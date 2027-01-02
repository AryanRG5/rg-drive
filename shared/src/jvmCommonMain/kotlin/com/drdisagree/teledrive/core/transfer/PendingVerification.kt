package com.drdisagree.teledrive.core.transfer

import com.drdisagree.teledrive.domain.model.TransferStage

/**
 * H Drive pending verification.
 *
 * An upload that reached Telegram is not finished until the remote
 * copy is verified, but a copy that merely could not be read back
 * (weak network, the document or a byte range timing out) is not a
 * corrupt copy. Deleting it and uploading the whole file again is
 * what made a finished file start uploading from zero.
 *
 * So the three verdicts stay apart:
 *
 * - [UploadCheck.VERIFIED] — adopt the copy, mark it backed up.
 * - [UploadCheck.DAMAGED] — size or head/tail bytes do not match, or
 *   the source changed during the upload: delete the remote copy and
 *   let the retry upload the file again.
 * - [UploadCheck.UNVERIFIED] — keep the remote copy, never upload
 *   the file again, only verify again later.
 *
 * The pending record is the transfer row itself: the remote chat and
 * message id, the [TransferStage.VERIFYING] stage and the full size
 * transferred, with the expected size and content hash on the file
 * row. Split uploads keep their recorded parts the same way. All of
 * it is already in the database, so it survives an app restart with
 * no migration, and a retry verifies the copy Telegram already has
 * instead of sending a second one.
 */
object PendingVerification {

    /** Shown in the queue while a copy waits to be verified. English only. */
    const val MESSAGE = "Verification pending — will retry"

    /** Wait before verifying again; the network may need a moment. */
    const val RETRY_AFTER_SECONDS = 60

    enum class Action {
        /** Copy is good: mark backed up, delete any superseded copy. */
        ADOPT,

        /** Copy is corrupt: delete it, the retry uploads the file again. */
        DELETE_AND_REUPLOAD,

        /** Copy could not be read back: keep it, verify again later. */
        KEEP_AND_REVERIFY
    }

    fun actionFor(check: UploadCheck): Action = when (check) {
        UploadCheck.VERIFIED -> Action.ADOPT
        UploadCheck.DAMAGED -> Action.DELETE_AND_REUPLOAD
        UploadCheck.UNVERIFIED -> Action.KEEP_AND_REVERIFY
    }

    fun failedOutcome(): TransferOutcome.Failed = TransferOutcome.Failed(
        message = MESSAGE,
        retryAfterSeconds = RETRY_AFTER_SECONDS,
        verificationPending = true
    )
}
