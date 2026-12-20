# Performance Guidelines — Poketa

## 1. Targets (Design Intent)

| Area | Target | Status |
|---|---|---|
| Cold start to usable home | < 2 s on mid-range device | Not measured |
| UI frame rate | 60 FPS for scrolling/lists | Not measured; no baseline profile or Macrobenchmark |
| Room query/update | < 50 ms for typical data sets | Not measured |
| Insight refresh | < 100 ms deterministic pass | Not measured |
| Backup export/import | < 2 s for typical data | Not measured |
| Local assistant (rule-based) | < 100 ms | Not measured |
| LLM first token / full answer | Device-dependent; acceptable on 6 GB+ with Qwen3 0.6B | Not measured; no streaming |
| Model download | Network-bound; progress updates ~4 Hz | Implemented, unmeasured |

These are engineering targets, not verified guarantees. Device measurements require a physical device/emulator and macrobenchmark tooling, neither available in the current environment.

## 2. Current Performance-Relevant Design

### 2.1 Data Layer
- Room with Flow observation; `PoketaViewModel` exposes state via `stateIn(viewModelScope, SharingStarted.Eagerly, initial)` for screens.
- Indexed columns: transactions (`categoryId`, `accountId`, `date`, `type`, unique `idempotencyKey`, unique `billOccurrenceId`), budgets unique `(categoryId, periodYear, periodMonth)`, contributions (`goalId`, `linkedTransactionId`, unique `idempotencyKey`), occurrences unique `(billId, periodKey)`, indexes on `dueDate`/`status`/`transactionId`, insights unique `dedupKey` + `priority`/`createdAt`, memory `type`/`state`/`updatedAt`/`sourceRef`.
- `FinanceSnapshotBuilder` loads all transactions and occurrences to compute balances/summaries in memory. Acceptable for personal-scale data (thousands of rows); would need aggregate queries or pagination for very large histories.
- Writes use `withTransaction` for multi-step operations (goal completion, bill payment, memory updates, backup restore) to reduce round trips and ensure atomicity.

### 2.2 Compose UI
- Material 3 with lightweight custom components; no heavy image assets (vector/icon-based), no third-party UI libraries beyond icons.
- Screens collect ViewModel `StateFlow`s; long lists use `LazyColumn` with keys (e.g., memory items grouped by type, transactions grouped by date).
- Memory evidence is loaded lazily on expansion (`LaunchedEffect` only when expanded and not cached).
- Pending LLM answer shows a lightweight pending indicator; no streaming yet.
- Theme colors/typography defined once in `ui/theme`; no dynamic color dependency.

### 2.3 Background Work
- `InsightRefreshWorker` is a `CoroutineWorker` scheduled every 6 hours with 15-minute initial delay and no battery-not-low constraint; runs deterministic detection + notification dispatch on IO.
- Notification dispatch is guarded by policy checks and only processes unnotified insights; digest at most once per day per kind.
- No exact alarms, foreground services, or polling loops.

### 2.4 AI and Downloads
- `LiteRtEngine` keeps the loaded engine across questions for the same model (reloads only on path/context change), serializes inference with a `Mutex`, and runs on `Dispatchers.IO`.
- When the app UI becomes hidden (`TRIM_MEMORY_UI_HIDDEN`), `AppContainer.onTrimMemory` launches `LiteRtEngine.closeWhenIdle()`, which waits for the inference mutex and releases model memory; the next question reloads the engine.
- Prompt assembly is budgeted: memory context capped at 10 items, history at last 6 turns, `PromptBudget.fit` trims memory/history to fit an estimated 1536-token input budget (2048 context − 512 output) based on chars/4. If the normal base prompt + question + 8 exceeds the budget, the orchestrator switches to compact snapshot text (categories/budgets/goals/bills max 6, insights max 3, omission notes); normal insights are capped at 6 with an omission note; system prompt asks for ~120 words.
- Model download streams in 256 KB buffers, updates UI state at most every 250 ms, and computes SHA-256 during streaming.
- Before download, `ModelDownloadPolicy` requires model size + 64 MB free space (unknown space does not block).
- `cancelDownload()` cancels the job and deletes the `.part` file.
- `closeQuietly()` is called on model deletion, after backup restore, and on backgrounding via `onTrimMemory`.

