# Cognitive Memory Specification — Poketa

Source: `app/src/main/java/com/poketa/app/cognitive/memory/MemoryEngine.kt`, memory entities/DAOs in `Models.kt`/`Daos.kt`, UI in `ui/screens/MemoryScreen.kt`.

## 1. Goals

- Give the local assistant durable, user-inspectable context about preferences, goals, and observed financial events.
- Keep memory transparent: every item has a type, state, source, evidence, and history; users can edit, delete, clear, and disable capture.
- Never silently persist conversation-derived inferences when approval is required (default on).
- Keep all memory on-device in the encrypted Room database.

## 2. Data Model

### 2.1 Memory Item
| Field | Values / Meaning |
|---|---|
| id | `mem_<UUID>` |
| type | `IDENTITY`, `FINANCIAL_FACT`, `EPISODIC`, `BEHAVIORAL`, `GOAL`, `DECISION`, `RELATIONAL`, `CONVERSATIONAL`, `HYPOTHESIS` |
| content | User-visible sentence |
| state | `CONFIRMED`, `OBSERVED`, `INFERRED`, `PENDING`, `STALE`, `SUPERSEDED` |
| sourceType | `USER_INPUT`, `APP_EVENT`, `TRANSACTION`, `BUDGET`, `SAVINGS_GOAL`, `BILL`, `CONVERSATION`, `SYSTEM` |
| sourceRef | Stable key used for app-event upserts (`budget:<categoryId>`, `goal:<id>`, `goal-completed:<id>`, `bill:<id>`, `bill-paid:<occurrenceId>`, `account:opening_balance`, `proposal:<proposalId>`) |
| createdAt / updatedAt / lastVerifiedAt | Instants |
| expiresAt | Reserved; not set today |
| approvalStatus | `NOT_REQUIRED`, `PENDING`, `APPROVED`, `REJECTED` |
| pinned | Ordering flag; no current UI toggle |

### 2.2 Supporting Tables
- `memory_evidence`: one or more evidence rows per item (`kind`, `refId`, `description`, `createdAt`); cascades on item delete.
- `memory_relations`: directed links between items (`relationType`), cascades.
- `memory_proposals`: pending conversation facts (`type`, `content`, `reason`, `sourceSnippet` max 280, `state` PENDING/APPROVED/REJECTED, timestamps).
- `memory_events`: audit log (`eventType`: CREATED, UPDATED, STALE, APPROVED, USER_EDITED, PROPOSAL_CREATED, PROPOSAL_REJECTED, MEMORY_DELETED, MEMORY_CLEARED, PREFERENCES_UPDATED).
- `memory_summaries`: generated digest rows (`content`, `memoryIdsCsv`, `createdAt`).
- `memory_preferences` (single row id=1): `autoCaptureAppEvents=true`, `allowInferredProposals=true`, `requireApprovalForConversationFacts=true`, `retentionDays=0`.

## 3. Capture Paths

### 3.1 App Events (Observed Memories)
Controlled by `autoCaptureAppEvents` (default true). `upsertFromAppEvent` runs in a DB transaction:

- Existing item with same `sourceRef`: content refreshed, state forced to `OBSERVED`, timestamps updated; evidence and `UPDATED` event appended only if content changed or state was not OBSERVED.
- Otherwise creates a new `OBSERVED` item with `NOT_REQUIRED` approval, one evidence row, and a `CREATED` event.

Hooks:

| Trigger | sourceRef | Type | Content pattern |
|---|---|---|---|
| Budget set (`recordBudgetSet`) | `budget:<categoryId>` | FINANCIAL_FACT | "Anggaran <kategori> ditetapkan Rp X untuk <bulan tahun>." |
| Goal created (`recordGoalCreated`) | `goal:<id>` | GOAL | "Target keuangan "<nama>" sebesar Rp X[ dengan target waktu <tanggal>]." |
| Goal completed (`recordGoalCompleted`) | `goal-completed:<id>` | EPISODIC | "Target keuangan "<nama>" sebesar Rp X tercapai pada <tanggal>." |
| Bill created (`recordBillCreated`) | `bill:<id>` | FINANCIAL_FACT | "Tagihan "<nama>" sebesar Rp X <jadwal>." (jadwal: sekali pada tanggal, setiap hari <hari>, setiap tanggal N setiap bulan, setiap tanggal N bulan <bulan>) |
| Bill paid (`recordBillPaid`) | `bill-paid:<occurrenceId>` | EPISODIC | "Tagihan "<nama>" sebesar Rp X dibayar pada <tanggal>." |
| Opening balance (`recordOpeningBalance`) | `account:opening_balance` | FINANCIAL_FACT | "Saldo awal <akun> yang tercatat: Rp X. Nilai ini berasal dari data yang dimasukkan pengguna dan bukan saldo bank terverifikasi." |

Invalidation (`markStale`, no-op if already STALE/SUPERSEDED):

