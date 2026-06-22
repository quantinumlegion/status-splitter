package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import android.widget.VideoView
import android.widget.MediaController
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.SplitSession
import com.example.engine.VideoMetadata
import com.example.ui.theme.*
import com.example.viewmodel.SplitViewModel
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.ceil

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitDashboardScreen(
    viewModel: SplitViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val history by viewModel.historyState.collectAsStateWithLifecycle()
    val selectedUri by viewModel.selectedUri.collectAsStateWithLifecycle()
    val metadata by viewModel.metadata.collectAsStateWithLifecycle()
    val partDurationSec by viewModel.partDurationSec.collectAsStateWithLifecycle()
    val customDurationText by viewModel.customDurationText.collectAsStateWithLifecycle()
    val trimStartMs by viewModel.trimStartMs.collectAsStateWithLifecycle()
    val trimEndMs by viewModel.trimEndMs.collectAsStateWithLifecycle()
    val lastSplitResultUris by viewModel.lastSplitResultUris.collectAsStateWithLifecycle()

    val isProcessing by viewModel.isProcessing.collectAsStateWithLifecycle()
    val processingProgress by viewModel.processingProgress.collectAsStateWithLifecycle()
    val processingPart by viewModel.processingPart.collectAsStateWithLifecycle()
    val totalParts by viewModel.totalParts.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val successMessage by viewModel.successMessage.collectAsStateWithLifecycle()
    val processingStatusLabel by viewModel.processingStatusLabel.collectAsStateWithLifecycle()

    var showClearHistoryDialog by remember { mutableStateOf(false) }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.selectVideo(uri)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = AmberPrimary.copy(alpha = 0.15f),
                            modifier = Modifier.size(36.dp),
                            border = BorderStroke(1.dp, AmberPrimary)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.ContentCut,
                                    contentDescription = null,
                                    tint = AmberPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Status Splitter",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = "Free Offline Video Slicer",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                },
                actions = {
                    if (history.isNotEmpty()) {
                        IconButton(onClick = { showClearHistoryDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Clear History",
                                tint = AccentCoral
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = DarkSlateBg,
                    titleContentColor = TextPrimary
                )
            )
        },
        containerColor = DarkSlateBg,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                item {
                    PrivacyBanner()
                }

                item {
                    if (selectedUri == null) {
                        EmptyPickerCard(
                            onClick = {
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            }
                        )
                    } else {
                        VideoInteractiveCard(
                            uri = selectedUri!!,
                            metadata = metadata,
                            trimStartMs = trimStartMs,
                            trimEndMs = trimEndMs,
                            onTrimChange = { start, end ->
                                viewModel.setTrimRange(start, end)
                            },
                            onDeselect = {
                                viewModel.selectVideo(null)
                            }
                        )
                    }
                }

                if (lastSplitResultUris != null) {
                    item {
                        UploadShareHubCard(
                            uris = lastSplitResultUris!!,
                            onShareAll = { shareVideoUris(context, lastSplitResultUris!!) },
                            onPlayClip = { playVideoUri(context, it) },
                            onShareClip = { shareVideoUris(context, listOf(it)) },
                            onClose = { viewModel.clearMessages() }
                        )
                    }
                }

                if (selectedUri != null && metadata != null) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, OutlinedBorder),
                            modifier = Modifier.fillMaxWidth().animateContentSize()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text(
                                    text = "Split Settings",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = LightAmber
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val presets = listOf(
                                        PresetOption(15, "Stories", "15s"),
                                        PresetOption(30, "WhatsApp", "30s"),
                                        PresetOption(60, "Short Feed", "60s"),
                                        PresetOption(0, "Custom", "Custom")
                                    )

                                    presets.forEach { preset ->
                                        val isSelected = (preset.sec == partDurationSec && preset.sec != 0) ||
                                                (preset.sec == 0 && partDurationSec <= 0)

                                        Button(
                                            onClick = {
                                                if (preset.sec > 0) {
                                                    viewModel.setPartDuration(preset.sec)
                                                } else {
                                                    viewModel.setPartDuration(-1)
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isSelected) AmberPrimary else DarkSlateBg,
                                                contentColor = if (isSelected) DarkCharcoal else TextPrimary
                                            ),
                                            border = BorderStroke(
                                                1.dp,
                                                if (isSelected) AmberPrimary else OutlinedBorder
                                            ),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(54.dp)
                                                .testTag("preset_${preset.label.lowercase()}"),
                                            contentPadding = PaddingValues(horizontal = 4.dp)
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = preset.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = preset.durationText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Normal
                                                )
                                            }
                                        }
                                    }
                                }

                                if (partDurationSec <= 0) {
                                    AnimatedVisibility(
                                        visible = true,
                                        enter = fadeIn() + expandVertically(),
                                        exit = fadeOut() + shrinkVertically()
                                    ) {
                                        OutlinedTextField(
                                            value = customDurationText,
                                            onValueChange = { viewModel.setCustomDurationText(it) },
                                            label = { Text("Clip Duration (seconds)", color = TextSecondary) },
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Number
                                            ),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedTextColor = TextPrimary,
                                                unfocusedTextColor = TextPrimary,
                                                focusedBorderColor = AmberPrimary,
                                                unfocusedBorderColor = OutlinedBorder,
                                                focusedLabelColor = AmberPrimary,
                                                cursorColor = AmberPrimary
                                            ),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("custom_duration_input")
                                        )
                                    }
                                }

                                val durationToSplit = (trimEndMs - trimStartMs)
                                val clipLength = if (partDurationSec <= 0) {
                                    customDurationText.toIntOrNull() ?: 30
                                } else {
                                    partDurationSec
                                }
                                val expectedParts = if (clipLength > 0) {
                                    ceil(durationToSplit.toDouble() / (clipLength * 1000)).toInt()
                                } else {
                                    1
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            color = DarkSlateBg,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        tint = LightAmber,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "This will split your trim duration (${formatMs(durationToSplit)}) into $expectedParts consecutive parts of $clipLength seconds. All audio and video lines remain perfectly synchronized.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        lineHeight = 16.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Button(
                                    onClick = { viewModel.splitVideo() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AmberPrimary,
                                        contentColor = DarkCharcoal
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(56.dp)
                                        .testTag("split_video_button")
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.MovieFilter,
                                            contentDescription = null
                                        )
                                        Text(
                                            text = "Split & Export Video (${expectedParts} Parts)",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (errorMessage != null || successMessage != null) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (errorMessage != null) AccentCoral.copy(alpha = 0.15f) else NeonTeal.copy(alpha = 0.15f)
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (errorMessage != null) AccentCoral else NeonTeal
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().animateContentSize()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = if (errorMessage != null) Icons.Default.Error else Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = if (errorMessage != null) AccentCoral else NeonTeal
                                    )
                                    Text(
                                        text = if (errorMessage != null) "Failed to Process" else "Splitting Complete!",
                                        fontWeight = FontWeight.Bold,
                                        color = if (errorMessage != null) AccentCoral else NeonTeal,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Spacer(modifier = Modifier.weight(1f))
                                    IconButton(
                                        onClick = { viewModel.clearMessages() },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "CloseAlert",
                                            tint = if (errorMessage != null) AccentCoral else NeonTeal,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = errorMessage ?: successMessage ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary
                                )

                                if (successMessage != null) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "💡 Tap the Share button in history below to quickly upload them sequentially to your WhatsApp status in correct order!",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = LightAmber
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Your Split History",
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = CircleShape,
                            color = OutlinedBorder,
                            modifier = Modifier.size(20.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = history.size.toString(),
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                if (history.isEmpty()) {
                    item {
                        EmptyHistoryCard(onSelectPlaceholder = {
                            videoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        })
                    }
                } else {
                    items(items = history, key = { it.id }) { session ->
                        HistoryItemCard(
                            session = session,
                            onShare = { shareVideoUris(context, session.filePathsJson.split(";")) },
                            onPlay = { 
                                val paths = session.filePathsJson.split(";")
                                if (paths.isNotEmpty()) {
                                    playVideoUri(context, paths[0])
                                }
                            },
                            onDelete = { viewModel.deleteHistorySession(session.id) }
                        )
                    }
                }
            }

            if (isProcessing) {
                ProcessingOverlay(
                    progress = processingProgress,
                    currentPart = processingPart,
                    totalParts = totalParts,
                    statusLabel = processingStatusLabel
                )
            }
        }
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            title = { Text("Clear All Split History?", fontWeight = FontWeight.Bold) },
            text = { Text("This will remove all logs from your local history. Original and exported clips will remain completely untouched in your gallery.", color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearHistory()
                        showClearHistoryDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentCoral)
                ) {
                    Text("Clear All", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text("Cancel", color = TextPrimary)
                }
            },
            containerColor = SurfaceCard,
            titleContentColor = TextPrimary,
            textContentColor = TextPrimary
        )
    }
}

