package com.drdisagree.teledrive.core.transfer

interface BackupResumeScheduler {
    /**
     * Wake the transfer queue once the hold conditions clear. [delayMinutes] is the wait until
     * the backup timer window opens (0 when the hold is not about time).
     */
    fun resumeWhen(chargingOnly: Boolean, wifiOnly: Boolean, delayMinutes: Long = 0)
}
