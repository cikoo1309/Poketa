# AI Architecture — Poketa

## 1. Design Principles

1. **On-device only**: no user financial data, prompts, or answers leave the device. The only network use is downloading a model file chosen by the user from Hugging Face (`huggingface.co/litert-community/...`).
2. **Finance Core is the single source of numeric truth**: the LLM never computes balances, budgets, savings, or bills; it only phrases answers over a precomputed snapshot.
3. **Always-available deterministic fallback**: `LocalAssistant` answers core finance questions without any model.
4. **Validated output**: model answers containing rupiah amounts outside the snapshot are replaced with the local answer.
5. **Memory is explicit and reviewable**: conversation-derived facts become proposals subject to user approval (configurable).

## 2. Components

| Component | Responsibility |
|---|---|
| `ModelCatalog` | Static specs for 3 curated LiteRT-LM models |
| `ModelManager` | Install detection, RAM-based model selection, HTTP download with progress, SHA-256 verification, deletion |
| `LiteRtEngine` | LiteRT-LM `Engine` wrapper: lazy load, conversation creation, CPU backend, Mutex serialization |
| `FinanceSnapshotBuilder` | Reads DB and computes a `FinanceSnapshot` via `FinanceCore` |
| `PromptBuilder` | Builds Indonesian system prompt with rules + snapshot text + memory context |
| `MemoryExtractor` | Regex extraction of memory candidates from user messages |
| `AnswerValidator` | Extracts rupiah amounts and checks they belong to the snapshot's allowed set |
| `LocalAssistant` | Rule-based deterministic answer engine and intent router |
| `AssistantOrchestrator` | End-to-end `ask()` flow: memory proposals → model selection → inference → validation → fallback |

## 3. Model Catalog

| ID | Display name | File | Size (bytes) | Context | Min RAM | Thinking |
|---|---|---|---|---|---|---|
| `qwen3-0.6b-w4a32` | Qwen3 0.6B Hemat RAM | `Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm` | 343,490,560 | 4096 | 6 GB | disabled |
| `qwen3-0.6b-int8` | Qwen3 0.6B INT8 | `Qwen3-0.6B.litertlm` | 613,722,264 | 4096 | 8 GB | disabled |
| `gemma-4-e2b-it` | Gemma 4 E2B IT | `gemma-4-E2B-it.litertlm` | 2,481,831,936 | 4096 | 8 GB | enabled |

- URLs point to `https://huggingface.co/litert-community/.../resolve/main/<file>`.
- SHA-256 digests are pinned in `ModelCatalog` and verified after every download and before reusing an existing file of matching size.
- Catalog `contextTokens` (4096) is descriptive metadata; the engine currently loads with `maxNumTokens = 2048`.
- The checksums/URLs/licenses were verified against upstream on 2026-12-20 via Hugging Face API tree/model endpoints and HTTP HEAD: all three files exist (HTTP 200), `content-length` matches `sizeBytes`, LFS `oid` matches the pinned SHA-256, and both repositories report `license: apache-2.0`, `gated: false`, `private: false`. Actual multi-GB download + computed hash and on-device inference remain unverified.

### 3.1 Install State and Selection

- A model is `installed` when `filesDir/models/<fileName>` exists and its length equals `sizeBytes`.
- `activeSpec(backendPreference)`:
  - `"local"` → `null` (never use a model).
  - explicit model ID → that model only if installed (even if above RAM guidance; user override).
  - `"auto"` → among installed models with `minRamGb <= totalRamGb` (rounded via `Math.round`), pick the smallest `minRamGb * 1000 + sizeBytes / 1_000_000`; if none fit, return `null` (no unsafe fallback).
- `totalRamGb()` uses `ActivityManager.MemoryInfo.totalMem`, rounded, minimum 1; falls back to 4 GB when unavailable.

### 3.2 Download Flow

