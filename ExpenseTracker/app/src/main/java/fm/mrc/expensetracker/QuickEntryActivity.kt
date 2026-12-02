package fm.mrc.expensetracker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import fm.mrc.expensetracker.ai.categoryFromHistory
import fm.mrc.expensetracker.domain.ALL_SPACES
import fm.mrc.expensetracker.ui.ProvideCustomization
import fm.mrc.expensetracker.ui.Suggestion
import fm.mrc.expensetracker.ui.TransactionEditor
import fm.mrc.expensetracker.ui.theme.ExpenseTrackerTheme
import fm.mrc.expensetracker.viewmodel.CustomizationViewModel
import fm.mrc.expensetracker.viewmodel.TransactionViewModel

/**
 * The transaction editor on its own, for shortcuts, the Quick Settings tile and widgets. It is the
 * same editor the app uses, so validation and saving are identical.
 */
class QuickEntryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val income = intent?.action == ADD_INCOME
        setContent {
            val customizationViewModel: CustomizationViewModel = viewModel()
            val customization by customizationViewModel.state.collectAsStateWithLifecycle()
            val viewModel: TransactionViewModel = viewModel()
            val all by viewModel.transactions.collectAsStateWithLifecycle()
            val spaces by viewModel.spaces.collectAsStateWithLifecycle()
            val selected by viewModel.selected.collectAsStateWithLifecycle()
            ExpenseTrackerTheme(customization.theme) {
                ProvideCustomization(customization) {
                    Surface(Modifier.fillMaxSize()) {
                        TransactionEditor(
                            original = null,
                            template = null,
                            suggest = { note, isIncome, _ ->
                                categoryFromHistory(all.orEmpty(), note, isIncome)
                                    ?.let { Suggestion(it, "Suggested from your earlier entries") }
                            },
                            onCopy = {},
                            onSave = { viewModel.save(it); finish() },
                            onDelete = {},
                            onClose = { finish() },
                            spaces = spaces,
                            defaultSpace = viewModel.target(),
                            chooseSpace = selected == ALL_SPACES,
                            startIncome = income
                        )
                    }
                }
            }
        }
    }

    companion object {
        const val ADD_EXPENSE = "fm.mrc.expensetracker.ADD_EXPENSE"
        const val ADD_INCOME = "fm.mrc.expensetracker.ADD_INCOME"

        fun intent(context: android.content.Context, action: String) =
            Intent(context, QuickEntryActivity::class.java).setAction(action)
    }
}
