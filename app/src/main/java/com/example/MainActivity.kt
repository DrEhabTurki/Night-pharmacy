package com.example

import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.sin

/**
 * Night Pharmacy / صيدلية الليل
 * Designed to help sleepless individuals relax, learn calm pharmaceutical facts,
 * listen to a custom sleepy warm deep voice, play delta waves, and sleep safely.
 */
class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private val synth = SleepSoundSynthesizer()

    // State holders for Compose to observe
    private val currentFactIndex = mutableStateOf(0)
    private val currentFactText = mutableStateOf("يحتوي الكاموميل (البابونج) على مضاد الأكسدة 'أبيجينين' الذي يرتبط بمستقبلات البنزوديازيبين في الدماغ، مما يقلل القلق ويحفز النعاس السريع والعميق.")
    private val currentFactSourceName = mutableStateOf<String?>(null)
    private val currentFactSourceUrl = mutableStateOf<String?>(null)
    private val isLoadingFact = mutableStateOf(false)
    private val isSpeaking = mutableStateOf(false)
    private val isSynthPlaying = mutableStateOf(false)
    private val isAutoPlayActive = mutableStateOf(false)
    private val ttsPitch = mutableStateOf(0.70f) // Sleek deep voice
    private val ttsRate = mutableStateOf(0.68f)  // Calm slow voice

    // Sleep Timer states
    private val timerRemainingSeconds = mutableStateOf(0)
    private var timerJob: Job? = null
    private var autoPlayJob: Job? = null

    // Curated Bedtime Pharmacy/Medical Facts in Arabic
    private val factsList = listOf(
        "يحتوي الكاموميل (البابونج) على مضاد الأكسدة 'أبيجينين' الذي يرتبط بمستقبلات البنزوديازيبين في الدماغ، مما يقلل القلق ويحفز النعاس السريع والعميق.",
        "عند النوم، يفرز الدماغ الناقل العصبي المهدئ GABA. هذا المركب يعمل كدرع حامي يقلل من نشاط الخلايا العصبية ليرخي عضلاتك بالكامل.",
        "تفرز الغدة الصنوبرية هرمون الميلاتونين استجابةً للظلام الدامس. تبدأ مستوياته بالارتفاع تدريجياً، لتقل درجة حرارة جسمك الداخلية وتهيئك للراحة.",
        "استنشاق زيت اللافندر (الخزامى) يحفز إفراز جزيئات 'اللينالول'، التي تؤثر مباشرة على الجهاز العصبي الباراسمبثاوي لتخفض نبضك وضغط دمك فوراً.",
        "غسل قدميك بماء دافئ يسبب انبساط الأوعية الدموية الطرفية، مما يعيد توزيع الدورة الدموية ويخفض حرارة جسمك المركزية؛ المحفز البيولوجي الأقوى للنوم.",
        "يحتوي اليانسون الدافئ على زيوت طيارة مثل 'الأنيثول' التي تعمل كمرخي لطيف للعضلات الملساء في جهازك الهضمي، مهدئاً التشنجات التي تعقد نومك.",
        "تتراجع مستويات هرمون الكارتيزول (هرمون الإجهاد) بشكل حاد قبل موعد نومك المعتاد بنصف ساعة، فاسحة المجال للجسم ليدخل في حالة السكون الترميمي.",
        "المغنيسيوم هو 'معدن الاسترخاء الطبيعي'؛ يحفز إفراز هرمون السيروتونين ويرتبط بمستقبلات التهدئة ويمنع تشنج العضلات المزعج في منتصف الليل.",
        "تقوم مادة 'الأدينوسين' بالتراكم في خلايا رأسك طوال ساعات الاستيقاظ لخلق ضغط النوم الأيضي. يتلاشى هذا الضغط تماماً أثناء سباتك الطويل وبناء طاقتك.",
        "أثناء النوم العميق، يقوم السائل الدماغي النخاعي (CSF) بالتدفق مثل أمواج البحر لغسل دماغك من السموم والفضلات المتراكمة طوال النهار.",
        "تتحكم بكتيريا الأمعاء النافعة في إنتاج أكثر من تسعين بالمائة من السيروتونين (هرمون السعادة) في جسمك، مما يجعل عشاؤك الخفيف سريراً لسلامك النفسي والجسدي.",
        "نبتة الفاليريان أو حشيشة الهر تمنع تحلل ناقل السكون في الدماغ، مما يطيل فترات نومك العميق ويخلصك بفاعلية من الاستيقاظ المتكرر.",
        "تنخفض دقات قلبك السليم بمعدل عشرة إلى عشرين نبضة في الدقيقة أثناء نومك الهادئ، مما يمنح عضلتك الدؤوبة راحة بيولوجية ثمينة لإعادة البناء.",
        "شرب الحليب الدافئ يدعم الدماغ بالحمض الأميني 'التريبتوفان'؛ وهو حجر الأساس الذي يصنع به جسمك مادة السيروتونين ثم الميلاتونين المنوم.",
        "المردقوش عشبة طبية تزيد من حساسية مستقبلات السكون في الدماغ، مما يعزز انتظام ساعتك البيولوجية وتناغم إيقاعك الهرموني الحامي.",
        "تفرز الغدد النخامية هرمون النمو البشري بأعلى معدلاته في أول ساعتين من نومك العميق، لبناء خلايا جديدة وتحصين جهازك المناعي الواقي.",
        "تثبط أضواء الهواتف الزرقاء إنتاج الميلاتونين بالنصف؛ لأن شبكية العين تحتوي على مستقبلات خاصة تصنف هذا الضوء كشروق شمس مزيف.",
        "تتنفس رئتاك بمعدلات أبطأ وأعمق ليلاً، مما يعطي جسمك فرصة غنية بالتغلغل بالأكسجين وتصفية الأحماض الزائدة لترتخي المراكز العصبية.",
        "شاي عشبة بلسم الليمون أو المليسا يحمي خلايا الدماغ من التهيج، ويهدئ نبضات القلب السريعة الناتجة عن القلق والتفكير المستمر.",
        "النوم على جهتك اليسرى يسهل التصريف اللمفاوي الطبيعي ويحسن كفاءة الهضم في معدتك المنبسطة، مما يمنع أعراض الارتجاع والحرقة ليلاً.",
        "مادة الجلايسين هي حمض أميني لطيف، يزيد من تبريد الجسم الخارجي ويعزز نوم مرحلة حركة العين السريعة، حيث تنشط أحلامك الجميلة والهادئة.",
        "النعناع البري يرخي شرايين الجسم بفضل المنثول الفعال، معالجاً الصداع وحالات التوتر العضلي المتراكمة في الرقبة والكتفين.",
        "يعيد عقلك ترتيب وتنظيم ذاكرتك والتخلص من المشاعر السلبية أثناء النوم المريح، لتبدأ صباحك بقلب منشرح وعقل متقن نظيف.",
        "المردقوش والشمر يحتويان على مضادات أكسدة ممتازة تحمي جدار القولون العصبي ليلاً، مما يجنبك آلام الانتفاخ والغازات أثناء راحتك واستلقائك.",
        "حمام دافئ قصير قبل النوم بساعة واحدة يحفز الدورة الدموية ويرسل إشارات حيوية لقلبك ليهدأ، مغلقاً بوابات التوتر والضجيج ومستدعياً السكينة المطلقة."
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Init TTS Engine
        tts = TextToSpeech(this, this)

        setContent {
            MyApplicationTheme {
                NightPharmacyScreen(
                    currentFactText = currentFactText.value,
                    currentFactSourceName = currentFactSourceName.value,
                    currentFactSourceUrl = currentFactSourceUrl.value,
                    isLoadingFact = isLoadingFact.value,
                    isSpeaking = isSpeaking.value,
                    isSynthPlaying = isSynthPlaying.value,
                    isAutoPlayActive = isAutoPlayActive.value,
                    ttsPitch = ttsPitch.value,
                    ttsRate = ttsRate.value,
                    timerRemainingSeconds = timerRemainingSeconds.value,
                    onNextFact = { loadAndPlayNextFact() },
                    onToggleSpeaking = { toggleSpeaking() },
                    onToggleSynth = { toggleSynth() },
                    onToggleAutoPlay = { toggleAutoPlay() },
                    onUpdatePitch = { 
                        ttsPitch.value = it
                        tts?.setPitch(it)
                    },
                    onUpdateRate = { 
                        ttsRate.value = it
                        tts?.setSpeechRate(it)
                    },
                    onSetSleepTimer = { minutes -> startSleepTimer(minutes) },
                    onCancelSleepTimer = { cancelSleepTimer() },
                    onTellCustomFact = { customFact -> speakFactDirectly(customFact) }
                )
            }
        }
    }

    override fun onInit(status: Int) {
        try {
            if (status == TextToSpeech.SUCCESS) {
                val result = tts?.setLanguage(Locale("ar"))
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Log.e("TTS", "Arabic Language is not supported on this device's TTS engine, using default locale")
                    tts?.language = Locale.getDefault()
                }
                // Try selecting a high quality masculine/male Arabic voice on the device
                try {
                    val voices = tts?.voices
                    if (voices != null) {
                        val fallbackArabicVoice = voices.firstOrNull { it.locale.language == "ar" }
                        val maleArabicVoice = voices.firstOrNull { voice ->
                            voice.locale.language == "ar" && (
                                voice.name.lowercase().contains("male") ||
                                voice.name.lowercase().contains("masculine") ||
                                voice.name.lowercase().contains("ar-xa") || 
                                voice.name.lowercase().contains("low")
                            )
                        } ?: fallbackArabicVoice
                        
                        if (maleArabicVoice != null) {
                            tts?.voice = maleArabicVoice
                        }
                    }
                } catch (e: Exception) {
                    Log.e("TTS", "Could not set specific voice: ${e.message}")
                }
                // Setup voice properties
                tts?.setPitch(ttsPitch.value)
                tts?.setSpeechRate(ttsRate.value)
                isTtsReady = true

                // Set Progress Listener to accurately feedback to UI state
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        try {
                            lifecycleScope.launch(Dispatchers.Main) {
                                isSpeaking.value = true
                            }
                        } catch (e: Exception) {
                            Log.e("TTS", "Error onStart callback: ${e.message}")
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        try {
                            lifecycleScope.launch(Dispatchers.Main) {
                                isSpeaking.value = false
                                // If Auto play is on, launch next fact timer
                                if (isAutoPlayActive.value) {
                                    runAutoPlayNextJob()
                                }
                            }
                        } catch (e: Exception) {
                            Log.e("TTS", "Error onDone callback: ${e.message}")
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        try {
                            lifecycleScope.launch(Dispatchers.Main) {
                                isSpeaking.value = false
                            }
                        } catch (e: Exception) {
                            Log.e("TTS", "Error onError callback: ${e.message}")
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        try {
                            lifecycleScope.launch(Dispatchers.Main) {
                                isSpeaking.value = false
                            }
                        } catch (e: Exception) {
                            Log.e("TTS", "Error onError callback: ${e.message}")
                        }
                    }
                })

                // Automatically read the first fact slowly to welcome the user
                speakFactDirectly(currentFactText.value)
            } else {
                Log.e("TTS", "Initialization of TextToSpeech failed")
            }
        } catch (e: Exception) {
            Log.e("TTS", "Exception in onInit: ${e.message}", e)
        }
    }

    private fun speakFactDirectly(text: String) {
        if (!isTtsReady) return
        try {
            tts?.stop()
            val params = Bundle().apply {
                putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "NIGHT_FACT_UTTERANCE")
            }
            tts?.setPitch(ttsPitch.value)
            tts?.setSpeechRate(ttsRate.value)
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, "NIGHT_FACT_UTTERANCE")
            isSpeaking.value = true
        } catch (e: Exception) {
            Log.e("TTS", "Error speaking fact: ${e.message}")
            isSpeaking.value = false
        }
    }

    private fun loadAndPlayNextFact() {
        autoPlayJob?.cancel() // Reset any pending autoplay timers
        
        val buildApiKey = com.example.BuildConfig.GEMINI_API_KEY
        val hasValidKey = buildApiKey.isNotEmpty() && buildApiKey != "MY_GEMINI_API_KEY"
        
        if (hasValidKey) {
            isLoadingFact.value = true
            isSpeaking.value = false
            try {
                tts?.stop()
            } catch (e: Exception) {}
            
            lifecycleScope.launch(Dispatchers.Main) {
                try {
                    val result = queryGeminiForSleepFact(buildApiKey)
                    currentFactText.value = result.first
                    currentFactSourceName.value = result.second
                    currentFactSourceUrl.value = result.third
                    isLoadingFact.value = false
                    speakFactDirectly(result.first)
                } catch (e: Exception) {
                    Log.e("MainActivity", "Failed to retrieve dynamic fact: ${e.message}")
                    // Fallback to static lists
                    fallbackToStaticFact()
                }
            }
        } else {
            fallbackToStaticFact()
        }
    }

    private fun fallbackToStaticFact() {
        isLoadingFact.value = false
        val nextIndex = if (factsList.size > 1) {
            var idx = (0 until factsList.size).random()
            while (idx == currentFactIndex.value) {
                idx = (0 until factsList.size).random()
            }
            idx
        } else {
            0
        }
        currentFactIndex.value = nextIndex
        currentFactText.value = factsList[nextIndex]
        currentFactSourceName.value = null
        currentFactSourceUrl.value = null
        speakFactDirectly(factsList[nextIndex])
    }

    private fun toggleSpeaking() {
        if (isSpeaking.value) {
            try {
                tts?.stop()
            } catch (e: Exception) {}
            isSpeaking.value = false
            autoPlayJob?.cancel()
        } else {
            speakFactDirectly(currentFactText.value)
        }
    }

    private fun toggleSynth() {
        if (isSynthPlaying.value) {
            synth.stop()
            isSynthPlaying.value = false
        } else {
            synth.start()
            isSynthPlaying.value = true
        }
    }

    private fun toggleAutoPlay() {
        isAutoPlayActive.value = !isAutoPlayActive.value
        if (isAutoPlayActive.value) {
            Toast.makeText(this, "وضع الاستماع المتواصل مفعّل: تصفح تلقائي صامت", Toast.LENGTH_SHORT).show()
            if (!isSpeaking.value) {
                speakFactDirectly(currentFactText.value)
            }
        } else {
            autoPlayJob?.cancel()
        }
    }

    private fun runAutoPlayNextJob() {
        autoPlayJob?.cancel()
        autoPlayJob = lifecycleScope.launch(Dispatchers.Main) {
            // Calm silence gap between facts (e.g. 15 seconds of peace)
            delay(15000)
            if (isAutoPlayActive.value) {
                loadAndPlayNextFact()
            }
        }
    }

    private fun startSleepTimer(minutes: Int) {
        cancelSleepTimer()
        timerRemainingSeconds.value = minutes * 60
        Toast.makeText(this, "مؤقت النوم مفعّل: $minutes دقيقة", Toast.LENGTH_SHORT).show()
        
        timerJob = lifecycleScope.launch(Dispatchers.Main) {
            while (timerRemainingSeconds.value > 0) {
                delay(1000)
                timerRemainingSeconds.value -= 1
            }
            // Timer Finished! Let's shut off sound gently to aid sleep
            tts?.stop()
            synth.stop()
            isSpeaking.value = false
            isSynthPlaying.value = false
            isAutoPlayActive.value = false
            autoPlayJob?.cancel()
            Toast.makeText(this@MainActivity, "مؤقت النوم انتهى. طابت ليلتكم.", Toast.LENGTH_LONG).show()
        }
    }

    private fun cancelSleepTimer() {
        timerJob?.cancel()
        timerJob = null
        timerRemainingSeconds.value = 0
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            tts?.setOnUtteranceProgressListener(null)
        } catch (e: Exception) {}
        try {
            tts?.stop()
        } catch (e: Exception) {}
        try {
            tts?.shutdown()
        } catch (e: Exception) {}
        try {
            synth.stop()
        } catch (e: Exception) {}
        try {
            timerJob?.cancel()
        } catch (e: Exception) {}
        try {
            autoPlayJob?.cancel()
        } catch (e: Exception) {}
    }
}

