package com.andymatt1.escudoweb

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.VideoView
import androidx.core.net.toUri

/**
 * Intro con video: se reproduce al abrir la app y al terminar (o al tocar
 * en cualquier punto) entra al Escudo. Tras instalar una actualización,
 * PackageReplacedReceiver entra directo al Escudo sin volver a verla.
 */
class SplashActivity : Activity() {

    private var navigated = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        val video = findViewById<VideoView>(R.id.splash_video)

        video.setVideoURI(
            "android.resource://${packageName}/${R.raw.scene_neon_alley_powerup}".toUri()
        )
        video.setOnPreparedListener { mediaPlayer ->
            mediaPlayer.isLooping = false
            video.start()
        }
        video.setOnCompletionListener { goToHome() }
        video.setOnErrorListener { _, _, _ ->
            goToHome()
            true
        }
        // Si por lo que sea no arranca en 3 s, no bloquear la app.
        video.postDelayed({ if (!navigated && !video.isPlaying) goToHome() }, 3_000)

        findViewById<android.view.View>(R.id.splash_root).setOnClickListener {
            goToHome()
        }
        findViewById<android.view.View>(R.id.splash_skip).setOnClickListener {
            goToHome()
        }
    }

    private fun goToHome() {
        if (navigated) return
        navigated = true
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    @Deprecated("De preciación de Android; back salta la intro.")
    override fun onBackPressed() {
        goToHome()
    }
}
