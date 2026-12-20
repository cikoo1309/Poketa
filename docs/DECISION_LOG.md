# Decision Log — Poketa

Format: decision, status, rationale, alternatives discarded. Dates reflect implementation session context (2026-12-20) unless noted; initial feature commit is `b1524fd`.

## Architecture and Build

### D-001 Manual dependency injection via `AppContainer`
- **Status**: Implemented.
- **Rationale**: Small single-module app; avoids annotation processing/reflection overhead and keeps startup simple.
- **Discarded**: Hilt/Koin (extra build complexity, no multi-module need).

### D-002 Single `:app` module
- **Status**: Implemented.
- **Rationale**: Scope fits one module; avoids premature modularization.
- **Discarded**: Multi-module `core/data/feature` split.

### D-003 Room + SQLCipher as single encrypted database
- **Status**: Implemented.
- **Rationale**: SQLCipher encrypts all financial, memory, and insight tables at rest; Room provides compile-time queries and Flow support.
- **Discarded**: Plain Room with field-level encryption (complex queries, partial protection); Realm/ObjectBox (extra dependency, migration lock-in).

### D-004 Database passphrase wrapped by Android Keystore AES-GCM
- **Status**: Implemented.
- **Rationale**: Avoids hardcoded key; passphrase random per install; key non-exportable.
- **Discarded**: User-derived DB password (bad UX, no recovery); hardcoded/obfuscated key (weak).

### D-005 Manual DI + Room schema export enabled
- **Status**: Implemented (`exportSchema = true`, `room.schemaLocation` set).
- **Rationale**: Preserves schema history for future migrations and review.
- **Discarded**: `fallbackToDestructiveMigration` (data loss risk; not used).

### D-006 OneDrive build issue handled by verifying in a temp copy
- **Status**: Operational workaround, not a product decision.
- **Rationale**: Gradle builds in the OneDrive path failed with locked resource/KSP directories; copying to a local temp directory allowed successful tests and debug build.
- **Discarded**: Disabling OneDrive sync or deleting user files; forcing builds in place repeatedly.

## Financial Engine

### D-007 Pure Kotlin `FinanceCore` is the single numeric source of truth
- **Status**: Implemented.
- **Rationale**: Deterministic, unit-testable math; LLM never computes numbers.
- **Discarded**: Letting the LLM calculate totals from raw transactions (hallucination and accuracy risk).

### D-008 Refunds reduce net expenses and do not count as income
- **Status**: Implemented and tested.
- **Rationale**: Matches product accounting semantics; monthly income excludes refunds; refunds net against category/month expense.
- **Discarded**: Treating refunds as income (inflates savings rate and distorts spending).

### D-009 Saturating arithmetic and bounded money values
- **Status**: Implemented (`MAX_AMOUNT = 999_999_999_999`, overflow-capped add/subtract).
- **Rationale**: Prevents overflow wrapping and absurd values.
- **Discarded**: Raw `Long` arithmetic with `Math.addExact` crashes.

### D-010 Deterministic occurrence period keys and due-date clamping
- **Status**: Implemented (`O:/W:/M:/Y:` keys, `clampDueDate`).
- **Rationale**: Idempotent bill occurrence generation and stable unique constraints; handles short months/leap years.
- **Discarded**: Random occurrence identifiers (duplicate risk) and unclamped dates (invalid dates).

### D-011 Bill payment transaction uses deterministic idempotency key and links occurrence
- **Status**: Implemented.
- **Rationale**: Prevents double payment/duplicate transaction and enables integrity detection.
- **Discarded**: Allowing multiple payments per occurrence; creating transactions without linkage.

### D-012 Category deletion keeps transactions uncategorized
- **Status**: Implemented (FK SET_NULL for transaction category; CASCADE budgets; bills SET_NULL and payment falls back to default category).
- **Rationale**: Preserves historical transaction amounts; deletion confirmation explains "Tanpa Kategori".
- **Discarded**: Blocking category deletion when referenced (poor UX) or cascading transactions (data loss).

### D-013 Budget states SAFE/WARNING/EXCEEDED at 80% and strict-over-limit
- **Status**: Implemented and tested (exactly at limit is not exceeded).
- **Rationale**: Matches product threshold semantics.
- **Discarded**: Treating limit equality as exceeded.

## AI

### D-014 Local-first AI with deterministic fallback
- **Status**: Implemented.
- **Rationale**: App remains useful without models; offline privacy; graceful degradation on any model failure.
- **Discarded**: Requiring a model download before assistant use; cloud LLM.

