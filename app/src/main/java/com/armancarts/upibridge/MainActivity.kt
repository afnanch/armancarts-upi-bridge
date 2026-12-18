package com.armancarts.upibridge

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val endpoint = findViewById<EditText>(R.id.endpoint)
        val secret = findViewById<EditText>(R.id.secret)
        val packages = findViewById<EditText>(R.id.packages)
        val status = findViewById<TextView>(R.id.status)

        endpoint.setText(Prefs.endpoint(this))
        secret.setText(Prefs.secret(this))
        packages.setText(Prefs.packagesRaw(this))
        status.text = Prefs.lastStatus(this)
        if (Prefs.endpoint(this).isBlank()) {
            status.text = "Paste the server address and the secret from your admin panel, then tap Save."
        }

        findViewById<Button>(R.id.save).setOnClickListener {
            Prefs.save(this, endpoint.text.toString(), secret.text.toString(), packages.text.toString())
            status.text = "Saved. Watched apps: " + Prefs.packages(this).joinToString(", ")
            Uploader.flush(this)
        }

        findViewById<Button>(R.id.access).setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        findViewById<Button>(R.id.test).setOnClickListener {
            status.text = "Sending test ping\u2026"
            Thread {
                val result = Uploader.ping(this)
                runOnUiThread { status.text = result }
            }.start()
        }
    }

    override fun onResume() {
        super.onResume()
        Uploader.flush(this)
    }
}
