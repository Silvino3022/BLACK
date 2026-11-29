package com.black.assistant

import android.app.Activity
import android.app.IntentService
import android.content.Intent

/**
 * Receives the result bundle returned by Termux RUN_COMMAND.
 * MainActivity only submits a small allowlist of local diagnostic commands.
 */
class TermuxResultService : IntentService("BLACK-TermuxResultService") {

    override fun onHandleIntent(intent: Intent?) {
        val prefs = getSharedPreferences("black_termux_results", MODE_PRIVATE)
        val bundle = intent?.getBundleExtra("result")

        if (bundle == null) {
            prefs.edit()
                .putString("stdout", "")
                .putString("stderr", "")
                .putInt("exitCode", -1)
                .putString("error", "O Termux não retornou o pacote de resultado.")
                .putBoolean("ready", true)
                .apply()
            return
        }

        val stdout = bundle.getString("stdout", "").orEmpty().take(12000)
        val stderr = bundle.getString("stderr", "").orEmpty().take(6000)
        val exitCode = bundle.getInt("exitCode", -1)
        val termuxErrorCode = bundle.getInt("err", Activity.RESULT_OK)
        val termuxErrorMessage = bundle.getString("errmsg", "").orEmpty().take(2000)

        val error = when {
            termuxErrorCode != Activity.RESULT_OK && termuxErrorMessage.isNotBlank() ->
                "Erro interno do Termux ($termuxErrorCode): $termuxErrorMessage"
            termuxErrorCode != Activity.RESULT_OK ->
                "O serviço do Termux informou erro interno ($termuxErrorCode)."
            else -> termuxErrorMessage
        }

        prefs.edit()
            .putString("stdout", stdout)
            .putString("stderr", stderr)
            .putInt("exitCode", exitCode)
            .putString("error", error)
            .putBoolean("ready", true)
            .apply()
    }
}