### D-015 LiteRT-LM CPU backend, serialized inference, non-streaming
- **Status**: Implemented (`Backend.CPU()`, `Mutex`, `maxOutputToken = 512`, `maxNumTokens = 2048`).
- **Rationale**: Simplicity and broad device compatibility for v0.1; avoids concurrent memory spikes.
- **Discarded**: GPU/NPU backend (device variance), parallel conversations, streaming (not implemented yet).

### D-016 Pinned 3-model catalog with SHA-256 verification
- **Status**: Implemented.
- **Rationale**: Curated options for 6 GB and 8 GB+ devices with integrity check on download.
- **Discarded**: Arbitrary user-imported model files (support/security complexity), single model only.

### D-017 Auto model selection only among installed models within RAM guidance
- **Status**: Fixed this increment (`activeSpec` filters `minRamGb <= rounded RAM`, returns null if none; no unsafe fallback).
- **Rationale**: Loading a model above device RAM risks OOM/crash; better to use local assistant.
- **Discarded**: Falling back to the smallest installed model regardless of RAM; overriding explicit user choice.

### D-018 Validate rupiah amounts against snapshot; fallback on mismatch
- **Status**: Implemented and tested (`AnswerValidator`, `allowedAmounts` including pairwise sums/differences of up to 24 positive values).
- **Rationale**: Guards against hallucinated figures while allowing simple derived totals.
- **Discarded**: Displaying model output unvalidated; blocking any answer containing numbers (too strict for legitimate sums).

### D-019 Strip `<think>` blocks; disable thinking for Qwen3
- **Status**: Implemented.
- **Rationale**: Keeps answers concise and hides reasoning; Gemma 4 spec keeps thinking enabled but output still stripped.
- **Discarded**: Showing raw reasoning to users.

### D-020 Memory proposals from conversation default to requiring approval
- **Status**: Implemented (`requireApprovalForConversationFacts = true`, `allowInferredProposals = true`).
- **Rationale**: Transparency and user control over inferred facts; rejected content is never re-proposed.
- **Discarded**: Silent auto-save of extracted facts.

### D-021 Mutation intent routed to guidance before financial answers
- **Status**: Fixed this increment (`mutationIntent` regex includes catat/tambah/hapus/ubah/edit/input; word-boundary matching avoids false positives like "tercatat").
- **Rationale**: Assistant is read-only; must not appear to execute mutations and must not misclassify "tercatat" in normal questions.
- **Discarded**: Broad substring matching (`catat` matched "tercatat").

## Proactive and Memory

### D-022 Deterministic insight detection with dedupe keys and auto-dismiss of stale stateful insights
- **Status**: Implemented; completed-goal detection fixed this increment.
- **Rationale**: Prevents duplicate insights; stateful insights disappear when their condition no longer holds, while dismissed rows remain suppressed.
- **Discarded**: Re-notifying dismissed insights; LLM-generated insights (unreliable/expensive).

### D-023 Completed goals always produce `SAVINGS_COMPLETED`; milestones only for ACTIVE
- **Status**: Fixed this increment (skip only ARCHIVED; completed or active-with-full-contributions emit completion; milestone only ACTIVE).
- **Rationale**: Regression where `COMPLETED` goals were skipped due to filtering on ACTIVE; completion is valuable even after status change.
- **Discarded**: Emitting milestones for completed goals (noise).

### D-024 Notification policy as pure function; P0 always delivered when master switch/permission allow
- **Status**: Implemented and tested (14 tests).
- **Rationale**: Makes quiet hours, caps, cooldowns, digest and channel rules deterministic and testable; integrity alerts (P0) bypass quiet hours/caps/cooldown but not master switch or OS permission.
- **Discarded**: Embedding policy logic in notifier/worker (hard to test).

### D-025 Worker rethrows `CancellationException`
- **Status**: Fixed this increment.
- **Rationale**: WorkManager cancellation must not be converted into `Result.retry()`.
- **Discarded**: Catching all exceptions as retry.

### D-026 Wipe-all keeps downloaded AI models and says so
- **Status**: Fixed this increment (UI copy and confirm dialog now state models are kept and removable separately in Model AI lokal).
- **Rationale**: `AppContainer.wipeAllData()` deletes financial/memory/insight data and prefs but not model files; UI must match behavior.
- **Discarded**: Deleting models in wipe (multi-GB re-download cost) without explicit user intent; leaving misleading copy.

