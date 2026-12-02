# Changelog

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

## 2.4

- Visual analytics, a transaction details view and a redesigned Home.

## 2.3

- Emerald redesign, first-time tour and swipe actions.

## 2.2

- Rebuilt as a rupee expense tracker with optional AI.

## Prototype (November 2024)

- The first version, by students from VRSEC, CSE - 3 (Design Thinking Group 1).
