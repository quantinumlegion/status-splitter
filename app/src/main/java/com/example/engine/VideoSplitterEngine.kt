package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import kotlin.math.ceil

data class VideoMetadata(
    val fileName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val videoWidth: Int,
    val videoHeight: Int,
    val bitRate: Int,
    val mimeType: String
)

interface SplitProgressListener {
    fun onProgress(percentage: Float, currentPart: Int, totalParts: Int)
}

object VideoSplitterEngine {

    fun copyUriToTempFile(context: Context, uri: Uri): File? {
        return try {
            val tempFile = File(context.cacheDir, "splitter_input_${System.currentTimeMillis()}.mp4")
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                FileOutputStream(tempFile).use { outputStream ->
                    inputStream.copyTo(outputStream)
                }
            }
            if (tempFile.exists() && tempFile.length() > 0) tempFile else null
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun getVideoMetadata(context: Context, uri: Uri): VideoMetadata? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            val durationMs = durationStr?.toLongOrNull() ?: 0L
            val widthStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val width = widthStr?.toIntOrNull() ?: 0
            val heightStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            val height = heightStr?.toIntOrNull() ?: 0
            val bitRateStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
            val bitRate = bitRateStr?.toIntOrNull() ?: 0
            val mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) ?: "video/mp4"

            var fileName = "Selected Video.mp4"
            var sizeBytes = 0L
            
            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (cursor.moveToFirst()) {
                        if (nameIndex != -1) {
                            fileName = cursor.getString(nameIndex) ?: fileName
                        }
                        if (sizeIndex != -1) {
                            sizeBytes = cursor.getLong(sizeIndex)
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            if (sizeBytes == 0L) {
                // Fallback size check if content provider returns 0
                try {
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                        sizeBytes = afd.length
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            VideoMetadata(
                fileName = fileName,
                durationMs = durationMs,
                sizeBytes = sizeBytes,
                videoWidth = width,
                videoHeight = height,
                bitRate = bitRate,
                mimeType = mime
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            try {
                retriever.release()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun splitVideoFile(
        context: Context,
        inputFile: File,
        partDurationSec: Int,
        trimStartMs: Long,
        trimEndMs: Long,
        listener: SplitProgressListener
    ): List<File> {
        val outputs = mutableListOf<File>()
        val segmentDurationUs = partDurationSec * 1000L * 1000L
        val finalTrimStartUs = trimStartMs * 1000L
        val finalTrimEndUs = trimEndMs * 1000L

        val totalTrimDurationUs = finalTrimEndUs - finalTrimStartUs
        if (totalTrimDurationUs <= 0) return emptyList()

        val partsCount = ceil(totalTrimDurationUs.toDouble() / segmentDurationUs).toInt()

        for (i in 0 until partsCount) {
            val partStartUs = finalTrimStartUs + (i * segmentDurationUs)
            val partEndUs = minOf(partStartUs + segmentDurationUs, finalTrimEndUs)

            val partIndex = i + 1
            val outputFile = File(context.cacheDir, "split_part_${partIndex}_${System.currentTimeMillis()}.mp4")
            
            val success = extractVideoSegment(inputFile, outputFile, partStartUs, partEndUs)
            if (success && outputFile.exists() && outputFile.length() > 0) {
                outputs.add(outputFile)
            }

            val progress = (partIndex.toFloat() / partsCount) * 100f
            listener.onProgress(progress, partIndex, partsCount)
        }

        return outputs
    }

    private fun extractVideoSegment(inputFile: File, outputFile: File, startUs: Long, endUs: Long): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(inputFile.absolutePath)
            val trackCount = extractor.trackCount

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val indexMap = HashMap<Int, Int>()
            val trackPresentationTimeOffsets = HashMap<Int, Long>()

            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    val outTrackIndex = muxer.addTrack(format)
                    indexMap[i] = outTrackIndex
                }
            }

            if (indexMap.isEmpty()) {
                return false
            }

            muxer.start()

            // Seek back to startUs for optimal processing
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            val bufferSize = 2 * 1024 * 1024 // 2MB frame buffer for heavy 4K/1080p
            val dstBuf = ByteBuffer.allocate(bufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            while (true) {
                bufferInfo.offset = 0
                bufferInfo.size = extractor.readSampleData(dstBuf, 0)

                if (bufferInfo.size < 0) {
                    break // EOS
                }

                val sampleTimeUs = extractor.sampleTime
                val trackIndex = extractor.sampleTrackIndex

                if (sampleTimeUs > endUs) {
                    break // Out of range boundary
                }

                if (indexMap.containsKey(trackIndex)) {
                    val outputTrack = indexMap[trackIndex]!!
                    val offset = trackPresentationTimeOffsets.getOrPut(trackIndex) { sampleTimeUs }

                    bufferInfo.presentationTimeUs = sampleTimeUs - offset
                    bufferInfo.flags = extractor.sampleFlags

                    muxer.writeSampleData(outputTrack, dstBuf, bufferInfo)
                }

                extractor.advance()
            }

            return true
        } catch (e: Exception) {
            e.printStackTrace()
            return false
        } finally {
            try {
                muxer?.stop()
                muxer?.release()
            } catch (e: Exception) {
                e.printStackTrace()
            }
            try {
                extractor.release()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun saveVideoToGallery(context: Context, file: File, displayName: String): Uri? {
        val resolver = context.contentResolver
        val videoCollection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val contentValues = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/StatusSplitter")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }

        val uri = resolver.insert(videoCollection, contentValues) ?: return null

        return try {
            resolver.openOutputStream(uri)?.use { outputStream ->
                FileInputStream(file).use { inputStream ->
                    inputStream.copyTo(outputStream)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
            }
            uri
        } catch (e: Exception) {
            e.printStackTrace()
            resolver.delete(uri, null, null)
            null
        }
    }
}