### D-027 Dismissed insight copy reflects actual behavior
- **Status**: Fixed this increment (dialog states same condition will not reappear in same period).
- **Rationale**: Matches dedupe/suppression implementation.
- **Discarded**: Claiming permanent dismissal across all time.

### D-028 Memory retention preference stored but not enforced yet
- **Status**: Known gap; documented.
- **Rationale**: UI shows a retention note ("disimpan sampai kamu menghapusnya") and does not expose `retentionDays`; enforcement deferred.
- **Discarded**: Exposing a non-functional retention input.

## UI and Security

### D-029 Transaction double-tap guard in ViewModel
- **Status**: Fixed this increment (`newTransactionInFlight` flag set synchronously, reset in `finally`).
- **Rationale**: Prevents duplicate inserts from rapid taps; UI state alone was racy.
- **Discarded**: Relying only on disabled button state or DB `findDuplicate` (unused today).

### D-030 Backup encryption format POKB v1 (PBKDF2 120k + AES-256-GCM)
- **Status**: Implemented and tested (6 crypto tests).
- **Rationale**: Standard primitives available on Android; authenticated encryption detects tampering; self-describing header.
- **Discarded**: Plain JSON only (unsafe), custom crypto, PBKDF2 with lower iterations.

### D-031 Backup restore validates before replacing all data in one transaction
- **Status**: Implemented.
- **Rationale**: Prevents partial/corrupt restores; failure rolls back.
- **Discarded**: Merge/upsert import (complex conflicts) and unvalidated direct insert.

### D-032 UI copy follows implemented behavior; docs corrected to code
- **Status**: This increment.
- **Rationale**: Documentation and copy must match actual screens (transactions filter/search, categories add sheet, memory tabs/events, settings wipe text).
- **Discarded**: Aspirational docs describing unimplemented controls.

### D-033 JVM unit tests first; instrumented tests deferred
- **Status**: This increment (initially 86 tests, now 136 tests, 0 failures).
- **Rationale**: Fast verification of pure financial/AI/policy/crypto logic without emulator; environment lacks device/emulator.
- **Discarded**: Adding Robolectric/Mockito now (dependency/network/time overhead) — recommended next.

### D-034 Extract pure `BackupValidator` from `BackupManager`
- **Status**: Implemented and tested (12 tests).
- **Rationale**: Backup payload validation rules are pure and critical; extracting them allows JVM coverage of corrupt/malicious backup rejection while keeping `BackupManager` focused on I/O and transaction.
- **Discarded**: Testing `BackupManager` through Android Room runtime (unavailable) or leaving validation untested.

### D-035 Prompt token budgeting (`PromptBudget`)
- **Status**: Implemented and tested (7 tests).
- **Rationale**: Working context is 2048 tokens with 512 max output; budgeting memory lines (max 10) and newest history turns (max 6) to an estimated 1536-token input budget reduces context overflow risk without dropping the authoritative snapshot.
- **Discarded**: Passing unbounded memory/history (overflow risk); truncating snapshot data (could hide authoritative numbers); exact tokenizer integration (LiteRT-LM API does not expose a simple tokenizer here).

### D-036 Model download free-space precheck (`ModelDownloadPolicy`)
- **Status**: Implemented and tested (3 tests).
- **Rationale**: Avoids downloading up to ~2.3 GB only to fail at rename; requires model size + 64 MB margin; unknown usable space does not block.
- **Discarded**: Relying on IOException late in download; blocking when usableSpace is unavailable (would break some environments).

### D-037 Unload LiteRT-LM engine when UI hidden
- **Status**: Implemented (`PoketaApplication.onTrimMemory` → `AppContainer.onTrimMemory` → `LiteRtEngine.closeWhenIdle`).
- **Rationale**: Releases multi-hundred-MB/GB model memory when backgrounded; `closeWhenIdle` waits on the inference mutex so an in-flight answer is not interrupted.
- **Discarded**: Closing immediately without mutex (could crash active inference); unloading on running-memory trim levels (could disrupt foreground use); keeping engine loaded always (memory pressure on 6 GB devices).

### D-038 Refresh notification permission state on resume
- **Status**: Implemented (`DisposableEffect` lifecycle observer in `SettingsScreen`).
- **Rationale**: Permission can change in system settings while app is backgrounded; state must reflect reality when returning.
- **Discarded**: Refreshing only after in-app permission launcher.