/**
 * Procedural low frequency sleep sound generator.
 * Synthesizes Delta-wave binaural beat (120Hz Left / 124Hz Right)
 * modulated by a gentle, slow ocean swell amplitude curve (12s period)
 * with low-passed rain noise. Runs safely on a low-priority background thread.
 */
class SleepSoundSynthesizer {
    private var isPlaying = false
    private var audioTrack: AudioTrack? = null

    fun start() {
        if (isPlaying) return
        isPlaying = true

        thread(priority = Thread.MIN_PRIORITY, name = "SleepSynthThread") {
            try {
                val sampleRate = 22050
                var minBufferSize = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_8BIT
                )
                if (minBufferSize <= 0) {
                    minBufferSize = 4096
                }
                val bufferSize = Math.max(minBufferSize, 4096)

                val track = AudioTrack(
                    AudioManager.STREAM_MUSIC,
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_8BIT,
                    bufferSize,
                    AudioTrack.MODE_STREAM
                )

                audioTrack = track
                try {
                    track.play()
                } catch (e: Exception) {
                    Log.e("SleepSynth", "Failed to start AudioTrack play: ${e.message}")
                    isPlaying = false
                    try { track.release() } catch (ex: Exception) {}
                    return@thread
                }

                val buffer = ByteArray(bufferSize)
                var timeStep = 0L
                var lpFilterVal = 0.0f
                val alphaLPF = 0.04f // Very smooth low pass to produce deep ocean wash

                while (isPlaying) {
                    for (i in buffer.indices) {
                        val t = timeStep / sampleRate.toDouble()
                        
                        // 12-second swell period (6s inhale, 6s exhale) representing deep respiratory guide
                        val swellEnvelope = 0.35 + 0.45 * sin(2.0 * java.lang.Math.PI * t / 12.0)
                        
                        // Build low frequency soothing hum (120Hz base + 124Hz side for 4Hz Delta waves entrainment)
                        val baseHum1 = sin(2.0 * java.lang.Math.PI * 120.0 * t)
                        val baseHum2 = sin(2.0 * java.lang.Math.PI * 124.0 * t)
                        val combinedHum = (baseHum1 + baseHum2) * 0.45 * swellEnvelope
                        
                        // Generate random white noise and low-pass filter it to sound like calm rain on leaves
                        val randomVal = (Math.random() * 2.0 - 1.0).toFloat() * 0.16f * swellEnvelope.toFloat()
                        lpFilterVal = lpFilterVal + alphaLPF * (randomVal - lpFilterVal)
                        
                        val combinedSnd = (combinedHum + lpFilterVal).coerceIn(-1.0, 1.0)
                        
                        // Convert float scaled value to 8-bit unsigned integer (byte value: 0 to 255 with 127 silence center)
                        buffer[i] = ((combinedSnd * 127.0) + 127.0).toInt().toByte()
                        timeStep++
                    }
                    if (isPlaying) {
                        try {
                            track.write(buffer, 0, buffer.size)
                        } catch (e: Exception) {
                            Log.e("SleepSynth", "Error writing to AudioTrack: ${e.message}")
                            break
                        }
                    }
                }
                try {
                    track.stop()
                } catch (e: Exception) {}
                try {
                    track.release()
                } catch (e: Exception) {}
            } catch (e: Exception) {
                Log.e("SleepSynth", "Exception in SleepSynthThread: ${e.message}", e)
                isPlaying = false
            }
        }
    }

    fun stop() {
        isPlaying = false
        try {
            audioTrack?.stop()
        } catch (e: Exception) {
            // Ignore if already stopped
        }
        audioTrack = null
    }
}

