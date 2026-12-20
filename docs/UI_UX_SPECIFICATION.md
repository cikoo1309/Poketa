# UI/UX Specification — Poketa

All user-facing copy is Indonesian. Navigation is defined in `app/src/main/java/com/poketa/app/ui/PoketaApp.kt`.

## 1. Navigation Map

Bottom navigation (5 destinations, hidden on secondary routes):

| Route | Label | Icon | Screen |
|---|---|---|---|
| `home` | Beranda | Home | `DashboardScreen` |
| `transactions` | Transaksi | ReceiptLong | `TransactionsScreen` |
| `assistant` | Asisten | AutoAwesome | `AssistantScreen` |
| `plan/0` | Rencana | TrackChanges | `PlanScreen(tab)` |
| `settings` | Pengaturan | Settings | `SettingsScreen` |

Secondary routes: `onboarding`, `insights`, `memory`, `models`, `categories`, `backup`. Insight notifications open `insights` via `MainActivity` extra `insight_id`. Bottom navigation uses a dark floating/rounded bar with lime selection. Snackbars use ink background with white text and lime action color.

## 2. Onboarding (`OnboardingScreen`)

Three pages with animated page indicator and "Lewati" (skip) on early pages:

1. **Intro** — brand mark "P", tagline "Keuangan pribadi yang berpikir di perangkatmu", product explanation.
2. **Privacy** — explains local-only data, no account/cloud, and notification/AI model choices.
3. **Start** — optional opening balance input (`AmountField`, "Saldo awal (opsional)") and optional model installation with download progress/status; user can finish without any model.

Completion sets onboarding completed and navigates to `home`, clearing the onboarding back stack. Opening balance validation errors surface via snackbar.

## 3. Dashboard (`DashboardScreen`)

Shows recorded actual balance, projected balance, monthly income/net expenses, budget summary, upcoming bills, savings goal progress, and active insights. Actions navigate to insights, transactions, assistant, memory, or specific Rencana tabs. Empty states guide the user to add transactions, budgets, goals, or bills.

## 4. Transactions (`TransactionsScreen`)

- List of transactions grouped by date with type indicators (income, expense, refund), amount formatting (`Money.format`), category, date, and description.
- Search field ("Cari kategori atau catatan", max 60 chars) matching category name or description; segmented type filter "Semua / Keluar / Masuk / Refund".
- Add/edit via bottom sheet: type selector, `AmountField`, category dropdown filtered by type, date picker, optional note (max 160 chars), save button.
- Bill-linked transactions are read-only in the sheet (`enabled = !linkedToBill`) to preserve payment linkage; editing/deleting linked payments is handled through bill workflows.
- Delete requires confirmation dialog.
- Repeated taps on "Simpan Transaksi" are guarded in `PoketaViewModel.saveTransaction` (`newTransactionInFlight`) so only one insert is launched per save.

## 5. Rencana (`PlanScreen`)

Segmented tabs:

- **Anggaran** — monthly category budgets with limit input, used/remaining/exceeded, utilization, progress bars, threshold states (`aman`, `hampir habis`, `terlampaui`), delete action.
- **Tabungan** — savings goals with name, target amount, optional target date, color key, progress, contribution history; add contribution sheet with optional "catat sebagai pengeluaran" linking; delete confirmations.
- **Tagihan** — recurring bills (`sekali`, `mingguan`, `bulanan`, `tahunan`), amount, due day, start/end date, active toggle; occurrences show status; "Tandai Lunas" records payment (creating/reusing linked expense) or allows choosing skip; payment history.

Validation errors are shown through the shared snackbar; sheets close on success via `onDone`.

## 6. Asisten (`AssistantScreen`)

- Chat-style but finance-specific interface: greeting/header, suggested prompts, message list with user/assistant bubbles, mode label (model name or local engine), sources, notice banner when fallback occurred, and proposal count for memory candidates.
- Input field with send action; disabled while `asking`; cancel is not exposed in UI (coroutine cancellation exists at orchestrator level).
- Links to Pusat Memori and Model AI.
- If no model is installed/selected/eligible, replies come from `LocalAssistant` with mode "Mesin lokal (tanpa model AI)" / "(model tidak tersedia)".
- Model failures show "Mesin lokal (fallback)" with an explanatory notice; numeric validation failures show "Mesin lokal (verifikasi angka)".

