package com.example.pantrypal.widget

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Button
import android.widget.EditText
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.example.pantrypal.R
import com.example.pantrypal.integration.ShoppingVoiceEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class WidgetQuickAddActivity : ComponentActivity() {
    private val speech = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val words = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!words.isNullOrBlank()) findViewById<EditText>(R.id.quick_add_name).setText(words)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_widget_quick_add)
        val input = findViewById<EditText>(R.id.quick_add_name)
        val submit = findViewById<Button>(R.id.quick_add_submit)
        submit.setOnClickListener {
            val name = input.text.toString().trim()
            if (name.isEmpty()) {
                input.error = getString(R.string.widget_quick_add_hint)
                return@setOnClickListener
            }
            submit.isEnabled = false
            lifecycleScope.launch {
                try {
                    ShoppingVoiceEntry.addShoppingItems(applicationContext, listOf(name))
                    finish()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    input.error = "Could not save. Check the item and try again."
                    submit.isEnabled = true
                }
            }
        }
        if (savedInstanceState == null && intent.action == "com.example.pantrypal.DICTATE") {
            try {
                speech.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PROMPT, "One item for your weekly shop"))
            } catch (_: ActivityNotFoundException) {
                input.error = "Speech input unavailable. Type the item instead."
            }
        }
    }
}