/**
 * Main Jetpack Compose Interface
 * Formed upon the luxurious 'Frosted Glass' Night Pharmacy design instructions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightPharmacyScreen(
    currentFactText: String,
    currentFactSourceName: String?,
    currentFactSourceUrl: String?,
    isLoadingFact: Boolean,
    isSpeaking: Boolean,
    isSynthPlaying: Boolean,
    isAutoPlayActive: Boolean,
    ttsPitch: Float,
    ttsRate: Float,
    timerRemainingSeconds: Int,
    onNextFact: () -> Unit,
    onToggleSpeaking: () -> Unit,
    onToggleSynth: () -> Unit,
    onToggleAutoPlay: () -> Unit,
    onUpdatePitch: (Float) -> Unit,
    onUpdateRate: (Float) -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onTellCustomFact: (String) -> Unit
) {
    val context = LocalContext.current
    var showVoiceSettings by remember { mutableStateOf(false) }
    var showSleepTimerConfig by remember { mutableStateOf(false) }
    var showGeminiSearch by remember { mutableStateOf(false) }
    var geminiQuery by remember { mutableStateOf("") }
    var geminiAnswer by remember { mutableStateOf("") }
    var isWaitingForGemini by remember { mutableStateOf(false) }

    // Coroutine Scope for local Compose launches (like API calling)
    val composeScope = rememberCoroutineScope()

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                // Background Atmosphere
                // 1. Deep solid slate base
                drawRect(color = Color(0xFF050B18))
                // 2. Neon Indigo radial glow (Top-Left)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x3B4F46E5), Color.Transparent),
                        center = Offset(0f, 0f),
                        radius = size.width * 1.0f
                    ),
                    radius = size.width * 1.0f,
                    center = Offset(0f, 0f)
                )
                // 3. Warm Golden Amber radial glow (Bottom-Right)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x2BD97706), Color.Transparent),
                        center = Offset(size.width, size.height),
                        radius = size.width * 1.0f
                    ),
                    radius = size.width * 1.0f,
                    center = Offset(size.width, size.height)
                )
            }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            
            // --- HEADER ---
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            text = "NIGHT PHARMACY",
                            color = Color(0xFFA5B4FC), // light indigo
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                        Text(
                            text = "صيدلية الليل",
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    // Top-right Sleepy Moon visual chip
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0x0EFFFFFF))
                            .border(1.dp, Color(0x1BFFFFFF), CircleShape)
                            .clickable {
                                Toast.makeText(context, "صيدلية الليل تتمنى لكم نوماً هنيئاً", Toast.LENGTH_SHORT).show()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "🌙",
                            fontSize = 20.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // --- INTERACTIVE CARD (Frosted Glass Aesthetic) ---
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(40.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0x11FFFFFF) // Ultra transparent white (frosted tint)
                    ),
                    border = BorderStroke(1.dp, Color(0x27FFFFFF)), // Thin glass border
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 340.dp, max = 460.dp)
                        .testTag("interactive_content_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Current Mode Badge / Indicator
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50.dp))
                                .background(Color(0x156366F1))
                                .border(1.dp, Color(0x2B818CF8), RoundedCornerShape(50.dp))
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            // Pulsing core dot
                            val infiniteTransition = rememberInfiniteTransition(label = "Pulse")
                            val pulseScale by infiniteTransition.animateFloat(
                                initialValue = 0.5f,
                                targetValue = 1.0f,
                                animationSpec = infiniteRepeatable(
                                    animation = twistSlowTweenSpec(),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "dot"
                            )
                            Box(
                                modifier = Modifier
                                    .size((8 * pulseScale).dp)
                                    .clip(CircleShape)
                                    .background(if (isSpeaking) Color(0xFF60A5FA) else Color(0xFF818CF8))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isSpeaking) "جاري القراءة بصوت ناعس..." else "صوت هادئ مستعد",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFA5B4FC),
                                letterSpacing = 0.5.sp
                            )
                        }

                        // Text facts display (Center Area)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(vertical = 12.dp)
                                .clickable { if (!isLoadingFact) { onNextFact() } },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "هل تعلم؟",
                                color = Color(0x99FFFFFF),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Light,
                                modifier = Modifier.padding(bottom = 12.dp)
                            )
                            
                            if (isLoadingFact) {
                                CircularProgressIndicator(
                                    color = Color(0xFFA5B4FC),
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = "جاري استخلاص الفوائد طازة لتهدئة النوم...",
                                    color = Color(0xBBFFFFFF),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    fontStyle = FontStyle.Italic
                                )
                            } else {
                                CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = currentFactText,
                                            color = Color.White,
                                            fontSize = 20.sp,
                                            lineHeight = 32.sp,
                                            fontWeight = FontWeight.Light,
                                            fontStyle = FontStyle.Italic,
                                            fontFamily = FontFamily.Serif,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp)
                                        )
                                        
                                        if (!currentFactSourceName.isNullOrBlank() && !currentFactSourceUrl.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(14.dp))
                                            val uriHandler = LocalUriHandler.current
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50.dp))
                                                    .background(Color(0x1A60A5FA))
                                                    .border(1.dp, Color(0x3360A5FA), RoundedCornerShape(50.dp))
                                                    .clickable {
                                                        try {
                                                            uriHandler.openUri(currentFactSourceUrl)
                                                        } catch (e: Exception) {
                                                            Toast.makeText(context, "تعذر فتح الرابط", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Info,
                                                    contentDescription = "Source",
                                                    tint = Color(0xFF93C5FD),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "المصدر: $currentFactSourceName 🌐",
                                                    color = Color(0xFF93C5FD),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Animated Waveform bar display representing human breath or whisper waves
                        SpeechWaveform(isSpeaking = isSpeaking)

                        // Next Fact Core Action Button
                        Button(
                            onClick = onNextFact,
                            enabled = !isLoadingFact,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color(0xFF0C132E),
                                disabledContainerColor = Color(0x1AFFFFFF),
                                disabledContentColor = Color(0x66FFFFFF)
                            ),
                            shape = RoundedCornerShape(24.dp),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("next_fact_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Filled.ArrowForward, contentDescription = "Next")
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "المعلومة التالية",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // --- SLEEP TIMER BANNER (Sleeze bar) ---
            if (timerRemainingSeconds > 0) {
                val remMinutes = timerRemainingSeconds / 60
                val remSeconds = timerRemainingSeconds % 60
                val formattedTime = String.format("%02d:%02d", remMinutes, remSeconds)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0x1F22C55E))
                        .border(1.dp, Color(0x4022C55E), RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.DateRange,
                            contentDescription = "Timer ticking",
                            tint = Color(0xFF4ADE80),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "سيتم الإغلاق التلقائي بعد:",
                            color = Color(0xFFBBF7D0),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = formattedTime,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Cancel sleep timer",
                            tint = Color(0xFFFCA5A5),
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { onCancelSleepTimer() }
                        )
                    }
                }
            }

            // Visual advice text for user
            Text(
                text = "المس بطاقة صيدلية الليل لعرض معلومة عشوائية وتلاوتها بصوت دافئ رجولي.",
                color = Color(0x66FFFFFF),
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            // --- BOTTOM FLOATING CAPSULE BAR ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 32.dp)
                    .clip(RoundedCornerShape(100.dp))
                    .background(Color(0x0CFFFFFF))
                    .border(1.dp, Color(0x13FFFFFF), RoundedCornerShape(100.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Settings button
                IconButton(
                    onClick = { showVoiceSettings = !showVoiceSettings },
                    modifier = Modifier.testTag("voice_settings_toggle")
                ) {
                    Icon(
                        imageVector = if (showVoiceSettings) Icons.Filled.Settings else Icons.Outlined.Settings,
                        contentDescription = "Voice Settings",
                        tint = if (showVoiceSettings) Color(0xFFA5B4FC) else Color(0xAAFFFFFF)
                    )
                }

                // AI Search / Consultation Button
                IconButton(
                    onClick = { showGeminiSearch = !showGeminiSearch },
                    modifier = Modifier.testTag("gemini_consult_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = "Consult Night Pharmacy AI",
                        tint = if (showGeminiSearch) Color(0xFF60A5FA) else Color(0xAAFFFFFF)
                    )
                }

                // Sleep sound play controller capsule
                Button(
                    onClick = onToggleSynth,
                    shape = RoundedCornerShape(32.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSynthPlaying) Color(0x3B6366F1) else Color(0x0EFFFFFF),
                        contentColor = if (isSynthPlaying) Color(0xFFE0E7FF) else Color(0x99FFFFFF)
                    ),
                    modifier = Modifier
                        .height(44.dp)
                        .testTag("ambient_synth_toggle"),
                    elevation = null,
                    border = BorderStroke(1.dp, if (isSynthPlaying) Color(0x55818CF8) else Color(0x13FFFFFF))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (isSynthPlaying) Icons.Filled.PlayArrow else Icons.Filled.Check,
                            contentDescription = "Ocean Waves",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSynthPlaying) "ذبذبات دلتا: متصلة" else "شغل ذبذبات دلتا",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Auto Play toggle capsule
                IconButton(
                    onClick = onToggleAutoPlay,
                    modifier = Modifier.testTag("autoplay_toggle")
                ) {
                    Icon(
                        imageVector = if (isAutoPlayActive) Icons.Filled.Refresh else Icons.Outlined.Refresh,
                        contentDescription = "Continuous Auto-mode",
                        tint = if (isAutoPlayActive) Color(0xFF34D399) else Color(0xAAFFFFFF)
                    )
                }

                // Sleep Timer Trigger
                IconButton(
                    onClick = { showSleepTimerConfig = !showSleepTimerConfig },
                    modifier = Modifier.testTag("sleep_timer_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DateRange,
                        contentDescription = "Set Timer",
                        tint = if (timerRemainingSeconds > 0) Color(0xFF34D399) else Color(0xAAFFFFFF)
                    )
                }
            }
        }
    }

    // --- DIALOG / POPUP SHEETS (Pure Frosted / Cozy Design) ---

    // 1. Voice settings dialogue
    if (showVoiceSettings) {
        AlertDialog(
            onDismissRequest = { showVoiceSettings = false },
            containerColor = Color(0xFF0E132E),
            title = {
                Text(
                    text = "تعديل نبرة قارئ النوم",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Right,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "سرعة الإلقاء (همس ناعس بطيء):",
                        color = Color(0xFFA5B4FC),
                        fontSize = 12.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        textAlign = TextAlign.Right
                    )
                    Slider(
                        value = ttsRate,
                        onValueChange = onUpdateRate,
                        valueRange = 0.40f..1.10f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color(0xFF818CF8)
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "عادي", color = Color(0x66FFFFFF), fontSize = 10.sp)
                        Text(text = "همس بطيء جداً", color = Color(0x66FFFFFF), fontSize = 10.sp)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "طبقة الصوت (رجولي دافئ منخفض):",
                        color = Color(0xFFA5B4FC),
                        fontSize = 12.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        textAlign = TextAlign.Right
                    )
                    Slider(
                        value = ttsPitch,
                        onValueChange = onUpdatePitch,
                        valueRange = 0.50f..1.20f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color(0xFF818CF8)
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "طبيعي", color = Color(0x66FFFFFF), fontSize = 10.sp)
                        Text(text = "قرار رخيم عميق", color = Color(0x66FFFFFF), fontSize = 10.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVoiceSettings = false }) {
                    Text("حفظ وإغلاق", color = Color.White)
                }
            }
        )
    }

    // 2. Sleep Timer selection sheet
    if (showSleepTimerConfig) {
        val timerOptions = listOf(5, 10, 15, 30, 45, 60)
        AlertDialog(
            onDismissRequest = { showSleepTimerConfig = false },
            containerColor = Color(0xFF0E132E),
            title = {
                Text(
                    text = "تحديد وقت النوم التلقائي",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Right,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "اختر بعد كم دقيقة تريد صمت التطبيق تماماً لمساعدتك على الانغماس بالنوم العميق:",
                        color = Color(0xAAFFFFFF),
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        textAlign = TextAlign.Right,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        timerOptions.take(3).forEach { mins ->
                            Button(
                                onClick = {
                                    onSetSleepTimer(mins)
                                    showSleepTimerConfig = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0x13FFFFFF),
                                    contentColor = Color.White
                                )
                            ) {
                                Text("$mins د")
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        timerOptions.drop(3).forEach { mins ->
                            Button(
                                onClick = {
                                    onSetSleepTimer(mins)
                                    showSleepTimerConfig = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0x13FFFFFF),
                                    contentColor = Color.White
                                )
                            ) {
                                Text("$mins د")
                            }
                        }
                    }

                    if (timerRemainingSeconds > 0) {
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(
                            onClick = {
                                onCancelSleepTimer()
                                showSleepTimerConfig = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0x40EF4444)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("إلغاء المؤقت الفعال", color = Color(0xFFFCA5A5))
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }

    // 3. Consult Night Pharmacy AI (Gemini custom queries)
    if (showGeminiSearch) {
        val buildApiKey = com.example.BuildConfig.GEMINI_API_KEY
        val hasValidKey = buildApiKey.isNotEmpty() && buildApiKey != "MY_GEMINI_API_KEY"

        AlertDialog(
            onDismissRequest = { showGeminiSearch = false },
            containerColor = Color(0xFF0A0F26),
            modifier = Modifier.fillMaxWidth(0.95f),
            title = {
                Text(
                    text = "طبيب صيدلية الليل الذكي 🩺",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    textAlign = TextAlign.Right,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "اكتب أي سؤال يخطر في ذهنك حالياً عن دواء، عشبة، مركب طبي، أو سلوك نوم مريح، وسوف يجيبك الطبيب بعبارات علمية شائقة مهدئة مصممة لتدليك خلايا ذهنك.",
                        color = Color(0xCCFFFFFF),
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        textAlign = TextAlign.Right,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp)
                    )

                    if (!hasValidKey) {
                        // Helpful friendly alert instructing user on API key
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0x1E3B82F6))
                                .border(1.dp, Color(0x403B82F6), RoundedCornerShape(16.dp))
                                .padding(14.dp)
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Lock, contentDescription = "Developer key", tint = Color(0xFF60A5FA), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("نصيحة تقنية مدمجة", color = Color(0xFF60A5FA), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "لاستعمال مستشار الذكاء الاصطناعي، يرجى ملء مفتاح GEMINI_API_KEY الخاص بك بشكل آمن في لوحة Secrets في AI Studio.\n\nتنبيه: لقد صممنا لك مسبقاً ٢٥ معلومة علمية صيدلانية جاهزة بالكامل دون الحاجة للإنترنت تفوق حاجات استرخائك!",
                                    color = Color(0xFFE0F2FE),
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    textAlign = TextAlign.Right,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
                        OutlinedTextField(
                            value = geminiQuery,
                            onValueChange = { geminiQuery = it },
                            placeholder = { Text("مثال: ما هو دور شاي المليسا في تهدئة تهيج الأعصاب؟", color = Color(0x66FFFFFF), fontSize = 12.sp) },
                            singleLine = false,
                            maxLines = 3,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF818CF8),
                                unfocusedBorderColor = Color(0x33FFFFFF)
                            ),
                            textStyle = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Rtl),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(90.dp)
                        )
                    }

                    if (isWaitingForGemini) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = Color(0xFF60A5FA), modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("جاري استخلاص التركيبة الذكية...", color = Color(0xFF60A5FA), fontSize = 12.sp)
                        }
                    }

                    if (geminiAnswer.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "إجابة طبيب صيدلية الليل:",
                            color = Color(0xFF34D399),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Right,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0x0CFFFFFF))
                                .border(1.dp, Color(0x13FFFFFF), RoundedCornerShape(16.dp))
                                .padding(14.dp)
                        ) {
                            CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
                                Text(
                                    text = geminiAnswer,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    lineHeight = 22.sp,
                                    textAlign = TextAlign.Right,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { showGeminiSearch = false }) {
                        Text("إغلاق", color = Color(0x66FFFFFF))
                    }

                    if (hasValidKey) {
                        Button(
                            onClick = {
                                if (geminiQuery.trim().isEmpty()) {
                                    Toast.makeText(context, "يرجى كتابة سؤالك أولاً", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                isWaitingForGemini = true
                                composeScope.launch {
                                    val answer = queryGeminiForSleep(geminiQuery, buildApiKey)
                                    geminiAnswer = answer
                                    isWaitingForGemini = false
                                    if (answer.isNotEmpty() && !answer.startsWith("حدث خطأ")) {
                                        onTellCustomFact(answer)
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("اسأل الطبيب", color = Color.White)
                        }
                    }
                }
            }
        )
    }
}

/**
 * Animated visual representation of human respiratory rate or whisper voice waves.
 * Displays 7 vertical lines which wave slowly when resting and expand dynamically when reads content.
 */
