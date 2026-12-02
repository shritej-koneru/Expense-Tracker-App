package fm.mrc.expensetracker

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
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            combine(
                dao.getAllTransactions(), dao.getSpaces(), dao.getTransfers(),
                dao.getDebts(), dao.getRepayments(), dao.getGoals()
            ) { _ -> }
                .debounce(500)
                .collect { refreshWidgets(this@ExpenseTrackerApp) }
        }
    }
}
