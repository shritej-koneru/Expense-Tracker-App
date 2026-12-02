package fm.mrc.expensetracker.widget

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.launch

/**
 * Asks for the phone's screen lock (PIN, pattern, password or biometrics). On success the widgets
 * show their amounts for [WidgetSettings.REVEAL_MILLIS], then mask them again.
 */
class UnlockActivity : ComponentActivity() {
    private val confirm = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) reveal() else finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!keyguard.isDeviceSecure) {
            // No screen lock is set, so there is nothing to ask for.
            reveal()
            return
        }
        @Suppress("DEPRECATION")
        val intent = keyguard.createConfirmDeviceCredentialIntent("Show amounts", "Unlock to see your balance")
        if (intent == null) reveal() else confirm.launch(intent)
    }

    private fun reveal() {
        val until = System.currentTimeMillis() + WidgetSettings.REVEAL_MILLIS
        WidgetSettings(this).revealUntil = until
        scheduleMask(this, until)
        lifecycleScope.launch {
            refreshWidgets(applicationContext)
            finish()
        }
    }
}
