package com.poketa.app.data.backup

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializer
import com.google.gson.JsonPrimitive
import com.google.gson.JsonSerializer
import com.poketa.app.core.model.AccountEntity
import com.poketa.app.core.model.BillEntity
import com.poketa.app.core.model.BillOccurrenceEntity
import com.poketa.app.core.model.BudgetEntity
import com.poketa.app.core.model.CategoryEntity
import com.poketa.app.core.model.GoalContributionEntity
import com.poketa.app.core.model.InsightEntity
import com.poketa.app.core.model.MemoryEventEntity
import com.poketa.app.core.model.MemoryEvidenceEntity
import com.poketa.app.core.model.MemoryItemEntity
import com.poketa.app.core.model.MemoryPreferenceEntity
import com.poketa.app.core.model.MemoryProposalEntity
import com.poketa.app.core.model.MemoryRelationEntity
import com.poketa.app.core.model.MemorySummaryEntity
import com.poketa.app.core.model.SavingsGoalEntity
import com.poketa.app.core.model.TransactionEntity
import java.time.Instant
import java.time.LocalDate

data class BackupPayload(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val exportedAtEpochMillis: Long = 0L,
    val account: AccountEntity? = null,
    val categories: List<CategoryEntity>? = null,
    val transactions: List<TransactionEntity>? = null,
    val budgets: List<BudgetEntity>? = null,
    val goals: List<SavingsGoalEntity>? = null,
    val contributions: List<GoalContributionEntity>? = null,
    val bills: List<BillEntity>? = null,
    val occurrences: List<BillOccurrenceEntity>? = null,
    val insights: List<InsightEntity>? = null,
    val memoryItems: List<MemoryItemEntity>? = null,
    val memoryEvidence: List<MemoryEvidenceEntity>? = null,
    val memoryProposals: List<MemoryProposalEntity>? = null,
    val memoryEvents: List<MemoryEventEntity>? = null,
    val memoryPreferences: MemoryPreferenceEntity? = null,
    val memorySummaries: List<MemorySummaryEntity>? = null,
    val memoryRelations: List<MemoryRelationEntity>? = null
) {
    companion object {
        const val FORMAT = "poketa-backup"
        const val VERSION = 1
    }
}

object BackupJson {
    fun gson(): Gson = GsonBuilder()
        .registerTypeAdapter(Instant::class.java, InstantEpochMillisAdapter())
        .registerTypeAdapter(LocalDate::class.java, LocalDateEpochDayAdapter())
        .setPrettyPrinting()
        .create()

    private class InstantEpochMillisAdapter : JsonSerializer<Instant>, JsonDeserializer<Instant> {
        override fun serialize(src: Instant, type: java.lang.reflect.Type, context: com.google.gson.JsonSerializationContext) =
            JsonPrimitive(src.toEpochMilli())

        override fun deserialize(json: com.google.gson.JsonElement, type: java.lang.reflect.Type, context: com.google.gson.JsonDeserializationContext): Instant =
            Instant.ofEpochMilli(json.asJsonPrimitive.asLong)
    }

    private class LocalDateEpochDayAdapter : JsonSerializer<LocalDate>, JsonDeserializer<LocalDate> {
        override fun serialize(src: LocalDate, type: java.lang.reflect.Type, context: com.google.gson.JsonSerializationContext) =
            JsonPrimitive(src.toEpochDay())

        override fun deserialize(json: com.google.gson.JsonElement, type: java.lang.reflect.Type, context: com.google.gson.JsonDeserializationContext): LocalDate {
            return LocalDate.ofEpochDay(json.asJsonPrimitive.asLong)
        }
    }
}
