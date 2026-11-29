package fm.mrc.expensetracker.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Transaction::class, Budget::class, Recurring::class, PendingPayment::class],
    version = 3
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

        // No destructive fallback on purpose: a missing migration must fail, not erase records.
        fun create(context: Context): TransactionDatabase =
            Room.databaseBuilder(context, TransactionDatabase::class.java, "transaction_database")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
