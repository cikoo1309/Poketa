# Tasks — Poketa

Status legend: `[x]` done and verified by code/tests where noted; `[~]` implemented but not runtime-verified; `[ ]` remaining. Phase definitions follow `poketa.md` section 18.

## Phase 0 — Repository Audit and Technical Validation
- [x] Inspect existing project structure, stack, and prior implementation (commit `b1524fd`).
- [x] Confirm single `:app` module, versions, manifest, ProGuard, Room schema export, SQLCipher setup.
- [~] Validate Gradle build in environment (workaround: temp copy due to OneDrive locks).
- [~] Verify dependency/security advisories and Android SDK/lint availability (lint runs: 0 errors, 5 version-only warnings; advisories not reviewed).

## Phase 1 — Financial Foundation
- [x] Finance Core: balances, monthly summary, refunds, category spending, budgets, savings, bills, projections, validation.
- [x] Room entities/DAOs/database with SQLCipher passphrase from Keystore.
- [x] Repository validation, bill payment idempotency, goal completion, category deletion behavior.
- [x] Seed defaults (account, 13 categories).
- [x] JVM tests for FinanceCore and IntelligenceRules (33 tests).
- [x] Transaction double-tap guard in `PoketaViewModel`.
- [~] Room/SQLCipher runtime behavior on device.

## Phase 2 — Design System and UI Polish
- [x] Compose theme/palette/typography/shapes, reusable components, navigation, bottom bar.
- [x] 11 screens implemented (Onboarding, Dashboard, Transactions, Categories, Plan, Insights, Memory, Assistant, Models, Backup, Settings).
- [x] Sound effects (4 raw sounds, SoundPool) and feedback snackbar/toast patterns.
- [x] UI copy corrections for wipe-all and insight dismissal.
- [~] Motion/60 FPS, accessibility, reduced motion verification.
- [ ] UI reference image comparison (reference image absent).
- [ ] Dark theme (not in current scope/implementation).

## Phase 3 — Local AI Foundation
- [x] Model catalog (Qwen3 0.6B W4A32, Qwen3 0.6B INT8, Gemma 4 E2B IT) with pinned sizes/SHA-256; URLs, sizes, LFS SHA-256, and apache-2.0 licenses verified against Hugging Face metadata/HEAD (2026-12-20).
- [x] ModelManager download with progress, SHA-256 check, cancel cleanup, delete.
- [x] RAM-gated auto model selection fix (no unsafe fallback; rounded RAM).
- [x] Free-space precheck before download (`ModelDownloadPolicy`, model size + 64 MB margin; tested).
- [x] LiteRtEngine (LiteRT-LM 0.21.0, CPU, Mutex, 2048 context, 512 output, topK 40/topP 0.9/temp 0.3/seed 0).
- [x] Prompt token budgeting (`PromptBudget` trims memory lines and newest history to estimated 1536-token input budget; tested) with compact snapshot fallback (list caps 6, insights 3, omission notes; tested).
- [x] Engine unload when UI hidden (`onTrimMemory` → `closeWhenIdle`).
- [x] FinanceSnapshot + PromptBuilder + AnswerValidator + LocalAssistant + AssistantOrchestrator.
- [x] Mutation-intent routing fix and regression tests.
- [x] JVM tests for assistant/extraction/validation/prompt (24 tests incl. injection refusal/fake amount/compact prompt).
- [~] Model download against live URLs and on-device inference (catalog metadata/HEAD verified; actual download hash + inference pending device).
- [ ] Streaming output (optional enhancement).
- [~] Snapshot-side token budgeting for extremely large data sets (compact list-cap fallback implemented/tested; real tokenizer/large-data validation pending).
- [ ] Download pause/resume.

## Phase 4 — Financial Intelligence
- [x] Deterministic insight detection (8 kinds), scoring, dedupe keys, stateful auto-dismiss, feedback, dismiss.
- [x] Completed-goal `SAVINGS_COMPLETED` fix (skip only ARCHIVED; milestones only ACTIVE).
- [x] Insights UI with priority grouping, evidence, feedback, dismiss, refresh.
- [x] JVM tests for detector (12 tests) and pure reconciler (7 tests: stale stateful selection, dismissed preservation, merge).
- [~] InsightService runtime behavior (Room-backed auto-dismiss/upsert).
- [ ] Instrumented tests for InsightService.

