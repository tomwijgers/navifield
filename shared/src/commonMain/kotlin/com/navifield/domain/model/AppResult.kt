package com.navifield.domain.model

/**
 * Canonical fallible return type for repository and service operations.
 */
sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>

    data class Failure(val error: DomainError) : AppResult<Nothing>
}

/**
 * Returns the encapsulated value if this result is [AppResult.Success], or `null` otherwise.
 */
fun <T> AppResult<T>.getOrNull(): T? =
    when (this) {
        is AppResult.Success -> value
        is AppResult.Failure -> null
    }

/**
 * Returns the encapsulated [DomainError] if this result is [AppResult.Failure], or `null` otherwise.
 */
fun <T> AppResult<T>.errorOrNull(): DomainError? =
    when (this) {
        is AppResult.Success -> null
        is AppResult.Failure -> error
    }

/**
 * Transforms a [AppResult.Success] value while preserving any [AppResult.Failure].
 */
inline fun <T, R> AppResult<T>.map(transform: (T) -> R): AppResult<R> =
    when (this) {
        is AppResult.Success -> AppResult.Success(transform(value))
        is AppResult.Failure -> this
    }

/**
 * Chains another fallible operation on [AppResult.Success] while short-circuiting [AppResult.Failure].
 */
inline fun <T, R> AppResult<T>.flatMap(transform: (T) -> AppResult<R>): AppResult<R> =
    when (this) {
        is AppResult.Success -> transform(value)
        is AppResult.Failure -> this
    }

/**
 * Reduces both [AppResult.Success] and [AppResult.Failure] into a single value.
 */
inline fun <T, R> AppResult<T>.fold(
    onSuccess: (T) -> R,
    onFailure: (DomainError) -> R,
): R =
    when (this) {
        is AppResult.Success -> onSuccess(value)
        is AppResult.Failure -> onFailure(error)
    }