1. `AssistantOrchestrator.startDownload(spec)` launches `ModelManager.startDownload` on an IO `SupervisorJob` scope; only one download at a time.
2. HTTP GET with redirects, 30 s connect timeout, 60 s read timeout, `User-Agent: Poketa/0.1 (Android)`.
3. Streams 256 KB chunks to `<file>.part`, updates `DownloadState` at most every 250 ms (progress, bytes, message).
4. On completion computes SHA-256; mismatch deletes `.part` and reports "Checksum model tidak cocok".
5. Renames `.part` to final file; state message "Model siap digunakan".
6. Cancellation (`ensureActive` in loop) deletes `.part` and rethrows `CancellationException`; network/IO errors delete `.part` and report an error.
7. Already-installed file with matching size and checksum short-circuits with "Model sudah terpasang".
8. Before opening a connection, `ModelDownloadPolicy.hasEnoughSpace(modelsDir.usableSpace, spec.sizeBytes)` requires model size plus a 64 MB margin; insufficient space reports an error without touching files. Unknown space (<= 0) does not block.
9. No pause/resume; retry starts from zero.

## 4. Inference Pipeline (`LiteRtEngine.generate`)

- Serialized by a single `Mutex`; runs on `Dispatchers.IO`.
- Engine reuse: kept if same model path, same `maxContext`, and `isInitialized()`; otherwise closed and recreated.
- `EngineConfig`: `backend = Backend.CPU()`, `maxNumTokens = 2048`, `cacheDir = cacheDir/litertlm`.
- `ConversationConfig`:
  - `systemInstruction = Contents.of(systemPrompt)`
  - `initialMessages` = last 6 history turns mapped to `Message.user` / `Message.model`
  - `samplerConfig = SamplerConfig(topK = 40, topP = 0.9, temperature = 0.3, seed = 0)`
  - `maxOutputToken = 512`
  - `thinkingConfig = ThinkingConfig(enableThinking = !spec.disableThinking)` (false for Qwen3 specs, true for Gemma 4)
- Sends current question as a user message; concatenates all `Content.Text` parts; closes the conversation in `finally`.
- Not streaming; UI shows a pending state until completion.
- The engine closes on model switch, after a failure requiring reload, via `closeQuietly()`, or when the app becomes backgrounded: `PoketaApplication.onTrimMemory(TRIM_MEMORY_UI_HIDDEN)` triggers `AppContainer.onTrimMemory`, which launches `LiteRtEngine.closeWhenIdle()` on IO; it waits for the inference mutex before closing so an in-flight answer is not interrupted. Next question reloads the model.

## 5. Prompt Contract

`PromptBuilder.systemPrompt(snapshot, memoryLines)` (Indonesian) instructs the model to:

1. Answer only from the provided financial data and memory context; never invent numbers or facts.
2. Write rupiah amounts exactly as in the data using `Rp 1.234.567` format.
3. Admit when requested information is not recorded.
4. Politely refuse non-personal-finance questions and give no specific investment product recommendations (stocks, crypto, mutual funds).
5. State it cannot modify/delete data; direct record requests to the Transaksi or Rencana menus.
6. Note figures come from user records, not verified bank balances; concise Indonesian, address user as "kamu", about 120 words max.
7. Never reveal reasoning; output only the final answer.

Snapshot content (`FinanceSnapshot.toPromptText()`): today's date; account name and opening balance; actual balance; projected balance after unpaid bills; current-month summary (income, gross expenses, refunds, net expenses, net cash flow, savings rate or unavailable, transaction count); net spending per category (amount, count, share %); this month's budgets (used, limit, remaining, state, utilization %); non-archived goals (saved, target, percent, status, remaining); unpaid bills within `[today - 1 year, today + 30 days]` for active bills with timing and effective status; up to 6 active insights; total transaction count.

Memory context: up to 10 lines from `MemoryEngine.buildContext(10)`, formatted `- [TYPE] content`.

## 6. Orchestration Flow (`AssistantOrchestrator.ask`)

