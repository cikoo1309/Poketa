package com.poketa.app.ui

import com.poketa.app.core.model.TransactionType
import com.poketa.app.core.util.OpResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate

class TransactionSaveCoordinator(
    private val scope: CoroutineScope,
    private val addTransaction: suspend (TransactionType, Long, Long?, LocalDate, String?) -> OpResult<*>,
    private val updateTransaction: suspend (Long, TransactionType, Long, Long?, LocalDate, String?) -> OpResult<*>,
    private val onSaved: (Boolean) -> Unit,
    private val onError: (String) -> Unit,
    private val afterMutation: () -> Unit
) {
    private var newTransactionInFlight = false

    fun save(
        editId: Long?,
        type: TransactionType,
        amount: Long,
        categoryId: Long?,
        date: LocalDate,
        description: String?,
        onDone: () -> Unit = {}
    ) {
        if (editId == null) {
            if (newTransactionInFlight) return
            newTransactionInFlight = true
        }
        scope.launch {
            try {
                val result = if (editId == null) {
                    addTransaction(type, amount, categoryId, date, description)
                } else {
                    updateTransaction(editId, type, amount, categoryId, date, description)
                }
                when (result) {
                    is OpResult.Success -> {
                        onDone()
                        onSaved(editId == null)
                        afterMutation()
                    }
                    is OpResult.Failure -> onError(result.message)
                }
            } finally {
                if (editId == null) newTransactionInFlight = false
            }
        }
    }
}
