package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.api.TextToneResponse
import com.example.data.api.EnvironmentScanResponse
import com.example.data.db.ReadTextRecord
import com.example.data.db.EnvironmentScanRecord
import com.example.ui.ApiState
import com.example.ui.MainViewModel
import com.example.ui.Novel
import com.example.ui.NovelChapter
import android.util.Log
import androidx.compose.ui.text.TextStyle
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// --- Color Constants for the Carbon Obsidian theme ---
val BgColor = Color(0xFF0C0C0E)
val CardColor = Color(0xFF141418)
val SurfaceTint = Color(0xFF1C1C22)
val TextLight = Color(0xFFE3E3E6)
val TextMuted = Color(0xFF90909A)
val NeonAccent = Color(0xFF00FFCC)
val AccentSec = Color(0xFF7F00FF)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    var hasCameraPermission by remember { mutableStateOf(false) }
    var hasRecordAudioPermission by remember { mutableStateOf(false) }

    // Permission launchers
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCameraPermission = isGranted
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasRecordAudioPermission = isGranted
    }

    // Check on launch
    LaunchedEffect(Unit) {
        val permission = Manifest.permission.CAMERA
        val isGranted = ContextCompat.checkSelfPermission(context, permission) == android.content.pm.PackageManager.PERMISSION_GRANTED
        hasCameraPermission = isGranted
        if (!isGranted) {
            permissionLauncher.launch(permission)
        }

        val audioPermission = Manifest.permission.RECORD_AUDIO
        val isAudioGranted = ContextCompat.checkSelfPermission(context, audioPermission) == android.content.pm.PackageManager.PERMISSION_GRANTED
        hasRecordAudioPermission = isAudioGranted
        if (!isAudioGranted) {
            audioPermissionLauncher.launch(audioPermission)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Don Text",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = TextLight,
                                letterSpacing = 0.5.sp
                            )
                        )
                        Text(
                            text = "AI Voice Reader & Camera Scanner",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = TextMuted,
                                letterSpacing = 1.sp
                            )
                        )
                    }
                },
                actions = {
                    Row(
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .background(
                                color = if (viewModel.isTtsReady) Color(0xFF1B5E20) else Color(0xFFB71C1C),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (viewModel.isTtsReady) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = "TTS Status",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (viewModel.isTtsReady) "TTS ACTIVE" else "TTS LOADING",
                            style = TextStyle(fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BgColor,
                    titleContentColor = TextLight
                )
            )
        },
        bottomBar = {
            CustomBottomNav(
                activeIndex = viewModel.activeTab,
                onTabSelected = {
                    viewModel.activeTab = it
                    // Stop TTS reading automatically when switching tabs
                    viewModel.stopSpeaking()
                }
            )
        },
        containerColor = BgColor
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            ConnectivityStatusBar(viewModel)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (viewModel.activeTab) {
                    0 -> TextVoiceTab(viewModel)
                    1 -> CameraScannerTab(viewModel, hasCameraPermission) {
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                    2 -> NovelsTab(viewModel)
                    3 -> NotesTab(viewModel)
                    4 -> HistoryArchiveTab(viewModel)
                }
            }
        }
    }
}