1. Trim question; read `UserPreferences.current()`; build `FinanceSnapshot`; compute `LocalAssistant.answer(question, snapshot)`.
2. Extract memory proposals with `MemoryExtractor.extractProposals(question)`:
   - explicit remember/catat phrasing, identity ("nama saya..."), habits ("saya selalu..."), dislikes ("saya tidak suka..."), goals ("target saya...").
   - Each candidate → `MemoryEngine.proposeFromConversation` (respects `allowInferredProposals`; compares a canonical key from `MemoryTextNormalizer` — trim, collapse whitespace, strip trailing punctuation, lowercase `id-ID` — against all proposals; rejected/approved matches suppress the new proposal, pending matches are reused), max 3 per message.
   - If `requireApprovalForConversationFacts` is false, proposals are auto-approved immediately.
   - Proposals are created even when the local fallback answers.
3. Select model via `modelManager.activeSpec(settings.aiBackend)`:
   - `null` → return local answer with mode label "Mesin lokal (tanpa model AI)" or "Mesin lokal (model tidak tersedia)".
4. Build prompt with token budgeting: memory context is capped at 10 lines; `PromptBudget.fit` estimates tokens (chars/4, 2048 context − 512 output = 1536 input budget) against the base prompt (snapshot + rules, without memory) and question, then keeps as many memory lines (in order) and newest history turns (up to 6) as fit. If the normal base prompt + question + 8 exceeds the input budget, the orchestrator rebuilds the snapshot in compact mode (`FinanceSnapshot.toPromptText(compact = true)`: categories/budgets/goals/bills capped at 6, insights at 3, with omission notes) before fitting memory/history. The final system prompt is rebuilt with the fitted memory lines and the fitted history is passed to inference. If even the compact base prompt exceeds budget, memory and history are dropped; snapshot truncation is list-capped and heuristic, not tokenizer-exact (known limitation).
5. Call `LiteRtEngine.generate`:
   - Exception (other than cancellation) → local fallback with mode "Mesin lokal (fallback)" and notice that the model could not run.
   - Blank output → same fallback.
6. Clean output: strip `<think>...</think>` blocks; if empty after stripping, use raw.
7. Validate with `AnswerValidator.validate`:
   - answer shorter than 8 chars → invalid.
   - no rupiah amounts → valid.
   - any parsed amount not in `snapshot.allowedAmounts()` → invalid → local fallback with mode "Mesin lokal (verifikasi angka)".
8. Valid → return model text, mode "<Model> (on-device)", sources `["Data keuangan lokal", "Model <name>"]`.

`AssistantReply` carries `text`, `modeLabel`, `usedModel`, `sources`, optional `modelNotice`, and `proposalsCreated`.

## 7. Numeric Guard (`AnswerValidator` / `allowedAmounts`)

- Parses `Rp 1.234.567`, `Rp 1,2 juta`, `Rp 500 ribu`, `Rp 50k`, etc. (dot/comma normalized; units `juta/jt`, `ribu/rb/k`).
- `allowedAmounts()` starts from snapshot values: opening/actual/projected balances; monthly income, gross expenses, refunds, net expenses, net cash flow; each category spend total; each budget used/limit/remaining/exceededBy; each goal saved/target/remaining; each upcoming bill amount. It takes absolute values and adds pairwise sums and absolute differences of up to the first 24 distinct positive values. This permits legitimate derived totals while rejecting invented figures.

## 8. Local Deterministic Assistant (`LocalAssistant`)

Routing order (highest priority first):

1. Greeting (halo/hai/hello/pagi/siang/malam) → short greeting with quick suggestions.
2. Out-of-scope topics (saham, kripto, reksa dana, trading, investasi saham, politik, cuaca, berita, hiburan, resep) → polite scope refusal; investment-product questions refused without product recommendations.
3. Mutation intent (`catat/catatkan/tambah/tambahkan/hapus/hapuskan/ubah/edit/input`) → explains it cannot modify data, points to Transaksi (income/expense) or Rencana (budget/savings/bills), notes assistant can still summarize.
4. Financial intents computed from snapshot: balance, projected balance, monthly summary/cash flow, category spending, budgets (status/remaining/over), savings goals, bills due/overdue, spending anomalies (via `SpendingAnalyzer`), and active insights. (Memory items are not injected into the local assistant; they only enter the LLM prompt and the memory screen.)
5. Fallback → brief guidance listing what can be asked, source "Panduan asisten lokal".

