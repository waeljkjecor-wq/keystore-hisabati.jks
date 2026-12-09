package com.hisabati.app.ui

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import com.hisabati.app.App
import com.hisabati.app.util.Prefs

open class BaseActivity : AppCompatActivity() {

    private var prompting = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
    }

    override fun onResume() {
        super.onResume()
        if (Prefs.lock(this) && !App.unlocked) askUnlock()
        else findViewById<View>(android.R.id.content)?.visibility = View.VISIBLE
    }

    private fun askUnlock() {
        if (prompting) return
        val auth = AUTHENTICATORS
        if (BiometricManager.from(this).canAuthenticate(auth) != BiometricManager.BIOMETRIC_SUCCESS) {
            App.unlocked = true
            return
        }
        prompting = true
        val content = findViewById<View>(android.R.id.content)
        content?.visibility = View.INVISIBLE
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    prompting = false
                    App.unlocked = true
                    content?.visibility = View.VISIBLE
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    prompting = false
                    finishAffinity()
                }
            })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("حساباتي")
            .setSubtitle("أكّد هويتك لفتح التطبيق")
            .setAllowedAuthenticators(auth)
            .build()
        prompt.authenticate(info)
    }

    companion object {
        const val AUTHENTICATORS =
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    }
}