// --- TAB 1: TEXT TO VOICE READER ---

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun TextVoiceTab(viewModel: MainViewModel) {
    val scrollState = rememberScrollState()
    
    // Sample document datasets
    val sampleDocs = listOf(
        SampleDoc("🎉 Birthday Greeting", "Wow! Happy birthday to my absolute favorite human being! I hope your day is overflowing with laughter, sweet surprises, and lots of cake! You deserve all the joy in the world today!"),
        SampleDoc("👻 Haunted Manor", "The wind whistled coldly through the decaying wood panels. No one had entered the black ruins of Oakshire Manor since the shadows claimed it sixty winters ago. Then, from the attic, came the unmistakable creak of footsteps..."),
        SampleDoc("📈 Q3 Boardroom Report", "Our performance during the third quarter indicates solid expansion in key demographics. Digital subscription yields rose by fifteen percent. Operational costs decremented, aligning closely with conservative executive targets. We anticipate steady, risk-mitigated growth in final segments."),
        SampleDoc("🌿 Morning Stream Meditation", "Settle in, close your gently heavy eyes, and notice your soft, rhythmic breathing in and out. Hear the flowing forest water of the creek. Let the cool pine breeze carry away your cluttered anxieties. Simply be present in the quiet green around you.")
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // AI Waveform visual feedback of the spoken vibe
        AnimatedVibeAuraCard(viewModel)

        Spacer(modifier = Modifier.height(16.dp))

        // Preloaded Document presets
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
        ) {
            Text(
                text = "Select Document or Sample Scene",
                style = MaterialTheme.typography.titleSmall,
                color = TextLight,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sampleDocs) { doc ->
                    Card(
                        onClick = {
                            viewModel.typingText = doc.content
                            viewModel.selectedDocName = doc.title
                            viewModel.stopSpeaking()
                        },
                        colors = CardDefaults.cardColors(
                            containerColor = if (viewModel.selectedDocName == doc.title) SurfaceTint else CardColor
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (viewModel.selectedDocName == doc.title) NeonAccent else Color.Transparent
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("doc_card_${doc.title.replace(" ", "_")}")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = doc.title,
                                style = TextStyle(
                                    color = if (viewModel.selectedDocName == doc.title) NeonAccent else TextMuted,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Dynamic Text Input Box
        OutlinedTextField(
            value = viewModel.typingText,
            onValueChange = {
                viewModel.typingText = it
                viewModel.selectedDocName = "Custom Source"
            },
            placeholder = {
                Text(
                    text = "Type messages or paste documents here to test AI vocal readers...",
                    color = TextMuted
                )
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = CardColor,
                unfocusedContainerColor = CardColor,
                focusedTextColor = TextLight,
                unfocusedTextColor = TextLight,
                focusedBorderColor = NeonAccent,
                unfocusedBorderColor = Color(0xFF282830)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .widthIn(max = 600.dp)
                .testTag("vocal_input_box"),
            shape = RoundedCornerShape(16.dp)
        )

        Spacer(modifier = Modifier.height(18.dp))

        // Large Readout Trigger block
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = {
                    viewModel.analyzeAndSpeakText(viewModel.typingText)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeonAccent,
                    contentColor = BgColor
                ),
                enabled = viewModel.typingText.isNotBlank() && viewModel.isTtsReady,
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("read_out_loud_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Speak Icon"
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "AI Voice Readout!",
                    style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 15.sp)
                )
            }

            if (viewModel.isSpeaking) {
                IconButton(
                    onClick = { viewModel.stopSpeaking() },
                    modifier = Modifier
                        .size(52.dp)
                        .background(color = Color(0xFFB71C1C), shape = RoundedCornerShape(14.dp))
                        .testTag("stop_speaking_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = "Stop Speech",
                        tint = Color.White
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // API Loading state for evaluation
        AnimatedVisibility(
            visible = viewModel.toneAnalysisState is ApiState.Loading,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = NeonAccent)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text("Don Text analyzing context...", fontWeight = FontWeight.Bold, color = TextLight)
                        Text("Calculating sentiments, tone pitch, speed rate...", fontSize = 11.sp, color = TextMuted)
                    }
                }
            }
        }

        // Action feedback when success
        if (viewModel.toneAnalysisState is ApiState.Success) {
            val response = (viewModel.toneAnalysisState as ApiState.Success<TextToneResponse>).data
            Card(
                colors = CardDefaults.cardColors(containerColor = CardColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .shadow(12.dp, RoundedCornerShape(16.dp)),
                border = BorderStroke(1.dp, Color(0xFF282830)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = response.emoji,
                            fontSize = 32.sp,
                            modifier = Modifier
                                .background(
                                    color = Color(android.graphics.Color.parseColor(response.vibeColor)).copy(alpha = 0.15f),
                                    shape = CircleShape
                                )
                                .padding(8.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(
                                text = "Tone: ${response.sentiment}",
                                fontWeight = FontWeight.Bold,
                                color = TextLight,
                                fontSize = 18.sp
                            )
                            Text(
                                text = "Pitch: ${response.pitch}x  |  Speed Rate: ${response.speechRate}x",
                                fontSize = 12.sp,
                                color = TextMuted
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Divider(color = Color(0xFF202028))
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Why this voice?",
                        fontWeight = FontWeight.Bold,
                        color = Color(android.graphics.Color.parseColor(response.vibeColor)),
                        fontSize = 11.sp,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = response.explanation,
                        color = TextLight,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }

        // Display error if present
        if (viewModel.toneAnalysisState is ApiState.Error) {
            val errMsg = (viewModel.toneAnalysisState as ApiState.Error).message
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF2C1318)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(modifier = Modifier.padding(16.dp)) {
                    Icon(Icons.Default.Error, contentDescription = "Error icon", tint = Color.Red)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("Vibe analysis issue", color = Color.White, fontWeight = FontWeight.Bold)
                        Text(errMsg, color = Color(0xFFFFB4AB), fontSize = 12.sp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        TranslationPanel(viewModel)

        Spacer(modifier = Modifier.height(16.dp))
        ComprehensionQuizPanel(viewModel)

        Spacer(modifier = Modifier.height(16.dp))
        VoiceCommandControlPanel(viewModel)
    }
}

@Composable
fun VoiceCommandControlPanel(viewModel: MainViewModel) {
    if (!viewModel.isSpeaking && !viewModel.isNarratorPaused) return

    val currentSentence = viewModel.sentencesToSpeak.getOrNull(viewModel.currentSentenceIndex) ?: ""
    val totalSentences = viewModel.sentencesToSpeak.size
    val progressPercent = if (totalSentences > 0) {
        (viewModel.currentSentenceIndex.toFloat() / totalSentences.toFloat())
    } else {
        0f
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardColor),
        border = BorderStroke(1.dp, NeonAccent.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .shadow(8.dp, RoundedCornerShape(16.dp))
            .padding(vertical = 12.dp)
            .testTag("voice_narration_control_panel")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header: Live state
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(
                                color = if (viewModel.isNarratorPaused) Color(0xFFFF9800) else NeonAccent,
                                shape = CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (viewModel.isNarratorPaused) "NARRATION PAUSED" else "NARRATOR PLAYING",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (viewModel.isNarratorPaused) Color(0xFFFF9800) else NeonAccent,
                        letterSpacing = 1.sp
                    )
                }

                Text(
                    text = "Sentence ${if (totalSentences > 0) viewModel.currentSentenceIndex + 1 else 0} of $totalSentences",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = TextMuted
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Subtitle / Active sentence text
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceTint, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Text(
                        text = "Now Reading:",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextMuted,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (currentSentence.isNotBlank()) "\"$currentSentence\"" else "... finished ...",
                        fontSize = 14.sp,
                        color = TextLight,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 18.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Progress bar
            LinearProgressIndicator(
                progress = { progressPercent },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = NeonAccent,
                trackColor = SurfaceTint
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Control Buttons Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (viewModel.isNarratorPaused) {
                    IconButton(
                        onClick = { viewModel.continueNarrating() },
                        modifier = Modifier
                            .size(44.dp)
                            .background(NeonAccent.copy(alpha = 0.15f), CircleShape)
                            .testTag("narrator_play_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Resume narration",
                            tint = NeonAccent
                        )
                    }
                } else {
                    IconButton(
                        onClick = { viewModel.pauseNarrating() },
                        modifier = Modifier
                            .size(44.dp)
                            .background(Color(0xFFFFA000).copy(alpha = 0.15f), CircleShape)
                            .testTag("narrator_pause_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Pause,
                            contentDescription = "Pause narration",
                            tint = Color(0xFFFFA000)
                        )
                    }
                }

                IconButton(
                    onClick = { viewModel.stopSpeaking() },
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color(0xFFD32F2F).copy(alpha = 0.15f), CircleShape)
                        .testTag("narrator_stop_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = "Stop speaking altogether",
                        tint = Color(0xFFD32F2F)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF222228)))
            Spacer(modifier = Modifier.height(12.dp))

            // Voice Command Controls UI sub-block
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (viewModel.isListeningForVoiceCommands) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = "Mic Indicator",
                            tint = if (viewModel.isListeningForVoiceCommands) NeonAccent else TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (viewModel.isListeningForVoiceCommands) "Live Mic Listening" else "Mic Standby",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (viewModel.isListeningForVoiceCommands) NeonAccent else TextMuted
                        )
                    }

                    if (viewModel.lastVoiceCommandDetected.isNotBlank()) {
                        Text(
                            text = viewModel.lastVoiceCommandDetected,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = NeonAccent,
                            modifier = Modifier
                                .background(NeonAccent.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    } else {
                        Text(
                            text = "Say 'Pause' / 'Continue'",
                            fontSize = 10.sp,
                            color = TextMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "QUICK VOICE ACTION SIMULATOR",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentSec,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.simulateVoiceCommand("pause") },
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceTint),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                    ) {
                        Text("🗣️ Say 'Pause'", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextLight)
                    }

                    Button(
                        onClick = { viewModel.simulateVoiceCommand("continue") },
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceTint),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                    ) {
                        Text("🗣️ Say 'Continue'", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextLight)
                    }
                }
            }
        }
    }
}

// --- TAB 2: ENVIRONMENT CAMERA SCANNER ---

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun CameraScannerTab(
    viewModel: MainViewModel,
    hasCameraPermission: Boolean,
    onRequestPermission: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isLiveActive by remember { mutableStateOf(false) }

    isLiveActive = viewModel.environmentPresets[viewModel.selectedPresetIndex].presetId == "live_camera"

    // Process CameraProvider objects for CameraX live rendering
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }
    var imageCapture: ImageCapture? by remember { mutableStateOf(null) }

    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Environment Scanner Vibe Eye",
            style = MaterialTheme.typography.titleMedium,
            color = TextLight,
            modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp)
        )
        Text(
            text = "Leverages Gemini multimodal vision to capture, translate text, list layout elements, and analyze structural wellness in your physical zone.",
            fontSize = 12.sp,
            color = TextMuted,
            modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp).padding(bottom = 12.dp)
        )

        // Select Input Mode (Dropdown Carousel)
        Card(
            colors = CardDefaults.cardColors(containerColor = CardColor),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(bottom = 16.dp),
            border = BorderStroke(1.dp, Color(0xFF282830))
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "Source Selection:",
                    style = TextStyle(fontSize = 11.sp, color = TextMuted, fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(viewModel.environmentPresets.size) { index ->
                        val preset = viewModel.environmentPresets[index]
                        val isSelected = viewModel.selectedPresetIndex == index
                        Card(
                            onClick = {
                                viewModel.selectedPresetIndex = index
                                viewModel.cameraScanState = ApiState.Idle
                                viewModel.capturedBitmapForAnalysis = null
                            },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) SurfaceTint else BgColor
                            ),
                            border = BorderStroke(1.dp, if (isSelected) NeonAccent else Color.Transparent)
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    text = if (preset.presetId == "live_camera") "CAMERA LIVE 📷" else preset.title,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) NeonAccent else TextMuted
                                )
                            }
                        }
                    }
                }
                Text(
                    text = viewModel.environmentPresets[viewModel.selectedPresetIndex].description,
                    fontSize = 11.sp,
                    color = TextMuted,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        // Camera Feed Bounding Card View representation
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .height(300.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.Black)
                .border(2.dp, if (viewModel.cameraScanState is ApiState.Loading) NeonAccent else Color(0xFF222228), ShapeDefaults.Medium),
            contentAlignment = Alignment.Center
        ) {
            if (isLiveActive) {
                if (hasCameraPermission) {
                    // Integrate CameraX Android Surface Preview
                    val previewView = remember { PreviewView(context) }
                    
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize()
                    )

                    DisposableEffect(lifecycleOwner) {
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }
                        imageCapture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                            .build()

                        val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

                        try {
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                cameraSelector,
                                preview,
                                imageCapture
                            )
                        } catch (exc: Exception) {
                            Log.e("DonTextCamera", "Bind failed for live preview component", exc)
                        }

                        onDispose {
                            cameraProvider.unbindAll()
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = "Camera Access Needed", tint = TextMuted, modifier = Modifier.size(54.dp))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Live feed requires camera permissions", color = TextMuted, textAlign = TextAlign.Center, fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onRequestPermission,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonAccent, contentColor = BgColor)
                        ) {
                            Text("Grant Permission", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            } else {
                // Testing Preset Rendering mockup display
                val currentPresetItem = viewModel.environmentPresets[viewModel.selectedPresetIndex]
                val styleId = if (currentPresetItem.presetId == "live_camera") "home_office" else currentPresetItem.presetId
                val tempPreset = viewModel.capturedBitmapForAnalysis
                    ?: remember(styleId) { viewModel.generateSamplePresetBitmap(styleId) }

                Image(
                    bitmap = tempPreset.asImageBitmap(),
                    contentDescription = "Scenic testing layout preview",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                
                // Overlay identifying label
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                        .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Preset Simulation Feed Ready",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Trigger Button: Scan & Analyze Environment
        Button(
            onClick = {
                if (isLiveActive && hasCameraPermission && imageCapture != null) {
                    // Flash capture
                    imageCapture?.takePicture(
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageCapturedCallback() {
                            override fun onCaptureSuccess(image: androidx.camera.core.ImageProxy) {
                                val rotationDegrees = image.imageInfo.rotationDegrees
                                val buffer = image.planes[0].buffer
                                val bytes = ByteArray(buffer.capacity())
                                buffer.get(bytes)
                                val originalBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                
                                // Perform rotated adjustment
                                val matrix = android.graphics.Matrix()
                                matrix.postRotate(rotationDegrees.toFloat())
                                val rotatedBitmap = Bitmap.createBitmap(
                                    originalBitmap, 0, 0, originalBitmap.width, originalBitmap.height, matrix, true
                                )
                                
                                image.close()
                                
                                viewModel.performEnvironmentScan(rotatedBitmap)
                            }

                            override fun onError(exception: ImageCaptureException) {
                                Log.e("DonTextCamera", "Cap error", exception)
                                // Fallback
                                viewModel.performEnvironmentScan(null)
                            }
                        }
                    )
                } else {
                    // Fallback using elegant procedural draw presets
                    viewModel.performEnvironmentScan(null)
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NeonAccent, contentColor = BgColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .widthIn(max = 600.dp)
                .testTag("scan_environment_button"),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Default.DocumentScanner, contentDescription = "Lens Icon")
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isLiveActive) "Capture & Scan Live Lens!" else "Scan Preset Mock Area!",
                style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 15.sp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Loading display
        AnimatedVisibility(
            visible = viewModel.cameraScanState is ApiState.Loading,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = NeonAccent)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text("Decoding environment vibes...", fontWeight = FontWeight.Bold, color = TextLight)
                        Text("Scanning text layers, spatial objects, and advice guidelines...", fontSize = 11.sp, color = TextMuted)
                    }
                }
            }
        }

        // Camera capture success visual
        if (viewModel.cameraScanState is ApiState.Success) {
            val response = (viewModel.cameraScanState as ApiState.Success<EnvironmentScanResponse>).data
            Card(
                colors = CardDefaults.cardColors(containerColor = CardColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .shadow(8.dp, RoundedCornerShape(16.dp)),
                border = BorderStroke(1.dp, Color(0xFF282830)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .background(NeonAccent.copy(alpha = 0.15f), CircleShape)
                                .padding(8.dp)
                        ) {
                            Icon(Icons.Default.FilterVintage, contentDescription = "Vibe", tint = NeonAccent, modifier = Modifier.size(28.dp))
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text("Aesthetic Vibe Decoded:", fontSize = 11.sp, color = TextMuted, fontWeight = FontWeight.Bold)
                            Text(response.environmentVibe, fontWeight = FontWeight.Bold, color = TextLight, fontSize = 18.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Divider(color = Color(0xFF202028))
                    Spacer(modifier = Modifier.height(12.dp))

                    // SECTION 1: Detected Text elements in layout
                    Text("OCR CAMERA READOUTS", fontSize = 10.sp, color = NeonAccent, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(response.detectedText, color = TextLight, fontSize = 13.sp, modifier = Modifier.padding(bottom = 12.dp))

                    // SECTION 2: Layout objects identified list
                    Text("IDENTIFIED OBJECTS", fontSize = 10.sp, color = AccentSec, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        response.objectsFound.forEach { obj ->
                            Surface(
                                color = Color(0xFF1C1C22),
                                border = BorderStroke(1.dp, Color(0xFF282830)),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = obj,
                                    fontSize = 11.sp,
                                    color = TextLight,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // SECTION 3: Deeper meaning
                    Text("ENVIRONMENTAL ANALYSIS & BREAKDOWN", fontSize = 10.sp, color = TextMuted, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(response.meaningBreakdown, color = TextLight, fontSize = 13.sp, lineHeight = 18.sp)

                    Spacer(modifier = Modifier.height(14.dp))

                    // SECTION 4: Action tips
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F1A13)),
                        border = BorderStroke(1.dp, Color(0xFF1B5E20)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Spa, contentDescription = "Advice Icon", tint = Color(0xFF81C784), modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("Aesthetic Advice Tip:", fontSize = 10.sp, color = Color(0xFFC8E6C9), fontWeight = FontWeight.Bold)
                                Text(response.suggestedAction, color = Color.White, fontSize = 12.sp, lineHeight = 16.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Bonus connection: Read layout breakdown text out loud using AI adaptive TTS pitch & rate!
                    Button(
                        onClick = {
                            val summarySpeechText = "Your environment vibe is ${response.environmentVibe}. ${response.meaningBreakdown} My top advice for you: ${response.suggestedAction}"
                            viewModel.analyzeAndSpeakText(summarySpeechText)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentSec, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(44.dp)
                    ) {
                        Icon(Icons.Default.RecordVoiceOver, contentDescription = "Speak analysis", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Read Breakdown Out Loud!", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }

        // Display error description
        if (viewModel.cameraScanState is ApiState.Error) {
            val errMsg = (viewModel.cameraScanState as ApiState.Error).message
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF2C1318)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(modifier = Modifier.padding(16.dp)) {
                    Icon(Icons.Default.Error, contentDescription = "Error icon", tint = Color.Red)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("Visual analysis failed", color = Color.White, fontWeight = FontWeight.Bold)
                        Text(errMsg, color = Color(0xFFFFB4AB), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

// --- TAB 3: ARCHIVE HISTORY LOGS ---

@Composable
fun HistoryArchiveTab(viewModel: MainViewModel) {
    val textHistoryList by viewModel.textHistory.collectAsStateWithLifecycle()
    val scanHistoryList by viewModel.scanHistory.collectAsStateWithLifecycle()
    var selectedCategoryIndex by remember { mutableIntStateOf(0) } // 0: Spoken Texts, 1: Camera Scans

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Local Archive Archive",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextLight
                )
                Text(
                    text = "Secure local persistence repository logs",
                    fontSize = 11.sp,
                    color = TextMuted
                )
            }

            // Clear history button elements
            IconButton(
                onClick = {
                    if (selectedCategoryIndex == 0) {
                        viewModel.clearAllTextHistory()
                    } else {
                        viewModel.clearAllScanHistory()
                    }
                },
                modifier = Modifier.testTag("clear_history_bin")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteSweep,
                    contentDescription = "Clear History",
                    tint = Color(0xFF9E2A2B)
                )
            }
        }

        // Category tab buttons switcher (Text vs Scanner)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .height(44.dp)
                .background(Color(0xFF14141A), RoundedCornerShape(12.dp))
                .padding(3.dp)
        ) {
            listOf("AI Spoken Readings", "Environmental Vision Scans").forEachIndexed { index, title ->
                val isSelected = selectedCategoryIndex == index
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(
                            color = if (isSelected) SurfaceTint else Color.Transparent,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { selectedCategoryIndex = index }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        style = TextStyle(
                            color = if (isSelected) NeonAccent else TextMuted,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // History logs render listing
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 600.dp)
        ) {
            if (selectedCategoryIndex == 0) {
                if (textHistoryList.isEmpty()) {
                    EmptyStateCard("No Spoken Readings", "Read texts using AI Adaptive voice on the reader panel to see logs saved here.", Icons.Outlined.SpeakerNotes)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(textHistoryList) { rec ->
                            TextHistoryItemCard(rec, onDelete = { viewModel.deleteTextRecord(rec.id) }, onPlay = {
                                viewModel.typingText = rec.originalText
                                viewModel.selectedDocName = "History Record"
                                viewModel.activeTab = 0
                                viewModel.analyzeAndSpeakText(rec.originalText)
                            })
                        }
                    }
                }
            } else {
                if (scanHistoryList.isEmpty()) {
                    EmptyStateCard("No Camera Scans", "Engage visual scans with live camera or presets to view insights saved here.", Icons.Outlined.PhotoCamera)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(scanHistoryList) { rec ->
                            ScanHistoryItemCard(rec, onDelete = { viewModel.deleteScanRecord(rec.id) })
                        }
                    }
                }
            }
        }
    }
}

// --- SUB-COMPONENTS & HELPERS ---

@Composable
fun AnimatedVibeAuraCard(viewModel: MainViewModel) {
    val auraColorStr = viewModel.activeVibeColor
    val moodColor = remember(auraColorStr) {
        try {
            Color(android.graphics.Color.parseColor(auraColorStr))
        } catch (e: Exception) {
            Color(0xFF2E7D32)
        }
    }

    // Glowing animation duration parameters
    val infiniteTransition = rememberInfiniteTransition()
    val glowScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        )
    )

    // Animated face waveform oscillation
    val waveOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 24f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        )
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = CardColor),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Color(0xFF282830)),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .shadow(16.dp, RoundedCornerShape(24.dp))
            .drawBehind {
                if (viewModel.isSpeaking) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(moodColor.copy(alpha = 0.28f), Color.Transparent),
                            radius = size.width * glowScale
                        )
                    )
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Visual Wave Form
            Box(
                modifier = Modifier
                    .size(90.dp)
                    .background(
                        brush = Brush.verticalGradient(
                            listOf(moodColor.copy(alpha = 0.4f), moodColor.copy(alpha = 0.05f))
                        ),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                IconButton(
                    onClick = {
                        if (viewModel.isSpeaking) viewModel.stopSpeaking()
                        else viewModel.analyzeAndSpeakText(viewModel.typingText)
                    },
                    modifier = Modifier.size(68.dp)
                ) {
                    if (viewModel.isSpeaking) {
                        // High-contrast equalizing audio ripplebars
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(40.dp, 60.dp, 50.dp, 30.dp, 55.dp).forEachIndexed { i, h ->
                                var animatedH by remember { mutableStateOf(h) }
                                LaunchedEffect(waveOffset) {
                                    animatedH = (15..h.value.toInt()).random().dp
                                }
                                Box(
                                    modifier = Modifier
                                        .width(5.dp)
                                        .height(animatedH)
                                        .background(moodColor, RoundedCornerShape(2.dp))
                                )
                            }
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Default.RecordVoiceOver,
                            contentDescription = "Speak Action Button",
                            tint = moodColor,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // AI dynamic subtitle status banner
            if (viewModel.isSpeaking) {
                Text(
                    text = "NOW PLAYING AI HARMONIC SPEECH",
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = moodColor,
                        letterSpacing = 1.5.sp
                    )
                )
            } else {
                Text(
                    text = "DON TEXT ENGINE READY",
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextMuted,
                        letterSpacing = 1.5.sp
                    )
                )
            }
        }
    }
}

@Composable
fun CustomBottomNav(activeIndex: Int, onTabSelected: (Int) -> Unit) {
    val items = listOf(
        NavigationItem("Reader", Icons.Default.RecordVoiceOver, Icons.Outlined.RecordVoiceOver),
        NavigationItem("Cam Lens", Icons.Default.Camera, Icons.Outlined.PhotoCamera),
        NavigationItem("Novels", Icons.Default.MenuBook, Icons.Outlined.MenuBook),
        NavigationItem("Notes", Icons.Default.EditNote, Icons.Outlined.EditNote),
        NavigationItem("Archive", Icons.Default.Archive, Icons.Outlined.Archive)
    )

    NavigationBar(
        containerColor = BgColor,
        tonalElevation = 8.dp,
        modifier = Modifier.navigationBarsPadding() // Edge-to-Edge System navigation pill safe drawing
    ) {
        items.forEachIndexed { index, item ->
            val isSelected = activeIndex == index
            NavigationBarItem(
                selected = isSelected,
                onClick = { onTabSelected(index) },
                icon = {
                    Icon(
                        imageVector = if (isSelected) item.activeIcon else item.inactiveIcon,
                        contentDescription = item.label,
                        tint = if (isSelected) NeonAccent else TextMuted
                    )
                },
                label = {
                    Text(
                        text = item.label,
                        style = TextStyle(
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) NeonAccent else TextMuted
                        )
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = SurfaceTint
                ),
                modifier = Modifier.testTag("nav_item_${item.label.lowercase()}")
            )
        }
    }
}

@Composable
fun TextHistoryItemCard(
    record: ReadTextRecord,
    onDelete: () -> Unit,
    onPlay: () -> Unit
) {
    val df = SimpleDateFormat("MMM dd, yyyy  HH:mm", Locale.getDefault())
    val formattedDate = df.format(Date(record.dateAdded))

    Card(
        colors = CardDefaults.cardColors(containerColor = CardColor),
        modifier = Modifier
            .fillMaxWidth()
            .shadow(2.dp, RoundedCornerShape(14.dp)),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color(0xFF222226))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = record.emoji,
                        fontSize = 18.sp,
                        modifier = Modifier
                            .background(
                                color = Color(android.graphics.Color.parseColor(record.vibeColor)).copy(alpha = 0.15f),
                                shape = CircleShape
                            )
                            .padding(6.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Tone: ${record.sentiment}",
                            fontWeight = FontWeight.Bold,
                            color = TextLight,
                            fontSize = 13.sp
                        )
                        Text(
                            text = formattedDate,
                            fontSize = 10.sp,
                            color = TextMuted
                        )
                    }
                }

                Row {
                    IconButton(
                        onClick = onPlay,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Play back", tint = NeonAccent)
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Trash", tint = Color(0xFFD32F2F))
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = record.originalText,
                color = TextLight,
                fontSize = 13.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 17.sp,
                modifier = Modifier.padding(start = 2.dp)
            )
        }
    }
}

