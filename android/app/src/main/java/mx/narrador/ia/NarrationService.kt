package mx.narrador.ia

import android.app.*
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.Button
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.Locale
import java.util.regex.Pattern

class NarrationService : Service(), TextToSpeech.OnInitListener {
    companion object {
        const val ACTION_START = "mx.narrador.START"
        const val ACTION_STOP = "mx.narrador.STOP"
        const val EXTRA_RESULT_CODE = "resultCode"
        const val EXTRA_DATA = "resultData"
        private const val CHANNEL = "narrator_channel"
        const val ACTION_TOGGLE_VOICE = "mx.narrador.TOGGLE_VOICE"
    }
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var tts: TextToSpeech? = null
    private var lastScore = ""
    private var lastSpokenAt = 0L
    private var narratorOne = true
    private var busy = false
    private var narrationEnabled = true
    private var floatingButton: Button? = null
    private var windowManager: WindowManager? = null
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopCapture(); stopSelf(); return START_NOT_STICKY }
        if (intent?.action == ACTION_TOGGLE_VOICE) { narrationEnabled = !narrationEnabled; updateFloatingButton(); if (!narrationEnabled) tts?.stop(); return START_NOT_STICKY }
        if (intent?.action == ACTION_START) {
            startForeground(7, notification("Analizando el marcador de FC Mobile"))
            val code = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            val data = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(EXTRA_DATA, Intent::class.java) else @Suppress("DEPRECATION") (intent.getParcelableExtra(EXTRA_DATA) as? Intent)
            if (data != null) beginCapture(code, data)
        }
        return START_NOT_STICKY
    }

    private fun beginCapture(code: Int, data: Intent) {
        try {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(code, data)
            val metrics = resources.displayMetrics
            val width = metrics.widthPixels.coerceAtLeast(1)
            val height = metrics.heightPixels.coerceAtLeast(1)
            reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            reader?.setOnImageAvailableListener({ source ->
                val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
                if (!busy) { busy = true; analyze(image) } else image.close()
            }, null)
            projection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { stopCapture(); stopSelf() }
            }, null)
            display = projection?.createVirtualDisplay("OaxacaNarrator", width, height, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader?.surface, null, null)
            showFloatingButton()
        } catch (_: Exception) { stopSelf() }
    }

    private fun showFloatingButton() {
        if (!android.provider.Settings.canDrawOverlays(this)) return
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val button = Button(this).apply {
            textSize = 12f
            setTextColor(Color.WHITE)
            setPadding(18, 8, 18, 8)
            background = GradientDrawable().apply { setColor(Color.rgb(22, 125, 86)); cornerRadius = 48f }
            setOnClickListener {
                narrationEnabled = !narrationEnabled
                if (!narrationEnabled) tts?.stop()
                updateFloatingButton()
            }
            setOnLongClickListener { stopCapture(); stopSelf(); true }
        }
        floatingButton = button
        val params = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, LayoutParams.TYPE_APPLICATION_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 18; y = 180
        }
        try { windowManager?.addView(button, params); updateFloatingButton() } catch (_: Exception) { floatingButton = null }
    }

    private fun updateFloatingButton() {
        floatingButton?.apply {
            text = if (narrationEnabled) "● NARRACIÓN ON" else "Ⅱ NARRACIÓN OFF"
            (background as? GradientDrawable)?.setColor(if (narrationEnabled) Color.rgb(22,125,86) else Color.rgb(90,90,90))
        }
    }

    private fun analyze(image: Image) {
        try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width
            val bitmap = Bitmap.createBitmap(image.width + rowPadding / pixelStride, image.height, Bitmap.Config.ARGB_8888)
            bitmap.copyPixelsFromBuffer(buffer)
            image.close()
            val cropped = Bitmap.createBitmap(bitmap, 0, 0, image.width, image.height)
            recognizer.process(InputImage.fromBitmap(cropped, 0))
                .addOnSuccessListener { result -> detectScore(result.text) }
                .addOnCompleteListener { bitmap.recycle(); cropped.recycle(); busy = false }
        } catch (_: Exception) { try { image.close() } catch (_: Exception) {}; busy = false }
    }

    private fun detectScore(text: String) {
        if (!narrationEnabled) return
        val pattern = Pattern.compile("(?<!\\d)([0-9])\\s*[-:]\\s*([0-9])(?!\\d)")
        val matcher = pattern.matcher(text)
        if (!matcher.find()) return
        val score = matcher.group(1) + "-" + matcher.group(2)
        if (lastScore.isEmpty()) { lastScore = score; return }
        if (score != lastScore) {
            val old = lastScore.split("-").mapNotNull { it.toIntOrNull() }
            val now = score.split("-").mapNotNull { it.toIntOrNull() }
            lastScore = score
            if (old.size == 2 && now.size == 2) {
                val goal = when {
                    now[0] > old[0] -> "¡GOOOOL del equipo de casa! El marcador cambia: $score."
                    now[1] > old[1] -> "¡GOOOOL del rival! Esto se pone interesante: $score."
                    else -> "El marcador ahora está $score."
                }
                speak(goal)
            }
        }
    }

    private fun speak(text: String) {
        val engine = tts ?: return
        val now = System.currentTimeMillis()
        if (now - lastSpokenAt < 5000) return
        lastSpokenAt = now
        val id = "event-" + now
        if (narratorOne) {
            engine.setPitch(1.12f); engine.setSpeechRate(1.08f)
            engine.speak(text, TextToSpeech.QUEUE_ADD, null, id)
        } else {
            engine.setPitch(0.82f); engine.setSpeechRate(0.94f)
            engine.speak("¡Qué partido! $text", TextToSpeech.QUEUE_ADD, null, id)
        }
        narratorOne = !narratorOne
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) tts?.language = Locale("es", "MX")
    }

    private fun stopCapture() {
        try { floatingButton?.let { windowManager?.removeView(it) } } catch (_: Exception) {}
        floatingButton = null
        windowManager = null
        try { display?.release() } catch (_: Exception) {}
        display = null
        try { reader?.close() } catch (_: Exception) {}
        reader = null
        try { projection?.stop() } catch (_: Exception) {}
        projection = null
        tts?.stop()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "Narración FC", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
    private fun notification(message: String) = NotificationCompat.Builder(this, CHANNEL)
        .setContentTitle("OAXACA FC NARRATOR").setContentText(message)
        .setSmallIcon(android.R.drawable.ic_media_play).setOngoing(true).build()

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() { stopCapture(); tts?.shutdown(); recognizer.close(); super.onDestroy() }
}
