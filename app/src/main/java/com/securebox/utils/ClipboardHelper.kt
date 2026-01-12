package com.securebox.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.securebox.logging.LogManager
import com.securebox.settings.LanguageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TAG = "ClipboardHelper"

object ClipboardHelper {
    private var clearJob: Job? = null

    fun copyWithAutoClear(
        context: Context,
        text: String,
        label: String = "SecureBox"
    ) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        LogManager.d(TAG, "Text copied to clipboard")

        // Schedule auto-clear
        val seconds = LanguageManager.clipboardClearSeconds.value
        if (seconds > 0) {
            clearJob?.cancel()
            clearJob = CoroutineScope(Dispatchers.Main).launch {
                delay(seconds * 1000L)
                clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                LogManager.d(TAG, "Clipboard cleared after ${seconds}s")
            }
        }
    }
}