### 2.5 Build and Startup
- Manual DI avoids reflection-heavy frameworks; `AppContainer` singletons are lazily created.
- `initializeAsync()` seeds defaults and refreshes insights on IO; Room flows drive first render.
- Release build uses R8 minification and resource shrinking; Compose BOM and dependency versions are pinned.
- Gradle configuration cache, build cache, and parallel execution are enabled.

## 3. Known Performance Risks

1. **Memory pressure with local models**: Gemma 4 E2B (~2.3 GB) and INT8 Qwen (~585 MB) plus engine runtime can stress 6–8 GB devices; auto selection is RAM-gated and the engine now closes when the UI is hidden, but there is no handling for intermediate running-memory trim levels and no device measurements.
2. **First inference latency**: engine initialization (`Engine.initialize()`) happens on first question after model switch/app start or after background unload; no pre-warm or loading indicator at engine level beyond pending answer state.
3. **Snapshot budgeting is heuristic**: memory/history are trimmed to fit the 1536-token input budget and a compact snapshot fallback caps list lengths (6 per list, 3 insights) with omission notes, but token counts use chars/4 rather than a real tokenizer; an extreme data set could still exceed the 2048-token working context.
4. **Full-table snapshot**: every assistant question reads all transactions, occurrences, budgets, goals, contributions, bills, insights. Acceptable for typical usage; grows linearly with history.
5. **No duplicate-scan in repository**: `findDuplicate` exists but is unused; duplicate prevention relies on UI guard and idempotency keys where used.
6. **Room version 1 without migrations**: schema changes later require careful migration work; no destructive fallback.
7. **Backup restore/export serializes all tables to JSON in memory**: fine for typical data; very large memory/evidence tables increase peak memory.
8. **No baseline profile/macrobenchmark/instrumented startup test**; cold-start and scroll jank unmeasured.
9. **Model download has no resume**: low-space devices are rejected up front by the 64 MB-margin check, but interrupted downloads restart from zero.
10. **Insights refresh on every mutation** calls detection and DB upserts; in rapid edit sequences this repeats work (no debounce).
11. **Sound playback** uses a single `SoundPool` (max 4 streams) that preloads all four raw sounds at init; `play` is wrapped in `runCatching`. Resource release/leak behavior is untested on device.

## 4. Guidelines for Future Work

- **Measure before optimizing**: add Macrobenchmark (startup, scroll, insight refresh) and JVM benchmarks for `FinanceCore`/`InsightDetector` on representative data sets.
- **Database**:
  - Add aggregate SQL queries for monthly summaries/category totals if transaction volume grows beyond a few thousand rows.
  - Add migrations with tests for every schema change; keep indices aligned with new queries.
  - Consider pagination/windowing for transaction and memory lists.
- **Compose**:
  - Keep `LazyColumn` items keyed and stable; avoid heavy recomposition in rows; hoist state.
  - Add baseline profile and startup profile before release; verify release build performance with R8.
  - Keep screens collecting narrow flows rather than whole-database flows where practical.
- **AI**:
  - Validate compact snapshot limits with realistic large data sets and consider a real tokenizer if LiteRT-LM exposes one; keep omission notes so the model knows data was summarized.
  - Consider unloading on intermediate trim levels or low-memory callbacks if device testing shows pressure; pre-warm engine when Models screen shows ready state if UX allows.
  - Consider streaming output to improve perceived latency; add resumable download if needed.
  - Keep `activeSpec` auto selection RAM-gated (no fallback to models above detected RAM).
- **Background work**:
  - Debounce insight refresh triggered by rapid UI mutations; keep WorkManager periodic refresh lightweight.
  - Avoid exact alarms; respect Doze/App Standby as implemented.
- **Memory/backups**:
  - Enforce `retentionDays` with a periodic cleanup if the feature is exposed.
  - Consider streaming JSON or chunked export for very large memory histories if needed.

## 5. Profiling Checklist

1. Cold start (debug and release) on low/mid/high devices.
2. Scroll transactions (1k+ rows), insights, and memory lists; check jank.
3. Run assistant question with each installed model; record engine init time, answer latency, peak memory, and thermal behavior.
4. Trigger insight refresh with 5k transactions; measure duration.
5. Export/import a backup with 5k transactions and memory items; check memory peak and duration.
6. Verify download cancel leaves no `.part` file and deletion frees disk.
7. Background/foreground transitions with model loaded; observe process memory and LMK behavior.
