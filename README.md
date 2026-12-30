# Poketa — Your Financial Life, Understood.

**A private, intelligent, offline-capable financial companion that runs entirely on your Android device.**

[![Android](https://img.shields.io/badge/Platform-Android-green.svg)](https://android.com)
[![Kotlin](https://img.shields.io/badge/Language-Kotlin-blue.svg)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4.svg)](https://developer.android.com/jetpack/compose)
[![License](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

---

## What Is Poketa?

Poketa is a **Financial Intelligence Engine** — a native Android app that combines personal financial management with on-device AI to help you understand your money, build better habits, and never miss a bill again.

**No accounts. No cloud. No tracking. Ever.**

Your financial data never leaves your device. The AI runs locally on your phone. You stay in control.

---

## The Problems Poketa Solves

| Problem | How Poketa Solves It |
|---------|---------------------|
| **You don't know where your money goes** | Transaction tracking with categories, search, filters, and monthly spending breakdowns by category |
| **You struggle to save consistently** | Savings goals with target amounts, deadlines, contribution tracking, and progress milestones |
| **You forget bills and recurring obligations** | Recurring bill management (once/weekly/monthly/yearly) with proactive due/overdue notifications |
| **You don't trust cloud apps with your financial data** | Fully offline — SQLCipher encryption, Android Keystore, zero network calls except optional model downloads |

---

## Core Capabilities

### 💰 Complete Financial Management (Works Without Any AI)

**Transactions**
- Income, expenses, and refunds with custom categories
- Full-text search across descriptions and categories
- Filter by type: All / Expenses / Income / Refunds
- Edit and delete with confirmation

**Budgets**
- Monthly category budgets with limit, used, remaining, and utilization %
- Three states: **SAFE** (< 80%), **WARNING** (≥ 80%), **EXCEEDED** (> 100%)
- Visual progress bars on dashboard and budget screen

**Savings Goals**
- Named goals with target amount and optional target date
- Contribution history with optional "record as expense" linking
- Progress percentage, remaining amount, completion detection
- Reopen completed goals if needed

**Bills & Recurring Payments**
- Four frequencies: Once, Weekly, Monthly, Yearly
- Idempotent occurrence generation — no duplicates ever
- Statuses: Scheduled, Due, Paid, Overdue, Skipped, Cancelled
- "Mark Paid" creates a linked expense transaction automatically
- Start/end dates, due day, active toggle

**Dashboard**
- **Actual balance** = opening balance + income + refunds − expenses
- **Projected balance** = actual balance − unpaid bills (next 30 days)
- Monthly summary: income, net expenses, cash flow, savings rate
- Current budget status, active savings goal progress, upcoming bills
- Active insights surfaced inline

---

### 🧠 On-Device AI Assistant (Optional, You Choose)

**Four Curated Models** — download only what fits your device:
| Model | Size | Context | Min RAM | Best For |
|-------|------|---------|---------|----------|
| Qwen3 0.6B INT4 4 GB | 347 MB | 1,280 tokens | 4 GB | Low-RAM devices |
| Qwen3 0.6B Hemat RAM | 343 MB | 4,096 tokens | 6 GB | Balanced (recommended) |
| Qwen3 0.6B INT8 | 614 MB | 4,096 tokens | 8 GB | Higher quality |
| Gemma 4 E2B IT | 2.48 GB | 4,096 tokens | 8 GB | Maximum capability |

**How the AI Works**
1. **Finance Core calculates everything** — balances, budgets, anomalies, projections (deterministic Kotlin)
2. **Snapshot built** — current financial state serialized for the model
3. **Prompt constructed** — system instructions + snapshot + your memory context (sanitized)
4. **Model generates answer** — runs locally via LiteRT-LM (CPU, serialized)
5. **Numeric validation** — every Rupiah amount checked against snapshot; invalid = fallback to LocalAssistant
6. **You see the answer** — with source labels: "Data keuangan lokal, Model [name]"

**Always Available: LocalAssistant**
- Deterministic rule-based answers for balance, spending, budgets, goals, bills, insights
- Works with zero models installed
- Handles mutation requests by guiding you to the right screen
- Refuses non-finance topics (stocks, crypto, politics, etc.)

---

### 🧩 Cognitive Memory (Your Financial Context, Remembered)

**9 Memory Types**
- **Identity** — your name, preferences
- **Financial Fact** — "My salary is Rp 10M/month"
- **Episodic** — "Paid rent on the 1st"
- **Behavioral** — "I always overspend on dining out"
- **Goal** — "Saving for emergency fund"
- **Decision** — "Switched to manual tracking"
- **Relational** — "Joint account with partner"
- **Conversational** — facts from chat
- **Hypothesis** — tentative observations

**How Memory Works**
- **App events auto-captured** — budget set, goal created, bill paid, opening balance recorded
- **Conversation proposals** — AI extracts facts from chat; you approve/edit/reject before saving
- **Pinning** — keep critical memories at top of lists and in AI context
- **Retention** — auto-prune non-pinned memories after 30/90/365 days (or keep forever)
- **Evidence-backed** — every memory links to source (transaction, budget, bill, conversation)
- **Full control** — view, edit, delete, clear all from Memory Center

---

### ⚡ Proactive Intelligence (Insights That Find You)

**Deterministic Detectors** — no AI hallucination, pure Kotlin logic:

| Insight Type | Trigger | Priority |
|--------------|---------|----------|
| **Bill Due** | Due in 0–3 days | High |
| **Bill Overdue** | Past due date | Critical (P0) |
| **Budget Warning** | ≥ 80% utilized | Medium |
| **Budget Exceeded** | > 100% utilized | High |
| **Spending Anomaly** | ≥ 1.5× avg, ≥ Rp 100K delta, ≥ 3 months data | Medium |
| **Savings Milestone** | 25% / 50% / 75% / 100% progress | Medium |
| **Paid Without Transaction** | Bill marked paid but no linked expense | Critical (P0) |

**Smart Notification Policy**
- Master on/off switch
- Per-kind toggles (bills, budgets, spending, savings, personal)
- Quiet hours (default 21:00–08:00)
- Daily cap on ordinary notifications (default 2)
- Per-kind cooldown (default 6 hours)
- P0 critical alerts bypass quiet hours and caps
- Daily digest (once/day, separate allowance)
- Private lockscreen visibility — sensitive amounts hidden on public view

---

### 🔒 Privacy & Security (Built In, Not Bolted On)

| Layer | Implementation |
|-------|----------------|
| **Database** | SQLCipher (AES-256) — `poketa.db` encrypted at rest |
| **Key Management** | Random 32-byte passphrase wrapped by Android Keystore AES-256-GCM (non-exportable) |
| **Backups** | **POKB** encrypted format (PBKDF2-HMAC-SHA256, 120K iterations, AES-256-GCM) or plain JSON export with explicit warning |
| **Restore** | Full validation (schema, IDs, amounts, foreign keys) before atomic replace in single transaction |
| **Wipe** | "Delete all data" clears financial tables, memory, insights, preferences — keeps downloaded models separate |
| **Network** | `INTERNET` permission only for user-initiated model downloads from Hugging Face; `allowBackup=false`, `usesCleartextTraffic=false` |
| **Analytics** | None. Zero. No tracking, no crash reporting, no telemetry. |

---

## Screens

| Screen | Purpose |
|--------|---------|
| **Beranda (Dashboard)** | Balance, budgets, goals, bills, insights — your financial overview |
| **Transaksi** | Transaction list with search, filters, add/edit/delete |
| **Asisten** | Chat with AI, suggested prompts, memory proposals notice, model/memory links |
| **Rencana** | Segmented tabs: Anggaran (Budgets) / Tabungan (Savings) / Tagihan (Bills) |
| **Wawasan (Insights)** | Active insights sorted by priority, expandable evidence, feedback, dismiss |
| **Pusat Memori (Memory Center)** | Tabs: Memori (items), Usulan (proposals), Preferensi (settings) |
| **Model AI** | Device RAM, engine selector, model catalog with download/delete/use |
| **Pengaturan (Settings)** | Opening balance, notifications, sound/haptics, reduced motion, backup, about |

---

## Quick Start

### For Users
1. **Download** the latest release APK from [Releases](https://github.com/cikoo1309/Poketa/releases)
2. **Install** on Android 8.0+ (API 26+)
3. **Open** — no account creation, no login, no internet required
4. **Optional**: Set opening balance in Settings → Saldo Awal
5. **Optional**: Download an AI model in Settings → Model AI Lokal

### For Developers
```bash
# Clone the repository
git clone https://github.com/cikoo1309/Poketa.git
cd Poketa

# Build debug APK
./gradlew.bat :app:assembleDebug

# Run unit tests (JVM + Robolectric)
./gradlew.bat :app:testDebugUnitTest

# Run instrumented tests (requires device/emulator)
./gradlew.bat :app:connectedDebugAndroidTest

# Build release APK (R8 minify + resource shrink)
./gradlew.bat :app:assembleRelease
```

**Requirements**: JDK 17, Android SDK (compileSdk 37.2), Gradle 9.7.1 (wrapper included)

---

## Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                    UI Layer (Compose)                        │
│  Dashboard • Transactions • Assistant • Plans • Settings    │
└──────────────────────────┬──────────────────────────────────┘
                           │ StateFlow / Method Calls
                           ▼
┌─────────────────────────────────────────────────────────────┐
│                      AppContainer (DI)                       │
│  FinanceRepository • MemoryEngine • InsightService          │
│  ModelManager • LiteRtEngine • AssistantOrchestrator        │
│  ProactiveNotifier • BackupManager • CryptoManager          │
└──────────────────────────┬──────────────────────────────────┘
                           │
         ┌─────────────────┼─────────────────┐
         ▼                 ▼                 ▼
┌─────────────────┐ ┌───────────────┐ ┌─────────────────┐
│  Finance Core   │ │  Room +       │ │  AI Pipeline    │
│  (Pure Kotlin)  │ │  SQLCipher    │ │  (LiteRT-LM)    │
│                 │ │               │ │                 │
│ • Balances      │ │ • Transactions│ │ • Model Catalog │
│ • Budgets       │ │ • Budgets     │ │ • Download +    │
│ • Savings       │ │ • Goals       │ │   SHA-256       │
│ • Bills         │ │ • Bills       │ │ • Inference     │
│ • Anomalies     │ │ • Memory      │ │ • Validation    │
│ • Priorities    │ │ • Insights    │ │ • LocalAssistant│
└─────────────────┘ └───────────────┘ └─────────────────┘
```

**Core Principle**: Finance Core (pure Kotlin, zero Android deps) is the single source of numeric truth. AI never calculates — only phrases validated data.

---

## Tech Stack

| Layer | Technology |
|-------|------------|
| **Language** | Kotlin 2.1+ |
| **UI** | Jetpack Compose (Material 3), Compose BOM 2026.12.00 |
| **Architecture** | Manual DI (`AppContainer`), StateFlow, single-module `:app` |
| **Database** | Room 2.8.5 + SQLCipher 4.22.0 (16 entities, schema export enabled) |
| **Preferences** | DataStore Preferences 1.3.0 |
| **Background Work** | WorkManager 2.12.0 (6h periodic insight refresh) |
| **On-Device AI** | LiteRT-LM 0.21.0 (CPU backend, Mutex-serialized) |
| **Serialization** | Gson 2.14.0 (backup payloads) |
| **Crypto** | Android Keystore (AES-256-GCM), PBKDF2-HMAC-SHA256 (120K iterations) |
| **Build** | AGP 9.5.3, Gradle 9.7.1, KSP 2.3.15, R8 minify + shrink |
| **Testing** | JUnit 4, Robolectric 4.18.1, AndroidX Test, Compose UI Test, WorkManager Testing |

---

## License

MIT License — see [LICENSE](LICENSE) for details.

**Third-party licenses**: All AI models are downloaded from Hugging Face under their respective licenses (Apache-2.0 for Qwen3, Gemma). Model files are not included in this repository.

---

## Acknowledgments

- **LiteRT-LM team** — for making on-device LLM inference accessible on Android
- **SQLCipher** — for transparent database encryption
- **Jetpack Compose** — for a delightful declarative UI toolkit
- **Indonesian financial literacy community** — for inspiring a privacy-first local alternative

---

## Connect

- **Issues**: [GitHub Issues](https://github.com/cikoo1309/Poketa/issues) — bugs, feature requests, questions
- **Discussions**: [GitHub Discussions](https://github.com/cikoo1309/Poketa/discussions) — architecture, design, general chat
- **Security**: See [SECURITY.md](SECURITY.md) for responsible disclosure

---

**Star this repo** if you believe financial privacy shouldn't be optional. ⭐

> *Poketa — Your Financial Life, Understood.*