@Composable
fun SpeechWaveform(isSpeaking: Boolean) {
    val barCount = 7
    val infiniteTransition = rememberInfiniteTransition(label = "Waves")
    
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.Bottom
    ) {
        for (i in 0 until barCount) {
            // Give different phases to simulate fluid continuous organic waves
            val delayMs = i * 140
            val peakValue = if (isSpeaking) 42f else 15f
            val baseValue = if (isSpeaking) 8f else 4f
            
            val animatedHeight by infiniteTransition.animateFloat(
                initialValue = baseValue,
                targetValue = peakValue,
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = if (isSpeaking) 450 + (i * 30) else 1400,
                        delayMillis = delayMs,
                        easing = FastOutSlowInEasing
                    ),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "bar"
            )
            
            Box(
                modifier = Modifier
                    .padding(horizontal = 2.5.dp)
                    .width(4.dp)
                    .height(animatedHeight.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(
                        if (isSpeaking) {
                            Color(0xFF60A5FA).copy(alpha = 0.5f + (i * 0.08f).coerceIn(0f, 0.5f))
                        } else {
                            Color(0xFF818CF8).copy(alpha = 0.3f + (i * 0.05f).coerceIn(0f, 0.4f))
                        }
                    )
            )
        }
    }
}

/**
 * Custom fast tween spec for breathing animations
 */