@Composable
fun ScanHistoryItemCard(
    record: EnvironmentScanRecord,
    onDelete: () -> Unit
) {
    val df = SimpleDateFormat("MMM dd, yyyy  HH:mm", Locale.getDefault())
    val formattedDate = df.format(Date(record.dateAdded))

    Card(
        colors = CardDefaults.cardColors(containerColor = CardColor),
        modifier = Modifier
            .fillMaxWidth()
            .shadow(2.dp, RoundedCornerShape(14.dp)),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color(0xFF222226))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .background(AccentSec.copy(alpha = 0.15f), CircleShape)
                            .padding(6.dp)
                    ) {
                        Icon(Icons.Default.RemoveRedEye, contentDescription = "Eye", tint = AccentSec, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Vibe: ${record.environmentVibe}",
                            fontWeight = FontWeight.Bold,
                            color = TextLight,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Preset: ${record.imagePresetName} | $formattedDate",
                            fontSize = 10.sp,
                            color = TextMuted
                        )
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Trash", tint = Color(0xFFD32F2F))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Identified text ocr
            Text(
                text = "OCR READOUTS:",
                fontSize = 9.sp,
                color = NeonAccent,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = record.detectedText,
                color = TextLight,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 6.dp)
            )

            // Objects list layout
            Text(
                text = "DETECTIONS:",
                fontSize = 9.sp,
                color = TextMuted,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = record.objectsFound,
                color = TextLight,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 6.dp)
            )

            // Detailed meaning
            Text(
                text = "BREAKDOWN SUMMARY:",
                fontSize = 9.sp,
                color = TextMuted,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = record.meaningBreakdown,
                color = TextLight,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
fun EmptyStateCard(title: String, subtitle: String, icon: ImageVector) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardColor),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFF222226)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "Empty list marker",
                tint = TextMuted,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                color = TextLight,
                fontSize = 15.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                color = TextMuted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                lineHeight = 16.sp
            )
        }
    }
}

