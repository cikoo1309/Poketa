# Product Requirements Document — Poketa

## 1. Identity

| Field | Value |
|---|---|
| Product | Poketa — Financial Intelligence Engine |
| Slogan | Your Financial Life, Understood. |
| Android package | `com.poketa.app` (`com.poketa.app.debug` for debug builds) |
| Current version | `0.1.0` (`versionCode 1`) |
| Platform | Android, `minSdk 26`, `targetSdk 36`, `compileSdk 37.2` |
| Default locale | Indonesian (`id-ID`), currency IDR |
| Default timezone | `Asia/Jakarta` (`DateFormats.DEFAULT_ZONE`) |
| Source of requirements | `poketa.md` (master project prompt) |

## 2. Vision and Problem Statement

Poketa is an offline-first personal finance companion that runs entirely on the user's Android device. It combines deterministic financial bookkeeping, rule-based proactive insight detection, a structured cognitive memory layer, and an optional on-device language model (LiteRT-LM) for explanations.

Core problems addressed:

- People do not know where their recorded money goes and cannot see upcoming obligations clearly.
- Cloud finance apps require accounts and upload sensitive financial data.
- Generic chatbots invent numbers and cannot be trusted with financial arithmetic.
- Users on mid-range devices (including 6 GB physical RAM) need AI features without sacrificing stability.

## 3. Target Users and Constraints

- Indonesian-speaking individuals who manually record income, expenses, budgets, savings goals, and bills.
- Users who want privacy: no login, no server, no analytics, no cloud sync.
- Devices with limited RAM/storage where the LLM is optional and must never block core finance features.
- Financial dates are `LocalDate`, timestamps are `Instant`, money is stored as `Long` Rupiah (never `Float`/`Double`).

## 4. Product Principles

1. The app is fully useful without any AI model installed.
2. Finance Core (pure Kotlin) is the single source of truth for all financial numbers.
3. The LLM never calculates authoritative balances, totals, budgets, savings, or forecasts, and never mutates data.
4. All data stays local; network access is used only for user-initiated model downloads from the curated catalog.
5. Insights are deterministic, evidence-backed, reproducible, and deduplicated.
6. Privacy and security are enforced outside the LLM.
7. AI output is validated before display; otherwise a deterministic local answer is used.

## 5. Implemented Scope (v0.1.0 working tree)

### 5.1 Financial foundation

- Single primary account ("Dompet Utama") with editable opening balance.
- Transaction types: `INCOME`, `EXPENSE`, `REFUND`; positive `Long` amounts, category, date, optional description, idempotency key, unique bill-occurrence link.
- Actual balance = opening balance + income + refunds − expenses; projected balance = actual balance − eligible unpaid bills (active bills, from 1 year ago through next 30 days).
- Monthly summary (income, gross expenses, refunds, net expenses, net cash flow, savings rate, transaction count) and category spending shares.
- Category budgets per month with used, remaining, exceeded amount, utilization percent, and `SAFE` (< 80%), `WARNING` (>= 80% and not over), `EXCEEDED` (> limit) states.
- Savings goals with contributions, progress percent, remaining amount, completion detection, optional linked expense transaction; goal progress never changes balance unless the user links a contribution to an expense.
- Recurring bills (`ONCE`, `WEEKLY`, `MONTHLY`, `YEARLY`) with idempotent occurrence generation by `(billId, periodKey)`, statuses `SCHEDULED`, `DUE`, `PAID`, `OVERDUE`, `SKIPPED`, `CANCELLED`, and payment that creates or reuses a unique expense transaction.
- 13 seeded default categories (expense and income), custom category add/delete.
- Amount validation: > 0, <= `999_999_999_999`, capped arithmetic against `Long` overflow, dates from year 2000 up to 10 years in the future.

### 5.2 Interface

- Indonesian-language Compose UI with bottom navigation: Beranda, Transaksi, Asisten, Rencana, Pengaturan.
- Onboarding (intro, privacy explanation, optional opening balance, optional model download), dashboard, transaction list with search/filter/add/edit/delete, plan tabs (Anggaran, Tabungan, Tagihan), assistant chat, insights, memory center, models, categories, backup/restore, settings.
- Light lime/mint design system, rounded cards, pill badges, progress bars, sheets, confirm dialogs, SoundPool UI sounds, haptics, and reduced-motion option.

### 5.3 On-device AI

- LiteRT-LM (`com.google.ai.edge.litertlm:litertlm-android:0.21.0`) with CPU backend, 2048-token working context, 512 max output tokens, single inference queue.
- Curated catalog: Qwen3 0.6B W4A32 (min 6 GB), Qwen3 0.6B INT8 (min 8 GB), Gemma 4 E2B IT (min 8 GB). Downloads require explicit user action, verify SHA-256, and never modify financial data.
- Auto selection picks the smallest installed model whose `minRamGb` fits rounded device RAM; if none fit, the AI is unavailable and the deterministic engine answers.
- `FinanceSnapshot` built from Room; `PromptBuilder` injects deterministic data and memory lines; `AnswerValidator` checks every `Rp` amount against allowed snapshot values (including pairwise sums/differences); invalid output falls back to `LocalAssistant`.
- Deterministic `LocalAssistant` answers balance, spending, budgets, income, goals, bills, insights, summary, scope refusals, mutation guidance, and fallback suggestions without a model.

### 5.4 Cognitive memory

