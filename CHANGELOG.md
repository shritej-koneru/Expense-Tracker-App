# Changelog

## 2.6

Compared with 2.5. Version code 8.

### Added
- Neo Brutalism ready-made look: black outlines, hard shadows and a dotted yellow page.
- Widget editor in **Settings > Widgets**: for each widget on the home screen, choose what it shows
  (Overview, Compact, Spending graph or Quick actions) and its Space, or let it switch with the app.
- About section in Settings with the version, an update check and a link to the author on GitHub.
- A message when the app starts if a newer release is on GitHub.

### Changed
- Widgets now use the app's theme.
- Tapping a widget opens the app on the Space it shows. Planner and Split bill open the planner and
  the split form.
- The one Space choice for all widgets is replaced by a choice per widget.

### Fixed
- Add income and Add expense on a widget saved to the first Space instead of the Space shown.
- Menus were see-through on gradient looks.

### Not changed
- Your records, the database, backups and CSV export.

## 2.5

Compared with 2.4. Version code 7.

### Added

**Money**
- Spaces, with opening balances, transfers between them and an All Spaces view.
- Savings goals with reserved money.
- Loans (lent and borrowed) with repayments, and bill splitting.
- Freelance projects and clients, with profit, outstanding amounts and a shareable summary.
- "Can I afford this?" purchase planner.

**Insights and reports**
- Smart insights with snooze and dismiss.
- Savings recommendations, recommended budgets and progress tracking.
- Monthly and yearly reports with a spending heatmap, and Money Wrapped.
- Sharing as image, PDF, text or CSV, with an option to hide amounts.

**AI (optional)**
- Review before saving: edit, untick or move entries, with duplicate warnings and batch undo.
- Questions about your money, and proposed changes that need Confirm.
- Assistant memory with a filter for secrets.
- Local only, Smart hybrid and Cloud preferred modes, ask-before-cloud and usage counts.
- Short entries and simple questions handled on the phone.
- Chat history and private chat.

**Outside the app**
- Four home screen widgets (Overview, Compact, Spending graph, Quick actions) in a dark One UI style,
  with masking and screen-lock unlock.
- App icon shortcuts, a Quick Settings tile and a quick entry screen.

**Appearance and settings**
- Nine ready-made looks, gradient app backgrounds, pure black, text size, and more per-part
  gradient controls. Five new colour presets (eleven in all).
- Settings grouped into five categories, with search.

### Changed

- Newer Material design: filled cards without outlines, larger corners, lighter type, large titles.
- Wallpaper colours are now on by default (Android 12 and newer).
- Chat no longer saves entries immediately; they are reviewed first.
- Chats are now kept (last 30) instead of being cleared when the app closes.
- CSV export has a new **Space** column after Date.
- Database upgraded from version 3 to 4. Existing records move into the first Space.
- Backups now include Spaces and the new records. Older backups still load.
- The app now also asks for the exact alarm permission, used only by widget masking.

### Fixed

- Widgets could keep showing old figures, or stay unmasked after the 30 seconds.
- Dark mode could be detected wrongly with a gradient background.
- White flash when opening in dark mode.
- Insight card buttons wrapped one letter per line with the side rail layout.
- Some colour presets had text that was hard to read.

### Not changed

- Adding, editing, copying, deleting and undoing a transaction.
- The calculator amount box, search and filters, and the month picker.
- The expense and income categories.
- Charts in Insights, budgets per category, recurring payments and pending client payments.
- Freelance cushion and tax set-aside.
- Swipe actions and the first-time tour.
- Amounts are rupees only, stored as paise.
- Records stay on the phone; Android cloud backup of the database stays off.
- Backups are still not encrypted.
- No phone notifications and no sync between phones.
- Android 8.0 or newer, and the same build, signing and upgrade steps.

### Design update

The 2.5 APK was later replaced with these design changes. The version number is still 2.5.

- Home balance card is left-aligned with a larger figure; the Space colour is a dot, not a border.
- Transfer and Edit Space moved into a three-dot menu on the balance card.
- The "On track" and "Over" pill is gone from the month card, and its figures are no longer boxed.
- Total income and spent keep a tile only on gradient, glass or picture cards, so they stay readable.
- Amounts use equal-width digits, so figures line up.
- Transaction badges use the category's chart colour.
- The top bar names the current tab. CSV export from the top bar is on Home only.
- On insight cards, Snooze and Dismiss are in a menu.
- Insights shows figures and charts first and suggestions last. Reports and Money Wrapped is a button
  under the overview.
- Shorter introduction in Chat.

## 2.4

- Visual analytics, a transaction details view and a redesigned Home.

## 2.3

- Emerald redesign, first-time tour and swipe actions.

## 2.2

- Rebuilt as a rupee expense tracker with optional AI.

## Prototype (November 2024)

- The first version, by students from VRSEC, CSE - 3 (Design Thinking Group 1).
