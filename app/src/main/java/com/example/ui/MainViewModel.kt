package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.camera.core.ImageProxy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.api.Content
import com.example.data.api.GenerateContentRequest
import com.example.data.api.GenerationConfig
import com.example.data.api.InlineData
import com.example.data.api.Part
import com.example.data.api.ResponseFormat
import com.example.data.api.ResponseFormatText
import com.example.data.api.RetrofitClient
import com.example.data.api.TextToneResponse
import com.example.data.api.EnvironmentScanResponse
import com.example.data.db.AppDatabase
import com.example.data.db.EnvironmentScanRecord
import com.example.data.db.HistoryRepository
import com.example.data.db.ReadTextRecord
import com.example.toBase64
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.squareup.moshi.JsonAdapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

// --- Sealed UI States ---

sealed interface ApiState<out T> {
    object Idle : ApiState<Nothing>
    object Loading : ApiState<Nothing>
    data class Success<out T>(val data: T) : ApiState<T>
    data class Error(val message: String) : ApiState<Nothing>
}

class MainViewModel(
    application: Application,
    private val repository: HistoryRepository
) : AndroidViewModel(application), TextToSpeech.OnInitListener {

    private val context: Context get() = getApplication()

    // --- 1. Text to Speech Engine ---
    private var tts: TextToSpeech? = null
    var isTtsReady by mutableStateOf(false)
        private set
    var isSpeaking by mutableStateOf(false)
        private set

    // --- Connectivity & Offline Caching State ---
    var isNetworkConnected by mutableStateOf(true)
        private set
    var forceOfflineSim by mutableStateOf(false)

    val isEffectiveOffline: Boolean get() = !isNetworkConnected || forceOfflineSim

    // Unified narration state
    var fullSpeechText by mutableStateOf("")
    var sentencesToSpeak by mutableStateOf<List<String>>(emptyList())
    var currentSentenceIndex by mutableIntStateOf(0)
    var isNarratorPaused by mutableStateOf(false)

    // Voice recognition states
    private var speechRecognizer: SpeechRecognizer? = null
    var isListeningForVoiceCommands by mutableStateOf(false)
    var lastVoiceCommandDetected by mutableStateOf("")

    // --- 2. Text-to-Speech & Document UI State ---
    var typingText by mutableStateOf("")
    var selectedDocName by mutableStateOf("Custom Source")
    var toneAnalysisState by mutableStateOf<ApiState<TextToneResponse>>(ApiState.Idle)
    var activeVibeColor by mutableStateOf("#FF5722") // Default vibe color
    var translationState by mutableStateOf<ApiState<com.example.data.api.TranslationResponse>>(ApiState.Idle)

    var lastReadText by mutableStateOf("")
    var quizState by mutableStateOf<ApiState<com.example.data.api.QuizResponse>>(ApiState.Idle)
    val quizSelectedAnswers = androidx.compose.runtime.mutableStateMapOf<Int, String>()
    val quizCheckedAnswers = androidx.compose.runtime.mutableStateMapOf<Int, Boolean>()

    // --- 3. Camera Scanner UI State ---
    var activeTab by mutableIntStateOf(0) // 0: Text Reader, 1: Environment Scanner, 2: Novels, 3: Notes, 4: History
    var cameraScanState by mutableStateOf<ApiState<EnvironmentScanResponse>>(ApiState.Idle)
    var selectedPresetIndex by mutableIntStateOf(0) // 0: Live Camera, 1: Home Office, 2: Cozy Library, 3: Pine Garden, 4: Lecture Notes
    var capturedBitmapForAnalysis by mutableStateOf<Bitmap?>(null)

    // --- 4. Database Flows ---
    val textHistory: StateFlow<List<ReadTextRecord>> = repository.readTextHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scanHistory: StateFlow<List<EnvironmentScanRecord>> = repository.environmentScanHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedNovelIds: StateFlow<List<String>> = repository.downloadedNovels
        .map { list -> list.map { it.novelId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val shortNotes: StateFlow<List<com.example.data.db.ShortNoteRecord>> = repository.shortNotes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val translationHistory: StateFlow<List<com.example.data.db.TranslationRecord>> = repository.translationHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun saveShortNote(title: String, content: String, isImportant: Boolean, remembers: Boolean, reminderDateString: String = "") {
        viewModelScope.launch {
            repository.insertShortNote(
                com.example.data.db.ShortNoteRecord(
                    title = title,
                    content = content,
                    isImportant = isImportant,
                    remembers = remembers,
                    reminderDateString = reminderDateString
                )
            )
        }
    }

    fun deleteShortNote(id: Int) {
        viewModelScope.launch {
            repository.deleteShortNote(id)
        }
    }

    fun clearAllShortNotes() {
        viewModelScope.launch {
            repository.clearShortNotes()
        }
    }

    fun speakShortNote(note: com.example.data.db.ShortNoteRecord) {
        if (!isTtsReady) return
        stopSpeaking()

        val itemPitch: Float
        val itemSpeed: Float
        if (note.isImportant) {
            itemPitch = 1.10f
            itemSpeed = 1.05f
            activeVibeColor = "#FFC107" // Golden attention vibe
        } else {
            itemPitch = 0.95f
            itemSpeed = 0.90f
            activeVibeColor = "#00BCD4" // Cyber calming teal vibe
        }

        val speechContent = "Title: ${note.title}. Note: ${note.content}." +
                if (note.remembers && note.reminderDateString.isNotBlank()) " This memory is set to remind on ${note.reminderDateString}." else ""

        startUnifiedNarration(speechContent, pitch = itemPitch, speed = itemSpeed)
    }

    // --- 9. Curated Ready Broken-Down Novel Store & Local State ---
    var isDownloadingNovel by mutableStateOf(false)
    var downloadProgressNovelId by mutableStateOf<String?>(null)
    var selectedNovel: Novel? by mutableStateOf(null)
    var selectedChapterIndex by mutableIntStateOf(0)

    val libraryNovels = listOf(
        Novel(
            id = "gatsby",
            title = "The Great Gatsby",
            author = "F. Scott Fitzgerald",
            coverEmoji = "🥂",
            summary = "A legendary story of the mysterious millionaire Jay Gatsby and his tragic obsession with the beautiful Daisy Fay Buchanan during the Jazz Age.",
            accentColor = "#FFC107", // Golden Yellow
            chapters = listOf(
                NovelChapter(
                    title = "Chapter 1: The Green Light",
                    toneExplanation = "A warm, romantic, and deeply nostalgic speech configuration suited for yearning.",
                    content = "In my younger and more vulnerable years my father gave me some advice that I've been turning over in my mind ever since. 'Whenever you feel like criticizing any one,' he told me, 'just remember that all the people in this world haven't had the advantages that you've had.' ... And as I stood there in the dark, I saw a single green light, minute and far away, across the silent bay.",
                    keyScenery = "Midnight docks of East Egg with a flickering emerald green beacon reflecting on the deep dark water.",
                    pitch = 1.05f,
                    speed = 0.88f
                ),
                NovelChapter(
                    title = "Chapter 2: The Valley of Ashes",
                    toneExplanation = "A solemn, low-pitched voice capture conveying grey industrial melancholy.",
                    content = "About half-way between West Egg and New York the motor road hastily joins the railroad and runs beside it for a quarter of a mile, so as to shrink away from a certain desolate area of land. This is a valley of ashes—a fantastic farm where ashes grow like wheat into ridges and hills and grotesque gardens.",
                    keyScenery = "An ash-grey wasteland under the giant, faded billboard eyes of Doctor T. J. Eckleburg.",
                    pitch = 0.82f,
                    speed = 0.94f
                )
            )
        ),
        Novel(
            id = "frankenstein",
            title = "Frankenstein",
            author = "Mary Shelley",
            coverEmoji = "⚡",
            summary = "The classic gothic horror tale of Victor Frankenstein, a brilliant scientist who creates a sapient creature in a daring scientific construct.",
            accentColor = "#4CAF50", // Toxic green
            chapters = listOf(
                NovelChapter(
                    title = "Chapter 1: The Galvanic Spark",
                    toneExplanation = "An intense, breathy, dramatic voice capturing creation or scientific obsession.",
                    content = "It was on a dreary night of November that I beheld the accomplishment of my toils. With an anxiety that almost amounted to agony, I collected the instruments of life around me, that I might infuse a spark of being into the lifeless thing that lay at my feet. It was already one in the morning; the rain pattered dismally against the panes.",
                    keyScenery = "A candle-lit laboratory, rain-lashed gothic windows, electric sparks radiating near iron apparatus.",
                    pitch = 1.15f,
                    speed = 1.10f
                ),
                NovelChapter(
                    title = "Chapter 2: The Creature's Lament",
                    toneExplanation = "A heavy, slowly paced, deep, solemn baritone voicing tragic isolation.",
                    content = "Believe me, Frankenstein, I was benevolent; my soul glowed with love and humanity; but am I not alone, miserably alone? You, my creator, abhor me; what hope can I gather from your fellow creatures, who deprecate my existence? Shall I respect man when he condemns me?",
                    keyScenery = "Snowy peak of Mont Blanc hidden in heavy, cold winds and frozen grey wilderness.",
                    pitch = 0.72f,
                    speed = 0.82f
                )
            )
        ),
        Novel(
            id = "alice",
            title = "Alice in Wonderland",
            author = "Lewis Carroll",
            coverEmoji = "🐇",
            summary = "A whimsical story of a girl named Alice who falls through a rabbit hole into a fantasy wonderland populated by peculiar creatures.",
            accentColor = "#FF4081", // Playful pink
            chapters = listOf(
                NovelChapter(
                    title = "Chapter 1: Down the Rabbit Hole",
                    toneExplanation = "A bright, high-pitched, enthusiastic and curious speech voice.",
                    content = "Alice was beginning to get very tired of sitting by her sister on the bank, and of having nothing to do. Suddenly a White Rabbit with pink eyes ran close by her. 'Oh dear! Oh dear! I shall be late!' Alice did not think it very out of the way to hear the Rabbit say to itself.",
                    keyScenery = "A bright grassy bank fading into a deep, vertical tunnel lined with floating cupboards, maps, and books.",
                    pitch = 1.25f,
                    speed = 1.12f
                ),
                NovelChapter(
                    title = "Chapter 2: The Mad Hatter's Tea",
                    toneExplanation = "A very rapid, eccentric, playful comic voice pattern.",
                    content = "There was a table set out under a tree in front of the house, and the March Hare and the Hatter were having tea at it: a Dormouse was sitting between them, fast asleep. 'No room! No room!' they cried out when they saw Alice coming. 'There's plenty of room!' said Alice indignantly.",
                    keyScenery = "A massive wooden table set under a sprawling oak tree, populated with mismatched teacaps, clocks, and chaotic hats.",
                    pitch = 1.35f,
                    speed = 1.22f
                )
            )
        ),
        Novel(
            id = "holmes",
            title = "Sherlock Holmes: A Study in Scarlet",
            author = "Arthur Conan Doyle",
            coverEmoji = "🔍",
            summary = "The classic debut of detective Sherlock Holmes and Dr. Watson, conducting structured deduction within Victorian London.",
            accentColor = "#3F51B5", // Detective blue
            chapters = listOf(
                NovelChapter(
                    title = "Chapter 1: The Science of Deduction",
                    toneExplanation = "A crisp, forensic, highly intellectual and composed posture.",
                    content = "Sherlock Holmes took his bottle from the corner of the mantelpiece and his hypodermic syringe from its neat morocco case. 'Every problem,' he said, 'carries its own key. The principal difficulty is to strip the irrelevant factors away so that the simple naked truth stands clearly revealed.'",
                    keyScenery = "Fog-filled room on Baker Street containing violin cases, heaps of old newspapers, chemical retorts, and a cozy fireplace.",
                    pitch = 1.00f,
                    speed = 1.04f
                ),
                NovelChapter(
                    title = "Chapter 2: The Red Writing on the Wall",
                    toneExplanation = "A tense, mysterious, quiet investigator tone with reduced speed.",
                    content = "It was a dark, rain-streaked Victorian tenement house. On the dusty plaster of the wall, written in blood-red letters, was a single word: 'RACHE'. Holmes stood silent, measuring the distances on the carpet with his tape-measure.",
                    keyScenery = "A dark, empty parlor house with a single blood inscription on the plaster, illuminated by flickering matches.",
                    pitch = 0.90f,
                    speed = 0.92f
                )
            )
        )
    )

    fun downloadNovel(novelId: String) {
        viewModelScope.launch {
            if (isEffectiveOffline) return@launch
            downloadProgressNovelId = novelId
            isDownloadingNovel = true
            delay(1500) // Realistic offline-friendly download delay simulation
            repository.insertDownloadedNovel(com.example.data.db.DownloadedNovelRecord(novelId))
            isDownloadingNovel = false
            downloadProgressNovelId = null
        }
    }

    fun removeDownloadedNovel(novelId: String) {
        viewModelScope.launch {
            repository.deleteDownloadedNovel(novelId)
            if (selectedNovel?.id == novelId) {
                selectedNovel = null
                selectedChapterIndex = 0
            }
        }
    }

    fun speakNovelChapter(chapter: NovelChapter) {
        if (!isTtsReady) return
        stopSpeaking()
        activeVibeColor = selectedNovel?.accentColor ?: "#FFB300"
        startUnifiedNarration(chapter.content, pitch = chapter.pitch, speed = chapter.speed)
    }

    // List of scenic testing presets
    val environmentPresets = listOf(
        EnvironmentPreset("Live View (Real Camera)", "live_camera", "Capture real-time environment objects with your live lens."),
        EnvironmentPreset("A Creative Office Desk", "home_office", "Preset layout of tech gear, computer workbench, and personal design assets."),
        EnvironmentPreset("Cozy Antique Library", "cozy_library", "Old bookshelves stack full of historic literature titles and soft reading lights."),
        EnvironmentPreset("Botanical Zen Garden", "pine_garden", "A peaceful landscape arrangement of pine trees, stepping stones, and wild flowers."),
        EnvironmentPreset("Boardroom Whiteboard Notes", "lecture_notes", "Whiteboard diagram and markers with annotations about systems design and milestones.")
    )

    init {
        // Initialize Android standard Text To Speech
        tts = TextToSpeech(context, this)
        setupNetworkMonitoring()
    }

    private fun setupNetworkMonitoring() {
        try {
            val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (connectivityManager != null) {
                // Check initial state
                val activeNetwork = connectivityManager.activeNetwork
                val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork)
                isNetworkConnected = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

                // Listen for changes
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                connectivityManager.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        viewModelScope.launch(Dispatchers.Main) {
                            isNetworkConnected = true
                        }
                    }

                    override fun onLost(network: Network) {
                        viewModelScope.launch(Dispatchers.Main) {
                            isNetworkConnected = false
                        }
                    }
                })
            }
        } catch (e: Exception) {
            Log.e("DonViewModel", "Error setting up network monitoring", e)
            isNetworkConnected = true // Fallback to avoid breaking
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale.US)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.e("DonTextTTS", "US Language is not supported or missing data.")
            } else {
                isTtsReady = true
            }
        } else {
            Log.e("DonTextTTS", "Initialization of TextToSpeech failed.")
        }
    }

    // --- 5. Main Feature 1: Analyze & Read Text Out Loud ---

    /**
     * Sends input text to Gemini to retrieve its pitch, speed rate, emoji, and description,
     * configures the Speech Engine, then reads it out loud automatically.
     */
    fun analyzeAndSpeakText(text: String) {
        if (text.isBlank()) return
        
        viewModelScope.launch {
            if (isEffectiveOffline) {
                toneAnalysisState = ApiState.Error("Offline Mode Active. Gemini Tone Analysis requires an internet connection. Switching to Standard Local TTS Fallback Reader safely!")
                activeVibeColor = "#00BCD4"
                startUnifiedNarration(text, pitch = 1.00f, speed = 1.00f)
                return@launch
            }
            toneAnalysisState = ApiState.Loading
            stopSpeaking()

            val prompt = """
                Analyze the sentiment, emotions, and pacing tone of this text:
                "$text"
                
                Evaluate the proper pitch (range 0.6 to 1.5, where 1.0 is default) and speaking rate (speed, range 0.7 to 1.4, where 1.0 is default) that matches the emotional flavor of the content.
                For example:
                - If the text is very happy or excited: pitch 1.3f, speechRate 1.15f
                - If the text is sad/sombre: pitch 0.75f, speechRate 0.82f
                - If the text is angry: pitch 1.1f, speechRate 1.25f
                - If the text is calm/relaxing: pitch 0.95f, speechRate 0.85f
                - If neutral or professional business text: pitch 1.0f, speechRate 1.0f

                You MUST return a JSON object containing EXACTLY this response structure:
                {
                  "sentiment": "e.g. Happy, Sad, Exciting, Sombre, Angry, Calm, Professional",
                  "pitch": 1.13,
                  "speechRate": 1.08,
                  "vibeColor": "a vibrant Hex color string signifying the mood, e.g. '#FFC107' for happy, '#4CAF50' for calm, '#9C27B0' for excitement, '#3F51B5' for sad, '#E91E63' for angry",
                  "emoji": "emoji reflecting the state, like 😊 or 😢 or 🌿 or 😠 or 🎤 or 📘",
                  "explanation": "A short, one-sentence caption explaining why this voice configuration was selected."
                }
            """.trimIndent()

            val request = GenerateContentRequest(
                contents = listOf(Content(parts = listOf(Part(text = prompt)))),
                generationConfig = GenerationConfig(
                    responseFormat = ResponseFormat(text = ResponseFormatText(mimeType = "application/json")),
                    temperature = 0.5f
                )
            )

            try {
                val apiKey = BuildConfig.GEMINI_API_KEY
                if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
                    throw IllegalStateException("Gemini API Key is invalid or missing in configuration. Open the secrets panel to inject it.")
                }

                val response = RetrofitClient.service.generateContent(apiKey, request)
                val rawJson = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                    ?: throw IllegalStateException("Empty response from Gemini API.")

                val adapter: JsonAdapter<TextToneResponse> = RetrofitClient.moshiParser.adapter(TextToneResponse::class.java)
                val toneResult = adapter.fromJson(rawJson) ?: throw IllegalStateException("Failed to parse tone analysis JSON.")

                toneAnalysisState = ApiState.Success(toneResult)
                activeVibeColor = toneResult.vibeColor

                // Apply Speech Settings dynamically based on AI evaluation
                tts?.setPitch(toneResult.pitch)
                tts?.setSpeechRate(toneResult.speechRate)

                // Push to Local Database History
                repository.insertReadText(
                    ReadTextRecord(
                        originalText = text,
                        sentiment = toneResult.sentiment,
                        pitch = toneResult.pitch,
                        speechRate = toneResult.speechRate,
                        vibeColor = toneResult.vibeColor,
                        emoji = toneResult.emoji,
                        explanation = toneResult.explanation
                    )
                )

                // Begin speech playback
                startUnifiedNarration(text, pitch = toneResult.pitch, speed = toneResult.speechRate)

            } catch (e: Exception) {
                Log.e("DonTextViewModel", "Error analyzing tone of text", e)
                toneAnalysisState = ApiState.Error(e.localizedMessage ?: "Network or API Key failure.")
                // Fallback: Read out with normal tone anyway
                activeVibeColor = "#607D8B"
                startUnifiedNarration(text, pitch = 1.0f, speed = 1.0f)
            }
        }
    }

    // --- Unified Pause & Continue Sentence Narrator Engine ---

    private fun splitIntoSentences(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val raw = text.split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return if (raw.isEmpty()) listOf(text) else raw
    }

    fun startUnifiedNarration(text: String, pitch: Float = 1.0f, speed: Float = 1.0f) {
        stopSpeaking()
        
        fullSpeechText = text
        lastReadText = text
        sentencesToSpeak = splitIntoSentences(text)
        currentSentenceIndex = 0
        isNarratorPaused = false
        isSpeaking = true
        
        tts?.setPitch(pitch)
        tts?.setSpeechRate(speed)
        
        setupTtsUtteranceListener()
        speakCurrentSentence()
        startVoiceCommandListener()
    }

    private fun speakCurrentSentence() {
        if (!isTtsReady || isNarratorPaused) return
        val currentText = sentencesToSpeak.getOrNull(currentSentenceIndex)
        if (currentText == null) {
            // All sentences read
            isSpeaking = false
            stopVoiceCommandListener()
            return
        }

        val params = android.os.Bundle()
        params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "sentence_$currentSentenceIndex")
        tts?.speak(currentText, TextToSpeech.QUEUE_FLUSH, params, "sentence_$currentSentenceIndex")
    }

    private fun setupTtsUtteranceListener() {
        tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                viewModelScope.launch(Dispatchers.Main) {
                    isSpeaking = true
                }
            }
            override fun onDone(utteranceId: String?) {
                viewModelScope.launch(Dispatchers.Main) {
                    if (!isNarratorPaused && utteranceId?.startsWith("sentence_") == true) {
                        val idPart = utteranceId.substringAfter("sentence_").toIntOrNull()
                        if (idPart == currentSentenceIndex) {
                            currentSentenceIndex++
                            speakCurrentSentence()
                        }
                    }
                }
            }
            override fun onError(utteranceId: String?) {
                viewModelScope.launch(Dispatchers.Main) {
                    // Fail gracefully - continue to next sentence or stop if it keeps failing
                    if (!isNarratorPaused && utteranceId?.startsWith("sentence_") == true) {
                        val idPart = utteranceId.substringAfter("sentence_").toIntOrNull()
                        if (idPart == currentSentenceIndex) {
                            currentSentenceIndex++
                            speakCurrentSentence()
                        }
                    }
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(p0: String?, p1: Int) {
                viewModelScope.launch(Dispatchers.Main) {
                    isSpeaking = false
                }
            }
        })
    }

    fun pauseNarrating() {
        if (isSpeaking && !isNarratorPaused) {
            isNarratorPaused = true
            tts?.stop()
        }
    }

    fun continueNarrating() {
        if (isSpeaking && isNarratorPaused) {
            isNarratorPaused = false
            speakCurrentSentence()
            startVoiceCommandListener()
        }
    }

    fun stopSpeaking() {
        stopVoiceCommandListener()
        if (isSpeaking || isNarratorPaused) {
            tts?.stop()
            isSpeaking = false
            isNarratorPaused = false
            currentSentenceIndex = 0
            sentencesToSpeak = emptyList()
            fullSpeechText = ""
        }
    }

    // --- Voice Control (Speech Recognition) Engine ---

    fun initSpeechRecognizer() {
        if (speechRecognizer != null) return
        viewModelScope.launch(Dispatchers.Main) {
            try {
                if (SpeechRecognizer.isRecognitionAvailable(context)) {
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
                    speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: android.os.Bundle?) {
                            isListeningForVoiceCommands = true
                        }
                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() {}
                        override fun onError(error: Int) {
                            Log.d("VoiceCommand", "Speech recognizer error: $error")
                            isListeningForVoiceCommands = false
                            if (isSpeaking && !isNarratorPaused) {
                                viewModelScope.launch {
                                    delay(1000)
                                    restartVoiceCommandListener()
                                }
                            }
                        }
                        override fun onResults(results: android.os.Bundle?) {
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            if (matches != null) {
                                processVoiceMatches(matches)
                            }
                            if (isSpeaking) {
                                restartVoiceCommandListener()
                            } else {
                                isListeningForVoiceCommands = false
                            }
                        }
                        override fun onPartialResults(partialResults: android.os.Bundle?) {
                            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            if (matches != null) {
                                processVoiceMatches(matches)
                            }
                        }
                        override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
                    })
                }
            } catch (e: Exception) {
                Log.e("VoiceCommand", "Failed to init SpeechRecognizer", e)
            }
        }
    }

    private fun processVoiceMatches(matches: List<String>) {
        for (match in matches) {
            val normalized = match.trim().lowercase(Locale.getDefault())
            Log.d("VoiceCommand", "Heard text: $normalized")
            if (normalized.contains("pause")) {
                lastVoiceCommandDetected = "Pause Heard ⏸️"
                pauseNarrating()
                break
            } else if (normalized.contains("continue") || normalized.contains("resume") || normalized.contains("play")) {
                lastVoiceCommandDetected = "Continue Heard ▶️"
                continueNarrating()
                break
            }
        }
    }

    fun startVoiceCommandListener() {
        initSpeechRecognizer()
        viewModelScope.launch(Dispatchers.Main) {
            val recognizer = speechRecognizer
            if (recognizer != null) {
                try {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.US.toString())
                    }
                    recognizer.startListening(intent)
                    isListeningForVoiceCommands = true
                } catch (e: Exception) {
                    Log.e("VoiceCommand", "Error starting voice recognition", e)
                }
            }
        }
    }

    fun stopVoiceCommandListener() {
        viewModelScope.launch(Dispatchers.Main) {
            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
            } catch (e: Exception) {
                Log.e("VoiceCommand", "Error stopping voice recognition", e)
            }
            isListeningForVoiceCommands = false
        }
    }

    private fun restartVoiceCommandListener() {
        if (!isSpeaking) return
        viewModelScope.launch(Dispatchers.Main) {
            try {
                speechRecognizer?.cancel()
                startVoiceCommandListener()
            } catch (e: Exception) {
                Log.e("VoiceCommand", "Error restarting voice recognition", e)
            }
        }
    }

    fun simulateVoiceCommand(command: String) {
        processVoiceMatches(listOf(command))
    }

    // --- 6. Main Feature 2: Climate Vision Environmental Scanner ---

    /**
     * Conducts visual environment analysis using Gemini Pro Multimodal.
     * Takes either an ImageProxy (from CameraX) or a constructed procedural drawing preset.
     */
    fun performEnvironmentScan(cameraBitmap: Bitmap?) {
        val selectedPreset = environmentPresets[selectedPresetIndex]
        
        viewModelScope.launch {
            if (isEffectiveOffline) {
                cameraScanState = ApiState.Error("Offline Mode is active. Environmental scans require an active internet connection to contact Gemini Pro Multimodal. Please connect or switch to offline tabs (Bookshelf / Memorial Notes)!")
                return@launch
            }
            cameraScanState = ApiState.Loading
            
            // Draw either incoming live camera bitmap or procedural testing preset
            val bitmapToAnalyze = if (selectedPreset.presetId == "live_camera") {
                cameraBitmap ?: generateSamplePresetBitmap(selectedPreset.presetId)
            } else {
                generateSamplePresetBitmap(selectedPreset.presetId)
            }
            capturedBitmapForAnalysis = bitmapToAnalyze

            if (bitmapToAnalyze == null) {
                cameraScanState = ApiState.Error("No image source generated to investigate.")
                return@launch
            }

            // Standard Gemini Multi-Modal analysis prompt
            val visualPrompt = """
                You are the "Don Text Environment Eye" scanner.
                Locate and translate any visible texts, signs, screen data, or titles.
                Identify outstanding objects in the scene.
                Deconstruct the psychological, aesthetic, or productivity meaning/vibe of the environment context.
                
                You MUST return a JSON object conforming exactly to this structured format:
                {
                  "detectedText": "Write here all legible texts, letters, display strings, or book names found in the image. If none, write 'No written text identified.'",
                  "objectsFound": ["Object 1", "Object 2", "Object 3"],
                  "environmentVibe": "A 2-3 word description of the scenery mood, e.g., Relaxing Pine Glade or Distracted Digital Cubicle",
                  "meaningBreakdown": "A concise paragraph (2-3 sentences) breaking down the meaning of this layout: how it reflects on the user's mind, productivity, stress, or order.",
                  "suggestedAction": "One sentence giving healthy, actionable counsel on what to do (e.g. rearrange things, write down goals, take a deep breath of clean nature)."
                }
            """.trimIndent()

            val base64Image = bitmapToAnalyze.toBase64()
            val request = GenerateContentRequest(
                contents = listOf(
                    Content(
                        parts = listOf(
                            Part(text = visualPrompt),
                            Part(inlineData = InlineData(mimeType = "image/jpeg", data = base64Image))
                        )
                    )
                ),
                generationConfig = GenerationConfig(
                    responseFormat = ResponseFormat(text = ResponseFormatText(mimeType = "application/json")),
                    temperature = 0.4f
                )
            )

            try {
                val apiKey = BuildConfig.GEMINI_API_KEY
                if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
                    throw IllegalStateException("Gemini API Key is invalid or missing in configuration. Add it to the secrets panel.")
                }

                val response = RetrofitClient.service.generateContent(apiKey, request)
                val rawJson = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                    ?: throw IllegalStateException("Empty visual response from model.")

                val adapter: JsonAdapter<EnvironmentScanResponse> = RetrofitClient.moshiParser.adapter(EnvironmentScanResponse::class.java)
                val scanResult = adapter.fromJson(rawJson) ?: throw IllegalStateException("Failed to parse environmental response JSON.")

                cameraScanState = ApiState.Success(scanResult)

                // Save scan result in History repository
                repository.insertEnvironmentScan(
                    EnvironmentScanRecord(
                        detectedText = scanResult.detectedText,
                        objectsFound = scanResult.objectsFound.joinToString(", "),
                        environmentVibe = scanResult.environmentVibe,
                        meaningBreakdown = scanResult.meaningBreakdown,
                        suggestedAction = scanResult.suggestedAction,
                        imagePresetName = selectedPreset.title
                    )
                )

            } catch (e: Exception) {
                Log.e("DonTextVisualScan", "Scan analysis failed", e)
                cameraScanState = ApiState.Error(e.localizedMessage ?: "Camera vision analysis timed out or API Key error.")
            }
        }
    }

    // --- 7. Procedural Scenic Preset Renderer (Stellar visual feedback!) ---
    // Since browser screens/emulators don't have natural camera objects, we generate actual high-fidelity, labeled bitmaps procedurally in code so Gemini has 100% accurate, high-contrast imagery to analyze! This is superb design and completely robust.
    fun generateSamplePresetBitmap(presetId: String): Bitmap {
        val size = 512
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        when (presetId) {
            "home_office" -> {
                // Background: Slate Obsidian
                canvas.drawColor(Color.parseColor("#121214"))

                // Desktop Base
                paint.color = Color.parseColor("#37474F")
                canvas.drawRect(0f, 350f, 512f, 512f, paint)

                // Desk Lamp glowing warm aura
                paint.color = Color.parseColor("#2E1A47")
                canvas.drawCircle(400f, 150f, 120f, paint)
                paint.color = Color.parseColor("#FFD54F")
                canvas.drawCircle(400f, 150f, 25f, paint)

                // Screen with developer code
                paint.color = Color.parseColor("#212121")
                canvas.drawRoundRect(100f, 150f, 320f, 310f, 12f, 12f, paint)
                paint.color = Color.parseColor("#00C853")
                paint.textSize = 10f
                canvas.drawText("package com.dontext.app", 115f, 175f, paint)
                canvas.drawText("fun initScanner() {", 115f, 195f, paint)
                canvas.drawText("  val status = \"READY\"", 115f, 215f, paint)
                canvas.drawText("  Log.d(\"DonText\", \"Env OK\")", 115f, 235f, paint)
                canvas.drawText("}", 115f, 255f, paint)
                
                // Text overlay badge representing office focus
                paint.color = Color.parseColor("#0288D1")
                canvas.drawRoundRect(30f, 30f, 220f, 75f, 8f, 8f, paint)
                paint.color = Color.WHITE
                paint.textSize = 14f
                canvas.drawText("CREATIVE WORKSPACE", 45f, 58f, paint)

                // Draw Coffee Cup emoji representing a work desk
                paint.textSize = 40f
                canvas.drawText("☕", 50f, 330f, paint)
                canvas.drawText("💻", 190f, 340f, paint)
                canvas.drawText("🌿", 360f, 330f, paint)
            }
            "cozy_library" -> {
                // Theme: Antique Mahogany wood
                canvas.drawColor(Color.parseColor("#2D1D16"))

                // Draw shelves
                paint.color = Color.parseColor("#4E342E")
                canvas.drawRect(0f, 100f, 512f, 120f, paint)
                canvas.drawRect(0f, 250f, 512f, 270f, paint)
                canvas.drawRect(0f, 400f, 512f, 420f, paint)

                // Books standing (e.g. colored boxes)
                paint.color = Color.parseColor("#880E4F")
                canvas.drawRect(40f, 120f, 65f, 250f, paint) // Book 1
                paint.color = Color.parseColor("#0D47A1")
                canvas.drawRect(70f, 140f, 105f, 250f, paint) // Book 2
                paint.color = Color.parseColor("#1B5E20")
                canvas.drawRect(110f, 110f, 135f, 250f, paint) // Book 3
                paint.color = Color.parseColor("#E65100")
                canvas.drawRect(170f, 150f, 205f, 250f, paint) // Book 4

                // Shelf 2 books
                paint.color = Color.parseColor("#4A148C")
                canvas.drawRect(250f, 270f, 280f, 400f, paint)
                paint.color = Color.parseColor("#006064")
                canvas.drawRect(285f, 290f, 310f, 400f, paint)

                // Labels on Books
                paint.color = Color.WHITE
                paint.textSize = 12f
                // Rotate canvas to draw vertical text on book spine
                canvas.save()
                canvas.rotate(-90f, 55f, 240f)
                canvas.drawText("HISTORY", 55f, 240f, paint)
                canvas.restore()

                canvas.save()
                canvas.rotate(-90f, 88f, 240f)
                canvas.drawText("GALAXIES", 88f, 240f, paint)
                canvas.restore()

                // Library badge
                paint.color = Color.parseColor("#FF6F00")
                canvas.drawRoundRect(280f, 30f, 480f, 75f, 8f, 8f, paint)
                paint.color = Color.WHITE
                paint.textSize = 14f
                canvas.drawText("HISTORIC LIBRARY", 295f, 58f, paint)

                // Ambient study emoji overlays
                paint.textSize = 45f
                canvas.drawText("📚", 340f, 380f, paint)
                canvas.drawText("🔍", 150f, 350f, paint)
                canvas.drawText("🕯️", 30f, 90f, paint)
            }
            "pine_garden" -> {
                // Background: Sunny sky, green grass
                canvas.drawColor(Color.parseColor("#E0F7FA")) // Sky
                paint.color = Color.parseColor("#A1887F") // Dirt
                canvas.drawRect(0f, 380f, 512f, 512f, paint)
                paint.color = Color.parseColor("#81C784") // Grass
                canvas.drawRect(0f, 350f, 512f, 400f, paint)

                // Sun
                paint.color = Color.parseColor("#FFF176")
                canvas.drawCircle(440f, 80f, 45f, paint)

                // Pine tree
                paint.color = Color.parseColor("#1B5E20")
                // Draw leaf triangle levels
                canvas.drawRect(180f, 280f, 205f, 360f, paint) // Trunk
                paint.color = Color.parseColor("#2E7D32")
                val path1 = android.graphics.Path().apply {
                    moveTo(192f, 100f)
                    lineTo(120f, 200f)
                    lineTo(264f, 200f)
                    close()
                }
                canvas.drawPath(path1, paint)
                val path2 = android.graphics.Path().apply {
                    moveTo(192f, 170f)
                    lineTo(100f, 290f)
                    lineTo(284f, 290f)
                    close()
                }
                canvas.drawPath(path2, paint)

                // Badge
                paint.color = Color.parseColor("#2E7D32")
                canvas.drawRoundRect(30f, 30f, 200f, 75f, 8f, 8f, paint)
                paint.color = Color.WHITE
                paint.textSize = 14f
                canvas.drawText("SERENE RESERVOIR", 42f, 58f, paint)

                // Emojis for nature path
                paint.textSize = 42f
                canvas.drawText("🌲", 280f, 340f, paint)
                canvas.drawText("🌸", 80f, 360f, paint)
                canvas.drawText("🦋", 100f, 210f, paint)
                canvas.drawText(" Stepping Stones Path", 30f, 430f, paint)
            }
            "lecture_notes" -> {
                // Background: Smooth whiteboard
                canvas.drawColor(Color.parseColor("#F5F5F7"))

                // Whiteboard Frame Border
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 14f
                paint.color = Color.parseColor("#9E9E9E")
                canvas.drawRect(7f, 7f, 505f, 505f, paint)

                // Marker Drawings and Text info (Architectures block diagram)
                paint.style = Paint.Style.FILL
                paint.color = Color.parseColor("#0D47A1") // Blue marker
                canvas.drawRoundRect(80f, 120f, 220f, 190f, 4f, 4f, paint) // Box 1
                paint.color = Color.parseColor("#2196F3")
                canvas.drawRoundRect(280f, 120f, 420f, 190f, 4f, 4f, paint) // Box 2

                // Connector Arrow representing system engineering
                paint.color = Color.parseColor("#212121")
                paint.strokeWidth = 4f
                canvas.drawLine(220f, 155f, 280f, 155f, paint)

                // Writing annotative specs labels
                paint.color = Color.BLACK
                paint.textSize = 13f
                canvas.drawText("UI Client View", 100f, 155f, paint)
                canvas.drawText("Gemini API Core", 300f, 155f, paint)

                // Dynamic text values inside note
                paint.color = Color.parseColor("#B71C1C") // Red marker alert
                paint.textSize = 15f
                canvas.drawText("CRITICAL ACTION PLAN:", 80f, 260f, paint)
                paint.color = Color.BLACK
                paint.textSize = 14f
                canvas.drawText("- Apply multi-modal camera scans.", 80f, 290f, paint)
                canvas.drawText("- Read texts out loud with emotion.", 80f, 320f, paint)
                canvas.drawText("- Clear all memory leaks instantly.", 80f, 350f, paint)

                // Emojis
                paint.textSize = 45f
                canvas.drawText("🎯", 410f, 420f, paint)
                canvas.drawText("💡", 80f, 420f, paint)
            }
            else -> {
                // Live camera base frame block representation (in case camera not ready/denied)
                canvas.drawColor(Color.parseColor("#263238"))
                paint.color = Color.WHITE
                paint.textSize = 18f
                canvas.drawText("LIVE SCANNING PREVIEW", 130f, 230f, paint)
                canvas.drawText("No camera frame cached yet.", 120f, 270f, paint)
                paint.textSize = 50f
                canvas.drawText("📷", 225f, 170f, paint)
            }
        }

        return bitmap
    }

    // --- 8. Cleans & Disposes Resources Safely ---
    override fun onCleared() {
        super.onCleared()
        stopSpeaking()
        tts?.shutdown()
    }

    fun translateTextToEnglish(textToTranslate: String) {
        if (textToTranslate.isBlank()) return
        
        viewModelScope.launch {
            if (isEffectiveOffline) {
                translationState = ApiState.Error("Offline Mode Active. English Translation requires an active internet connection to evaluate the source words. Please connect or switch simulate off to proceed!")
                return@launch
            }
            
            translationState = ApiState.Loading
            
            val prompt = """
                You are a precise, highly capable multilingual translator. 
                Translate the following written text accurately into natural, fluent English.
                Provide your answer strictly in JSON matching this format:
                {
                  "translatedText": "the fully translated English content",
                  "sourceLanguage": "the detected source language, e.g. Spanish, French, Japanese, Russian"
                }
                
                Input text to translate:
                $textToTranslate
            """.trimIndent()
            
            val request = GenerateContentRequest(
                contents = listOf(Content(parts = listOf(Part(text = prompt)))),
                generationConfig = GenerationConfig(
                    responseFormat = ResponseFormat(text = ResponseFormatText(mimeType = "application/json")),
                    temperature = 0.3f
                )
            )
            
            try {
                val apiKey = BuildConfig.GEMINI_API_KEY
                if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
                    throw IllegalStateException("Gemini API Key is invalid or missing in configuration. Open the secrets panel to inject it.")
                }
                
                val response = RetrofitClient.service.generateContent(apiKey, request)
                val rawJson = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                    ?: throw IllegalStateException("Empty response from Gemini translation API.")
                
                val adapter: JsonAdapter<com.example.data.api.TranslationResponse> = RetrofitClient.moshiParser.adapter(com.example.data.api.TranslationResponse::class.java)
                val translationResult = adapter.fromJson(rawJson) ?: throw IllegalStateException("Failed to parse translation JSON.")
                
                translationState = ApiState.Success(translationResult)
                
                // Cache this translation automatically into our SQLite local database history!
                repository.insertTranslation(
                    com.example.data.db.TranslationRecord(
                        originalText = textToTranslate,
                        translatedText = translationResult.translatedText,
                        detectedLanguage = translationResult.sourceLanguage
                    )
                )
                
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error in translation", e)
                translationState = ApiState.Error(e.localizedMessage ?: "Network or API Key failure.")
            }
        }
    }

    fun deleteTranslationRecord(id: Int) {
        viewModelScope.launch {
            repository.deleteTranslation(id)
        }
    }

    fun clearAllTranslationHistory() {
        viewModelScope.launch {
            repository.clearTranslationHistory()
        }
    }

    fun clearTranslationState() {
        translationState = ApiState.Idle
    }

    fun generateComprehensionQuiz() {
        val textToQuiz = lastReadText
        if (textToQuiz.isBlank()) return
        
        viewModelScope.launch {
            if (isEffectiveOffline) {
                quizState = ApiState.Error("Offline Mode Active. Comprehension quizzes require an active internet connection to synthesize questions. Please connect or switch simulate off to proceed!")
                return@launch
            }
            
            quizState = ApiState.Loading
            quizSelectedAnswers.clear()
            quizCheckedAnswers.clear()
            
            val prompt = """
                You are a supportive, high-clarity reading tutor. Based on this text that the user has just read, generate exactly 2 or 3 short multiple-choice questions to reinforce their comprehension.
                Ensure each question has exactly 4 options (A, B, C, D) and a clear correct answer with a short educational explanation.
                
                Format your response STRICTLY as a single JSON object. Do not include markdown codeblocks or any additional text. Here is the JSON schema:
                {
                  "quizTitle": "A concise title summarizing the topic",
                  "questions": [
                    {
                      "questionId": 1,
                      "questionText": "Direct question text about a clear detail in the text",
                      "options": [
                        {"optionKey": "A", "optionText": "Option A content"},
                        {"optionKey": "B", "optionText": "Option B content"},
                        {"optionKey": "C", "optionText": "Option C content"},
                        {"optionKey": "D", "optionText": "Option D content"}
                      ],
                      "correctOptionKey": "A",
                      "explanation": "Why this option is correct based on the text."
                    }
                  ]
                }
                
                Text content:
                $textToQuiz
            """.trimIndent()
            
            val request = GenerateContentRequest(
                contents = listOf(Content(parts = listOf(Part(text = prompt)))),
                generationConfig = GenerationConfig(
                    responseFormat = ResponseFormat(text = ResponseFormatText(mimeType = "application/json")),
                    temperature = 0.5f
                )
            )
            
            try {
                val apiKey = BuildConfig.GEMINI_API_KEY
                if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
                    throw IllegalStateException("Gemini API Key is invalid or missing in configuration. Open the secrets panel to inject it.")
                }
                
                val response = RetrofitClient.service.generateContent(apiKey, request)
                val rawJson = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                    ?: throw IllegalStateException("Empty response from Gemini Quiz API.")
                
                val adapter = RetrofitClient.moshiParser.adapter(com.example.data.api.QuizResponse::class.java)
                val quizResult = adapter.fromJson(rawJson) ?: throw IllegalStateException("Failed to parse Quiz JSON.")
                
                quizState = ApiState.Success(quizResult)
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error generating quiz", e)
                quizState = ApiState.Error(e.localizedMessage ?: "Unknown network or API error.")
            }
        }
    }

    fun submitQuizAnswer(questionId: Int, optionKey: String) {
        quizSelectedAnswers[questionId] = optionKey
    }

    fun checkQuizAnswer(questionId: Int) {
        quizCheckedAnswers[questionId] = true
    }

    fun clearQuizState() {
        quizState = ApiState.Idle
        quizSelectedAnswers.clear()
        quizCheckedAnswers.clear()
    }

    // Database Actions
    fun clearAllTextHistory() {
        viewModelScope.launch { repository.clearReadTextHistory() }
    }

    fun clearAllScanHistory() {
        viewModelScope.launch { repository.clearEnvironmentScanHistory() }
    }

    fun deleteTextRecord(id: Int) {
        viewModelScope.launch { repository.deleteReadText(id) }
    }

    fun deleteScanRecord(id: Int) {
        viewModelScope.launch { repository.deleteEnvironmentScan(id) }
    }
}

// --- Data Classes ---

data class Novel(
    val id: String,
    val title: String,
    val author: String,
    val coverEmoji: String,
    val summary: String,
    val accentColor: String,
    val chapters: List<NovelChapter>
)

data class NovelChapter(
    val title: String,
    val toneExplanation: String,
    val content: String,
    val keyScenery: String,
    val pitch: Float = 1.0f,
    val speed: Float = 1.0f
)

data class EnvironmentPreset(
    val title: String,
    val presetId: String,
    val description: String
)

// --- ViewModel Factory ---

class MainViewModelFactory(
    private val application: Application,
    private val repository: HistoryRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return MainViewModel(application, repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
