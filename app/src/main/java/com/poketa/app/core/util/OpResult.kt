package com.poketa.app.core.util

sealed interface OpResult<out T> {
    data class Success<T>(val data: T) : OpResult<T>
    data class Failure(val message: String) : OpResult<Nothing>
}
