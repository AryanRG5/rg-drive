package com.drdisagree.teledrive.core.backup

/**
 * RG Drive Backup Start Date/Time: pure decision logic, alag file.
 *
 * User ek date/time chunta hai (masalan 26 Feb 2025); backup scan me us se
 * pehle ki files skip ho jati hain, chahe saare folders select hon. Ye sirf
 * backup scan par lagta hai — manual upload is se mutasir nahi hota, aur
 * skip hui file phone se delete nahi hoti.
 */
object BackupStartDateFilter {

    /**
     * True jab file backup se skip honi chahiye.
     *
     * @param fileModifiedAtMs file ki last-modified date/time (epoch ms)
     * @param startAtMs chuni hui start date/time (epoch ms); 0 ya kam = off
     */
    fun shouldSkip(fileModifiedAtMs: Long, startAtMs: Long): Boolean {
        if (startAtMs <= 0L) return false
        // Date maloom nahi (kuch files par 0 aata hai): skip karne se file
        // hamesha ke liye backup se reh sakti hai, is liye allow karo.
        if (fileModifiedAtMs <= 0L) return false
        return fileModifiedAtMs < startAtMs
    }
}
