package fm.mrc.expensetracker

import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.channels.awaitClose
import android.content.SharedPreferences
import android.content.Context
import android.app.Application
import fm.mrc.expensetracker.data.TransactionDatabase
import fm.mrc.expensetracker.widget.refreshWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

class ExpenseTrackerApp : Application() {
    val database: TransactionDatabase by lazy { TransactionDatabase.create(this) }

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        // Keeps the home screen widgets current whenever the data changes while the app runs.
        val dao = database.transactionDao()
        // The same when the theme changes, so widgets follow the app's look.
        val look = callbackFlow {
            val prefs = getSharedPreferences("customization", Context.MODE_PRIVATE)
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(Unit) }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            // Widgets that follow the app switch when another Space is picked.
            val app = getSharedPreferences("settings", Context.MODE_PRIVATE)
            app.registerOnSharedPreferenceChangeListener(listener)
            trySend(Unit)
            awaitClose {
                prefs.unregisterOnSharedPreferenceChangeListener(listener)
                app.unregisterOnSharedPreferenceChangeListener(listener)
            }
        }
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            val data = combine(
                dao.getAllTransactions(), dao.getSpaces(), dao.getTransfers(),
                dao.getDebts(), dao.getRepayments(), dao.getGoals()
            ) { _ -> }
            combine(data, look) { _, _ -> }
                .debounce(500)
                .collect { refreshWidgets(this@ExpenseTrackerApp) }
        }
    }
}
