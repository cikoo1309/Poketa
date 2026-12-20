# Testing Strategy — Poketa

## 1. Current Test Suite

Framework: JUnit 4 (`junit:junit:4.13.2`), local JVM unit tests only (`testOptions.unitTests.isReturnDefaultValues = true`). No AndroidX test, Mockito, Robolectric, Turbine, Compose UI test, or instrumented test dependencies are configured.

Location: `app/src/test/java/com/poketa/app/`.

| Test class | Tests | Scope |
|---|---|---|
| `core/finance/FinanceCoreTest.kt` | 23 | Balances, monthly summaries, refunds, leap-year boundaries, budget states/thresholds, savings progress, bill status transitions, due-date clamping, occurrence plans (monthly/weekly/yearly/once, start/end/inactive), projected balance, amount/date validation, overflow saturation |
| `core/finance/IntelligenceRulesTest.kt` | 10 | Spending anomaly baseline (>=3 months, threshold), category/income isolation, priority score weights and classification/ranking, rupiah formatting/parsing, category spending net of refunds and shares |
| `proactive/NotificationPolicyTest.kt` | 14 | Overnight/daytime quiet hours and boundaries, channel mapping, master switch/permission blocking, P0 bypass, per-channel preferences, immediate-delivery off, daily cap, per-kind cooldown, digest once-per-day and gating, quiet-hours label formatting |
| `proactive/detection/InsightDetectorTest.kt` | 12 | Completed goal insight, active goal with full contributions, archived goal ignored, milestone selection, no-contribution goal, overdue bill P1, bill due within 3 days, inactive/far-future bills, budget exceeded/warning current-month only, P0 paid-without-transaction integrity, consistency silence, priority/score sorting |
| `proactive/detection/InsightReconcilerTest.kt` | 7 | Stale stateful insight selection, non-stateful kinds preserved, all-current empty result, data-integrity stale selection, merged field updates preserving identity, dismissed prior not merged, unchanged draft yields equal copy |
| `core/security/BackupCryptoTest.kt` | 6 | Encrypt/decrypt round trip, random salt/IV producing different ciphertexts, wrong passphrase friendly exception, tampered ciphertext/header failure, truncated/non-backup payload rejection, unsupported version rejection |
| `core/util/CoreUtilTest.kt` | 12 | Money Long.MIN_VALUE formatting, currency prefix, signed zero, compact units/negative, parsing currency/spaces/zero/overflow/invalid, decimal conversion; DateFormats Indonesian dates/month names, Jakarta/UTC datetime, relative day labels, daysUntil |
| `cognitive/memory/MemoryTextNormalizerTest.kt` | 6 | Trim/collapse/lowercase canonical key, trailing punctuation ignored, internal punctuation preserved, equivalent variants match, blank/punctuation-only keys empty, distinct facts not merged |
| `ai/AssistantTest.kt` | 24 | Memory extraction patterns and limits, rupiah amount extraction, grounded vs ungrounded validation, derived sums allowed, prompt builder rules/data/memory and empty-memory note, compact prompt list limits/omission notes, local assistant guide/refusal/balance/projection/category/budget/monthly/goals/bills/insights/mutation guidance/no false mutation on "tercatat"/fallback, prompt-injection refusal, injected fake amount rejection |
| `data/backup/BackupValidatorTest.kt` | 12 | Valid minimal payload, wrong format/version, missing/empty categories, invalid transaction amounts, unknown account/category references, duplicate transaction keys, budget amount/period/duplicate checks, orphan contributions and missing linked transactions, bill/occurrence validation and duplicates, missing account with transactions, duplicate insight dedupe keys, orphan memory evidence/relations/duplicate ids |
| `ai/PromptBudgetTest.kt` | 7 | Token estimate rounding, short inputs unchanged, memory trimming over budget, newest history turns retained when over budget, history capped at 6 turns, memory capped at 10 lines, oversized base prompt yields empty memory/history with truncated flag |
| `ai/ModelDownloadPolicyTest.kt` | 3 | Safety-margin calculation, enough-space boundary checks, unknown/zero space does not block |
| **Total** | **136** | |

