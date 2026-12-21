package com.poketa.app.ui

import com.poketa.app.core.model.TransactionType
import com.poketa.app.core.util.OpResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class TransactionSaveCoordinatorTest {
    private val date = LocalDate.of(2026, 12, 20)

    @Test
    fun newTransaction_ignoresSecondCallWhileFirstIsInFlight() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var addCalls = 0
        val events = mutableListOf<String>()
        val coordinator = TransactionSaveCoordinator(
            scope = CoroutineScope(Dispatchers.Unconfined),
            addTransaction = { _, _, _, _, _ ->
                addCalls++
                if (addCalls == 1) {
                    started.complete(Unit)
                    release.await()
                }
                OpResult.Success(1L)
            },
            updateTransaction = { _, _, _, _, _, _ -> OpResult.Success(Unit) },
            onSaved = { events += if (it) "saved-new" else "saved-edit" },
            onError = { events += "error:$it" },
            afterMutation = { events += "mutation" }
        )

        coordinator.save(
            null, TransactionType.EXPENSE, 10_000L, 1L, date, "kopi",
            onDone = { events += "done" }
        )
        started.await()
        coordinator.save(
            null, TransactionType.EXPENSE, 20_000L, 1L, date, "teh",
            onDone = { events += "done" }
        )
        assertEquals(1, addCalls)
        assertEquals(emptyList<String>(), events)

        release.complete(Unit)
        assertEquals(listOf("done", "saved-new", "mutation"), events)

        coordinator.save(
            null, TransactionType.EXPENSE, 30_000L, 1L, date, "roti",
            onDone = { events += "done" }
        )
        assertEquals(2, addCalls)
        assertEquals(listOf("done", "saved-new", "mutation", "done", "saved-new", "mutation"), events)
    }

    @Test
    fun failure_resetsGuardAndDoesNotRunSuccessCallbacks() = runBlocking {
        var addCalls = 0
        val events = mutableListOf<String>()
        val coordinator = TransactionSaveCoordinator(
            scope = CoroutineScope(Dispatchers.Unconfined),
            addTransaction = { _, _, _, _, _ ->
                addCalls++
                OpResult.Failure("Nominal harus lebih dari 0")
            },
            updateTransaction = { _, _, _, _, _, _ -> OpResult.Success(Unit) },
            onSaved = { events += "saved" },
            onError = { events += "error:$it" },
            afterMutation = { events += "mutation" }
        )

        coordinator.save(
            null, TransactionType.EXPENSE, 0L, 1L, date, null,
            onDone = { events += "done" }
        )
        assertEquals(1, addCalls)
        assertEquals(listOf("error:Nominal harus lebih dari 0"), events)

        coordinator.save(
            null, TransactionType.EXPENSE, 10_000L, 1L, date, null,
            onDone = { events += "done" }
        )
        assertEquals(2, addCalls)
    }

    @Test
    fun editUpdate_bypassesNewTransactionGuardAndUsesEditMessage() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var addCalls = 0
        var updateCalls = 0
        var updatedId: Long? = null
        val events = mutableListOf<String>()
        val coordinator = TransactionSaveCoordinator(
            scope = CoroutineScope(Dispatchers.Unconfined),
            addTransaction = { _, _, _, _, _ ->
                addCalls++
                started.complete(Unit)
                release.await()
                OpResult.Success(1L)
            },
            updateTransaction = { id, _, _, _, _, _ ->
                updateCalls++
                updatedId = id
                OpResult.Success(Unit)
            },
            onSaved = { events += if (it) "saved-new" else "saved-edit" },
            onError = { events += "error:$it" },
            afterMutation = { events += "mutation" }
        )

        coordinator.save(
            null, TransactionType.EXPENSE, 10_000L, 1L, date, "kopi",
            onDone = { events += "done-new" }
        )
        started.await()
        coordinator.save(
            7L, TransactionType.EXPENSE, 15_000L, 1L, date, "kopi edit",
            onDone = { events += "done-edit" }
        )
        assertEquals(1, updateCalls)
        assertEquals(7L, updatedId)
        assertEquals(listOf("done-edit", "saved-edit", "mutation"), events)

        coordinator.save(
            null, TransactionType.EXPENSE, 20_000L, 1L, date, "teh",
            onDone = { events += "done-ignored" }
        )
        assertEquals(1, addCalls)

        release.complete(Unit)
        assertEquals(1, addCalls)
        assertEquals(listOf("done-edit", "saved-edit", "mutation", "done-new", "saved-new", "mutation"), events)
    }

    @Test
    fun exception_resetsGuardSoLaterSaveCanProceed() = runBlocking {
        val exceptions = mutableListOf<Throwable>()
        val scope = CoroutineScope(
            SupervisorJob() + Dispatchers.Unconfined + CoroutineExceptionHandler { _, throwable -> exceptions += throwable }
        )
        var addCalls = 0
        val coordinator = TransactionSaveCoordinator(
            scope = scope,
            addTransaction = { _, _, _, _, _ ->
                addCalls++
                if (addCalls == 1) throw IllegalStateException("boom")
                OpResult.Success(1L)
            },
            updateTransaction = { _, _, _, _, _, _ -> OpResult.Success(Unit) },
            onSaved = {},
            onError = {},
            afterMutation = {}
        )

        coordinator.save(null, TransactionType.EXPENSE, 10_000L, 1L, date, null)
        assertEquals(1, addCalls)
        assertEquals(1, exceptions.size)
        assertEquals("boom", exceptions.single().message)

        coordinator.save(null, TransactionType.EXPENSE, 20_000L, 1L, date, null)
        assertEquals(2, addCalls)
        assertEquals(1, exceptions.size)
    }
}