## 7. Wawasan (`InsightsScreen`)

- Active insights sorted by priority then score, each with priority pill, kind label, title, body.
- Expandable evidence panel: evidence bullets, analysis period, calculation result, data completeness, reliability, score, creation time.
- Feedback thumbs (useful / not useful, toggleable), dismiss with confirmation ("Sembunyikan wawasan ini?"); copy states that the same condition will not reappear in the same period.
- Manual refresh action in top bar and empty state ("Periksa sekarang").
- All copy is Indonesian; no charts are rendered here yet (evidence is textual).

## 8. Pusat Memori (`MemoryScreen`)

- Three tabs: **Memori** (grouped by type, expandable evidence fetched on demand, edit, delete, clear-all, memory summary card, top-bar action to rebuild summaries), **Usulan** (pending proposals with approve/edit/reject, or empty state pointing to the Assistant), and **Preferensi** (switches for auto-capture app events, allow inferred proposals, require approval for conversation facts; retention note "memori disimpan sampai kamu menghapusnya"; recent 12 memory activity events; clear-all button).
- `MemoryPreferenceEntity.retentionDays` exists in the data model but is not exposed or enforced in the UI.

## 9. Model AI (`ModelsScreen`)

- Device RAM display, AI mode selector (`Otomatis`, `Mesin lokal saja`, explicit model ids), catalog cards with model name, size, context, minimum RAM, description, compatibility note.
- Explicit warning for models above detected RAM ("Bisa dicoba, tetapi mungkin lambat atau gagal dimuat") — explicit selection is a user override; auto mode never picks an unfit model.
- Download with progress, cancel, delete, installed status, and error/status messages. No pause/resume and no pre-download storage-space check.

## 10. Pengaturan (`SettingsScreen`)

Cards for:

- Opening balance edit sheet (with current actual balance).
- Notifications: master switch, runtime permission request (Android 13+), immediate delivery, daily digest, per-kind switches (tagihan, anggaran, perubahan pengeluaran, progres tabungan, wawasan pribadi), quiet hours enable/start/end, max daily ordinary, cooldown; P0 note that critical data-integrity alerts bypass quiet hours/caps.
- Sound & haptics: sound switch, volume slider, haptics, reduced motion.
- Navigation rows: Model AI lokal, Pusat Memori, Wawasan, Kategori, Cadangan & Pemulihan.
- About: version, local-first description, disclaimer (no investment/credit/loan advice, no server).
- Delete all data: confirmation explains that transactions, budgets, goals, bills, insights, AI memory, and preferences are erased; downloaded AI models are **kept** and removable separately in Model AI; defaults are re-seeded and user returns to onboarding.

## 11. Kategori (`CategoriesScreen`)

Lists expense and income categories in two sections/tabs, marks defaults, allows adding custom categories with a name (max 40 chars; kind follows the active section), and deletes categories with confirmation. The confirmation states that old transactions become "Tanpa Kategori", category budgets are deleted, and bills fall back to the default category when paid.

## 12. Cadangan & Pemulihan (`BackupScreen`)

- Encrypted export card (recommended) with passphrase sheet (min 8 chars, confirmation, max 128) and Android file picker (`CreateDocument`, `.pokb`).
- Plaintext JSON export card with explicit danger confirmation and `.json` file picker.
- Restore card: pick any file; sheet asks optional passphrase (required for `.pokb`, blank for JSON), warns that current data will be replaced; progress state disables dismissal; failures show snackbar error and leave existing data intact.
- Copy explains POKB v1 header (salt 16 bytes, IV 12 bytes, AES-GCM) and validation behavior.

## 13. States, Errors, and Feedback

- Loading: Compose state flows initialized eagerly; `settingsLoaded` gates startup; buttons disable while operations are in flight where implemented.
- Empty states: dashboard/transactions/insights/assistant/memory/models provide actionable empty copy.
- Errors: `OpResult.Failure` messages surface via snackbar; backup/model download errors are shown inline.
- Destructive actions (delete transaction, goal, bill, budget, category, memory, wipe all) use confirmation dialogs.

## 14. Accessibility and Localization

- Indonesian strings are hardcoded in composables (not in `strings.xml` except app name/slogan); no multi-language support yet.
- Icon-only buttons carry content descriptions in key places; a full TalkBack/font-scale/contrast audit remains pending.
- Reduced motion preference exists; haptics/sound are user-controllable.
