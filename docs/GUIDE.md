# Expense Tracker guide

How every part of the app works, version 2.6. For pictures of each screen see the
[README](../README.md). For what is new see the [changelog](../CHANGELOG.md).

All amounts are in Indian rupees and are stored as whole paise, so there are no rounding errors.

## Contents

1. [Finding your way around](#finding-your-way-around)
2. [Recording money](#recording-money)
3. [Home](#home)
4. [Spaces](#spaces)
5. [Insights](#insights)
6. [Reports and Money Wrapped](#reports-and-money-wrapped)
7. [Budgets](#budgets)
8. [Tools](#tools)
9. [AI features](#ai-features)
10. [Widgets and shortcuts](#widgets-and-shortcuts)
11. [Appearance and layout](#appearance-and-layout)
12. [Settings](#settings)
13. [Data, privacy and backups](#data-privacy-and-backups)
14. [Known limits](#known-limits)
15. [For developers](#for-developers)

## Finding your way around

| Tab | What is there |
| --- | --- |
| Home | Balance, this month, history, search, Spaces |
| Chat | Record entries by typing, and ask about your money |
| Insights | Alerts, recommendations, reports, charts and planning |
| Budgets | Monthly limits per category |
| Tools | Goals, loans, projects, purchase planner, recurring, client payments, backup |

The top bar names the tab you are on. The gear opens Settings. On Home, the share icon next to it
exports every transaction as CSV.

A tour starts on first launch. It begins with a page about permissions and privacy, then walks
over the real screens. Replay it from **Settings > General > Revisit tutorial**.

## Recording money

**Add** opens the entry screen. Choose Expense or Income, type the amount, pick a category and
save. The note is optional. The amount box works out sums, with `+ - × ÷` buttons above the note,
so `250+40` records ₹290. The date and time can be changed.

| Type | Categories |
| --- | --- |
| Expense | Food, Transport, Bills, Shopping, Software, Health, Entertainment, Other |
| Income | Salary, Freelance, Investment, Other |

If you pick a project (see [Projects and clients](#projects-and-clients)), the entry is linked to it.

- **Details:** tap a transaction to see it, then **Edit** to change or delete it.
- **Copy as new:** records the same entry again with the current date and time.
- **Swipe:** right copies as a new entry, left asks to delete. A deletion can be undone for a few
  seconds. Swiping can be turned off in **Settings > General**.

## Home

From the top: Space chips, the balance card with total income and spent, an alert card, reminders for
recurring payments that are due, the month selector, what is left this month, over-budget warnings,
then history grouped by day. The round badge on each entry has the colour its category has in the
charts. Search looks through notes and categories across all months, and can
show only income or only expenses. Tap the month name to jump to any month and year.

Reminders appear inside the app only. There are no phone notifications.

## Spaces

Spaces keep money apart, for example Personal and Business. Each has a name, colour and opening
balance. Budgets, recurring payments, goals, loans, clients, projects and client payments belong
to one Space.

- **+ New** creates a Space. To change one, select it and choose **Edit** from the three-dot menu on
  the balance card.
- **Transfer between Spaces**, in the same menu, moves money. It changes both balances and is never counted as income
  or spending.
- **All Spaces** shows one combined view with a row per Space.

Records made before Spaces existed are in the first Space.

## Insights

From the top: By month or All time, the savings overview, **Reports and Money Wrapped**, the charts,
the planning cards, then smart insights and recommendations.

- **Smart insights:** observations worked out on the phone, with no AI and no network. They cover
  budgets over or close to the limit, spending against the same days last month, income falls,
  bills due within a week, loans and client payments, project costs, goals and habits. Each needs
  a minimum amount of data. Cards have **Open budgets** or **Open tools** where
  that applies, and **Ask AI**. **Snooze** and **Dismiss** are in the three-dot menu.
- **Recommended for you:** estimated savings from your own history: trimming a category, small
  purchases, or reviewing a subscription. **Track this** follows progress; it changes nothing else.
  **Not interested** asks why and adjusts later suggestions. **Personalize** sets the saving style
  and which categories to protect.
- **Recommended monthly budgets:** from recent finished months. **Set budget**, **Edit** or
  **Reject** each one. A budget changes only when you tap.
- **Charts, By month or All time:** savings ring, spending and income pie charts, daily spending
  bars, income against spending, balance over time, spending habits and what changed. Tap a chart
  for exact figures.
- **Safe to spend:** this month's income, less spending and recurring expenses still due, as a
  total and per day, with a month-end spending estimate.
- **AI tips:** optional, needs a provider.
- **Freelance cushion:** how many months your balance would cover average spending.
- **Tax set-aside:** a percentage you choose, applied to freelance income. It is your own rule,
  not a tax calculation.

## Reports and Money Wrapped

**Insights > Reports and Money Wrapped.** Monthly or yearly: totals, savings rate, averages, biggest purchase,
purchases under ₹100, weekdays against weekends, change from the period before, top categories, a
spending heatmap (tap a day), budgets, loan movements, projects and milestones.

**Play Wrapped** shows the same figures as full-screen cards; swipe to move through them.

Share a report as an image, PDF, text or CSV. **Hide amounts** replaces money with percentages and
counts in the image, PDF and text. The CSV always has amounts.

Only real income and spending count. Transfers, loans, repayments and money set aside for goals
never appear as income or expenses.

## Budgets

Tap a category to set a monthly limit. The limit applies every month. Each category shows **On
track**, **Over** or **No limit**.

## Tools

### Goals

A target amount with an optional deadline and priority. **Add money** reserves part of your balance,
**Withdraw** releases it. The card shows what is needed per month, week and day. Goals can be
paused, completed, edited or deleted. Reserved money is still part of your balance.

### Settlements

Money you lent or borrowed, with due date, repayments, settle in full and history. These move your
balance and are never income or spending.

**Split a bill:** enter what you paid and the people, split equally, by exact amounts or by
percentage. Your share is recorded as an expense and the others as money owed to you. Shares add up
to the exact total.

### Projects and clients

Clients have a name and contact. A project has an agreed amount, a cost budget and a due date.
Record payments, link expenses from the entry screen, and see profit (before tax), what is
outstanding and whether it is overdue. A project summary can be shared as text. Projects can be
archived; they cannot be deleted from the screen.

### Can I afford this?

Enter a price, days until your next income and optionally savings to protect. It shows what is
free to spend before and after, after goals, money you owe and recurring payments. It records
nothing.

### Recurring payments

Monthly rent, subscriptions or EMIs. When due, tap **Record** or **Skip**.

### Pending client payments

Money clients owe. **Mark received** adds it as Freelance income.

### Backup and export

See [Data, privacy and backups](#data-privacy-and-backups).

## AI features

Everything else works without AI.

### Connecting a provider

**Settings > AI providers.** NVIDIA, Claude (Anthropic), OpenAI, Google Gemini, OpenRouter and
Groq. Paste your key and tap **Save and test**. The app reads the provider's model list, sends a
very small test request and keeps the first model that answers. If none does, nothing is saved.
**Change model** picks another. Providers may charge. Keys are encrypted with the Android Keystore,
left out of all backups, and only ever sent to their own provider.

### Where requests are handled

**Settings > AI and privacy.** No language model runs on the phone. "On this phone" means ordinary
app logic.

| Mode | Behaviour |
| --- | --- |
| Local only | Nothing is sent. Short entries and simple questions still work |
| Smart hybrid (default) | The phone handles what it can; the rest goes to your provider |
| Cloud preferred | Everything goes to your provider; the phone answers only when none is connected |

**Ask before sending a request to the cloud** adds a confirmation. The screen counts how many
requests were handled on the phone and how many were sent.

### Chat

- **Recording:** "Paid 250 for lunch and 1,200 for electricity yesterday", or the short form
  "Lunch 80, bus 30". Entries appear in a review list: untick, edit, change Space, then confirm.
  Nothing is saved before that. Likely duplicates are flagged. A saved batch can be undone.
- **Asking (Copilot):** questions about balance, budgets, goals, projects or a purchase. Figures
  are calculated on the phone; the model chooses which to look up and explains them.
- **Proposals:** setting a budget, creating or adding to a goal, or recording a project payment
  happens only after you tap **Confirm**.
- **History:** the last 30 chats, words only. Delete one or clear all.
- **Private chat:** no memory is used or saved, and the chat is not kept. What you type is still
  sent to your provider when the request needs the cloud.

### Memory

Preferences you want the assistant to remember: financial rules, preferences, lifestyle, Space,
assistant and transaction preferences, up to 200 characters each. Add them yourself, or tap
**Save** on a suggestion. Text that looks like a password, PIN, OTP, key or card number is refused.
Only memories relevant to a question are sent. They stay on the phone and are not in backups.

### Auto-categorise

When you type a note, a note you used before is matched on the phone. Otherwise AI suggests a
category. Your own choice is never replaced.

### What is sent

| Feature | Sent to your provider |
| --- | --- |
| Chat | What you type and entries saved earlier in that chat |
| Money questions | The figures needed: totals, categories, names of goals, projects and Spaces |
| Auto-categorise | The note and amount being entered |
| AI tips | Monthly and category totals, budgets, amounts owed |
| Explain buttons | The suggestion, your saving style, protected and reducible categories |
| Memory | Only saved memories that match the question |

Entry notes (apart from what you type or the note being categorised), client names and the people
behind loans are not sent.

## Widgets and shortcuts

| Widget | Shows |
| --- | --- |
| Overview | Space name and balance, this month's income and spending, safe today, add buttons |
| Compact | Safe to spend today, spent today, the top goal and what it still needs |
| Spending graph | This month's spending against last month, six months of income and spending, top category |
| Quick actions | Expense, income, purchase planner, split bill |

Widgets follow the app's theme. Add them from your launcher or from **Settings > Widgets**. The
graph is removed while amounts are hidden.

**Your widgets**, at the top of that page, lists each widget on your home screen. Tap one to choose:

- **Shows:** any of the four kinds above, whatever it was added as. Resize it if content is cut off.
- **Switch with the app:** shows the Space open in the app. Turn it off to keep one Space or All
  Spaces on that widget.

Add income and Add expense save to the Space the widget shows (All Spaces asks which). Tapping a
widget opens the app on that Space; Planner and Split bill open the planner and the split form.

A light or dark change made by the phone, or a new wallpaper, reaches widgets at their next update.
Options for all widgets:

- **Hide balance** and **Hide income and spending** mask amounts.
- **Ask for screen lock** keeps amounts masked until you tap and unlock; they hide again after
  30 seconds. If Android does not allow exact alarms, hiding can run late. Without a screen lock
  on the phone there is nothing to unlock with.

Also: long-press the app icon for Add expense, Add income, Split a bill and Purchase planner; add
the **Add expense** Quick Settings tile from the quick settings editor. Quick entry opens a small
entry screen without opening the whole app.

## Appearance and layout

**Settings > Appearance.**

- **Ready-made looks:** Emerald, Aurora, Sunset, Lagoon, Berry Blush, Neon Night, Midnight Gold,
  Ocean Glass, Paper and Neo Brutalism.
- **Basic:** System, Light or Dark; wallpaper colours (Android 12 and newer, on by default); eleven
  colour presets; card corners; app background (Plain, Soft, Vibrant); gradient end colour.
- **Advanced:** style summary cards, transaction rows, top bar, navigation bar, add button and
  charts separately: solid, gradient, glass or picture/pattern, accent colour, gradient direction,
  end colour and strength, opacity and border. For the whole app: card roundness, background, pure
  black in dark mode and text size from 85% to 130%.
- **Layout:** bottom bar, floating pill or side rail; start screen; compact, balanced or spacious;
  order, visibility and style of Home sections. Total balance always stays at the top.

## Settings

Five categories: Appearance, AI and privacy, AI providers, Widgets, General. The search box at the
top finds a setting and opens its category.

**About**, at the bottom, shows the version, checks for updates and links to the author on GitHub.
The app also checks once when it starts and offers a newer release if there is one. **Update** opens
the release page in your browser; download the APK there and install it over the app. The check
asks GitHub for the latest release and sends nothing about you or your records.

## Data, privacy and backups

- Records are stored only on your phone. Android cloud backup of the database is turned off.
- Permissions: **Internet**, used for the update check and for AI after you add a key; **exact
  alarms**, used only to mask widget amounts again after an unlock. Files are chosen with Android's own picker.
- **Save backup** (Tools) holds all records, Spaces, goals, loans, projects, budgets and the tax
  percentage. It is **not encrypted**. API keys, memories, chat history, themes, layout, pictures
  and widget settings are not in it.
- **Restore from backup** replaces everything. The whole file is checked first; a damaged file
  changes nothing. Backups made before Spaces load into the first Space.
- **CSV export** has the columns Date, Space, Type, Category, Description, Amount. It cannot be
  restored.

## Known limits

- The month-end spending estimate is a straight-line pace, so it swings widely early in a month or
  after a large bill such as rent.
- No phone notifications.
- Projects can be archived but not deleted from the screen.
- Settings search opens the category without scrolling to the setting. Categories cannot be
  reordered.
- The gradient app background applies to the main screen; quick entry stays plain.
- Widget screen-lock unlocking has not been tested on a physical phone with a PIN.
- Amounts are rupees only. There is no sync between phones.

## For developers

Source is in `ExpenseTracker/app/src/main/java/fm/mrc/expensetracker`.

| Folder | Contents |
| --- | --- |
| `data` | Room database, tables and migrations |
| `domain` | Money, reports, planning, Spaces, settlements, projects, themes, backup |
| `ai` | Providers, chat, local parser, Copilot, memory, insights, recommendations |
| `viewmodel` | Connects data to screens |
| `ui` | Jetpack Compose screens and theme |
| `widget` | Home screen widgets and unlock |

Database version 4 tables: transactions, budgets, recurring, pending_payments, spaces, transfers,
goals, debts, repayments, clients, projects. Transaction, transfer and repayment dates are epoch
seconds; due dates and deadlines are epoch days. When you change a table, raise the version, write a
migration and commit the new schema in `app/schemas`.

Build and release steps are in the [README](../README.md#build).