`LocalAssistant` answers are always grounded in the snapshot; tests cover routing, refusal, fallback, and grounding.

## 9. Memory Extraction Details

`MemoryExtractor.extractProposals(text)`:

- Collapses whitespace, returns empty for blank input.
- Patterns:
  - explicit: `(?i)\b(?:tolong\s+)?(?:ingat|ingatlah|catat|catatlah)\s+(?:bahwa\s+|kalau\s+)?(.{4,180})` → `FINANCIAL_FACT` if content contains finance keywords (gaji, anggaran, tabungan, tagihan, pengeluaran, pemasukan, target, utang, cicilan, nabung, budget) else `CONVERSATIONAL`; prefixes "Pengguna meminta mengingat: " if lowercase.
  - identity: `nama(ku| saya)` / `panggil(aku|saya)` + 2–40 letters → `IDENTITY` "Nama panggilan pengguna: X".
  - habit: `(aku|saya) (selalu|biasanya|sering) ...` → `BEHAVIORAL` "Pengguna selalu ...".
  - dislike: `(aku|saya) (tidak|gak|ga|nggak) (suka|bisa|mau) ...` → `BEHAVIORAL` "Pengguna tidak suka atau tidak bisa ...".
  - goal: `target(ku| saya)? ...` → `GOAL` "Target pengguna: ...".
- Content clipped to 180 chars, trailing punctuation trimmed, distinct by content, max 3 candidates per message.
- Extraction is heuristic; extraction quality on varied phrasing is not benchmarked on-device.

## 10. Failure Modes and Fallbacks

| Failure | Behavior |
|---|---|
| No model installed / `aiBackend = local` | Local assistant answers; mode label explains local engine |
| Explicit model missing | `activeSpec` null → local assistant |
| Auto mode, no installed model fits RAM | `activeSpec` null → local assistant (no unsafe selection) |
| Engine init/inference throws or blank output | Local fallback + notice "Model X tidak dapat dijalankan saat ini..." |
| Answer contains ungrounded rupiah amount | Local fallback + notice about verification |
| Download HTTP error / network failure | `.part` deleted; error message in `DownloadState`; retry possible |
| Checksum mismatch | `.part` deleted; error message; retry possible |
| Download cancelled | `.part` deleted; state "Unduhan dibatalkan" |

## 11. Privacy and Security Notes

- Model downloads send only the HTTP request to Hugging Face; no prompts or data are uploaded.
- Model files live in app-private `filesDir/models`; removed on uninstall or via Models screen.
- `wipeAllData()` deletes financial data, memory, insights, and preferences but keeps downloaded model files (removable separately).
- Prompt data is generated on-device and sent only to the local LiteRT-LM engine.
- Model output is treated as untrusted text and validated before display when it contains amounts; UI also shows source labels.

## 12. Known AI Limitations

- Small models (0.6B–2B) can produce weak reasoning; numeric validation only checks rupiah amounts, not semantic correctness of non-numeric claims.
- No streaming, tool calling, RAG, embeddings, or multi-turn memory beyond last 6 chat turns + stored memory items.
- Context window loaded at 2048 tokens; `PromptBudget` bounds memory lines and history (chars/4 estimate), and a compact snapshot fallback caps categories/budgets/goals/bills at 6 and insights at 3 with omission notes, but there is no real tokenizer and an extreme data set could still exceed the working context.
- Regex-only memory extraction; no on-device LLM-based extraction.
- No model integrity check at load time beyond file size on install detection; checksum verified on download and on redundant download, not on every load.
- Engine unloads when the app UI becomes hidden (`TRIM_MEMORY_UI_HIDDEN`) or on explicit model switch/delete, but not on intermediate running-memory trim levels; no device performance benchmarks or thermal tuning.