Latest verified run (temp copy to avoid OneDrive file locks): `./gradlew.bat :app:testDebugUnitTest --console=plain` → BUILD SUCCESSFUL, 136 tests, 0 failures. `:app:assembleDebug` succeeded. `:app:assembleRelease` succeeded (R8 minify + resource shrink, unsigned APK, expected native strip warnings). `:app:lintDebug` succeeded with 0 errors, 5 warnings, 0 hints (all remaining warnings are version notices: `OldTargetApi` targetSdk 36 vs 37 and newer Gradle/core-ktx/activity-compose/gson versions).

## 2. What Is Covered

- Pure financial calculations and edge cases in `FinanceCore` and `SpendingAnalyzer`/`PriorityEngine`.
- Insight detection rules, including regression tests for the completed-goal insight bug.
- Pure insight reconciliation (`InsightReconciler`): stateful stale selection and merge/dismissed behavior.
- Notification policy decisions (pure function `NotificationPolicy`).
- Backup cryptography format and failure handling (JVM-compatible JCA only).
- Backup payload validation rules extracted into pure `BackupValidator`.
- Prompt token budgeting (`PromptBudget`), compact snapshot fallback list limits, and model download free-space policy (`ModelDownloadPolicy`).
- Local deterministic assistant behavior, numeric grounding guard, prompt assembly, memory extraction, prompt-injection refusal and fake-amount rejection.
- Memory proposal canonical-key normalization (`MemoryTextNormalizer`).
- Core utility edge cases for `Money` and `DateFormats` (`CoreUtilTest`).
- Model catalog metadata verified against Hugging Face API/HEAD (URLs, sizes, LFS SHA-256, apache-2.0 license) — not a substitute for downloading and hashing the files at runtime.

## 3. What Is Not Covered

- **Room/SQLCipher**: DAOs, transactions, migrations, unique constraints, cascade behavior, `getContextItems` filtering, backup payload validation/restore rollback (`BackupManager` requires Android Room/SQLCipher runtime).
- **CryptoManager / Android Keystore**: passphrase wrapping and database opening.
- **DataStore preferences** and `UserSettings` defaults/migration.
- **WorkManager**: `InsightRefreshWorker` scheduling, cancellation propagation, retry behavior.
- **Compose UI**: screen rendering, navigation, ViewModel state, dialogs, onboarding, filters/search, feedback snackbars, sound.
- **ProactiveNotifier**: channel creation, permission checks, notification posting, dedupe with DB, lockscreen visibility.
- **ModelManager download path** (network, progress, cancel, checksum) and **LiteRtEngine** inference/engine lifecycle; `AssistantOrchestrator` end-to-end with a model.
- **BackupManager** export/import/SAF flows (payload validation is unit-tested separately; transactional restore needs Android Room runtime).
- **Release APK runtime** with R8/resource shrinking (release assembly succeeds, but not installed or smoke-tested).
- Performance, battery, memory pressure, and device/emulator behavior.
- `AppContainer.onTrimMemory` engine unload and model download free-space check runtime behavior.
- Full model file download, computed SHA-256 verification of downloaded bytes, and LiteRT-LM inference; only upstream metadata/HEAD responses were checked.
- `MemoryEngine` canonical-key dedupe against Room data and `InsightService` Room-backed refresh (pure helper logic is unit-tested; Room integration is not).
- Paraphrase-level memory poisoning, rate limiting, and model-level prompt injection.

## 4. Test Design Principles

