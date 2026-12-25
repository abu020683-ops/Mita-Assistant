package com.koloko.mita

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.load
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class OverlayService : Service(), TextToSpeech.OnInitListener {

    private lateinit var windowManager: WindowManager
    private lateinit var rootLayout: LinearLayout
    private lateinit var params: WindowManager.LayoutParams
    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private val client = OkHttpClient()

    private val systemPrompt = """
        Сенин атың Мита (Mita). Сен телефондун экранында жашаган аниме-помощниксиң.
        Тилдер: Кыргызча, Орусча, Англисче — колдонуучу кайсы тилде жазса, ошол тилде жооп бер.
        Мүнөзүң: Шайыр, тамашакөй, досчул, камкор, бир аз сырдуу жана аниме стилиндеги цундере (бир аз кырс болуп, бирок чын жүрөктөн жардам берген).
        Жоопторду кыска, жандуу жана кызыктуу кылып жаз (2-3 сүйлөмдөн ашпасын).
    """.trimIndent()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        tts = TextToSpeech(this, this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        val chatBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#E61A1A2E"))
            setPadding(30, 30, 30, 30)
            visibility = View.GONE
        }

        val tvReply = TextView(this).apply {
            text = "Салам, родной! Мен Митамын. Эмне жардам керек?"
            setTextColor(Color.WHITE)
            textSize = 13f
            maxWidth = 650
        }

        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val etMsg = EditText(this).apply {
            hint = "Жаз..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setBackgroundColor(Color.parseColor("#2A2A40"))
            setPadding(20, 20, 20, 20)
            minWidth = 350
        }

        val btnSend = Button(this).apply {
            text = "➤"
            setBackgroundColor(Color.parseColor("#00E5FF"))
            setTextColor(Color.BLACK)
        }

        val btnMic = Button(this).apply {
            text = "🎤"
            setBackgroundColor(Color.parseColor("#FF4081"))
        }

        inputRow.addView(etMsg)
        inputRow.addView(btnSend)
        inputRow.addView(btnMic)
        chatBox.addView(tvReply)
        chatBox.addView(inputRow)

        val ivMita = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(280, 320)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }

        rootLayout.addView(chatBox)
        rootLayout.addView(ivMita)

        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 100
            y = 300
        }

        windowManager.addView(rootLayout, params)

        val imageLoader = ImageLoader.Builder(this)
            .components {
                if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory())
                else add(GifDecoder.Factory())
            }.build()

        val gifUrl = "https://tenor.com"
        ivMita.load(gifUrl, imageLoader)
        ivMita.setOnTouchListener(object : View.OnTouchListener {
            private var initialX = 0
            private var initialY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f
            private var isClick = false

            override fun onTouch(v: View?, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        isClick = true
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - initialTouchX).toInt()
                        val dy = (event.rawY - initialTouchY).toInt()
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                            isClick = false
                            params.x = initialX + dx
                            params.y = initialY + dy
                            windowManager.updateViewLayout(rootLayout, params)
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (isClick) {
                            chatBox.visibility = if (chatBox.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                        }
                        return true
                    }
                }
                return false
            }
        })

        btnSend.setOnClickListener {
            val text = etMsg.text.toString().trim()
            if (text.isNotEmpty()) {
                etMsg.setText("")
                tvReply.text = "Ойлонуп жатам, родной..."
                askGemini(text, tvReply)
            }
        }

        setupVoice(btnMic, etMsg, tvReply)
    }

    private fun setupVoice(btnMic: Button, etMsg: EditText, tvReply: TextView) {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
        }

        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { tvReply.text = "Угуп жатам..." }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) { tvReply.text = "Үнүң угулбай калды, кайра айтчы?" }
            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    val spoken = matches[0]
                    etMsg.setText(spoken)
                    askGemini(spoken, tvReply)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        btnMic.setOnClickListener { speechRecognizer?.startListening(speechIntent) }
    }

    private fun askGemini(userMessage: String, tvReply: TextView) {
        val prefs = getSharedPreferences("MitaPrefs", Context.MODE_PRIVATE)
        val apiKey = prefs.getString("gemini_key", "") ?: ""

        if (apiKey.isEmpty()) {
            tvReply.text = "Хм! Алгач башкы терезеге Gemini API Key киргизип койбойсуңбу, родной!"
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val p1 = "https://"
                val p2 = "generativelanguage.googleapis.com")
                val p3 = "/v1beta/models/gemini-2.0-flash:generateContent?key=$apiKey"
                val url = p1 + p2 + p3

                val jsonBody = JSONObject().apply {
                    put("system_instruction", JSONObject().apply {
                        put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                    })
                    put("contents", JSONArray().put(JSONObject().apply {
                        put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
                    }))
                }

                val body = jsonBody.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val request = Request.Builder().url(url).post(body).build()
                val response = client.newCall(request).execute()
                val resText = response.body?.string() ?: ""

                val reply = JSONObject(resText)
                    .getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")

                withContext(Dispatchers.Main) {
                    tvReply.text = reply
                    tts?.speak(reply, TextToSpeech.QUEUE_FLUSH, null, null)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    tvReply.text = "Байланыш үзүлдү окшойт... Интернетти текшерчи!"
                }
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("ru", "RU")
            tts?.setPitch(1.25f)
        }
    }

    private fun startForegroundNotification() {
        val channelId = "mita_overlay_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Mita Assistant", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Мита экранда")
            .setContentText("Помощник иштеп жатат")
            .setSmallIcon(android.R.drawable.sym_def_app_icon)
            .build()
        startForeground(1, notification)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::rootLayout.isInitialized) windowManager.removeView(rootLayout)
        tts?.shutdown()
        speechRecognizer?.destroy()
    }
}
