# Risk Register — Poketa

Scoring: Likelihood (L) and Impact (I) Low/Medium/High; Priority = combination. Status values: Open, Mitigated, Accepted, Monitoring.

| ID | Risk | Category | L | I | Priority | Mitigation / Current State | Status |
|---|---|---|---|---|---|---|---|
| R-01 | Room/SQLCipher/Keystore behavior unverified on device; DB open failure or passphrase loss could block app | Security/Data | Medium | High | High | Code uses standard SQLCipher factory + Keystore AES-GCM; needs instrumented/device test and clear error handling. Currently only JVM crypto backup tests exist. | Open |
| R-02 | Room schema version 1 with no migrations; future schema changes could cause data loss or crashes | Data | High (future) | High | High | `exportSchema = true` enabled; must write explicit migrations and migration tests before any schema change; no destructive fallback. | Monitoring |
| R-03 | Local LLM OOM/crash or poor latency on 6 GB devices (esp. Gemma 4 E2B ~2.3 GB or INT8 Qwen) | Performance/Stability | Medium | High | High | Auto mode RAM-gated (`minRamGb <= rounded RAM`, null if none); engine now closes when UI hidden (`onTrimMemory` → `closeWhenIdle`) and is reused while active. No running-memory trim handling or 6 GB device benchmark. | Partially mitigated |
| R-04 | Model URLs/SHA-256 in catalog unverified against live Hugging Face; downloads could fail or reject valid files | AI | Medium | Medium | Medium | Pinned values with SHA-256 verification on download; verify URLs/checksums and model licenses before release. | Open |
| R-05 | AI answer contains semantically wrong non-numeric claims or wrong derived amount not covered by validator | AI | Medium | Medium | Medium | Numeric guard validates rupiah amounts against snapshot (incl. pairwise sums/diffs of up to 24 values); prompt strict; local fallback. Semantic claims not validated. | Partially mitigated |
| R-06 | Prompt injection via user text or stored memory attempts to bypass rules | AI Security | Medium | Medium | Medium | System prompt rules; read-only assistant; output validation; no tools; memory proposals require approval; JVM tests cover local refusal and fake-amount rejection. No exhaustive prompt-injection suite or model-level injection testing. | Partially mitigated |
| R-07 | Memory poisoning via repeated proposals or auto-approved conversation facts | AI/Memory | Low-Medium | Medium | Medium | Defaults require approval; rejected content never re-proposed; proposals deduped by exact content. Exact-match dedupe allows near-duplicates; no rate limiting. | Partially mitigated |
| R-08 | Context window overflow (snapshot + memory + history vs 2048 loaded tokens) causing truncated/failed prompts | AI | Medium | Medium | Medium | `PromptBudget` trims memory (max 10 lines) and newest history (max 6 turns) to estimated 1536-token input budget; snapshot itself not truncated. | Partially mitigated |
| R-09 | Duplicate transactions from paths other than UI double-tap (e.g., future callers) | Financial Integrity | Low-Medium | Medium | Medium | VM `newTransactionInFlight` guard; idempotency keys for bill payments/contributions; `TransactionDao.findDuplicate` exists but unused. Wire repository-level duplicate check if needed. | Partially mitigated |
| R-10 | Notification permission/state not refreshed on resume; user may think notifications are on/off incorrectly | UX | Medium | Low | Low | Settings screen now rechecks permission on `ON_RESUME` via lifecycle observer and after launcher result. | Mitigated |
| R-11 | Memory `retentionDays` stored but not enforced; misleading expectation if exposed later | Privacy/Memory | Low | Medium | Low | UI currently says memory stored until user deletes; no retention input exposed. Enforce if feature exposed. | Accepted (documented) |
| R-12 | Release build (R8/shrink) untested at runtime; ProGuard keeps may be incomplete | Release | Medium | High | High | `:app:assembleRelease` succeeds (R8 + resource shrink, unsigned APK) and `lintDebug` has 0 errors; keep rules for LiteRT-LM/Gson/Room/SQLCipher. APK not installed/smoke-tested on device. | Partially mitigated |
| R-13 | No app lock/biometric, no FLAG_SECURE; unlocked device or screenshots expose data | Security | Medium | Medium | Medium | Out of scope for v0.1; document and consider for v1.0 hardening. | Accepted |
| R-14 | OneDrive/Gradle locked-directory build failures block local verification | Environment | High | Medium | Medium | Verify in temp copy via robocopy; documented in TESTING_STRATEGY and progress. | Mitigated (workaround) |
| R-15 | No instrumented/UI tests; Compose, Room, WorkManager, SAF backup, notifications unverified at runtime | Quality | High | High | High | JVM tests expanded to 110 (incl. BackupValidator, PromptBudget, download policy) and lint 0 errors; still no instrumented/Robolectric/device tests. | Partially mitigated |
| R-16 | Model download lacks resume; large Gemma download (~2.3 GB) may fail late | UX/Storage | Medium | Medium | Medium | Free-space precheck (model size + 64 MB margin) added; `.part` cleanup and error messages implemented; retry restarts from zero. | Partially mitigated |
| R-17 | No streaming; slow first answer after model load feels unresponsive | UX | Medium | Low | Low | Pending state shown; engine cached after first load. Consider pre-warm/streaming. | Accepted |
| R-18 | `AppContainer.wipeAllData()` keeps models; user may expect full wipe | Privacy/UX | Low | Low | Low | UI copy and confirm dialog now explicitly state models are kept and removable separately. | Mitigated |
| R-19 | Backup plain JSON export leaks sensitive data if stored insecurely | Security | Medium | Medium | Medium | Encrypted `.pokb` is primary flow with PBKDF2/AES-GCM; plain export user-initiated. Consider warning/gating. | Partially mitigated |
| R-20 | Insight refresh on every mutation may cause repeated work/jank with large data sets | Performance | Low-Medium | Low | Low | Deterministic pass is fast for typical data; no debounce yet. | Accepted/Monitoring |
| R-21 | No dependency vulnerability scanning; pinned versions may have known CVEs by release | Security/Supply Chain | Medium | Medium | Medium | Versions pinned; run dependency/security review before release. | Open |
| R-22 | Financial data loss on uninstall/device loss since no cloud backup and backups are manual | Data | Medium | High | High | User-initiated encrypted backups via SAF; no auto backup (privacy). Clear onboarding copy about manual backup needed. | Accepted (by privacy design) |
| R-23 | UI reference image absent; visual fidelity to design reference cannot be verified | Design | Medium | Low | Low | Design system documented from implemented tokens; no pixel reference comparison possible. | Accepted |
| R-24 | Accessibility and reduced-motion requirements unverified | Accessibility | Medium | Medium | Medium | Material components used; lint has 0 errors; no TalkBack/font-scale/contrast/reduced-motion audit. | Open |

## Top Priorities Before v1.0

1. Device/instrumented verification of database, backup, notifications, UI, and release APK runtime (R-01, R-12, R-15).
2. 6 GB device AI benchmark, memory-pressure tuning, and model catalog verification (R-03, R-04).
3. Prompt-injection/memory-poisoning testing and snapshot token budgeting (R-06, R-07, R-08).
4. Schema migration policy before any DB change (R-02).
5. Accessibility and manual QA matrix (R-24, R-15).