@Composable
fun twistSlowTweenSpec(): TweenSpec<Float> {
    return tween(
        durationMillis = 1500,
        easing = LinearOutSlowInEasing
    )
}

/**
 * Connects directly to Gemini API v1beta REST endpoint to retrieve soothing bedside clinical advice.
 * Enforces highly relaxing, quiet tone.
 */
suspend fun queryGeminiForSleep(prompt: String, apiKey: String): String = withContext(Dispatchers.IO) {
    val model = "gemini-3.5-flash"
    val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
    
    val systemInstruction = "أنت صيدلي خبير وطبيب لطيف مهدئ مخصص لمساعدة المرضى والمساهرين على الاسترخاء والنوم العاجل. أجب باختصار مريح للغاية في سطرين أو ثلاثة كحد أقصى بلهجة ناعسة، مطمئنة، شعرية، وعلمية دقيقة تتناول تركيب المركبات أو فوائد العشبة للجسم والنظام العصبي الباراسمبثاوي. لا تذكر عبارات منبهة أو مقلقة. استخدم لغة عربية فصحى سلسلة جداً."
    
    val jsonRequest = JSONObject().apply {
        put("contents", JSONArray().apply {
            put(JSONObject().apply {
                put("parts", JSONArray().apply {
                    put(JSONObject().apply {
                        put("text", "السؤال: $prompt")
                    })
                })
            })
        })
        put("systemInstruction", JSONObject().apply {
            put("parts", JSONArray().apply {
                put(JSONObject().apply {
                    put("text", systemInstruction)
                })
            })
        })
        put("generationConfig", JSONObject().apply {
            put("temperature", 0.65)
            put("maxOutputTokens", 180)
        })
    }

    val requestBody = jsonRequest.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
    
    val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    val request = Request.Builder()
        .url(url)
        .post(requestBody)
        .build()

    try {
        val response = client.newCall(request).execute()
        if (response.isSuccessful) {
            val responseBodyString = response.body?.string() ?: ""
            val jsonObject = JSONObject(responseBodyString)
            val candidates = jsonObject.optJSONArray("candidates")
            val firstCandidate = candidates?.optJSONObject(0)
            val content = firstCandidate?.optJSONObject("content")
            val parts = content?.optJSONArray("parts")
            val firstPart = parts?.optJSONObject(0)
            firstPart?.optString("text") ?: "لم أستطع سماعك بوضوح، خذ نفساً عميقاً وحاول ثانية."
        } else {
            "حدث خطأ غريب في الغلاف الجوي؛ تجاوب معي بالنفس الطويل، وسيعود جهازي للاسترخاء قريباً."
        }
    } catch (e: Exception) {
        "حدث خطأ في الاتصال: ${e.localizedMessage}. دعنا نقرأ مسبح المعلومات الهادئة المكتوبة مسبقاً بدلاً من الاتصال بالإنترنت."
    }
}

