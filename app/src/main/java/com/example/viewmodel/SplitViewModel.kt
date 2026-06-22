package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.SplitSession
import com.example.data.SplitSessionRepository
import com.example.engine.SplitProgressListener
import com.example.engine.VideoMetadata
import com.example.engine.VideoSplitterEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class SplitViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getDatabase(application)
    private val repository = SplitSessionRepository(database.splitSessionDao())

    val historyState: StateFlow<List<SplitSession>> = repository.allSessions
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _selectedUri = MutableStateFlow<Uri?>(null)
    val selectedUri: StateFlow<Uri?> = _selectedUri.asStateFlow()

    private val _metadata = MutableStateFlow<VideoMetadata?>(null)
    val metadata: StateFlow<VideoMetadata?> = _metadata.asStateFlow()

    private val _partDurationSec = MutableStateFlow(30)
    val partDurationSec: StateFlow<Int> = _partDurationSec.asStateFlow()

    private val _customDurationText = MutableStateFlow("30")
    val customDurationText: StateFlow<String> = _customDurationText.asStateFlow()

    private val _trimStartMs = MutableStateFlow(0L)
    val trimStartMs: StateFlow<Long> = _trimStartMs.asStateFlow()

    private val _trimEndMs = MutableStateFlow(0L)
    val trimEndMs: StateFlow<Long> = _trimEndMs.asStateFlow()

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _processingProgress = MutableStateFlow(0f)
    val processingProgress: StateFlow<Float> = _processingProgress.asStateFlow()

    private val _processingPart = MutableStateFlow(1)
    val processingPart: StateFlow<Int> = _processingPart.asStateFlow()

    private val _totalParts = MutableStateFlow(1)
    val totalParts: StateFlow<Int> = _totalParts.asStateFlow()

    private val _processingStatusLabel = MutableStateFlow("")
    val processingStatusLabel: StateFlow<String> = _processingStatusLabel.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _successMessage = MutableStateFlow<String?>(null)
    val successMessage: StateFlow<String?> = _successMessage.asStateFlow()

    private val _lastSplitResultUris = MutableStateFlow<List<String>?>(null)
    val lastSplitResultUris: StateFlow<List<String>?> = _lastSplitResultUris.asStateFlow()

    fun selectVideo(uri: Uri?) {
        _selectedUri.value = uri
        _errorMessage.value = null
        _successMessage.value = null
        _lastSplitResultUris.value = null
        if (uri != null) {
            viewModelScope.launch(Dispatchers.IO) {
                _isProcessing.value = true
                _processingStatusLabel.value = "Reading video metadata..."
                val meta = VideoSplitterEngine.getVideoMetadata(getApplication(), uri)
                _metadata.value = meta
                if (meta != null) {
                    _trimStartMs.value = 0L
                    _trimEndMs.value = meta.durationMs
                } else {
                    _errorMessage.value = "Failed to load video info. Some video formats might not be supported."
                }
                _isProcessing.value = false
            }
        } else {
            _metadata.value = null
            _trimStartMs.value = 0L
            _trimEndMs.value = 0L
        }
    }

    fun setPartDuration(duration: Int) {
        _partDurationSec.value = duration
    }

    fun setCustomDurationText(text: String) {
        _customDurationText.value = text
        text.toIntOrNull()?.let {
            if (it > 0) {
                _partDurationSec.value = it
            }
        }
    }

    fun setTrimRange(startMs: Long, endMs: Long) {
        _trimStartMs.value = startMs
        _trimEndMs.value = endMs
    }

    fun clearMessages() {
        _errorMessage.value = null
        _successMessage.value = null
        _lastSplitResultUris.value = null
    }

    fun deleteHistorySession(id: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteSessionById(id)
        }
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearHistory()
        }
    }

    fun splitVideo() {
        val uri = _selectedUri.value ?: run {
            _errorMessage.value = "No video selected"
            return
        }
        val meta = _metadata.value ?: run {
            _errorMessage.value = "Failed to load video details"
            return
        }

        val targetDuration = if (_partDurationSec.value <= 0) {
            _customDurationText.value.toIntOrNull() ?: 30
        } else {
            _partDurationSec.value
        }

        if (targetDuration <= 0) {
            _errorMessage.value = "Please enter a valid part duration"
            return
        }

        val startMs = _trimStartMs.value
        val endMs = _trimEndMs.value
        if (startMs >= endMs || endMs > meta.durationMs) {
            _errorMessage.value = "Invalid trimming range"
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            _isProcessing.value = true
            _errorMessage.value = null
            _successMessage.value = null
            
            _processingStatusLabel.value = "Preparing local cache files..."
            val localCacheFile = VideoSplitterEngine.copyUriToTempFile(getApplication(), uri)
            
            if (localCacheFile == null) {
                _errorMessage.value = "Could not read input video. Make sure you have enough storage space."
                _isProcessing.value = false
                return@launch
            }

            try {
                _processingStatusLabel.value = "Analyzing splitting timeline..."
                _processingProgress.value = 0f

                val splitOutputs = VideoSplitterEngine.splitVideoFile(
                    context = getApplication(),
                    inputFile = localCacheFile,
                    partDurationSec = targetDuration,
                    trimStartMs = startMs,
                    trimEndMs = endMs,
                    listener = object : SplitProgressListener {
                        override fun onProgress(percentage: Float, currentPart: Int, totalParts: Int) {
                            _processingProgress.value = percentage
                            _processingPart.value = currentPart
                            _totalParts.value = totalParts
                            _processingStatusLabel.value = "Extracting clip $currentPart of $totalParts..."
                        }
                    }
                )

                if (splitOutputs.isEmpty()) {
                    _errorMessage.value = "Splitting failed. The video codec is not supported or the duration is too short."
                    _isProcessing.value = false
                    return@launch
                }

                _processingStatusLabel.value = "Saving split files to public Movies directory..."
                val savedUris = mutableListOf<String>()
                
                splitOutputs.forEachIndexed { idx, file ->
                    val segmentName = "${meta.fileName.substringBeforeLast(".")}_part_${idx + 1}.mp4"
                    val savedUri = VideoSplitterEngine.saveVideoToGallery(getApplication(), file, segmentName)
                    if (savedUri != null) {
                        savedUris.add(savedUri.toString())
                    }
                    try { file.delete() } catch (ex: Exception) { ex.printStackTrace() }
                }

                if (savedUris.isEmpty()) {
                    _errorMessage.value = "Failed to save files. Check available storage."
                    _isProcessing.value = false
                    return@launch
                }

                val session = SplitSession(
                    originalFileName = meta.fileName,
                    originalDurationMs = endMs - startMs,
                    originalSizeBytes = meta.sizeBytes,
                    splitDurationSec = targetDuration,
                    partsCount = savedUris.size,
                    filePathsJson = savedUris.joinToString(";")
                )
                repository.insertSession(session)

                _lastSplitResultUris.value = savedUris
                _successMessage.value = "Split complete! Created ${savedUris.size} clips in Movies/StatusSplitter."
            } catch (e: Exception) {
                e.printStackTrace()
                _errorMessage.value = "Error during splitting: ${e.localizedMessage}"
            } finally {
                try { localCacheFile.delete() } catch (e: Exception) { e.printStackTrace() }
                _isProcessing.value = false
            }
        }
    }
}
