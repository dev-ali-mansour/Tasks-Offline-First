package dev.alimansour.tasks.domain.error

/**
 * Error triage model (Slide 18):
 * - Transient failures (network unavailable, timeout, 5xx) trigger WorkManager retry + backoff.
 * - Permanent failures (4xx validation/rejection) mark the row FAILED instead of retrying forever.
 */
sealed interface SyncError {
    data object NetworkUnavailable : SyncError
    data object Timeout : SyncError
    data class ServerError(val code: Int, val message: String) : SyncError
    data class Rejected(val code: Int, val reason: String) : SyncError
}

sealed interface RemoteResult<out T> {
    data class Success<out T>(val data: T) : RemoteResult<T>
    data class Failure(val error: SyncError) : RemoteResult<Nothing>
}

sealed interface SyncOutcome {
    data class Completed(val pushedCount: Int, val pulledCount: Int, val failedCount: Int) : SyncOutcome
    data class RetryableFailure(val reason: SyncError) : SyncOutcome
}
