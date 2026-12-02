package fm.mrc.expensetracker.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Transaction::class, Budget::class, Recurring::class, PendingPayment::class,
        Space::class, Transfer::class, Goal::class, Debt::class, Repayment::class,
        Client::class, Project::class
    ],
    version = 4
)
abstract class TransactionDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao

    companion object {
        /**
         * Version 1 (the prototype release) stored money as a decimal `amount`.
         * Version 2 stores whole hundredths and adds budgets. Dates are unchanged.
         * Room runs this in a transaction, so a failure leaves the old data as it was.
         */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE `transactions_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`description` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, " +
                        "`isIncome` INTEGER NOT NULL, `category` TEXT NOT NULL, `date` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "INSERT INTO `transactions_new` (id, description, amountMinor, isIncome, category, date) " +
                        "SELECT id, description, CAST(ROUND(amount * 100) AS INTEGER), isIncome, category, date " +
                        "FROM `transactions`"
                )
                db.execSQL("DROP TABLE `transactions`")
                db.execSQL("ALTER TABLE `transactions_new` RENAME TO `transactions`")
                db.execSQL(
                    "CREATE TABLE `budgets` (`category` TEXT NOT NULL, `limitMinor` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`category`))"
                )
            }
        }

        /** Version 3 adds recurring and pending payments. Existing tables are untouched. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE `recurring` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, " +
                        "`isIncome` INTEGER NOT NULL, `category` TEXT NOT NULL, " +
                        "`dayOfMonth` INTEGER NOT NULL, `nextDue` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE `pending_payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`client` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `dueDay` INTEGER NOT NULL)"
                )
            }
        }

        /** Space 1 is the home of everything recorded before Spaces existed. */
        private const val FIRST_SPACE =
            "INSERT INTO `spaces` (`id`, `name`, `color`, `openingMinor`, `goalMinor`) " +
                "VALUES (1, 'Main', 4278939215, 0, 0)"

        /** Version 4 adds Spaces and transfers; every existing record moves into Space 1. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE `spaces` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `color` INTEGER NOT NULL, " +
                        "`openingMinor` INTEGER NOT NULL, `goalMinor` INTEGER NOT NULL)"
                )
                db.execSQL(FIRST_SPACE)
                db.execSQL(
                    "CREATE TABLE `debts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`person` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `lent` INTEGER NOT NULL, " +
                        "`note` TEXT NOT NULL, `date` INTEGER NOT NULL, `dueDay` INTEGER NOT NULL, " +
                        "`spaceId` INTEGER NOT NULL DEFAULT 1)"
                )
                db.execSQL(
                    "CREATE TABLE `repayments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`debtId` INTEGER NOT NULL, `amountMinor` INTEGER NOT NULL, `date` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE `goals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `color` INTEGER NOT NULL, `targetMinor` INTEGER NOT NULL, " +
                        "`savedMinor` INTEGER NOT NULL, `deadlineDay` INTEGER NOT NULL, " +
                        "`priority` INTEGER NOT NULL, `paused` INTEGER NOT NULL, " +
                        "`completed` INTEGER NOT NULL, `spaceId` INTEGER NOT NULL DEFAULT 1)"
                )
                db.execSQL(
                    "CREATE TABLE `clients` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `contact` TEXT NOT NULL, `spaceId` INTEGER NOT NULL DEFAULT 1)"
                )
                db.execSQL(
                    "CREATE TABLE `projects` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `clientId` INTEGER NOT NULL, `agreedMinor` INTEGER NOT NULL, " +
                        "`budgetMinor` INTEGER NOT NULL, `dueDay` INTEGER NOT NULL, `completed` INTEGER NOT NULL, " +
                        "`archived` INTEGER NOT NULL, `spaceId` INTEGER NOT NULL DEFAULT 1)"
                )
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `projectId` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE `transfers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`fromSpace` INTEGER NOT NULL, `toSpace` INTEGER NOT NULL, " +
                        "`amountMinor` INTEGER NOT NULL, `date` INTEGER NOT NULL, `note` TEXT NOT NULL)"
                )
                listOf("transactions", "recurring", "pending_payments").forEach {
                    db.execSQL("ALTER TABLE `$it` ADD COLUMN `spaceId` INTEGER NOT NULL DEFAULT 1")
                }
                // The key now includes the Space, so the table is rebuilt.
                db.execSQL(
                    "CREATE TABLE `budgets_new` (`category` TEXT NOT NULL, `limitMinor` INTEGER NOT NULL, " +
                        "`spaceId` INTEGER NOT NULL DEFAULT 1, PRIMARY KEY(`spaceId`, `category`))"
                )
                db.execSQL(
                    "INSERT INTO `budgets_new` (category, limitMinor, spaceId) " +
                        "SELECT category, limitMinor, 1 FROM `budgets`"
                )
                db.execSQL("DROP TABLE `budgets`")
                db.execSQL("ALTER TABLE `budgets_new` RENAME TO `budgets`")
            }
        }

        // No destructive fallback on purpose: a missing migration must fail, not erase records.
        fun create(context: Context): TransactionDatabase =
            Room.databaseBuilder(context, TransactionDatabase::class.java, "transaction_database")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) = db.execSQL(FIRST_SPACE)
                })
                .build()
    }
}
