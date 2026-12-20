# Technical Architecture — Poketa

## 1. Overview

Poketa is a single-module Android application (`:app`) written in Kotlin with Jetpack Compose. It follows pragmatic layered architecture with manual dependency injection and no separate Gradle modules.

```text
UI (Compose screens + PoketaViewModel)
        │ StateFlow / method calls
        ▼
AppContainer (manual DI, application-scoped singletons)
        │
        ├── FinanceRepository ──► FinanceCore / SpendingAnalyzer / PriorityEngine (pure Kotlin)
        │        │                       ▲
        │        ▼                       │
        │   Room DAOs ──► PoketaDatabase (SQLCipher, poketa.db)
        │        │
        │        ├── MemoryEngine ──► memory tables + summaries
        │        ├── InsightService ──► InsightDetector ──► insights table
        │        └── BackupManager ──► BackupPayload JSON + BackupCrypto (POKB)
        │
        ├── ProactiveNotifier (NotificationCompat, channels, policy)
        ├── InsightRefreshWorker / ProactiveScheduler (WorkManager, 6 h periodic)
        ├── ModelManager (catalog, download, SHA-256, RAM selection)
        ├── LiteRtEngine (LiteRT-LM CPU inference, single mutex)
        └── AssistantOrchestrator ──► FinanceSnapshotBuilder + PromptBuilder + AnswerValidator + LocalAssistant
```

## 2. Package Layout

```text
com.poketa.app
├── MainActivity.kt            Compose host, onboarding gate, insight notification intent
├── PoketaApplication.kt       Creates AppContainer, initializeAsync()
├── ai/
│   ├── AssistantOrchestrator.kt  ChatTurn, MemoryExtractor, AnswerValidator, PromptBuilder, orchestrator
│   ├── FinanceSnapshot.kt        Snapshot DTOs + FinanceSnapshotBuilder
│   ├── LiteRtEngine.kt           LiteRT-LM Engine wrapper (Mutex, CPU backend, closeWhenIdle)
│   ├── LocalAssistant.kt         Deterministic rule-based answers
│   ├── ModelCatalog.kt           Curated model specs
│   ├── ModelDownloadPolicy.kt    Free-space requirement helper
│   ├── ModelManager.kt           Install state, download, checksum, activeSpec
│   └── PromptBudget.kt           Token budget estimation and memory/history fitting
├── cognitive/memory/
│   ├── MemoryEngine.kt           Memory capture, proposals, approval, summaries
│   └── MemoryTextNormalizer.kt   Canonical proposal key normalization
├── core/
│   ├── finance/FinanceCore.kt    MoneyRules, balances, summaries, budgets, savings, bills, occurrences
│   ├── finance/PriorityEngine.kt Weighted priority score + mapping
│   ├── finance/SpendingAnalyzer.kt Anomaly detection
│   ├── model/Models.kt           Room entities + enums
│   ├── security/BackupCrypto.kt  POKB AES-GCM encryption
│   ├── security/CryptoManager.kt Keystore-wrapped DB passphrase
│   └── util/                     Money, DateFormats, OpResult
├── data/
│   ├── FinanceRepository.kt      Validated mutations + queries + memory/insight hooks
│   ├── backup/BackupManager.kt   Export/validate/restore
│   ├── backup/BackupValidator.kt Pure payload validation rules
│   ├── backup/BackupPayload.kt   Versioned DTO + Gson adapters
│   ├── local/                    Room DB, DAOs, converters
│   └── prefs/UserPreferences.kt  DataStore settings
├── di/AppContainer.kt
├── proactive/
│   ├── detection/InsightDetector.kt, InsightReconciler.kt, InsightService.kt
│   ├── InsightRefreshWorker.kt   CoroutineWorker + ProactiveScheduler
│   ├── NotificationPolicy.kt     Pure policy decisions
│   └── ProactiveNotifier.kt      Channels, posting, digest, dedupe state
└── ui/
    ├── PoketaApp.kt              NavHost + bottom bar + snackbar
    ├── PoketaViewModel.kt        AndroidViewModel exposing StateFlows and actions
    ├── components/Common.kt      Reusable Compose components + feedback helper
    ├── screens/                  11 screens
    ├── sound/SoundPlayer.kt      SoundPool
    └── theme/Theme.kt            Palette, typography, shapes, UiEffects
```