// --- Auxiliary Classes ---
data class SampleDoc(val title: String, val content: String)
data class NavigationItem(val label: String, val activeIcon: ImageVector, val inactiveIcon: ImageVector)

@Composable
fun NovelsTab(viewModel: MainViewModel) {
    val context = LocalContext.current
    val downloadedIds by viewModel.downloadedNovelIds.collectAsStateWithLifecycle()
    var subTab by remember { mutableStateOf(0) } // 0: Library Store, 1: Bookshelf Offline

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Rounded sub-tabs switch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceTint, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("📚 Cloud Library", "💾 Saved Bookshelf").forEachIndexed { index, title ->
                val active = subTab == index
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            color = if (active) NeonAccent else Color.Transparent,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { subTab = index }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = if (active) BgColor else TextMuted,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (viewModel.selectedNovel != null) {
            // Detailed Reader Screen
            NovelReaderView(viewModel)
        } else {
            // List screen
            if (subTab == 0) {
                // Cloud Store List
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Column {
                            Text(
                                text = "AVAILABLE TO DOWNLOAD",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = NeonAccent,
                                letterSpacing = 1.sp
                            )
                            if (viewModel.isEffectiveOffline) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF2C1318)),
                                    border = BorderStroke(1.dp, Color(0xFFFFB4AB).copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth().testTag("offline_books_warning_card")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Warning,
                                            contentDescription = "Offline warning",
                                            tint = Color(0xFFFFB4AB),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "You are currently offline. Downloader is on standby. Switch to 'Saved Bookshelf' to read your offline cached books!",
                                            color = Color(0xFFFFB4AB),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            lineHeight = 15.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(viewModel.libraryNovels) { novel ->
                        val isDownloaded = downloadedIds.contains(novel.id)
                        val isDownloadingThis = viewModel.isDownloadingNovel && viewModel.downloadProgressNovelId == novel.id

                        val cardAccent = remember(novel.accentColor) {
                            try { Color(android.graphics.Color.parseColor(novel.accentColor)) } catch(e: Exception) { NeonAccent }
                        }

                        Card(
                            colors = CardDefaults.cardColors(containerColor = CardColor),
                            border = BorderStroke(1.dp, if (isDownloaded) cardAccent.copy(alpha = 0.5f) else Color(0xFF222226)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(4.dp, RoundedCornerShape(16.dp))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = novel.coverEmoji,
                                        fontSize = 32.sp,
                                        modifier = Modifier
                                            .background(cardAccent.copy(alpha = 0.15f), CircleShape)
                                            .padding(8.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = novel.title,
                                            fontWeight = FontWeight.Bold,
                                            color = TextLight,
                                            fontSize = 17.sp
                                        )
                                        Text(
                                            text = "by ${novel.author}",
                                            fontSize = 12.sp,
                                            color = TextMuted
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Text(
                                    text = novel.summary,
                                    fontSize = 13.sp,
                                    color = TextLight,
                                    lineHeight = 18.sp
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${novel.chapters.size} Chapters analysis ready",
                                        fontSize = 11.sp,
                                        color = TextMuted,
                                        fontFamily = FontFamily.Monospace
                                    )

                                    if (isDownloaded) {
                                        Button(
                                            onClick = {
                                                viewModel.selectedNovel = novel
                                                viewModel.selectedChapterIndex = 0
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = cardAccent)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.MenuBook, contentDescription = "Read", tint = BgColor, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Read", color = BgColor, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    } else if (isDownloadingThis) {
                                        Box(
                                            modifier = Modifier.height(36.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(
                                                color = cardAccent,
                                                modifier = Modifier.size(24.dp),
                                                strokeWidth = 2.dp
                                            )
                                        }
                                    } else {
                                        Button(
                                            onClick = { 
                                                if (viewModel.isEffectiveOffline) {
                                                    android.widget.Toast.makeText(context, "Offline: Cannot download new books. Please connect or toggle Online!", android.widget.Toast.LENGTH_SHORT).show()
                                                } else {
                                                    viewModel.downloadNovel(novel.id)
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (viewModel.isEffectiveOffline) Color(0xFF1c1212) else SurfaceTint
                                            ),
                                            border = BorderStroke(1.dp, if (viewModel.isEffectiveOffline) Color(0xFFD32F2F).copy(alpha = 0.3f) else cardAccent.copy(alpha = 0.5f))
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = if (viewModel.isEffectiveOffline) Icons.Default.WifiOff else Icons.Default.Download, 
                                                    contentDescription = "Download status icon", 
                                                    tint = if (viewModel.isEffectiveOffline) Color(0xFF9E2A2B) else cardAccent, 
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = if (viewModel.isEffectiveOffline) "Locked" else "Get Free", 
                                                    color = if (viewModel.isEffectiveOffline) Color(0xFF9E2A2B) else cardAccent, 
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Offline Bookshelf Tab
                val bookshelfNovels = viewModel.libraryNovels.filter { downloadedIds.contains(it.id) }

                if (bookshelfNovels.isEmpty()) {
                    EmptyStateCard(
                        title = "YOUR BOOKSHELF IS EMPTY",
                        subtitle = "Select masterpiece novels from the 'Cloud Library' tab to download with ready breakdowns.",
                        icon = Icons.Default.MenuBook
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            Text(
                                text = "READY OFFLINE BOOKS (${bookshelfNovels.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = NeonAccent,
                                letterSpacing = 1.sp
                            )
                        }

                        items(bookshelfNovels) { novel ->
                            val cardAccent = remember(novel.accentColor) {
                                try { Color(android.graphics.Color.parseColor(novel.accentColor)) } catch(e: Exception) { NeonAccent }
                            }

                            Card(
                                colors = CardDefaults.cardColors(containerColor = CardColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.selectedNovel = novel
                                        viewModel.selectedChapterIndex = 0
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = novel.coverEmoji,
                                        fontSize = 28.sp,
                                        modifier = Modifier
                                            .background(cardAccent.copy(alpha = 0.15f), CircleShape)
                                            .padding(6.dp)
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = novel.title,
                                            fontWeight = FontWeight.Bold,
                                            color = TextLight,
                                            fontSize = 15.sp
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = novel.author,
                                                fontSize = 12.sp,
                                                color = TextMuted
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .background(Color(0xFF1B5E20), RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                                            ) {
                                                Text("💾 CACHED ON-DEVICE", fontSize = 7.5.sp, color = Color(0xFF81C784), fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }

                                    IconButton(
                                        onClick = { viewModel.removeDownloadedNovel(novel.id) }
                                    ) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete offline contents", tint = Color(0xFFD32F2F))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NovelReaderView(viewModel: MainViewModel) {
    val novel = viewModel.selectedNovel ?: return
    val chapterIndex = viewModel.selectedChapterIndex
    val chapter = novel.chapters.getOrNull(chapterIndex) ?: return

    val bookAccent = remember(novel.accentColor) {
        try { Color(android.graphics.Color.parseColor(novel.accentColor)) } catch(e: Exception) { NeonAccent }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Back Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        ) {
            IconButton(
                onClick = {
                    viewModel.stopSpeaking()
                    viewModel.selectedNovel = null
                }
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back to Bookshelf", tint = TextLight)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = novel.title,
                    fontWeight = FontWeight.Bold,
                    color = TextLight,
                    fontSize = 16.sp
                )
                Text(
                    text = novel.author,
                    fontSize = 11.sp,
                    color = TextMuted
                )
            }
        }

        // Horizontal Chapters Selector
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            itemsIndexed(novel.chapters) { index, ch ->
                val isSelected = index == chapterIndex
                Box(
                    modifier = Modifier
                        .background(
                            color = if (isSelected) bookAccent else SurfaceTint,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            viewModel.stopSpeaking()
                            viewModel.selectedChapterIndex = index
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = ch.title.substringBefore(":"),
                        color = if (isSelected) BgColor else TextLight,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Breakdown analysis of this Chapter
        Card(
            colors = CardDefaults.cardColors(containerColor = CardColor),
            border = BorderStroke(1.dp, Color(0xFF222226)),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Text(
                    text = chapter.title,
                    fontWeight = FontWeight.Bold,
                    color = TextLight,
                    fontSize = 18.sp
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Breakdown: Landscape scenery
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceTint.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FilterHdr,
                        contentDescription = "Landscape scene design",
                        tint = bookAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "PRESET SCENERY AMBIENCE:",
                            fontSize = 9.sp,
                            color = TextMuted,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = chapter.keyScenery,
                            fontSize = 12.sp,
                            color = TextLight,
                            lineHeight = 16.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Breakdown: Tone settings
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceTint.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Atmosphere tone info",
                        tint = bookAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "AI SPEECH POSTER TONE:",
                            fontSize = 9.sp,
                            color = TextMuted,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${chapter.toneExplanation} (Pitch: ${chapter.pitch}x, Rate: ${chapter.speed}x)",
                            fontSize = 12.sp,
                            color = TextLight,
                            lineHeight = 16.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Substantial divider
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color(0xFF222226))
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Core chapter narrative content
                Text(
                    text = "CHAPTER STORY READOUT:",
                    fontSize = 9.sp,
                    color = bookAccent,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = chapter.content,
                    fontSize = 14.sp,
                    color = TextLight,
                    lineHeight = 22.sp,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Auditory Loudspeaker trigger controls
        Card(
            colors = CardDefaults.cardColors(containerColor = CardColor),
            border = BorderStroke(1.dp, Color(0xFF282830)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (viewModel.isSpeaking) "DYNAMIC AUDIO ACTIVE" else "AUDITORY ENGINE LAID",
                        fontWeight = FontWeight.Bold,
                        color = if (viewModel.isSpeaking) bookAccent else TextMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = if (viewModel.isSpeaking) "Now speaking with tailored mood tone..." else "Read out loud this broken down chapter",
                        fontSize = 12.sp,
                        color = TextLight
                    )
                }

                IconButton(
                    onClick = {
                        if (viewModel.isSpeaking) {
                            viewModel.stopSpeaking()
                        } else {
                            viewModel.speakNovelChapter(chapter)
                        }
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .background(bookAccent, CircleShape)
                ) {
                    Icon(
                        imageVector = if (viewModel.isSpeaking) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = "Speak Chapter narrative",
                        tint = BgColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun NotesTab(viewModel: MainViewModel) {
    val notesList by viewModel.shortNotes.collectAsStateWithLifecycle()
    var showAddForm by remember { mutableStateOf(false) }
    var filterIndex by remember { mutableStateOf(0) } // 0: All, 1: Important, 2: Remembers

    // Active form inputs
    var titleInput by remember { mutableStateOf("") }
    var contentInput by remember { mutableStateOf("") }
    var isImportantInput by remember { mutableStateOf(false) }
    var remembersInput by remember { mutableStateOf(false) }
    var reminderDateInput by remember { mutableStateOf("") }

    val filteredNotes = remember(notesList, filterIndex) {
        when (filterIndex) {
            1 -> notesList.filter { it.isImportant }
            2 -> notesList.filter { it.remembers }
            else -> notesList
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        floatingActionButton = {
            if (!showAddForm) {
                FloatingActionButton(
                    onClick = { showAddForm = true },
                    containerColor = NeonAccent,
                    contentColor = BgColor,
                    modifier = Modifier.testTag("fab_add_note")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add new Note/Memory",
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Screen Header + Clear state
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "MEMORIES & REMINDERS",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = NeonAccent,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "Dynamic Narrated Notes",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextLight
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(Color(0xFF2E7D32), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "SQLite Local Engine Active (Offline Safe 💾)",
                            fontSize = 10.sp,
                            color = Color(0xFF81C784),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (notesList.isNotEmpty()) {
                    TextButton(
                        onClick = { viewModel.clearAllShortNotes() },
                        colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFD32F2F))
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear All Memories", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear All", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Filter Chips Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("All Notes", "⭐ Important", "🔔 Remembers").forEachIndexed { colIndex, label ->
                    val isSelected = filterIndex == colIndex
                    val chipColor = if (isSelected) NeonAccent else SurfaceTint
                    val textColor = if (isSelected) BgColor else TextLight

                    Box(
                        modifier = Modifier
                            .background(chipColor, RoundedCornerShape(12.dp))
                            .clickable { filterIndex = colIndex }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = label,
                            color = textColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (showAddForm) {
                // Expanded visual card input
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardColor),
                    border = BorderStroke(1.dp, NeonAccent.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "CREATE NEW SAVED MEMORY",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = NeonAccent,
                            letterSpacing = 1.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        TextField(
                            value = titleInput,
                            onValueChange = { titleInput = it },
                            label = { Text("Note Title", color = TextMuted) },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = SurfaceTint,
                                unfocusedContainerColor = SurfaceTint,
                                focusedTextColor = TextLight,
                                unfocusedTextColor = TextLight,
                                cursorColor = NeonAccent,
                                focusedIndicatorColor = NeonAccent
                            ),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("note_title_input")
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        TextField(
                            value = contentInput,
                            onValueChange = { contentInput = it },
                            label = { Text("Narrative / Detail to Remember", color = TextMuted) },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = SurfaceTint,
                                unfocusedContainerColor = SurfaceTint,
                                focusedTextColor = TextLight,
                                unfocusedTextColor = TextLight,
                                cursorColor = NeonAccent,
                                focusedIndicatorColor = NeonAccent
                            ),
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("note_content_input")
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        // Switch options: Important & Remembers
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Mark as Important ⭐", color = TextLight, fontSize = 13.sp)
                            Switch(
                                checked = isImportantInput,
                                onCheckedChange = { isImportantInput = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = NeonAccent, checkedTrackColor = SurfaceTint)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Setup Remembrance ⏰", color = TextLight, fontSize = 13.sp)
                            Switch(
                                checked = remembersInput,
                                onCheckedChange = { remembersInput = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = NeonAccent, checkedTrackColor = SurfaceTint)
                            )
                        }

                        if (remembersInput) {
                            Spacer(modifier = Modifier.height(6.dp))
                            TextField(
                                value = reminderDateInput,
                                onValueChange = { reminderDateInput = it },
                                label = { Text("When to remember? (e.g. Tomorrow or June 15)", color = TextMuted) },
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = SurfaceTint,
                                    unfocusedContainerColor = SurfaceTint,
                                    focusedTextColor = TextLight,
                                    unfocusedTextColor = TextLight,
                                    cursorColor = NeonAccent,
                                    focusedIndicatorColor = NeonAccent
                                ),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("note_reminder_input")
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = { showAddForm = false },
                                colors = ButtonDefaults.textButtonColors(contentColor = TextMuted)
                            ) {
                                Text("Cancel")
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Button(
                                onClick = {
                                    if (titleInput.isNotBlank() && contentInput.isNotBlank()) {
                                        viewModel.saveShortNote(
                                            title = titleInput,
                                            content = contentInput,
                                            isImportant = isImportantInput,
                                            remembers = remembersInput,
                                            reminderDateString = reminderDateInput
                                        )
                                        // Reset inputs
                                        titleInput = ""
                                        contentInput = ""
                                        isImportantInput = false
                                        remembersInput = false
                                        reminderDateInput = ""
                                        showAddForm = false
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonAccent)
                            ) {
                                Text("Save Note", color = BgColor, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (filteredNotes.isEmpty()) {
                EmptyStateCard(
                    title = "NO NOTES OR MEMORIES RECORDED",
                    subtitle = "Click the '+' Floating Action Button to jot down important notes, memories, and timed remembrations.",
                    icon = Icons.Default.EditNote
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredNotes) { note ->
                        val df = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault())
                        val formattedDate = df.format(java.util.Date(note.dateCreated))

                        val cardAccent = if (note.isImportant) Color(0xFFFFA000) else Color(0xFF00BCD4)

                        Card(
                            colors = CardDefaults.cardColors(containerColor = CardColor),
                            border = BorderStroke(1.dp, if (note.isImportant) cardAccent.copy(alpha = 0.5f) else Color(0xFF222226)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(2.dp, RoundedCornerShape(14.dp))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .background(cardAccent.copy(alpha = 0.15f), CircleShape)
                                                .padding(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (note.isImportant) Icons.Default.Star else Icons.Default.StickyNote2,
                                                contentDescription = "Note Type icon",
                                                tint = cardAccent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(10.dp))

                                        Column {
                                            Text(
                                                text = note.title,
                                                fontWeight = FontWeight.Bold,
                                                color = TextLight,
                                                fontSize = 15.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = formattedDate,
                                                fontSize = 11.sp,
                                                color = TextMuted
                                            )
                                        }
                                    }

                                    // Display remembrance bell dynamically
                                    if (note.remembers) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .background(Color(0xFFFF5722).copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.NotificationsActive,
                                                contentDescription = "Removes memory target reminder",
                                                tint = Color(0xFFFF5722),
                                                modifier = Modifier.size(12.dp)
                                            )
                                            if (note.reminderDateString.isNotBlank()) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = note.reminderDateString,
                                                    color = Color(0xFFFF5722),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Text(
                                    text = note.content,
                                    fontSize = 13.sp,
                                    color = TextLight,
                                    lineHeight = 18.sp
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                // Footer actions: Read out loud and Delete
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(Color(0xFF222226))
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (note.isImportant) "CRITICAL MEMORY" else "STANDARD NOTE",
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = cardAccent.copy(alpha = 0.8f),
                                        fontWeight = FontWeight.Bold
                                    )

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { viewModel.speakShortNote(note) },
                                            modifier = Modifier
                                                .size(32.dp)
                                                .background(cardAccent.copy(alpha = 0.15f), CircleShape)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.VolumeUp,
                                                contentDescription = "Speak note content out loud",
                                                tint = cardAccent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

                                        IconButton(
                                            onClick = { viewModel.deleteShortNote(note.id) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "Delete Note",
                                                tint = Color(0xFFD32F2F),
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
        }
    }
}

@Composable
fun ConnectivityStatusBar(viewModel: MainViewModel) {
    val context = LocalContext.current
    val isOffline = viewModel.isEffectiveOffline

    AnimatedVisibility(
        visible = true,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (isOffline) Color(0xFF2E1B0E) else Color(0xFF0F1A13)
            ),
            shape = RoundedCornerShape(0.dp),
            border = BorderStroke(
                width = 1.dp,
                color = if (isOffline) Color(0xFFCC5A01).copy(alpha = 0.4f) else Color(0xFF1B5E20).copy(alpha = 0.4f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("connectivity_status_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isOffline) Icons.Default.WifiOff else Icons.Default.Wifi,
                        contentDescription = if (isOffline) "Offline Mode" else "Online Mode",
                        tint = if (isOffline) Color(0xFFCC5A01) else NeonAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = if (isOffline) {
                                if (viewModel.forceOfflineSim) "OFFLINE SIMULATION ACTIVE" else "CONNECTION OFFLINE"
                            } else {
                                "ONLINE MODE ENABLED"
                            },
                            color = if (isOffline) Color(0xFFFFB300) else NeonAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isOffline) {
                                "💾 SQLite Caching is fully active for saved books & notes"
                            } else {
                                "☁️ Gemini AI Multimodal Tone Analysis & Vision Scanner functional"
                            },
                            color = TextMuted,
                            fontSize = 9.5.sp,
                            lineHeight = 12.sp
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            viewModel.forceOfflineSim = !viewModel.forceOfflineSim
                            val msg = if (viewModel.forceOfflineSim) "Offline Mode Simulated!" else "Online Mode Restored!"
                            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (isOffline) Color(0xFFCC5A01).copy(alpha = 0.15f) else Color(0xFF1C1C22),
                            contentColor = if (isOffline) Color(0xFFFFB300) else TextLight
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp).testTag("simulate_offline_toggle")
                    ) {
                        Text(
                            text = if (viewModel.forceOfflineSim) "🔌 Go Online" else "🔌 Simulate Offline",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TranslationPanel(viewModel: MainViewModel) {
    val context = LocalContext.current
    val isWifiOff = viewModel.isEffectiveOffline
    val translationHistory by viewModel.translationHistory.collectAsStateWithLifecycle()

    var showHistory by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardColor),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("translation_panel_card"),
        border = BorderStroke(1.dp, Color(0xFF282830)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.MenuBook,
                        contentDescription = "Translate Globe",
                        tint = NeonAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "ENGLISH TRANSLATOR CORE",
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = NeonAccent,
                            letterSpacing = 1.sp
                        )
                    )
                }

                // Small badge showing state
                Box(
                    modifier = Modifier
                        .background(
                            if (isWifiOff) Color(0xFFCC5A01).copy(alpha = 0.15f) else Color(0xFF00FFCC).copy(alpha = 0.15f),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (isWifiOff) "OFFLINE SAFE (CACHE)" else "ONLINE ACTIVE ☁️",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isWifiOff) Color(0xFFFFB300) else NeonAccent
                    )
                }
            }

            Text(
                text = "Convert foreign text in input box directly to English. Powered by Gemini Pro translation schemas.",
                fontSize = 11.sp,
                color = TextMuted,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
            )

            // Primary Translation Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (viewModel.typingText.isBlank()) {
                            android.widget.Toast.makeText(context, "Please enter some text in the text box above to translate!", android.widget.Toast.LENGTH_SHORT).show()
                        } else {
                            viewModel.translateTextToEnglish(viewModel.typingText)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isWifiOff) Color(0xFF261c1c) else AccentSec,
                        contentColor = Color.White
                    ),
                    enabled = viewModel.typingText.isNotBlank(),
                    border = BorderStroke(
                        1.dp,
                        if (isWifiOff) Color(0xFFD32F2F).copy(alpha = 0.3f) else AccentSec.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("translate_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MenuBook,
                        contentDescription = "Translate icon",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isWifiOff) "Locked (Offline)" else "Translate to English 🇺🇸",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (viewModel.translationState !is ApiState.Idle) {
                    OutlinedButton(
                        onClick = { viewModel.clearTranslationState() },
                        border = BorderStroke(1.dp, Color(0xFF3F3F46)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(44.dp).testTag("clear_translation_button"),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextLight)
                    ) {
                        Text("Reset", fontSize = 12.sp)
                    }
                }
            }

            // Stateful response panels
            Spacer(modifier = Modifier.height(12.dp))

            when (val state = viewModel.translationState) {
                is ApiState.Loading -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceTint),
                        border = BorderStroke(1.dp, Color(0xFF282830)),
                        modifier = Modifier.fillMaxWidth().testTag("translation_loading_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AccentSec)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("Translating to English...", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextLight)
                                Text("Identifying source vocabulary & sentiments...", fontSize = 10.sp, color = TextMuted)
                            }
                        }
                    }
                }

                is ApiState.Error -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF2C1318)),
                        border = BorderStroke(1.dp, Color(0xFFFFB4AB).copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth().testTag("translation_error_card")
                    ) {
                        Row(modifier = Modifier.padding(12.dp)) {
                            Icon(Icons.Default.Error, contentDescription = "Error icon", tint = Color(0xFFFF9800), modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("Translation Blocked", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text(state.message, color = Color(0xFFFFB4AB), fontSize = 11.sp, lineHeight = 14.sp)
                            }
                        }
                    }
                }

                is ApiState.Success -> {
                    val result = state.data
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceTint),
                        border = BorderStroke(1.dp, NeonAccent.copy(alpha = 0.3f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("translation_success_card")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .background(Color(0xFF1C132E), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "DETECTED: ${result.sourceLanguage.uppercase()}",
                                        fontSize = 8.5.sp,
                                        color = AccentSec,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    // 🔊 Read Aloud
                                    IconButton(
                                        onClick = {
                                            viewModel.startUnifiedNarration(result.translatedText)
                                        },
                                        modifier = Modifier.size(28.dp).testTag("speak_translation_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.VolumeUp,
                                            contentDescription = "Read translation out loud",
                                            tint = NeonAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    // Replace Box
                                    IconButton(
                                        onClick = {
                                            viewModel.typingText = result.translatedText
                                            viewModel.selectedDocName = "English Translation"
                                            android.widget.Toast.makeText(context, "Input field updated with translation!", android.widget.Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(28.dp).testTag("replace_input_translation_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.EditNote,
                                            contentDescription = "Replace input source text",
                                            tint = NeonAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    // Save to Notes Memory
                                    IconButton(
                                        onClick = {
                                            viewModel.saveShortNote(
                                                title = "Translation (${result.sourceLanguage})",
                                                content = "${viewModel.typingText}\n\n⬇️ Translated English:\n${result.translatedText}",
                                                isImportant = false,
                                                remembers = false
                                            )
                                            android.widget.Toast.makeText(context, "Translation saved to Memorial Notes 💾", android.widget.Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(28.dp).testTag("save_translation_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.StickyNote2,
                                            contentDescription = "Save to notes memory",
                                            tint = NeonAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = result.translatedText,
                                fontSize = 14.sp,
                                color = TextLight,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 18.sp,
                                modifier = Modifier.testTag("translated_text_display")
                            )
                        }
                    }
                }
                else -> {}
            }

            Divider(color = Color(0xFF222228), modifier = Modifier.padding(vertical = 12.dp))

            // OFFLINE CACHED TRANSLATIONS ACCORDION
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showHistory = !showHistory }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Archive,
                        contentDescription = "Logs",
                        tint = TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Translation Storage Cache (${translationHistory.size})",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextMuted
                    )
                }

                Text(
                    text = if (showHistory) "Collapse ▲" else "Expand ▼",
                    fontSize = 10.sp,
                    color = TextMuted,
                    fontWeight = FontWeight.Bold
                )
            }

            AnimatedVisibility(visible = showHistory) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (translationHistory.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SurfaceTint, RoundedCornerShape(8.dp))
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("No off-line cached translations on-device yet.", fontSize = 10.sp, color = TextMuted)
                        }
                    } else {
                        translationHistory.forEach { record ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SurfaceTint),
                                border = BorderStroke(1.dp, Color(0xFF222226)),
                                modifier = Modifier.fillMaxWidth().testTag("translate_cache_card_${record.id}")
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Language: ${record.detectedLanguage.uppercase()}",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AccentSec
                                        )

                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            IconButton(
                                                onClick = {
                                                    viewModel.startUnifiedNarration(record.translatedText)
                                                },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.VolumeUp,
                                                    contentDescription = "Read translation",
                                                    tint = TextMuted,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }

                                            IconButton(
                                                onClick = {
                                                    viewModel.deleteTranslationRecord(record.id)
                                                    android.widget.Toast.makeText(context, "Removed from device cache!", android.widget.Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.DeleteOutline,
                                                    contentDescription = "Delete cache item",
                                                    tint = Color(0xFFD32F2F),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Original: \"${record.originalText}\"",
                                        fontSize = 11.sp,
                                        color = TextMuted,
                                        fontStyle = FontStyle.Italic
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "English: \"${record.translatedText}\"",
                                        fontSize = 12.sp,
                                        color = TextLight,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        FilledTonalButton(
                            onClick = {
                                viewModel.clearAllTranslationHistory()
                                android.widget.Toast.makeText(context, "Full Translation Cache Cleared!", android.widget.Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color(0xFF2C1318),
                                contentColor = Color(0xFFFFB4AB)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(32.dp)
                                .testTag("clear_translation_cache_btn")
                        ) {
                            Text("Clear Off-line Translation Cache 🗑️", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ComprehensionQuizPanel(viewModel: MainViewModel) {
    val context = LocalContext.current
    val isWifiOff = viewModel.isEffectiveOffline
    val lastRead = viewModel.lastReadText
    val quizState = viewModel.quizState
    
    Card(
        colors = CardDefaults.cardColors(containerColor = CardColor),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("comprehension_quiz_panel"),
        border = BorderStroke(1.dp, Color(0xFF282830)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.MenuBook,
                        contentDescription = "Quiz Brain",
                        tint = NeonAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "COMPREHENSION CHALLENGE CORE",
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = NeonAccent,
                            letterSpacing = 1.sp
                        )
                    )
                }

                // Small badge showing status
                Box(
                    modifier = Modifier
                        .background(
                            if (lastRead.isBlank()) Color(0xFFCC5A01).copy(alpha = 0.15f) else Color(0xFF00FFCC).copy(alpha = 0.15f),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (lastRead.isBlank()) "PENDING READ" else "CHALLENGE UNLOCKED 🎓",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (lastRead.isBlank()) Color(0xFFFFB300) else NeonAccent
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (lastRead.isBlank()) {
                // Locked empty state
                Text(
                    text = "Listen to chapters, notes, or use our reader engine to read some content. This will automatically unlock standard AI comprehension quizzes!",
                    fontSize = 12.sp,
                    color = TextMuted,
                    lineHeight = 16.sp
                )
                
                Spacer(modifier = Modifier.height(12.dp))
                
                OutlinedButton(
                    onClick = {
                        viewModel.lastReadText = "Jetpack Compose is Android's modern toolkit for building native UI. It simplifies and accelerates UI development on Android with less code, powerful tools, and intuitive Kotlin APIs. By expressing UI declaratively, your application state changes automatically update your visual interfaces cleanly."
                        android.widget.Toast.makeText(context, "Loaded a sample text snippet! You can now generate a test quiz.", android.widget.Toast.LENGTH_SHORT).show()
                    },
                    border = BorderStroke(1.dp, Color(0xFF3F3F46)),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .testTag("load_demo_text_quiz_btn")
                ) {
                    Text("Load Sample Learning Snippet 📝", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                // Interactive quiz state
                Column {
                    // Show a styled excerpt of what was read
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceTint),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFF222226)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "LATEST READ EXCERPT",
                                fontSize = 8.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = TextMuted
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (lastRead.length > 150) "${lastRead.take(150)}..." else lastRead,
                                fontSize = 11.sp,
                                color = TextLight,
                                fontStyle = FontStyle.Italic,
                                lineHeight = 15.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (quizState is ApiState.Idle) {
                        // Prompt trigger
                        Button(
                            onClick = { viewModel.generateComprehensionQuiz() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AccentSec,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .testTag("generate_quiz_btn")
                        ) {
                            Text("Spark AI Comprehension Quiz ✨", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        // Display results or loading
                        when (quizState) {
                            is ApiState.Loading -> {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = SurfaceTint),
                                    border = BorderStroke(1.dp, Color(0xFF222226)),
                                    modifier = Modifier.fillMaxWidth().testTag("quiz_loading")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AccentSec)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text("Generating Comprehension Questions...", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextLight)
                                            Text("Synthesizing context, options, and structured results...", fontSize = 10.sp, color = TextMuted)
                                        }
                                    }
                                }
                            }

                            is ApiState.Error -> {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFF2C1318)),
                                        border = BorderStroke(1.dp, Color(0xFFFFB4AB).copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth().testTag("quiz_error")
                                    ) {
                                        Row(modifier = Modifier.padding(12.dp)) {
                                            Icon(Icons.Default.Error, contentDescription = "Quiz Error", tint = Color(0xFFFF9800))
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column {
                                                Text("Failed to build Quiz", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                Text(quizState.message, color = Color(0xFFFFB4AB), fontSize = 11.sp)
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    OutlinedButton(
                                        onClick = { viewModel.generateComprehensionQuiz() },
                                        modifier = Modifier.fillMaxWidth().height(38.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                        border = BorderStroke(1.dp, Color(0xFF3F3F46)),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Retry Generating", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            is ApiState.Success -> {
                                val quiz = quizState.data
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Quiz: ${quiz.quizTitle.uppercase()}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                            color = TextLight
                                        )
                                        
                                        Text(
                                            text = "Reset Quiz",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AccentSec,
                                            modifier = Modifier
                                                .clickable { viewModel.clearQuizState() }
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }

                                    quiz.questions.forEach { question ->
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = SurfaceTint),
                                            border = BorderStroke(1.dp, Color(0xFF222228)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("quiz_question_card_${question.questionId}")
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                // Question text
                                                Text(
                                                    text = "Q${question.questionId}: ${question.questionText}",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TextLight,
                                                    lineHeight = 16.sp
                                                )

                                                Spacer(modifier = Modifier.height(8.dp))

                                                // Quiz Options
                                                val selectedOption = viewModel.quizSelectedAnswers[question.questionId]
                                                val isChecked = viewModel.quizCheckedAnswers[question.questionId] ?: false

                                                question.options.forEach { option ->
                                                    val isSelected = selectedOption == option.optionKey
                                                    val isCorrect = option.optionKey == question.correctOptionKey
                                                    
                                                    val optionBg = when {
                                                        isChecked && isCorrect -> Color(0xFF1B3D23) // highlight correct in green if checked
                                                        isChecked && isSelected && !isCorrect -> Color(0xFF4C1D24) // highlight wrong selection in red
                                                        isSelected -> AccentSec.copy(alpha = 0.2f)
                                                        else -> Color.Transparent
                                                    }

                                                    val optionBorder = when {
                                                        isChecked && isCorrect -> Color(0xFF4CAF50)
                                                        isChecked && isSelected && !isCorrect -> Color(0xFFD32F2F)
                                                        isSelected -> AccentSec
                                                        else -> Color(0xFF222228)
                                                    }

                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(vertical = 4.dp)
                                                            .background(optionBg, RoundedCornerShape(8.dp))
                                                            .border(1.dp, optionBorder, RoundedCornerShape(8.dp))
                                                            .clickable(enabled = !isChecked) {
                                                                viewModel.submitQuizAnswer(question.questionId, option.optionKey)
                                                            }
                                                            .padding(10.dp)
                                                            .testTag("option_${question.questionId}_${option.optionKey}")
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(20.dp)
                                                                .background(
                                                                    if (isSelected) AccentSec else Color(0xFF1C132E),
                                                                    CircleShape
                                                                )
                                                                .border(1.dp, if (isSelected) AccentSec else TextMuted, CircleShape),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                text = option.optionKey,
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = if (isSelected) Color.White else TextLight
                                                            )
                                                        }

                                                        Spacer(modifier = Modifier.width(10.dp))

                                                        Text(
                                                            text = option.optionText,
                                                            fontSize = 11.sp,
                                                            color = TextLight,
                                                            lineHeight = 15.sp
                                                        )
                                                    }
                                                }

                                                Spacer(modifier = Modifier.height(8.dp))

                                                // Action: Check Answer
                                                if (!isChecked) {
                                                    Button(
                                                        onClick = { viewModel.checkQuizAnswer(question.questionId) },
                                                        enabled = selectedOption != null,
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = if (selectedOption != null) Color(0xFF1C132E) else Color(0xFF141418),
                                                            contentColor = if (selectedOption != null) NeonAccent else TextMuted
                                                        ),
                                                        border = BorderStroke(1.dp, if (selectedOption != null) AccentSec.copy(alpha = 0.5f) else Color(0xFF222228)),
                                                        shape = RoundedCornerShape(8.dp),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(36.dp)
                                                            .testTag("check_answer_btn_${question.questionId}")
                                                    ) {
                                                        Text("Evaluate My Answer", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                } else {
                                                    // Show explanation of the query
                                                    val choseCorrectly = selectedOption == question.correctOptionKey
                                                    Card(
                                                        colors = CardDefaults.cardColors(
                                                            containerColor = if (choseCorrectly) Color(0xFF0F2615) else Color(0xFF2B1417)
                                                        ),
                                                        border = BorderStroke(
                                                            1.dp,
                                                            if (choseCorrectly) Color(0xFF2E7D32).copy(alpha = 0.5f) else Color(0xFFB71C1C).copy(alpha = 0.5f)
                                                        ),
                                                        shape = RoundedCornerShape(8.dp),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Column(modifier = Modifier.padding(10.dp)) {
                                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                                Icon(
                                                                    imageVector = if (choseCorrectly) Icons.Default.CheckCircle else Icons.Default.Warning,
                                                                    contentDescription = "Evaluation Icon",
                                                                    tint = if (choseCorrectly) Color(0xFF81C784) else Color(0xFFE57373),
                                                                    modifier = Modifier.size(14.dp)
                                                                )
                                                                Spacer(modifier = Modifier.width(6.dp))
                                                                Text(
                                                                    text = if (choseCorrectly) "CORRECT! WELL DONE!" else "INCORRECT (CORRECT ANSWER: ${question.correctOptionKey})",
                                                                    fontSize = 9.sp,
                                                                    fontFamily = FontFamily.Monospace,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = if (choseCorrectly) Color(0xFF81C784) else Color(0xFFE57373)
                                                                )
                                                            }
                                                            Spacer(modifier = Modifier.height(4.dp))
                                                            Text(
                                                                text = question.explanation,
                                                                fontSize = 11.sp,
                                                                color = TextLight,
                                                                lineHeight = 14.sp
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            else -> {}
                        }
                    }
                }
            }
        }
    }
}