- Budget removed → `budget:<categoryId>` STALE, event "Anggaran kategori dihapus pengguna".
- Goal removed → `goal:<id>` STALE.
- Bill cancelled/deleted → `bill:<id>` STALE.

Note: the opening-balance content itself states it is user-entered, not a verified bank balance. Completed-goal memories use a separate `goal-completed:<id>` key and do not alter the original goal memory.

### 3.2 Conversation Proposals
- `AssistantOrchestrator.ask` extracts up to 3 candidates via `MemoryExtractor` (see AI Architecture) and calls `MemoryEngine.proposeFromConversation`.
- Ignored when `allowInferredProposals` is false, content blank, or identical content was previously REJECTED.
- If identical PENDING proposal exists, its id is reused (no duplicate).
- Otherwise inserts PENDING proposal with reason and source snippet (trimmed to 280 chars) and logs `PROPOSAL_CREATED`.
- If `requireApprovalForConversationFacts` is false, orchestrator immediately calls `approveProposal(id)` (auto-confirm).
- `approveProposal(id, editedContent?)`: transaction; only PENDING allowed; marks proposal APPROVED with `decidedAt`; creates CONFIRMED memory with `sourceType = CONVERSATION`, `sourceRef = proposal:<id>`, `APPROVED`; adds CONVERSATION evidence including reason and snippet; logs `APPROVED`.
- `rejectProposal(id)`: transaction; only PENDING allowed; marks REJECTED; logs `PROPOSAL_REJECTED`. Rejected content is never re-proposed (exact string match).
- Decisions are one-shot; approved proposals cannot be re-decided.

## 4. User Operations

| Operation | Behavior |
|---|---|
| Approve proposal | As above; optional edited content before saving |
| Reject proposal | Marks rejected, logs event |
| Edit memory | Non-empty trimmed content; sets state CONFIRMED and approval APPROVED; updates timestamps; adds `USER_EDIT` evidence and `USER_EDITED` event |
| Delete memory | Deletes item (evidence cascades), deletes item events, removes summaries referencing it, rebuilds summaries, logs `MEMORY_DELETED` (type included) |
| Clear all | Transaction: delete summaries, relations, items, proposals, events; then log `MEMORY_CLEARED` |
| Rebuild summaries | Manual top-bar action; see below |
| Update preferences | Upserts row id=1 and logs `PREFERENCES_UPDATED` |

## 5. Context and Summaries

- `buildContext(limit = 20)`: `MemoryDao.getContextItems(now, limit)` returns active, non-expired items (CONFIRMED/OBSERVED, excluding stale/superseded/rejected and expired), ordered pinned first then recency. The assistant passes `limit = 10`.
- `rebuildSummaries()`: considers CONFIRMED and OBSERVED items; if none, returns without writing. Builds: "Ringkasan N memori aktif: C terkonfirmasi, O teramati. <first 8 contents joined by ' | '>[ | dan M memori lain.]" and inserts a new `memory_summaries` row with CSV of included ids. Summaries are append-only snapshots; there is no automatic rebuild on every mutation except delete-memory path.
- `ensureDefaults()` creates default preferences if missing at app initialization.

## 6. Preference Semantics

| Preference | Default | Effect |
|---|---|---|
| `autoCaptureAppEvents` | true | Gates app-event memories; disabling stops new/updated observed memories but leaves existing ones |
| `allowInferredProposals` | true | Gates conversation proposals; disabling prevents proposal creation |
| `requireApprovalForConversationFacts` | true | When false, new proposals are approved automatically |
| `retentionDays` | 0 | Stored only; no expiry job or filtering enforces it today |

## 7. UI Surfaces (MemoryScreen)

- Tabs: **Memori** (items with type/state/source badges, expandable evidence loaded on demand, edit/delete, clear-all, summary card, rebuild action in top bar), **Usulan** (pending proposals with approve/edit/reject; empty state directs user to Assistant), **Preferensi** (three switches, retention note "memori disimpan sampai kamu menghapusnya", recent activity events limited to 12, clear-all button).
- Clear-all confirmation warns memory and history are removed; it does not delete financial records.
- There is no UI for `retentionDays`, pinning, manual memory creation, or relation viewing.

## 8. Guarantees and Limitations

- All multi-step operations use Room transactions; partial writes are rolled back on failure.
- Evidence is never edited; history is append-only except deletions/clear-all.
- Proposals are deduped by canonical key (`MemoryTextNormalizer`: trim, collapse whitespace, strip trailing punctuation, lowercase `id-ID`) across all proposals: rejected or approved matches suppress re-proposal, pending matches are reused. Paraphrase-level near-duplicates remain possible; no rate limiting.
- App-event upserts overwrite content in place; there is no version history of prior content (only evidence/event entries).
- Observed memories are not auto-staled when related transactions change; only explicit removals/cancellations stale them.
- No automatic summary rebuild on every change; summaries can lag until rebuild/delete.
- No retention enforcement, no encryption beyond the database, no sync/export-only backup inclusion (memory is included in backup payload).