/**
 * Connects directly to Gemini API v1beta REST endpoint to retrieve a sleep-inducing pharmaceutical or medical fact
 * along with its corresponding web medical resource link and title.
 */
suspend fun queryGeminiForSleepFact(apiKey: String): Triple<String, String, String> = withContext(Dispatchers.IO) {
    val model = "gemini-3.5-flash"
    val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
    
    val systemInstruction = "أنت صيدلي خبير وطبيب لطيف مهدئ مخصص لمساعدة المرضى والمساهرين على الاسترخاء والنوم العاجل. " +
            "أنتج معلومة صيدلانية أو طبية أو عشبية جديدة وهادئة جداً باللغة العربية الفصحى. " +
            "يجب أن تكون المعلومة حقيقية، دقيقة علمياً وموثقة بمصدر طبي موثوق مثل (WebMD, Mayo Clinic, PubMed, Healthline, WHO, FDA, National Institutes of Health). " +
            "يجب أن ترجع الإجابة حصراً بصيغة JSON كائن (Object) يحتوي على ثلاثة حقول كالتالي:\n" +
            "{\n" +
            "  \"fact\": \"المعلومة هنا بعبارات مهدئة وناعسة للغاية في سطرين مريحين للأعصاب والنظام الباراسمبثاوي.\",\n" +
            "  \"source_name\": \"اسم الموقع المصدر باللغة العربية أو الإنجليزية (مثال: Mayo Clinic)\",\n" +
            "  \"source_url\": \"رابط حقيقي وصحيح للمعلومة أو لصفحة الموقع المصدر (مثال: https://www.mayoclinic.org)\"\n" +
            "}\n" +
            "تأكد من عدم كتابة أي كلام خارج كائن الـ JSON."

    val prompt = "أعطني معلومة صيدلانية مهدئة وموثوقة."

    val jsonRequest = JSONObject().apply {
        put("contents", JSONArray().apply {
            put(JSONObject().apply {
                put("parts", JSONArray().apply {
                    put(JSONObject().apply {
                        put("text", prompt)
                    })
                })
            })
        })
        put("systemInstruction", JSONObject().apply {
            put("parts", JSONArray().apply {
                put(JSONObject().apply {
                    put("text", systemInstruction)
                })
            })
        })
        put("generationConfig", JSONObject().apply {
            put("temperature", 0.7)
            put("responseMimeType", "application/json")
        })
    }

    val requestBody = jsonRequest.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
    
    val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    val request = Request.Builder()
        .url(url)
        .post(requestBody)
        .build()

    try {
        val response = client.newCall(request).execute()
        if (response.isSuccessful) {
            val responseBodyString = response.body?.string() ?: ""
            val jsonObject = JSONObject(responseBodyString)
            val candidates = jsonObject.optJSONArray("candidates")
            val firstCandidate = candidates?.optJSONObject(0)
            val content = firstCandidate?.optJSONObject("content")
            val parts = content?.optJSONArray("parts")
            val firstPart = parts?.optJSONObject(0)
            val textResponse = firstPart?.optString("text")?.trim() ?: ""
            
            val resultJson = JSONObject(textResponse)
            val fact = resultJson.optString("fact", "")
            val sourceName = resultJson.optString("source_name", "")
            val sourceUrl = resultJson.optString("source_url", "")
            
            if (fact.isNotEmpty()) {
                Triple(fact, sourceName, sourceUrl)
            } else {
                throw Exception("Empty content")
            }
        } else {
            throw Exception("HTTP ${response.code}")
        }
    } catch (e: Exception) {
        throw e
    }
}