### D-039 Lint fixes: API 27 nav-bar theme split and no StateFlow.value in composition
- **Status**: Implemented; `:app:lintDebug` now 0 errors, 12 warnings, 2 hints.
- **Rationale**: `android:windowLightNavigationBar` requires API 27 (moved to `values-v27/themes.xml`); reading `vm.chat.value` inside `remember` keys in `AssistantScreen` violated Compose lint.
- **Discarded**: Raising minSdk to 27 (product supports API 26); suppressing lint warnings without fixing.

### D-040 Verify release assembly (R8 + resource shrink) and lint in temp copy
- **Status**: `:app:assembleRelease` succeeds (unsigned APK), `:app:lintDebug` 0 errors.
- **Rationale**: Catches ProGuard/R8 configuration issues and lint blockers before device testing.
- **Discarded**: Relying on debug build only; release runtime smoke test still pending device availability.

### D-041 Verify model catalog against Hugging Face metadata
- **Status**: Verified on 2026-12-20 via Hugging Face API tree/model endpoints and HTTP HEAD on resolve URLs: all three catalog files exist (HTTP 200), `content-length` matches pinned `sizeBytes`, LFS `oid` matches pinned SHA-256, and both repositories report `license: apache-2.0`, `gated: false`, `private: false`. Full multi-GB download + computed hash and on-device LiteRT-LM inference remain unverified.
- **Rationale**: Catches stale URLs, renamed files, size/SHA typos, or license surprises cheaply without downloading ~3.4 GB in this environment.
- **Discarded**: Downloading all model files solely for verification here (bandwidth/time), leaving catalog metadata unverified until device testing.

### D-042 Canonical-key memory proposal dedupe (`MemoryTextNormalizer`)
- **Status**: Implemented and tested (6 tests); `MemoryEngine.proposeFromConversation` checks all proposals by canonical key (trim, collapse whitespace, strip trailing punctuation, lowercase `id-ID`). Rejected/approved matches suppress new proposals; pending matches are reused.
- **Rationale**: Exact-string dedupe missed trivial variants (case, spacing, trailing punctuation) and allowed re-proposal of already-approved facts; canonicalization closes those gaps without a schema change.
- **Discarded**: Room/SQLite collation or schema migration for normalized content (premature for v1); exact-match-only dedupe; aggressive synonym/paraphrase matching (risk of merging distinct facts).

### D-043 Extract pure `InsightReconciler` from `InsightService`
- **Status**: Implemented and tested (7 tests); `InsightService` delegates stale-ID selection and merge logic to `InsightReconciler`.
- **Rationale**: Stale auto-dismiss rules and dismissed-row preservation are critical and pure; extracting them enables JVM regression tests without Room.
- **Discarded**: Leaving reconciliation inline untested or requiring Robolectric just for this logic.

### D-044 Compact snapshot fallback in prompt budgeting
- **Status**: Implemented and tested (`AssistantTest` compact prompt test; `PromptBudgetTest` 7 tests). `FinanceSnapshot.toPromptText(compact)` caps categories/budgets/goals/bills at 6 and insights at 3 with omission notes; `AssistantOrchestrator` switches to compact mode when normal base prompt + question + 8 > 1536 estimated tokens before fitting memory/history.
- **Rationale**: Bounds snapshot growth for large data sets while keeping authoritative numbers in normal usage; omission notes tell the model data was summarized.
- **Discarded**: Always sending unbounded snapshot text (context overflow risk); always truncating snapshot (would hide authoritative numbers even when they fit); real tokenizer integration (LiteRT-LM API does not expose a simple tokenizer here).

### D-045 Lint warning cleanup
- **Status**: Implemented; `:app:lintDebug` now 0 errors, 5 warnings, 0 hints. Fixed: AutoMirrored `ArrowBack`/`ReceiptLong`, `ModifierParameter` ordering in `Pill`/`PoketaTopBar`/`SwitchRow` with call-site updates, merged `mipmap-anydpi-v26` into `mipmap-anydpi`, removed unused `poketa_black`/`app_slogan`, suppressed intentional `UsableSpace` check with rationale, replaced `mutableStateOf(Int)` hints with `mutableIntStateOf`.
- **Rationale**: Removes actionable lint noise while avoiding unvalidated dependency/targetSdk upgrades in an environment without a device.
- **Discarded**: Raising targetSdk 37 or bumping Gradle/AndroidX/Gson versions without runtime validation; leaving `ModifierParameter` warnings suppressed; keeping obsolete resource folders/unused resources.
