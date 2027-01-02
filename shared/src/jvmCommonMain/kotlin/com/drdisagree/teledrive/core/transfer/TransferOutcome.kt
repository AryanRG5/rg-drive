package com.drdisagree.teledrive.core.transfer

sealed interface TransferOutcome {
    data object Completed : TransferOutcome
    data object Paused : TransferOutcome
    data object Canceled : TransferOutcome
    data class Failed(
        val message: String,
        val retryAfterSeconds: Int? = null,
        val damaged: Boolean = false,
        /**
         * The file is already on Telegram; only verifying that copy
         * is still owed. A retry must verify, never upload again.
         */
        val verificationPending: Boolean = false
    ) : TransferOutcome
}
