package mx.narrador.ia

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.net.Uri
import android.provider.Settings

class MainActivity : Activity() {
    private val captureRequest = 4107
    private lateinit var status: TextView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 48, 28, 28)
            setBackgroundColor(Color.rgb(12, 16, 27))
        }
        val title = TextView(this).apply {
            text = "⚽ OAXACA FC NARRATOR"
            textSize = 25f; setTextColor(Color.WHITE)
        }
        val subtitle = TextView(this).apply {
            text = "Dos comentaristas hombres • Control flotante sobre FC Mobile"
            textSize = 15f; setTextColor(Color.LTGRAY); setPadding(0, 14, 0, 28)
        }
        status = TextView(this).apply {
            text = "Listo para analizar FC Mobile."
            textSize = 16f; setTextColor(Color.WHITE); setPadding(0, 12, 0, 24)
        }
        val start = Button(this).apply {
            text = "INICIAR NARRACIÓN AUTOMÁTICA"
            setOnClickListener {
                val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                startActivityForResult(manager.createScreenCaptureIntent(), captureRequest)
            }
        }
        val stop = Button(this).apply {
            text = "DETENER NARRACIÓN"
            setOnClickListener {
                startService(Intent(this@MainActivity, NarrationService::class.java).setAction(NarrationService.ACTION_STOP))
                status.text = "Narración detenida."
            }
        }
        val note = TextView(this).apply {
            text = "Cómo usarla:\n1. Pulsa iniciar y acepta compartir pantalla.\n2. Cambia a FC Mobile.\n3. La app leerá el marcador y anunciará cambios detectados.\n\nMantén visible el marcador para mejorar la detección. La primera versión reconoce cambios de marcador; la detección de jugadas complejas se ampliará después."
            textSize = 14f; setTextColor(Color.LTGRAY); setPadding(0, 28, 0, 0)
        }
        layout.addView(title); layout.addView(subtitle); layout.addView(status)
        layout.addView(start); layout.addView(stop); layout.addView(note)
        setContentView(layout)
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == captureRequest && resultCode == RESULT_OK && data != null) {
            val service = Intent(this, NarrationService::class.java).apply {
                action = NarrationService.ACTION_START
                putExtra(NarrationService.EXTRA_RESULT_CODE, resultCode)
                putExtra(NarrationService.EXTRA_DATA, data)
            }
            startForegroundService(service)
            status.text = "Narración activa. Ahora abre FC Mobile."
        } else if (requestCode == captureRequest) status.text = "Permiso de captura cancelado."
    }
}
