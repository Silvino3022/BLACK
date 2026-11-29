package com.black.assistant

import android.app.IntentService
import android.content.Intent

class TermuxResultService : IntentService("BLACK-TermuxResultService") {
    override fun onHandleIntent(intent: Intent?) {
        val bundle = intent?.getBundleExtra("result")
        val prefs = getSharedPreferences("black_termux_results", MODE_PRIVATE)
        if (bundle == null) {
            prefs.edit()
                .putBoolean("ready", true)
                .putString("error", "O Termux não retornou um pacote de resultado.")
                .putInt("termuxErr", 0)
                .apply()
            return
        }

        // Termux RUN_COMMAND returns its result bundle under the documented "result" key.
        // err == Activity.RESULT_OK (-1) means the Termux service itself had no internal error.
        prefs.edit()
            .putBoolean("ready", true)
            .putString("stdout", bundle.getString("stdout", "").orEmpty().take(12000))
            .putString("stderr", bundle.getString("stderr", "").orEmpty().take(6000))
            .putInt("exitCode", bundle.getInt("exitCode", -1))
            .putInt("termuxErr", bundle.getInt("err", -1))
            .putString("error", bundle.getString("errmsg", "").orEmpty().take(2000))
            .apply()
    }
}
