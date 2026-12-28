package com.didi.coach

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var keyInput: EditText
    private lateinit var goalInput: EditText

    private val captureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK && res.data != null) {
            val svc = Intent(this, DidiOverlayService::class.java).apply {
                putExtra("api_key", keyInput.text.toString().trim())
                putExtra("goal", goalInput.text.toString().trim().ifBlank { "Pika Edit & GitHub" })
                putExtra("result_code", res.resultCode)
                putExtra("data", res.data)
            }
            startForegroundService(svc)
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        keyInput = EditText(this).apply { hint = "Proxy URL ([https://...workers.dev](https://...workers.dev))" }
        goalInput = EditText(this).apply {
            setText("Pika Edit me Find/Replace aur GitHub me index.html upload")
        }
        val startBtn = Button(this).apply {
            text = "Start Didi Watch"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                    return@setOnClickListener
                }
                val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                captureLauncher.launch(mpm.createScreenCaptureIntent())
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 80, 48, 48)
            addView(keyInput)
            addView(goalInput)
            addView(startBtn)
        }
        setContentView(root)
    }
}
