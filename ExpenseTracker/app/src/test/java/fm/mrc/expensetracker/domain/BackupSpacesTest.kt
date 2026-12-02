package fm.mrc.expensetracker.domain

import fm.mrc.expensetracker.data.Space
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.data.Transfer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.json.JSONObject
import org.junit.Test

class BackupSpacesTest {
    private val savings = Space(2, "Savings", 0xFF1565C0L, openingMinor = 5000, goalMinor = 90000)
    private val data = BackupData(
        transactions = listOf(Transaction(1, "Pay", 10000, true, "Freelance", 100, spaceId = 2, projectId = 1)),
        budgets = emptyList(), recurring = emptyList(), pending = emptyList(), taxPercent = 0,
        spaces = listOf(DEFAULT_SPACE, savings),
        transfers = listOf(Transfer(1, 1, 2, 2500, 100, "Save")),
        goals = listOf(fm.mrc.expensetracker.data.Goal(1, "Laptop", 0xFF1565C0L, 90000, 5000, 20000, 2, spaceId = 2)),
        debts = listOf(fm.mrc.expensetracker.data.Debt(1, "Asha", 50000, true, "Lunch", 100, 20000, 2)),
        repayments = listOf(fm.mrc.expensetracker.data.Repayment(1, 1, 20000, 150)),
        clients = listOf(fm.mrc.expensetracker.data.Client(1, "Acme", "a@b.c", 2)),
        projects = listOf(fm.mrc.expensetracker.data.Project(1, "Site", 1, 90000, 20000, 20000, false, false, 2))
    )

    @Test
    fun spacesAndTransfersRoundTrip() {
        assertEquals(data, parseBackup(toBackupJson(data)))
    }

    @Test
    fun oldBackupWithoutSpacesRestoresIntoMain() {
        val json = JSONObject(toBackupJson(data)).apply {
            remove("spaces")
            remove("transfers")
            remove("goals")
            remove("debts")
            remove("repayments")
            remove("clients")
            remove("projects")
            for (key in listOf("transactions", "budgets", "recurring", "pending")) {
                val rows = getJSONArray(key)
                for (i in 0 until rows.length()) rows.getJSONObject(i).remove("spaceId").also { rows.getJSONObject(i).remove("projectId") }
            }
        }
        val old = parseBackup(json.toString())
        assertEquals(listOf(DEFAULT_SPACE), old.spaces)
        assertEquals(1L, old.transactions.single().spaceId)
    }

    @Test
    fun rejectsOverRepaidOrOrphanedDebts() {
        val over = data.copy(repayments = listOf(data.repayments[0].copy(amountMinor = 50001)))
        assertThrows(IllegalArgumentException::class.java) { parseBackup(toBackupJson(over)) }
        val orphan = data.copy(repayments = listOf(data.repayments[0].copy(debtId = 9)))
        assertThrows(IllegalArgumentException::class.java) { parseBackup(toBackupJson(orphan)) }
    }

    @Test
    fun rejectsUnknownSpaceAndBadTransfer() {
        val orphan = data.copy(transactions = listOf(data.transactions[0].copy(spaceId = 9)))
        assertThrows(IllegalArgumentException::class.java) { parseBackup(toBackupJson(orphan)) }
        val loop = data.copy(transfers = listOf(data.transfers[0].copy(toSpace = 1)))
        assertThrows(IllegalArgumentException::class.java) { parseBackup(toBackupJson(loop)) }
    }

    @Test
    fun rejectsUnknownProjectOrClient() {
        val badTx = data.copy(transactions = listOf(data.transactions[0].copy(projectId = 9)))
        assertThrows(IllegalArgumentException::class.java) { parseBackup(toBackupJson(badTx)) }
        val badClient = data.copy(projects = listOf(data.projects[0].copy(clientId = 9)))
        assertThrows(IllegalArgumentException::class.java) { parseBackup(toBackupJson(badClient)) }
    }
}
