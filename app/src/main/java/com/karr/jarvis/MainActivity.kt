package com.karr.jarvis

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private val SECRET_SALT = 7391
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private val handler = Handler(Looper.getMainLooper())
    private var pendingAction: (() -> Unit)? = null

    private lateinit var logView: TextView
    private lateinit var statusBadge: TextView
    private lateinit var listenBtn: Button

    private val permissions = arrayOf(
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.CAMERA
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#030712"))
            setPadding(40, 48, 40, 40)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val logo = TextView(this).apply {
            text = "J.A.R.V.I.S."
            textSize = 22f
            setTextColor(Color.parseColor("#38BDF8"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        statusBadge = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.parseColor("#FBBF24"))
            setPadding(20, 10, 20, 10)
            setBackgroundColor(Color.parseColor("#0B1221"))
            setOnClickListener { showProDialog("Откройте полный доступ ко всем функциям навсегда за 199 ₽!") }
        }

        header.addView(logo)
        header.addView(statusBadge)

        listenBtn = Button(this).apply {
            text = "🎙 НАЖМИ И СКАЖИ «ДЖАРВИС...»"
            textSize = 15f
            setBackgroundColor(Color.parseColor("#0284C7"))
            setTextColor(Color.WHITE)
            setPadding(30, 40, 30, 40)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, 40, 0, 30)
            layoutParams = lp
            setOnClickListener {
                if (hasAllPermissions()) {
                    startListening()
                } else {
                    ActivityCompat.requestPermissions(this@MainActivity, permissions, 101)
                }
            }
        }

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            setBackgroundColor(Color.parseColor("#0B1221"))
            setPadding(24, 24, 24, 24)
        }

        logView = TextView(this).apply {
            text = "J.A.R.V.I.S.: Системы запущены. К вашим услугам, сэр.\n\nКоманды:\n• Джарвис, который час\n• Джарвис, позвони маме (PRO)\n• Джарвис, включи фонарик (PRO)\n• Джарвис, открой телеграм (PRO)\n• Джарвис, найди погоду"
            textSize = 14f
            setTextColor(Color.parseColor("#E0F2FE"))
        }
        scroll.addView(logView)

        val proBtn = Button(this).apply {
            text = "⚡ АКТИВИРОВАТЬ PRO (199 ₽)"
            setBackgroundColor(Color.parseColor("#D97706"))
            setTextColor(Color.BLACK)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, 24, 0, 0)
            layoutParams = lp
            setOnClickListener { showProDialog("Активируйте полный безлимитный доступ навсегда за 199 ₽!") }
        }

        root.addView(header)
        root.addView(listenBtn)
        root.addView(scroll)
        root.addView(proBtn)
        setContentView(root)

        updateBadge()
        tts = TextToSpeech(this, this)
        initSpeechRecognizer()
    }

    private fun prefs() = getSharedPreferences("jarvis_prefs", Context.MODE_PRIVATE)
    private fun isPro(): Boolean = prefs().getBoolean("is_pro", false)
    private fun getFreeUses(): Int = prefs().getInt("free_uses", 0)

    private fun updateBadge() {
        if (isPro()) {
            statusBadge.text = "★ PRO АКТИВЕН"
        } else {
            val left = (3 - getFreeUses()).coerceAtLeast(0)
            statusBadge.text = "ДЕМО ($left/3) • 199 ₽"
        }
    }

    private fun hasAllPermissions(): Boolean = permissions.all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
            startListening()
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("ru", "RU")
            tts?.setPitch(0.84f)
            tts?.setSpeechRate(1.05f)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    handler.post {
                        pendingAction?.invoke()
                        pendingAction = null
                    }
                }
                override fun onError(utteranceId: String?) {}
            })
            speakAndRun("Системы запущены. К вашим услугам, сэр.") {}
        }
    }

    private fun addLog(line: String) {
        logView.append("\n\n$line")
    }

    private fun speakAndRun(text: String, action: () -> Unit) {
        addLog("J.A.R.V.I.S.: $text")
        pendingAction = action
        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "jarvis_msg")
        }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, "jarvis_msg")
    }

    private fun initSpeechRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                listenBtn.text = "🟢 СЛУШАЮ ВАС..."
            }
            override fun onResults(results: Bundle?) {
                listenBtn.text = "🎙 НАЖМИ И СКАЖИ «ДЖАРВИС...»"
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                if (spoken.isNotEmpty()) {
                    addLog("Вы: $spoken")
                    handleCommand(spoken.lowercase(Locale("ru")))
                }
            }
            override fun onError(error: Int) {
                listenBtn.text = "🎙 НАЖМИ И СКАЖИ «ДЖАРВИС...»"
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun startListening() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
        }
        speechRecognizer?.startListening(intent)
    }

    private fun handleCommand(raw: String) {
        if (!raw.contains("джарвис")) {
            speakAndRun("Назовите моё имя перед командой, сэр.") {}
            return
        }
        val cmd = raw.substringAfter("джарвис").trim()
        if (cmd.isEmpty()) {
            speakAndRun("Да, сэр, слушаю вас.") {}
            return
        }

        val isProCmd = cmd.startsWith("позвони") || cmd.contains("фонарик") || cmd.contains("открой")
        if (isProCmd && !isPro()) {
            speakAndRun("Эта функция доступна только в полной версии, сэр.") {
                showProDialog("Звонки, фонарик и запуск приложений доступны в J.A.R.V.I.S. PRO за 199 ₽.")
            }
            return
        }

        var autoPaywall = false
        if (!isPro()) {
            val used = getFreeUses()
            if (used >= 3) {
                showProDialog("Пробный лимит (3 команды) исчерпан. Активируйте PRO за 199 ₽!")
                return
            }
            val nextUsed = used + 1
            prefs().edit().putInt("free_uses", nextUsed).apply()
            updateBadge()
            if (nextUsed == 3) autoPaywall = true
        }

        val afterFree = {
            if (autoPaywall) {
                handler.postDelayed({
showProDialog("Вы использовали все 3 пробные команды! Активируйте PRO-версию за 199 ₽.")
}, 1000)
}
}
when {
cmd.startsWith("позвони") -> {
val target = cmd.removePrefix("позвони").trim()
speakAndRun("Да, сэр.") { callContact(target) }
}
cmd.contains("включи фонарик") -> {
speakAndRun("Да, сэр.") { toggleFlashlight(true) }
}
cmd.contains("выключи фонарик") -> {
speakAndRun("Да, сэр.") { toggleFlashlight(false) }
}
cmd.contains("открой телеграм") -> {
speakAndRun("Да, сэр.") { openApp("org.telegram.messenger") }
}
cmd.contains("который час") || cmd.contains("сколько времени") -> {
val time = SimpleDateFormat("HH:mm", Locale("ru")).format(Date())
speakAndRun("Да, сэр. Сейчас $time.") { afterFree() }
}
else -> {
val q = cmd.removePrefix("найди").trim()
speakAndRun("Да, сэр. Ищу информацию по запросу.") {
afterFree()
val searchUrl = "https://" + "ya.ru/search/?text=" + Uri.encode(q)
startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(searchUrl)))
}
}
}
}
private fun callContact(name: String) {
val cursor = contentResolver.query(
ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
null, null, null
)
var number: String? = null
cursor?.use {
while (it.moveToNext()) {
val cName = it.getString(0)?.lowercase(Locale("ru")) ?: ""
if (cName.contains(name)) {
number = it.getString(1)
break
}
}
}
if (number != null) {
startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:$number")))
} else {
speakAndRun("Сэр, контакт $name не найден в телефонной книге.") {}
}
}
private fun toggleFlashlight(state: Boolean) {
try {
val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
val firstCam = cm.cameraIdList.firstOrNull()
if (firstCam != null) cm.setTorchMode(firstCam, state)
} catch (_: Exception) {}
}
private fun openApp(pkg: String) {
val intent = packageManager.getLaunchIntentForPackage(pkg)
if (intent != null) startActivity(intent)
}
private fun verifyKey(raw: String): Boolean {
val clean = raw.trim().uppercase(Locale.US)
val usedSet = prefs().getStringSet("used_keys", emptySet()) ?: emptySet()
if (usedSet.contains(clean)) return false
val parts = clean.split("-")
if (parts.size != 4 || parts.get(0) != "JV") return false
val today = SimpleDateFormat("ddMM", Locale.US).format(Date())
if (parts.get(1) != today) return false
val num = (parts.get(1) + parts.get(2)).toLongOrNull() ?: return false
val expected = ((num * 17 + SECRET_SALT) % 899 + 100).toString()
return parts.get(3) == expected
}
private fun showProDialog(message: String) {
val input = EditText(this).apply {
hint = "ВВЕДИТЕ КЛЮЧ (JV-...)"
inputType = InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
}
AlertDialog.Builder(this)
.setTitle("⚡ J.A.R.V.I.S. PRO (199 ₽)")
.setMessage("$message\n\nНажмите «Купить ключ» для перехода в Telegram (@KARR123l) или введите полученный код:")
.setView(input)
.setPositiveButton("Активировать") { _, _ ->
val code = input.text.toString().trim().uppercase(Locale.US)
if (verifyKey(code)) {
val newSet = (prefs().getStringSet("used_keys", emptySet()) ?: emptySet()).toMutableSet()
newSet.add(code)
prefs().edit().putBoolean("is_pro", true).putStringSet("used_keys", newSet).apply()
updateBadge()
speakAndRun("Индивидуальный ключ принят. Полный доступ активирован, сэр.") {}
} else {
Toast.makeText(this, "Неверный или использованный ключ!", Toast.LENGTH_LONG).show()
}
}
.setNeutralButton("Купить ключ (199 ₽)") { _, _ ->
val msg = Uri.encode("Здравствуйте! Хочу купить ключ активации для Android-приложения J.A.R.V.I.S. PRO за 199 ₽.")
val tgUrl = "https://" + "t.me/" + "KARR123l?text=" + msg
startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(tgUrl)))
}
.setNegativeButton("Закрыть", null)
.show()
}
override fun onDestroy() {
speechRecognizer?.destroy()
tts?.shutdown()
super.onDestroy()
}
}