## Phase 5 — Cognitive Memory
- [x] Memory entities/DAOs, MemoryEngine capture paths, proposals/approval/edit/delete/clear, evidence, events, summaries, preferences.
- [x] MemoryScreen tabs (Memori, Usulan, Preferensi), evidence lazy loading, recent 12 events, rebuild action.
- [x] Conversation memory extraction proposals and auto-approve option.
- [x] Canonical-key proposal dedupe (`MemoryTextNormalizer`, 6 tests; rejected/approved suppressed, pending reused).
- [~] Memory runtime flows on device.
- [ ] Enforce `retentionDays` if exposed.
- [ ] Add UI for pinning/relations (optional).

## Phase 6 — Proactive Intelligence
- [x] NotificationPolicy pure rules (quiet hours, channels, P0 bypass, caps, cooldown, digest).
- [x] ProactiveNotifier channels/posting/dispatch, lockscreen private visibility.
- [x] InsightRefreshWorker (6h periodic, 15m delay) with cancellation rethrow fix; scheduler.
- [x] JVM tests for policy (14 tests).
- [~] Notification runtime delivery/permission/lockscreen behavior on device.
- [x] Settings notification permission refresh on resume (lifecycle observer).

## Phase 7 — Security and Performance Validation
- [x] SQLCipher DB, Keystore passphrase wrapping, backup encryption POKB v1, backup validation/restore transaction.
- [x] Pure `BackupValidator` extraction with JVM tests (12 tests).
- [x] Manifest hardening (`allowBackup=false`, data extraction excludes, cleartext false, minimal permissions), ProGuard keep rules.
- [x] BackupCrypto JVM tests (6 tests).
- [x] Documentation set created (`docs/` 14 files).
- [x] Temp-copy verification: `:app:testDebugUnitTest` (136 tests, 0 failures), `:app:assembleDebug` and `:app:assembleRelease` successful, `:app:lintDebug` 0 errors/5 version-only warnings/0 hints.
- [x] Lint blockers fixed (API 27 theme split; removed StateFlow.value in composition) and warning cleanup (AutoMirrored icons, modifier ordering, mipmap merge, unused resources, UsableSpace suppression, mutableIntStateOf).
- [~] Prompt injection testing: local-assistant refusal and fake-amount rejection tested; model-level/exhaustive suite pending.
- [~] Memory poisoning test suite: canonical-key normalization tests added (6); paraphrase/rate-limit cases pending.
- [ ] Database security runtime validation (SQLCipher open, Keystore failure paths).
- [ ] Key management edge cases (data clear, backup/restore across installs).
- [ ] Backup/restore end-to-end on device incl. SAF and rollback.
- [ ] Data deletion verification on device (wipe-all, clear memory, delete model).
- [~] Model integrity verification: catalog URLs/sizes/LFS SHA-256/licenses verified against Hugging Face metadata/HEAD; actual download + computed hash pending device/network run.
- [ ] Offline validation (airplane mode flows; assistant local fallback).
- [ ] 6 GB physical device testing.
- [ ] Battery profiling and thermal optimization.
- [ ] UI frame performance / 60 FPS validation.
- [ ] Accessibility audit (TalkBack, touch targets, contrast, reduced motion).
- [ ] Release APK install and runtime smoke test (assembly already succeeds; unsigned APK).
- [x] Lint run (`:app:lintDebug`).
- [~] Regression test expansion: 136 JVM tests incl. BackupValidator/PromptBudget/ModelDownloadPolicy/MemoryTextNormalizer/InsightReconciler/CoreUtil; repository/ViewModel/UI/instrumented tests still pending.

## Immediate Next Tasks (Ordered)
1. Build and install a release variant in an environment with Android SDK/device; run smoke tests on onboarding, transactions, budgets, goals, bills, backup, memory, assistant, notifications.
2. Add Robolectric/instrumented tests for Room/SQLCipher, `FinanceRepository`, `BackupManager` transactional restore, `InsightService`, and `PoketaViewModel.saveTransaction` guard.
3. Test actual model downloads on device (success, cancel, checksum mismatch, low storage); metadata/URLs/sizes/SHA-256/licenses already verified against Hugging Face.
4. Benchmark assistant latency/memory on 6 GB and 8 GB devices; evaluate intermediate trim-memory handling and validate compact snapshot fallback with large real data sets / real tokenizer.
5. Add exhaustive prompt-injection and paraphrase-level memory-poisoning/rate-limit tests; consider rate limiting if needed.
6. Address remaining lint warnings (targetSdk 37/dependency version review with device validation) and Kotlin deprecation warnings (bottom sheet state, PasswordVisualTransformation, Slider); audit accessibility/reduced motion.
7. Wire repository-level duplicate transaction check (`findDuplicate`) if product requires.
