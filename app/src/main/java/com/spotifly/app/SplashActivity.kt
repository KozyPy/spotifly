package com.spotifly.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.spotifly.app.ui.EqualizerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Animated launcher screen: logo pops in, equalizer dances, then fades into MainActivity.
 */
class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        val logo = findViewById<View>(R.id.splashLogo)
        val eq = findViewById<EqualizerView>(R.id.splashEq)
        val title = findViewById<View>(R.id.splashTitle)
        val tagline = findViewById<View>(R.id.splashTagline)

        eq.configure(bars = 5, color = Color.parseColor("#1DB954"))

        logo.alpha = 0f
        logo.scaleX = 0.55f
        logo.scaleY = 0.55f
        logo.rotation = -12f
        eq.alpha = 0f
        eq.scaleX = 0.7f
        eq.scaleY = 0.7f
        title.alpha = 0f
        title.translationY = 28f
        tagline.alpha = 0f
        tagline.translationY = 18f

        logo.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .rotation(0f)
            .setDuration(650L)
            .setInterpolator(OvershootInterpolator(1.4f))
            .start()

        eq.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setStartDelay(220L)
            .setDuration(420L)
            .setInterpolator(DecelerateInterpolator())
            .start()

        title.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(300L)
            .setDuration(450L)
            .setInterpolator(DecelerateInterpolator())
            .start()

        tagline.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(430L)
            .setDuration(450L)
            .setInterpolator(DecelerateInterpolator())
            .start()

        lifecycleScope.launch {
            delay(1850L)
            if (isFinishing) return@launch
            startActivity(Intent(this@SplashActivity, MainActivity::class.java))
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.fade_in, R.anim.fade_out)
            finish()
        }
    }
}
