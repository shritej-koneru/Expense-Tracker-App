"""Turns a copy of the version 1 database into a backup file that version 2.3 can restore.

    python v1_to_backup.py path/to/transaction_database output.json

Keep the -wal and -shm files, if there are any, next to the database copy: the newest records
can be in them. Work on a copy. The output holds your financial records and is not encrypted.
"""
import json
import sqlite3
import sys

source, target = sys.argv[1:]
db = sqlite3.connect(source)
if db.execute('PRAGMA user_version').fetchone()[0] != 1:
    sys.exit('This is not a version 1 database. Nothing was written.')

rows = db.execute(
    'SELECT id, description, amount, isIncome, category, date FROM transactions ORDER BY id'
).fetchall()
if not rows:
    sys.exit('No records found. Check that the -wal file was copied too. Nothing was written.')

# Money becomes whole paise, rounded the same way as the app's own upgrade.
paise = db.execute('SELECT id, CAST(ROUND(amount * 100) AS INTEGER) FROM transactions').fetchall()
paise = dict(paise)
backup = {
    'app': 'manual-expense-tracker',
    'format': 1,
    'taxPercent': 0,
    'transactions': [
        {'id': i, 'description': note, 'amountMinor': paise[i], 'isIncome': bool(income),
         'category': category, 'date': date}
        for i, note, _, income, category, date in rows
    ],
    'budgets': [], 'recurring': [], 'pending': [],
}
# 'x' refuses to overwrite an existing file.
with open(target, 'x', encoding='utf-8') as out:
    json.dump(backup, out, indent=2, ensure_ascii=False)

income = sum(paise[r[0]] for r in rows if r[3])
spent = sum(paise[r[0]] for r in rows if not r[3])
print('Wrote %d records: income %.2f, spent %.2f' % (len(rows), income / 100, spent / 100))