- Structured `MemoryItemEntity` with type, state, source, evidence, timestamps, approval status, pin flag.
- Automatic app-event memories for opening balance, budget set/removed, goal created/completed/removed, bill created/cancelled/paid, deduplicated by `sourceRef` and marked `STALE` on removal.
- Conversation proposals extracted by `MemoryExtractor` (explicit remember, identity, habits, dislikes, goals); pending proposals require approval by default, rejected content is not re-proposed, approved/edited memories are `CONFIRMED` with evidence and events.
- Memory Center for viewing, editing, deleting, clearing, and configuring preferences; deletion removes evidence/relations and rebuilds summaries.

### 5.5 Proactive intelligence

- Deterministic detectors: bill due within 0–3 days, bill overdue, budget warning, budget exceeded, savings milestones (25/50/75%) and completion, spending anomaly (>= 1.5x average, >= Rp 100,000 delta, >= 3 months with data, provisional flag when < 6 months), paid-without-transaction integrity issue.
- Priority mapping and weighted score: Financial Impact 30%, Urgency 25%, Evidence Quality 25%, Personal Relevance 15%, Novelty 5%.
- Every insight stores evidence JSON, analysis period, calculation result, data completeness, reliability, entity reference, score, dedupe key, timestamps, feedback, dismissed state, notified state.
- `InsightService` refreshes on mutations, on app start, on manual refresh, and via `InsightRefreshWorker` (WorkManager periodic every 6 hours, initial delay 15 minutes). Stateful insights that no longer apply are auto-dismissed.
- Notification policy: master switch, runtime permission, per-kind preferences, immediate delivery, quiet hours (default 21:00–08:00), daily cap (default 2 ordinary), per-kind cooldown (default 360 minutes), daily digest (max 1/day, separate allowance), P0 bypass of soft limits, private lock-screen visibility with generic public version.

### 5.6 Security and data lifecycle

- Room + SQLCipher database `poketa.db`; random 32-byte DB passphrase wrapped with Android Keystore AES-256-GCM.
- Android auto backup and device transfer disabled (`allowBackup=false`, extraction rules exclude all domains), cleartext traffic disabled.
- Encrypted backup format `POKB` v1 (PBKDF2-HMAC-SHA256, 120,000 iterations, 16-byte salt, 12-byte IV, AES-256-GCM) and explicit plaintext JSON export with warning; restore validates schema/IDs/amounts/foreign keys before replacing data in one transaction.
- "Hapus semua data" wipes financial tables, memory, insights, and preferences, re-seeds defaults, and keeps downloaded model files separate (removable in Model AI).
- Backup payload validation is a pure `BackupValidator` (unit-tested); model downloads check free space (model size + 64 MB); the LLM engine unloads when the UI is hidden; settings refresh notification permission state on resume; memory proposals dedupe by canonical key; prompt budgeting falls back to compact snapshot lists; model catalog URLs/sizes/SHA-256/licenses were verified against Hugging Face metadata/HEAD (actual download hash and inference still device-unverified).

## 6. Milestones and Current Status

| Milestone | Scope | Status |
|---|---|---|
| Foundation v0.1 | Finance core, Room/SQLCipher, Compose UI, design system, sounds, backup | Implemented; 136 JVM tests, lint 0 errors/5 version-only warnings, debug + release assembly pass; no instrumented/device tests |
| Intelligence v0.2 | LiteRT-LM, model manager, snapshot context, orchestrator, validation, local assistant | Implemented in code incl. prompt budgeting + compact snapshot fallback, RAM gating, free-space precheck, background unload; catalog metadata verified, runtime/inference unverified on device |
| Cognitive Memory v0.3 | Structured memory, evidence, proposals, approval, Memory Center | Implemented in code incl. canonical-key proposal dedupe (JVM-tested); Room integration and runtime untested |
| Proactive v0.4 | Detectors, priority, notifications, scheduling, feedback | Implemented in code; policy/detector/reconciler unit tests added; notification runtime untested |
| Hardening v1.0 | Security/perf validation, device matrix, accessibility, release readiness | Not complete (see `TASKS.md`, `IMPLEMENTATION_PROGRESS.md`) |

## 7. Non-Goals (unchanged)

No bank integration or sync, no automatic transfers/payments, no cloud sync, no accounts/server, no multi-user, no investment recommendations, no crypto portfolio, no unrestricted AI data access, no conversational transaction execution, no heavy 3D decoration.

## 8. Acceptance Criteria for the Current Increment

- Deterministic financial calculations and existing behavior remain intact.
- Completed savings goals produce a `SAVINGS_COMPLETED` insight.
- Auto AI selection never loads a model that exceeds device RAM; unavailable AI degrades to local answers.
- Worker cancellation is not converted into a retry.
- Local assistant routes explicit mutation requests to guidance, not financial reports.
- Transaction save is guarded against repeated taps creating duplicates.
- JVM unit tests pass and `:app:assembleDebug` succeeds.
- Documentation reflects only verified implementation and explicitly lists unverified areas.

## 9. Open Product Questions / Limitations

- UI reference image from `poketa.md` is not present in the repository; visual fidelity to it is unverified.
- Model catalog URLs/sizes/SHA-256/licenses match Hugging Face metadata/HEAD, but actual multi-GB downloads, computed hashes, and LiteRT-LM behavior on physical 6 GB devices are unverified.
- Notification channels/digest rely on WorkManager timing (not exact alarms); digest time-of-day is not user-configurable.
- No dark theme, no app lock/biometric gate, no CSV export, no conversational streaming.
- Play Store release signing/minification is not validated.
