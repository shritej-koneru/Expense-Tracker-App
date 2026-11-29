# Manual Expense Tracker

An offline Android app for tracking income and spending, and seeing where your money goes.
Records are stored on your phone. The only permission is internet access, which is used for
the optional AI features and only after you add your own API key.

## Features

- **Quick entry:** tap **Add**, type the amount, tap a category and save. The note is optional.
  The amount box also works out sums such as `120+45`.
- **Copy as new:** open a past transaction to record it again with the current date.
- **View, edit and delete:** tap a transaction to see its details, then tap **Edit** to change or
  delete it. A deletion can be undone for a few seconds.
- **Search and filter:** search notes and categories across all months, or show only income or expenses.
- **Home:** your total balance, total income and total spent at the top, then the chosen month
  (income, spending and what is left), then your history.
- **Insights:** view **By month** or **All time**. A savings ring, pie charts for spending and income
  by category, daily spending bars, income against spending by month and your balance over time.
  Tap charts to read exact figures.
- **Month calendar:** tap the month name to pick any month and year.
- **More insights:** safe amount to spend per day, a month-end spending estimate, category
  changes, a freelance cushion (how long your balance would last) and a tax set-aside based on
  a percentage you choose. The set-aside is your own rule, not a tax calculation.
- **Budgets:** set a monthly limit per category and get a warning when you go over.
- **Recurring payments:** monthly rent, subscriptions or EMIs. The Home screen says when one is
  due; there are no phone notifications. Tap **Record** or **Skip**.
- **Pending client payments:** track what clients owe. **Mark received** adds it as Freelance income.
- **Backup and restore:** save everything to a file and load it back.
- **CSV export:** save every transaction to a file you can open in a spreadsheet.
- Light and dark themes with an emerald colour scheme.
- **First-time tour:** a short walkthrough over the real screens. Replay it from **Settings**.
- **Swipe actions:** swipe a transaction right to copy it or left to delete it. Deleting asks
  for confirmation and can be undone. You can turn swiping off in **Settings**.

All amounts are in Indian rupees (₹).

## AI features (optional)

Open **Settings** (the gear at the top), choose a provider, paste your API key and tap
**Save and test**. NVIDIA, Claude (Anthropic), OpenAI, Google Gemini, OpenRouter and Groq are
supported. The app reads the provider's model list and sends a very small test request to likely
models, then to basic ones, and keeps the first that answers. If none does, it shows an error and
saves nothing. You can pick another model with **Change model**. Providers may charge for requests.

- **Chat:** describe what happened. Complete entries are saved at once and can be undone. The
  assistant asks for anything missing, such as the amount. Check what it saved.
- **Auto-categorise:** type a note when adding an entry. A note you have used before is matched
  on the phone. Otherwise AI suggests a category. Your own choice is never replaced.
- **AI tips:** in Insights. They can be wrong and are not financial advice.

What is sent to the provider you choose:

| Feature | Sent |
| --- | --- |
| Chat | What you type, and entries saved earlier in the same chat |
| Auto-categorise | The note and amount being entered |
| AI tips | Monthly and category totals, budgets, recurring and pending totals, balance averages. No notes or client names |

API keys are encrypted using the Android Keystore. They are left out of the app's backup files
and Android backups, so add them again on a new phone. The chat is cleared when the app closes.

### Testing the AI code against NVIDIA

The live tests are skipped unless the `NVIDIA_API_KEY` environment variable is set. Never write a
key into a file in this project.

```bash
NVIDIA_API_KEY=your-key ./gradlew testDebugUnitTest --rerun --no-daemon
```

Running them repeatedly can reach NVIDIA's rate limit.

## Backups

Cloud backup of the database is turned off, so your records do not go to Google Drive. Use
**Tools > Save backup** regularly and keep the file somewhere other than your phone. It holds all
transactions, budgets, recurring and pending payments and the tax percentage. It is **not
encrypted**.

**Restore from backup** replaces everything in the app. The whole file is checked first, and a
damaged file changes nothing. CSV export is for spreadsheets and cannot be restored.

## Requirements

Android 8.0 (API 26) or newer.

## Build

You need the Android SDK (API 34) and JDK 17. Android Studio includes a suitable JDK. Newer
JDKs such as 25 do not work with this Gradle version.

```bash
cd ExpenseTracker
./gradlew testDebugUnitTest assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Releasing

```powershell
cd ExpenseTracker
.\gradlew.bat assembleRelease
.\sign-release.ps1
```

The script writes the signed APK to `ExpenseTracker/dist`. On its first run it creates a key in
your user folder under `keys`, and asks you for a password. **Back up that file and the password.**
Every later update must be signed with the same key. Never commit either one.

## Upgrading from version 1

The new version converts existing records automatically the first time it opens. Android only installs
an update over an app that was signed with the same key.

**If installation fails, do not uninstall the old app.** Uninstalling deletes its records.
Version 1 has no export. If the installed copy is a debug build, this command lists its database
with the phone connected by USB and USB debugging on:

```bash
adb shell run-as fm.mrc.expensetracker ls databases
```

If it lists `transaction_database`, the files can be copied off the phone before you change
anything. If it reports that the package is not debuggable, you need the original signing key.

Dates chosen with the date picker in version 1 were saved at midnight UTC (05:30 in India). The
upgrade keeps them as they are. You can correct one by editing it.

## Code layout

All paths are under `ExpenseTracker/app/src/main/java/fm/mrc/expensetracker`.

| Folder | Contents |
| --- | --- |
| `data` | Room database, tables and migrations |
| `domain` | Amounts, reports, planning, backup and CSV, covered by unit tests |
| `viewmodel` | Connects the database to the screens |
| `ui` | Jetpack Compose screens |
| `ai` | AI providers, model selection, chat checks and key storage |

When you change a table, raise the database version, write a migration and commit the new file
in `app/schemas`.

## Acknowledgments

Version 1 was developed by students from **VRSEC, CSE - 3 (Design Thinking Group 1)**.