## 3. Dependency Injection and Lifecycle

- `PoketaApplication.onCreate()` constructs `AppContainer(application)` and calls `initializeAsync()`.
- `AppContainer` lazily creates `CryptoManager`, `PoketaDatabase`, `UserPreferences`, `MemoryEngine`, `InsightService`, `FinanceRepository`, `ProactiveNotifier`, `BackupManager`, `ModelManager`, `LiteRtEngine`, `AssistantOrchestrator`.
- `initializeAsync()` runs on `Dispatchers.IO`: seeds defaults, refreshes insights, dispatches pending notifications, schedules `InsightRefreshWorker`.
- `PoketaViewModel` is an `AndroidViewModel` using `viewModelScope`; it exposes Room-backed `StateFlow`s via `stateIn(..., SharingStarted.Eagerly, ...)`.
- `MainActivity` collects settings to choose onboarding vs home, and forwards notification `insight_id` extras to navigate to the insights screen.
- `PoketaApplication.onTrimMemory` forwards `TRIM_MEMORY_UI_HIDDEN` to `AppContainer.onTrimMemory`, which closes the LiteRT-LM engine on an IO scope once idle (`LiteRtEngine.closeWhenIdle()` acquires the inference mutex) to release model memory while backgrounded.

## 4. Data Flow and Threading

- Room DAOs return `Flow` for observation and `suspend` functions for writes; UI never queries the database directly.
- `FinanceRepository` performs validation (amounts, dates, category kind, duplicate keys, bill links) and returns `OpResult<T>` (`Success`/`Failure`).
- Mutations call `MemoryEngine` hooks and `InsightService.refresh()`; `PoketaViewModel.afterMutation()` refreshes insights and dispatches notifications on `Dispatchers.IO` after each successful operation.
- LLM inference runs in `LiteRtEngine.generate` under a `Mutex` on `Dispatchers.IO`; only one conversation runs at a time.
- Model downloads run in `AssistantOrchestrator`'s IO `SupervisorJob` scope via `ModelManager.startDownload`; cancellation deletes `.part` files and rethrows `CancellationException`.

## 5. Financial Core Boundary

`FinanceCore` is pure Kotlin (no Android imports) and the authoritative calculator:

- `actualBalance(opening, transactions)`: opening + income + refund − expense with saturating arithmetic.
- `monthlySummary`, `categorySpending`, `netSpendingForCategory`: month-scoped, refunds net against expenses.
- `budgetProgress`: used = net expenses for category in period; states SAFE (< 80%), WARNING (>= 80% and used <= limit), EXCEEDED (used > limit).
- `savingsProgress`: sums contributions for goal, clamps percent at 100, `isCompleted = saved >= target`.
- `effectiveBillStatus`: SCHEDULED/DUE/OVERDUE derived from due date; PAID/SKIPPED/CANCELLED stable.
- `occurrencePlan`: idempotent period keys (`O:yyyy-MM-dd`, `W:yyyy-MM-dd`, `M:yyyy-MM`, `Y:yyyy`) with `clampDueDate` for short months/leap years.
- `eligibleUnpaidWithin` and `projectedBalance`: unpaid SCHEDULED/DUE occurrences in window.
- `MoneyRules`: `MAX_AMOUNT = 999_999_999_999`, date range year >= 2000 and <= today + 10 years, overflow-capped add/subtract.

## 6. Security Components

