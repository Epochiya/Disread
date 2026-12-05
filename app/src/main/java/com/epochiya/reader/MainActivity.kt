package com.epochiya.reader

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(applicationContext)
        // Ignore taps while another app draws over Disread (tapjacking).
        window.decorView.filterTouchesWhenObscured = true
        setContent {
            Store.systemDark = isSystemInDarkTheme()
            val p = Store.active
            LaunchedEffect(p) {
                val c = p.rail.toArgb()
                val bar = if (p.light) SystemBarStyle.light(c, c) else SystemBarStyle.dark(c)
                enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
            }
            // Hide content from screenshots and the recent-apps screen when the user asks for it.
            LaunchedEffect(Store.blockShots) {
                if (Store.blockShots) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density * Store.zoom, d.fontScale)) {
                ReaderTheme {
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        if (Build.VERSION.SDK_INT >= 31 && (Store.contrast != 1f || Store.saturation != 1f)) {
                            renderEffect = RenderEffect.createColorFilterEffect(filter(Store.contrast, Store.saturation)).asComposeRenderEffect()
                        }
                    }) {
                        if (Store.locked) LockScreen(onBio = ::askBiometric)
                        else key(Store.profileId) { App() }
                    }
                }
            }
        }
    }

    private fun filter(contrast: Float, saturation: Float): ColorMatrixColorFilter {
        val m = ColorMatrix().apply { setSaturation(saturation) }
        val t = (1f - contrast) * 128f
        m.postConcat(ColorMatrix(floatArrayOf(
            contrast, 0f, 0f, 0f, t,
            0f, contrast, 0f, 0f, t,
            0f, 0f, contrast, 0f, t,
            0f, 0f, 0f, 1f, 0f,
        )))
        return ColorMatrixColorFilter(m)
    }

    private fun askBiometric() {
        if (!biometricAvailable(this)) return
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { Store.locked = false }
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Disread")
                .setNegativeButtonText("Use PIN")
                .setAllowedAuthenticators(BIOMETRIC_STRONG or BIOMETRIC_WEAK)
                .build()
        )
    }

    override fun onStop() { super.onStop(); if (!isChangingConfigurations) Store.onLeave() }
    override fun onStart() { super.onStart(); Store.onReturn() }
    override fun onDestroy() { super.onDestroy(); if (isFinishing) Store.onClosed() }
}
