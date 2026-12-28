package com.drdisagree.teledrive.core.telegram

/**
 * Compatibility facade for older call sites. All routing rules live in
 * [RgFileRouting]; there are exactly six category topics.
 */
object DriveCategories {
    val ALL: List<String> get() = RgFileRouting.TOPICS

    fun emojiFor(category: String): String = RgFileRouting.emojiFor(category)

    fun nameFor(fileName: String, mimeType: String): String =
        RgFileRouting.nameFor(fileName, mimeType)
}