- `CryptoManager`: Android Keystore AES-256-GCM key (`poketa_master_key_v1`) encrypts a random 32-byte SQLCipher passphrase stored as Base64 in private `SharedPreferences` (`poketa_secure_store`). Output format: version byte + 12-byte IV + ciphertext/tag.
- `PoketaDatabase.create`: loads `sqlcipher` native lib, uses `SupportOpenHelperFactory(passphrase, null, false)`.
- `BackupCrypto`: POKB v1 header (`POKB` + version + 16-byte salt + 12-byte IV) + AES-256-GCM ciphertext; key derived with PBKDF2WithHmacSHA256, 120,000 iterations, 256-bit key.
- `BackupManager`: exports all tables via `BackupPayload` (Gson, `Instant` epoch millis, `LocalDate` epoch day); delegates payload validation to pure `BackupValidator` (format/version/amount ranges/references/uniqueness) before deleting and inserting inside `withTransaction`; exceptions roll back and return failure.
- Manifest: `INTERNET`, `POST_NOTIFICATIONS`, `ACCESS_NETWORK_STATE`; `allowBackup=false`, `fullBackupContent=false`, data extraction rules exclude all domains, `usesCleartextTraffic=false`.

## 7. Proactive Pipeline

1. `FinanceRepository` mutation or `InsightRefreshWorker`/app start/manual refresh calls `InsightService.refresh()`.
2. `InsightDetector.detect()` builds drafts from current categories, transactions, budgets, goals, contributions, bills, occurrences.
3. `InsightService` delegates to pure `InsightReconciler`: auto-dismisses stateful insights whose dedupe keys disappeared (`staleIds`), inserts new insights with `insertIgnore`, updates existing non-dismissed ones (`merged` returns null for dismissed rows), and preserves dismissed rows.
4. `ProactiveNotifier.dispatchPendingInsights()` reads unnotified insights, applies `NotificationPolicy.decideInsight`, posts notifications (private visibility + generic public version), marks notified, then evaluates `decideDigest` and posts at most one digest per day.
5. WorkManager schedules `InsightRefreshWorker` every 6 hours with 15-minute initial delay (no exact alarms).

## 8. Build and Toolchain

| Item | Version / Value |
|---|---|
| Gradle wrapper | 9.7.1 |
| Android Gradle Plugin | 9.5.3 |
| Kotlin Compose plugin | 2.4.10 |
| KSP | 2.3.15 |
| compileSdk | 37.2 (release(37) minorApiLevel 2) |
| minSdk / targetSdk | 26 / 36 |
| Java | 17 |
| Compose BOM | 2026.12.00 |
| Room | 2.8.5 |
| SQLCipher Android | 4.22.0 |
| DataStore Preferences | 1.3.0 |
| WorkManager | 2.12.0 |
| LiteRT-LM | 0.21.0 |
| Gson | 2.14.0 |
| Coroutines Android | 1.11.0 |
| JUnit | 4.13.2 (only test dependency) |
| Release config | R8 minify + resource shrink; keep rules for LiteRT-LM, Gson, Room, SQLCipher |

Build configuration: `gradle.properties` enables parallel builds, build cache, configuration cache, and `org.gradle.tooling.parallel=true` (pre-existing uncommitted change). `local.properties` points at the local Android SDK and is untracked.

## 9. Environment Constraints

- On Windows with the repository inside OneDrive, Gradle tasks that clean/rewrite `app/build` resources and KSP caches can fail with locked directories (likely OneDrive sync and/or IDE language servers). Verified workaround: copy the repo to a local temp directory excluding build/Gradle/IDE folders and run Gradle there.
- KSP exports the Room schema to `app/schemas/com.poketa.app.data.local.PoketaDatabase/1.json`.

## 10. Known Architectural Gaps

- No Hilt/Koin; manual DI is intentional and sufficient for this size.
- No migration objects yet (database version 1 only).
- No download pause/resume; free-space precheck exists (`ModelDownloadPolicy`, 64 MB margin).
- No structured logging/telemetry; errors surface as UI messages.
- No CI pipeline; tests run locally.