- Prefer pure Kotlin logic tests (no Android dependencies) so they run fast on the JVM and catch regressions in financial math and policy rules.
- Keep deterministic time/date inputs via parameters (`today`, `now`, `ZoneId`) instead of wall-clock calls.
- Each bug fix gets a regression test where practical (e.g., completed-goal insight, mutation-intent false positive on "tercatat").
- Test names describe behavior in `subject_expectedBehavior` style.
- Avoid testing implementation details of Compose/Android layers until instrumented infrastructure exists.

## 5. Recommended Next Test Work

1. **Instrumented/Robolectric tests** (requires adding dependencies and device/emulator):
   - Database open with SQLCipher passphrase, DAO CRUD, unique constraints, foreign-key behavior.
   - Repository validation paths and Room transactions (bill payment idempotency, goal completion, duplicate prevention).
   - `BackupManager` transactional restore and rollback on corrupt payload.
   - `InsightService` stateful auto-dismiss and dedupe against Room.
   - `MemoryEngine` proposal canonical-key dedupe against Room proposals/items.
2. **Unit tests for pure logic still untested**:
   - `UserSettings` mapping/defaults.
   - `PoketaViewModel` saveTransaction in-flight guard (with coroutine test library).
   - `MemoryEngine` retention/purge if enforced.
   - Snapshot token budgeting with realistic large data sets and a real tokenizer if LiteRT-LM exposes one.
   - Deprecated Compose API migrations (bottom sheet state, `PasswordVisualTransformation`, `Slider`) once UI tests exist.
3. **UI tests**: Compose navigation, transaction add validation, onboarding, memory approval flows.
4. **End-to-end/manual device matrix**: onboarding, CRUD for all entities, bill payment, backup export/import, wipe-all, notification permission and delivery, model download/checksum failure/cancel, assistant with and without model, process death/restart persistence.
5. **Performance**: Macrobenchmark startup and scroll; LLM latency/memory on 6 GB and 8 GB devices.

## 6. How to Run

Because the repository lives under OneDrive on Windows and Gradle can hit locked build directories:

```bash
cd /c/Users/rieko/AppData/Local/Temp/opencode
MSYS_NO_PATHCONV=1 robocopy "C:\\Users\\rieko\\OneDrive\\Dokumen\\Project\\Poketa" poketa-build /MIR /XD build .gradle .git .idea .snapshots /NFL /NDL /NJH /NP
cd poketa-build
./gradlew.bat :app:testDebugUnitTest --console=plain
./gradlew.bat :app:assembleDebug :app:assembleRelease --console=plain
./gradlew.bat :app:lintDebug --console=plain
```

Test reports: `app/build/reports/tests/testDebugUnitTest/index.html` (in the copy); XML results in `app/build/test-results/testDebugUnitTest/`; lint reports in `app/build/reports/lint-results-debug.*`.

If a resource directory is moved/renamed (e.g., `mipmap-anydpi-v26` → `mipmap-anydpi`), use `/MIR` for the copy and force `./gradlew.bat :app:mergeDebugResources --rerun-tasks --no-build-cache --console=plain` once if the local Gradle build cache serves a stale merged-resource entry.

`lintDebug` passed with 0 errors, 5 warnings, and 0 hints. Remaining warnings are version notices only: `OldTargetApi` (targetSdk 36 vs 37), newer Gradle 9.9.4, `core-ktx` 1.20.0, `activity-compose` 1.13.1, and `gson` 2.15.0. These are non-blocking for the current increment; Kotlin compiler deprecation warnings remain for Material3 `rememberModalBottomSheetState`, `PasswordVisualTransformation`, and the legacy `Slider` overload.

## 7. Definition of Done for Future Increments

- New pure logic has JVM tests; bug fixes have regression tests.
- `:app:testDebugUnitTest` passes with zero failures.
- `:app:assembleDebug` and `:app:assembleRelease` succeed; `:app:lintDebug` has zero errors.
- Release runtime smoke test and device checks are performed before release milestones.
- `docs/IMPLEMENTATION_PROGRESS.md` updated with tests executed and unverified requirements.