@Composable
fun PrivacyBanner() {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, OutlinedBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = NeonTeal.copy(alpha = 0.15f),
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = NeonTeal,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "100% Secure & Offline Privacy",
                    color = TextPrimary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "This app process your videos entirely locally on your phone. No network connections are made and no video data ever leaves your device.",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 14.sp
                )
            }
        }
    }
}

@Composable
fun EmptyPickerCard(onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, OutlinedBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("select_video_picker")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 40.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = AmberPrimary.copy(alpha = 0.12f),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.VideoCall,
                        contentDescription = null,
                        tint = AmberPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Pick Video to Split",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = "Select any long mp4/mkv video file from your device",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = AmberPrimary,
                modifier = Modifier.height(38.dp)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Choose Video",
                        color = DarkCharcoal,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
fun VideoInteractiveCard(
    uri: Uri,
    metadata: VideoMetadata?,
    trimStartMs: Long,
    trimEndMs: Long,
    onTrimChange: (Long, Long) -> Unit,
    onDeselect: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, OutlinedBorder),
        modifier = Modifier.fillMaxWidth().testTag("interactive_video_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Movie,
                    contentDescription = null,
                    tint = AmberPrimary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = metadata?.fileName ?: "Loaded Video",
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (metadata != null) "${formatBytesToMB(metadata.sizeBytes)} • ${metadata.videoWidth}x${metadata.videoHeight}" else "Loading details...",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                IconButton(
                    onClick = onDeselect,
                    modifier = Modifier
                        .size(30.dp)
                        .background(OutlinedBorder, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Remove Video",
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .background(DarkSlateBg, RoundedCornerShape(12.dp))
                    .border(BorderStroke(1.dp, OutlinedBorder), RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val mediaController = MediaController(ctx)
                            mediaController.setAnchorView(this)
                            setMediaController(mediaController)
                        }
                    },
                    update = { view ->
                        if (view.tag != uri) {
                            view.tag = uri
                            view.setVideoURI(uri)
                            view.requestFocus()
                            view.seekTo(1)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (metadata != null) {
                var sliderPosition by remember(uri, metadata) {
                    mutableStateOf(0f..1f)
                }

                val originalDuration = metadata.durationMs
                val finalStart = (sliderPosition.start * originalDuration).toLong()
                val finalEnd = (sliderPosition.endInclusive * originalDuration).toLong()

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Trim Selection:",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = LightAmber
                        )
                        Text(
                            text = "${formatMs(finalStart)} - ${formatMs(finalEnd)} / Total ${formatMs(originalDuration)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    RangeSlider(
                        value = sliderPosition,
                        onValueChange = { range ->
                            sliderPosition = range
                            onTrimChange(
                                (range.start * originalDuration).toLong(),
                                (range.endInclusive * originalDuration).toLong()
                            )
                        },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            activeTrackColor = AmberPrimary,
                            inactiveTrackColor = OutlinedBorder,
                            thumbColor = LightAmber
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    val currentVal = (sliderPosition.start * originalDuration).toLong()
                                    val newVal = maxOf(0L, currentVal - 1000L)
                                    val newFrac = newVal.toFloat() / originalDuration
                                    val endFrac = sliderPosition.endInclusive
                                    if (newFrac < endFrac) {
                                        sliderPosition = newFrac..endFrac
                                        onTrimChange(newVal, (endFrac * originalDuration).toLong())
                                    }
                                },
                                colors = IconButtonDefaults.iconButtonColors(containerColor = OutlinedBorder.copy(alpha = 0.5f)),
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease Start", tint = TextPrimary, modifier = Modifier.size(16.dp))
                            }
                            Text(
                                text = "Start",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            IconButton(
                                onClick = {
                                    val currentVal = (sliderPosition.start * originalDuration).toLong()
                                    val endVal = (sliderPosition.endInclusive * originalDuration).toLong()
                                    val newVal = minOf(endVal - 1000L, currentVal + 1000L)
                                    val newFrac = newVal.toFloat() / originalDuration
                                    val endFrac = sliderPosition.endInclusive
                                    sliderPosition = newFrac..endFrac
                                    onTrimChange(newVal, endVal)
                                },
                                colors = IconButtonDefaults.iconButtonColors(containerColor = OutlinedBorder.copy(alpha = 0.5f)),
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase Start", tint = TextPrimary, modifier = Modifier.size(16.dp))
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    val currentVal = (sliderPosition.endInclusive * originalDuration).toLong()
                                    val startVal = (sliderPosition.start * originalDuration).toLong()
                                    val newVal = maxOf(startVal + 1000L, currentVal - 1000L)
                                    val newFrac = newVal.toFloat() / originalDuration
                                    val startFrac = sliderPosition.start
                                    sliderPosition = startFrac..newFrac
                                    onTrimChange(startVal, newVal)
                                },
                                colors = IconButtonDefaults.iconButtonColors(containerColor = OutlinedBorder.copy(alpha = 0.5f)),
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease End", tint = TextPrimary, modifier = Modifier.size(16.dp))
                            }
                            Text(
                                text = "End",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            IconButton(
                                onClick = {
                                    val currentVal = (sliderPosition.endInclusive * originalDuration).toLong()
                                    val newVal = minOf(originalDuration, currentVal + 1000L)
                                    val newFrac = newVal.toFloat() / originalDuration
                                    val startFrac = sliderPosition.start
                                    if (startFrac < newFrac) {
                                        sliderPosition = startFrac..newFrac
                                        onTrimChange((startFrac * originalDuration).toLong(), newVal)
                                    }
                                },
                                colors = IconButtonDefaults.iconButtonColors(containerColor = OutlinedBorder.copy(alpha = 0.5f)),
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase End", tint = TextPrimary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Start: ${formatMs(finalStart)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Text(
                            text = "Duration to split: ${formatMs(finalEnd - finalStart)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = AmberPrimary
                        )
                        Text(
                            text = "End: ${formatMs(finalEnd)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyHistoryCard(onSelectPlaceholder: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard.copy(alpha = 0.3f)),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, OutlinedBorder.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.VideoLibrary,
                contentDescription = null,
                tint = TextSecondary.copy(alpha = 0.5f),
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = "No local splits logged",
                color = TextSecondary,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            Text(
                text = "Items you copy or export will display here with direct one-tap sequential sharing options for quick status scheduling.",
                color = TextSecondary.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun HistoryItemCard(
    session: SplitSession,
    onShare: () -> Unit,
    onPlay: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, OutlinedBorder),
        modifier = Modifier.fillMaxWidth().testTag("history_item_${session.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = DarkSlateBg,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.ContentCut,
                            contentDescription = null,
                            tint = LightAmber,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = session.originalFileName,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Split into ${session.partsCount} pieces (${session.splitDurationSec}s per clip)",
                        color = NeonTeal,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Source Trim: ${formatMs(session.originalDurationMs)} • ${formatBytesToMB(session.originalSizeBytes)}",
                        color = TextSecondary,
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete item",
                        tint = AccentCoral.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            HorizontalDivider(color = OutlinedBorder, thickness = 1.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val formattedTime = remember(session.timestamp) {
                    val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
                    sdf.format(Date(session.timestamp))
                }
                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onPlay,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DarkSlateBg,
                            contentColor = TextPrimary
                        ),
                        border = BorderStroke(1.dp, OutlinedBorder),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = NeonTeal
                            )
                            Text("Play", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Button(
                        onClick = onShare,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LightAmber,
                            contentColor = DarkCharcoal
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp).testTag("share_button_${session.id}")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Text("Share Status Series", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProcessingOverlay(
    progress: Float,
    currentPart: Int,
    totalParts: Int,
    statusLabel: String
) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceCard),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, OutlinedBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .shadow(20.dp, RoundedCornerShape(24.dp)),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                CircularProgressIndicator(
                    progress = { progress / 100f },
                    color = AmberPrimary,
                    strokeWidth = 6.dp,
                    modifier = Modifier.size(72.dp),
                    trackColor = OutlinedBorder
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = statusLabel,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Clip $currentPart of $totalParts • ${progress.toInt()}% Finished",
                        color = NeonTeal,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                LinearProgressIndicator(
                    progress = { progress / 100f },
                    color = AmberPrimary,
                    trackColor = OutlinedBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )

                Text(
                    text = "Running purely offline. This copying process does not re-encode frames, preventing zero-quality degradation.",
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 15.sp
                )
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSecs = ms / 1000
    val hours = totalSecs / 3600
    val minutes = (totalSecs % 3600) / 60
    val seconds = totalSecs % 60
    return if (hours > 0) {
        String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
}

private fun formatBytesToMB(bytes: Long): String {
    if (bytes <= 0) return "0.00 MB"
    val mb = bytes.toDouble() / (1024 * 1024)
    return String.format(Locale.getDefault(), "%.2f MB", mb)
}

private fun shareVideoUris(context: Context, uriStrings: List<String>) {
    val uris = ArrayList<Uri>()
    uriStrings.forEach {
        try {
            if (it.isNotBlank()) {
                uris.add(Uri.parse(it))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    if (uris.isEmpty()) {
        Toast.makeText(context, "No clips found to share", Toast.LENGTH_SHORT).show()
        return
    }

    val intent = Intent().apply {
        if (uris.size == 1) {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            action = Intent.ACTION_SEND_MULTIPLE
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        type = "video/mp4"
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    
    context.startActivity(Intent.createChooser(intent, "Share consecutive Status clips to WhatsApp"))
}

private fun playVideoUri(context: Context, uriString: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(uriString), "video/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Could not open video player: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
    }
}

data class PresetOption(
    val sec: Int,
    val label: String,
    val durationText: String
)

@Composable
fun UploadShareHubCard(
    uris: List<String>,
    onShareAll: () -> Unit,
    onPlayClip: (String) -> Unit,
    onShareClip: (String) -> Unit,
    onClose: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(2.dp, NeonTeal),
        modifier = Modifier
            .fillMaxWidth()
            .shadow(12.dp, RoundedCornerShape(20.dp))
            .animateContentSize()
            .testTag("upload_share_hub_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = NeonTeal.copy(alpha = 0.15f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            tint = NeonTeal,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Upload & Share",
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        fontSize = 17.sp
                    )
                    Text(
                        text = "${uris.size} consecutive clips ready for any social app",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(30.dp)
                        .background(OutlinedBorder, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Hub",
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Text(
                text = "🔥 Upload your status clips to automatic storytelling series in correct sequential order:",
                style = MaterialTheme.typography.bodySmall,
                color = LightAmber,
                fontWeight = FontWeight.Medium
            )

            // Direct action button
            Button(
                onClick = onShareAll,
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeonTeal,
                    contentColor = DarkCharcoal
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Share Status Series",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }

            // Instructions Box
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DarkSlateBg, RoundedCornerShape(12.dp))
                    .border(BorderStroke(1.dp, OutlinedBorder), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "How to upload to WhatsApp / Instagram / Snapchat:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = "1. Tap 'Share Status Series' above.\n" +
                           "2. Choose your social app (e.g., WhatsApp, Instagram, or Facebook).\n" +
                           "3. Select 'My Status' or 'Your Story' with multi-select enabled.\n" +
                           "4. Clips are ordered automatically, so they transition seamlessly back-to-back!",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    lineHeight = 16.sp
                )
            }

            HorizontalDivider(color = OutlinedBorder, thickness = 1.dp)

            // Individual clips list header
            Text(
                text = "Individual Video Segments",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uris.forEachIndexed { index, uriStr ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DarkSlateBg, RoundedCornerShape(10.dp))
                            .border(BorderStroke(1.dp, OutlinedBorder), RoundedCornerShape(10.dp))
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = AmberPrimary.copy(alpha = 0.15f),
                                modifier = Modifier.size(28.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = (index + 1).toString(),
                                        color = AmberPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Text(
                                text = try {
                                    Uri.parse(uriStr).lastPathSegment ?: "Segment ${index + 1}.mp4"
                                } catch (e: Exception) {
                                    "Segment ${index + 1}.mp4"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = { onPlayClip(uriStr) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Play Part ${index + 1}",
                                    tint = NeonTeal,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onShareClip(uriStr) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Send,
                                    contentDescription = "Share Part ${index + 1}",
                                    tint = AmberPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

