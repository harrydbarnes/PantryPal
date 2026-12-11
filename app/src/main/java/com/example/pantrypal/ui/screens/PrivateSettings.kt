package com.example.pantrypal.ui.screens

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle

@Composable
internal fun PrivacyPreference() {
    if (Build.VERSION.SDK_INT < 30) return
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("launch", Context.MODE_PRIVATE)
    var locked by remember { mutableStateOf(prefs.getBoolean("private", false)) }
    if (context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true) {
        Text("Require biometrics or device unlock for Settings, backups and household sharing")
        Switch(checked = locked, onCheckedChange = {
            prefs.edit().putBoolean("private", it).apply()
            locked = it
        })
    }
}

@Composable
internal fun privateScreenLocked(protected: Boolean): Boolean {
    if (!protected || Build.VERSION.SDK_INT < 30) return false
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("launch", Context.MODE_PRIVATE)
    if (!prefs.getBoolean("private", false) ||
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure != true) return false
    var unlocked by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { unlocked = false }
    if (unlocked) return false
    DisposableEffect(attempt) {
        val cancel = CancellationSignal()
        BiometricPrompt.Builder(context)
            .setTitle("Unlock PantryPal settings")
            .setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL)
            .build().authenticate(cancel, context.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (!cancel.isCanceled) unlocked = true
                }
            })
        onDispose { cancel.cancel() }
    }
    Button(onClick = { attempt++ }) { Text("Unlock settings") }
    return true
}
