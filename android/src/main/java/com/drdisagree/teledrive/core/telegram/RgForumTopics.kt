package com.drdisagree.teledrive.core.telegram

import com.drdisagree.teledrive.core.common.SafeLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.drinkless.tdlib.TdApi

/**
 * RG Drive forum setup: one private forum supergroup with exactly the six
 * category topics from [RgFileRouting.TOPICS] (plus Telegram's built-in
 * General topic, which user files never use).
 *
 * Topic functions are built by reflection and fields are set by name, because
 * the bundled TDLib version's topic API shape differs from newer versions
 * (for example `messageThreadId: Long` vs `forumTopicId: Int`, and extra
 * boolean fields on toggle/create functions). Setting named fields avoids
 * guessing constructor argument order for those functions.
 *
 * Failures are never swallowed and never fall back to a channel or General:
 * they throw a [TelegramException] carrying the real Telegram error plus
 * guided manual setup steps.
 */
class RgForumTopics(
    private val store: RgForumTopicStore,
    private val send: suspend (TdApi.Function<*>) -> TdApi.Object,
    private val pacedSend: suspend (TdApi.Function<*>) -> TdApi.Object
) {
    data class ChatKind(
        val chatId: Long,
        val title: String,
        val supergroupId: Long?,
        val isChannel: Boolean,
        val isForum: Boolean?,
        val isCreator: Boolean,
        val isPrivate: Boolean
    ) {
        val isSupergroup: Boolean get() = supergroupId != null
        val isGroup: Boolean get() = isSupergroup && !isChannel
    }

    data class TopicInfo(
        val name: String,
        val id: Long,
        val isGeneral: Boolean,
        val isClosed: Boolean,
        val isHidden: Boolean
    )

    private data class VerifiedTopics(val ids: Map<String, Long>, val verifiedAtMs: Long)

    private val mutex = Mutex()
    private val verifiedByChat = mutableMapOf<Long, VerifiedTopics>()

    /**
     * Creates the one RG Drive forum supergroup and its six topics.
     *
     * Verified constructor order for the bundled TDLib (1.8.56,
     * `com.github.tdlibx:td`): `CreateNewSupergroupChat(title, isForum,
     * isChannel, description, location, messageAutoDeleteTime, forImport)`.
     * The request fields are checked again before sending, and the returned
     * chat is verified to be a non-channel forum group with all topics before
     * this returns. On any failure it throws; it never claims success and
     * never substitutes a channel.
     */
    suspend fun createForumGroup(title: String, description: String): TdApi.Chat {
        val request = TdApi.CreateNewSupergroupChat(
            title,
            false, // isForum: pehle plain supergroup, forum ensure() toggle karega
            false, // isChannel: channel NAHI (dono false = native order jo bhi ho, channel nahi banta)
            description,
            null, // location: ordinary supergroup
            0, // messageAutoDeleteTime: off
            false // forImport
        )
        check(!request.isForum && !request.isChannel) {
            "CreateNewSupergroupChat request ghalat bana: isForum=${request.isForum}, isChannel=${request.isChannel}"
        }
        val chat = try {
            pacedSend(request) as? TdApi.Chat
                ?: throw TelegramException(500, "Telegram ne group create karke chat wapas nahi bheja")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw guided(
                action = "RG Drive forum group auto-create nahi ho saka",
                realError = e,
                extra = "Retry se pehle Telegram me check kar lo ke '$title' group ban to nahi gaya; " +
                    "agar ban gaya hai to naya group mat banao, usi ko select karo taake duplicate group na bane."
            )
        }
        try {
            val kind = chatKind(chat.id)
            if (!kind.isGroup) {
                throw TelegramException(
                    500,
                    "Telegram ne forum group ke bajaye ${if (kind.isChannel) "channel" else "ghair-supergroup chat"} " +
                        "banaya (chatId=${chat.id}, title='${chat.title}')"
                )
            }
            // ensure() turns Topics on if needed, creates/verifies the six
            // topics, and throws a guided error if it cannot.
            ensure(chat.id, forceVerify = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw guided(
                action = "Group ban gaya hai lekin forum topics setup mukammal nahi hua",
                realError = e,
                extra = "Bana hua group: '${chat.title}' (chatId=${chat.id}). Naya group dobara mat banao; " +
                    "isi group me manual steps mukammal karke RG Drive me isi ko select karo."
            )
        }
        SafeLog.d(TAG, "Created and verified RG Drive forum group #${chat.id}")
        return chat
    }

    /** Kind of a chat, for drive discovery/selection. Throws the real error. */
    suspend fun chatKind(chatId: Long): ChatKind {
        val chat = send(TdApi.GetChat(chatId)) as? TdApi.Chat
            ?: throw TelegramException(500, "Telegram ne chat ki maloomat wapas nahi bheji")
        val type = chat.type as? TdApi.ChatTypeSupergroup
            ?: return ChatKind(
                chatId = chatId,
                title = chat.title.orEmpty(),
                supergroupId = null,
                isChannel = false,
                isForum = null,
                isCreator = false,
                isPrivate = false
            )
        val supergroup = send(TdApi.GetSupergroup(type.supergroupId)) as? TdApi.Supergroup
            ?: throw TelegramException(500, "Telegram ne supergroup ki maloomat wapas nahi bheji")
        return ChatKind(
            chatId = chatId,
            title = chat.title.orEmpty(),
            supergroupId = type.supergroupId,
            isChannel = type.isChannel,
            isForum = supergroup.fieldBoolean("isForum"),
            isCreator = supergroup.status is TdApi.ChatMemberStatusCreator,
            isPrivate = supergroup.usernames?.activeUsernames.isNullOrEmpty()
        )
    }

    /**
     * Ensures the six category topics exist in [chatId] and returns their IDs.
     * Existing topics are reused (duplicate detection is trimmed and
     * case-insensitive; an exact-name topic wins, then the lowest ID), only
     * missing topics are created, and the final live list is verified before
     * the IDs are persisted. Throws a guided error on any failure.
     */
    suspend fun ensure(chatId: Long, forceVerify: Boolean = false): Map<String, Long> =
        mutex.withLock { ensureLocked(chatId, forceVerify) }

    /**
     * Best-effort ensure for read/sync paths: a transient topic failure must
     * not block reading existing files. It is logged here; the upload gate
     * ([validateUploadDrive]/[topicFor]) still throws the guided error
     * before any file is sent. Cancellation always propagates.
     */
    suspend fun ensureBestEffort(chatId: Long, label: String) {
        try {
            ensure(chatId, forceVerify = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SafeLog.w(TAG, "Forum topics ensure failed for $label drive #$chatId: ${e.message}")
        }
    }

    /** Upload gate: a channel or a group without verified topics cannot upload. */
    suspend fun validateUploadDrive(chatId: Long) {
        ensure(chatId, forceVerify = true)
    }

    /**
     * Resolves a category name to a [TdApi.MessageTopic] for SendMessage,
     * ensuring all topics first. Legacy category names fold into Other Files.
     */
    suspend fun topicFor(chatId: Long, name: String): TdApi.MessageTopic {
        val canonical = RgFileRouting.canonicalTopicName(name)
            ?: throw guided(
                action = "Category '$name' RG Drive ki 6 categories me nahi hai, upload rok diya gaya hai",
                realError = null
            )
        val id = ensure(chatId)[canonical]
            ?: throw guided(
                action = "Category '$canonical' ka topic verify nahi ho saka, upload rok diya gaya hai",
                realError = null
            )
        return messageTopicForum(id)
    }

    /**
     * Internal system documents (folder state, index, key backup, APK icons)
     * deliberately live in General. This still verifies the forum group and
     * its six topics first, so internal uploads never fall back to a channel.
     */
    suspend fun ensureForInternalGeneral(chatId: Long) {
        ensure(chatId)
    }

    /** Live topic list (all topics, including General and legacy topics). */
    suspend fun listTopics(chatId: Long): List<TopicInfo> =
        mutex.withLock { listTopicsLocked(chatId) }

    /**
     * Topic ID -> name for mapping synced messages. General is excluded so
     * General files keep a null topic. Falls back to the persisted cache when
     * the live list cannot be read.
     */
    suspend fun topicNames(chatId: Long): Map<Long, String> {
        val live = try {
            listTopics(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SafeLog.w(TAG, "Topic list read failed, using persisted cache: ${e.message}")
            emptyList()
        }
        if (live.isNotEmpty()) {
            return live.filterNot { it.isGeneral }.associate { it.id to it.name }
        }
        val cached = verifiedByChat[chatId]?.ids ?: loadPersisted(chatId)
        return cached.entries.associate { (name, id) -> id to name }
    }

    /** Forum topic ID of a message, or null for General/thread/non-topic messages. */
    fun messageTopicId(message: TdApi.Message): Long? {
        val topic = runCatching { message.javaClass.getField("topicId").get(message) }
            .getOrNull() ?: return null
        if (topic.javaClass.simpleName != "MessageTopicForum") return null
        return topic.fieldLong("forumTopicId") ?: topic.fieldLong("messageThreadId")
    }

    suspend fun forget(chatId: Long) {
        mutex.withLock { verifiedByChat.remove(chatId) }
        try {
            store.forget(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SafeLog.w(TAG, "Persisted topic cache clear failed: ${e.message}")
        }
    }

    private suspend fun ensureLocked(chatId: Long, forceVerify: Boolean): Map<String, Long> {
        if (!forceVerify) {
            verifiedByChat[chatId]?.let { verified ->
                val fresh = System.currentTimeMillis() - verified.verifiedAtMs < VERIFY_TTL_MS
                if (fresh && verified.ids.keys.containsAll(RgFileRouting.TOPICS)) {
                    return verified.ids
                }
            }
        }

        val kind = try {
            chatKind(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: TelegramException) {
            throw guided("Drive group check nahi ho saka, upload rok diya gaya hai", e)
        }
        if (!kind.isSupergroup) {
            throw guided(
                action = "Ye drive supergroup nahi hai (chatId=$chatId, title='${kind.title}'), " +
                    "categories nahi ban sakti aur upload rok diya gaya hai",
                realError = null
            )
        }
        if (kind.isChannel) {
            throw guided(
                action = "Ye channel hai, forum group nahi (chatId=$chatId, title='${kind.title}'). " +
                    "Channel me categories/topics nahi banti, is liye upload channel ya General me nahi bheja gaya",
                realError = null
            )
        }
        if (!kind.isPrivate) {
            throw guided(
                action = "Ye group public hai (chatId=$chatId, title='${kind.title}'). " +
                    "RG Drive ke liye apna private forum group chahiye, upload rok diya gaya hai",
                realError = null
            )
        }

        var topics = listOrEnableForum(kind)
        var selected = selectCategoryTopics(topics)
        val failures = mutableListOf<String>()

        for (name in RgFileRouting.TOPICS) {
            if (selected.containsKey(name)) continue
            // Re-list immediately before creating so a topic created on
            // another device in the meantime is reused, not duplicated.
            topics = try {
                listTopicsLocked(chatId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failures += "$name: topic list dobara nahi parhi ja saki (${e.message})"
                continue
            }
            selected = selectCategoryTopics(topics)
            if (selected.containsKey(name)) continue
            try {
                createTopic(chatId, name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The create may still have landed; only record a failure if
                // the topic is genuinely absent on a fresh list.
                val after = try {
                    listTopicsLocked(chatId)
                } catch (listError: CancellationException) {
                    throw listError
                } catch (_: Exception) {
                    emptyList()
                }
                if (selectCategoryTopics(after).containsKey(name)) {
                    topics = after
                    selected = selectCategoryTopics(after)
                } else {
                    failures += "$name: ${e.message}"
                }
            }
        }

        topics = try {
            listTopicsLocked(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: TelegramException) {
            throw guided("Topics banane ke baad final list verify nahi ho saki, upload rok diya gaya hai", e)
        }
        selected = selectCategoryTopics(topics)
        val missing = RgFileRouting.TOPICS.filter { it !in selected }
        if (missing.isNotEmpty()) {
            throw guided(
                action = "Ye category topics nahi ban sake: ${missing.joinToString()}. Upload rok diya gaya hai",
                realError = null,
                extra = failures.takeIf { it.isNotEmpty() }
                    ?.joinToString(prefix = "Asal errors: ", separator = "; ")
            )
        }

        // A closed category topic would reject uploads; reopen it. Create
        // failures recorded above are stale once the final list verifies, so
        // only reopen failures can still fail the setup here.
        val reopenFailures = mutableListOf<String>()
        val closed = topics.filter { topic ->
            topic.isClosed && selected.values.contains(topic.id)
        }
        for (topic in closed) {
            try {
                reopenTopic(chatId, topic.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reopenFailures += "${topic.name}: band topic dobara nahi khul saka (${e.message})"
            }
        }
        if (reopenFailures.isNotEmpty()) {
            throw guided(
                action = "Forum topics mukammal verify nahi hue, upload rok diya gaya hai",
                realError = null,
                extra = "Asal errors: ${reopenFailures.joinToString(separator = "; ")}"
            )
        }

        val ids = RgFileRouting.TOPICS.associateWith { selected.getValue(it) }
        verifiedByChat[chatId] = VerifiedTopics(ids, System.currentTimeMillis())
        try {
            store.save(chatId, ids)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Live IDs are verified; a cache-write failure must not block the
            // upload, but it is logged rather than silently ignored.
            SafeLog.w(TAG, "Persisted topic cache save failed: ${e.message}")
        }
        return ids
    }

    private suspend fun listOrEnableForum(kind: ChatKind): List<TopicInfo> {
        // A non-forum group may answer GetForumTopics with an empty list
        // instead of an error, so a known isForum=false is enabled first.
        if (kind.isForum == false) {
            enableForumOrThrow(kind, listError = null)
            return listAfterEnable(kind)
        }
        try {
            val topics = listTopicsLocked(kind.chatId)
            if (topics.isNotEmpty() || kind.isForum == true) return topics
            // isForum unknown and no topics visible: try enabling, then re-list.
            enableForumOrThrow(kind, listError = null)
            return listAfterEnable(kind)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e.message?.contains("Manual tareeqa:") == true) throw e
            if (kind.isForum == true) {
                throw guided("Forum topics ki list nahi parhi ja saki, upload rok diya gaya hai", e)
            }
            enableForumOrThrow(kind, listError = e)
            return listAfterEnable(kind)
        }
    }

    private suspend fun enableForumOrThrow(kind: ChatKind, listError: Throwable?) {
        try {
            enableForum(kind.supergroupId!!)
        } catch (e: CancellationException) {
            throw e
        } catch (toggleError: Exception) {
            throw guided(
                action = "Group me Topics (forum) auto-on nahi ho saka, upload rok diya gaya hai",
                realError = toggleError,
                extra = listError?.let { "Topic list ka error: ${it.message}" }
            )
        }
    }

    private suspend fun listAfterEnable(kind: ChatKind): List<TopicInfo> = try {
        listTopicsLocked(kind.chatId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw guided(
            action = "Topics on karne ke baad bhi topic list nahi parhi ja saki, upload rok diya gaya hai",
            realError = e
        )
    }

    private suspend fun enableForum(supergroupId: Long) {
        val function = newFunction(
            "ToggleSupergroupIsForum",
            mapOf(
                "supergroupId" to supergroupId,
                "isForum" to true,
                "hasForumTabs" to false,
                "hasForumSidebar" to false,
                "hasHiddenMembers" to false
            ),
            requiredFields = setOf("supergroupId", "isForum")
        )
        pacedSend(function)
    }

    private suspend fun createTopic(chatId: Long, name: String) {
        val icon = newObject(
            "ForumTopicIcon",
            mapOf(
                "color" to (TOPIC_COLORS[name] ?: DEFAULT_TOPIC_COLOR),
                "customEmojiId" to 0L
            )
        )
        val function = newFunction(
            "CreateForumTopic",
            mapOf(
                "chatId" to chatId,
                "name" to name,
                "isNameImplicit" to false,
                "icon" to icon
            ),
            requiredFields = setOf("chatId", "name", "icon")
        )
        pacedSend(function)
    }

    private suspend fun reopenTopic(chatId: Long, topicId: Long) {
        val function = newFunction(
            "ToggleForumTopicIsClosed",
            mapOf(
                "chatId" to chatId,
                "forumTopicId" to topicId,
                "messageThreadId" to topicId,
                "isClosed" to false
            ),
            requiredFields = setOf("chatId", "isClosed")
        )
        pacedSend(function)
    }

    private suspend fun listTopicsLocked(chatId: Long): List<TopicInfo> {
        val all = LinkedHashMap<Long, TopicInfo>()
        var offsetDate = 0
        var offsetMessageId = 0L
        var offsetTopicId = 0L
        repeat(MAX_TOPIC_PAGES) {
            val function = newFunction(
                "GetForumTopics",
                mapOf(
                    "chatId" to chatId,
                    "query" to "",
                    "iconCustomEmojiId" to 0L,
                    "excludeOpen" to false,
                    "excludeClosed" to false,
                    "offsetDate" to offsetDate,
                    "offsetMessageId" to offsetMessageId,
                    "offsetMessageThreadId" to offsetTopicId,
                    "offsetForumTopicId" to offsetTopicId,
                    "limit" to TOPIC_PAGE_LIMIT
                ),
                requiredFields = setOf("chatId", "limit")
            )
            val result = send(function)
            val topics = (result.fieldValue("topics") as? Array<*>).orEmpty()
            if (topics.isEmpty()) return all.values.toList()
            topics.mapNotNull { it?.let(::parseTopic) }
                .forEach { topic -> all.putIfAbsent(topic.id, topic) }
            val nextDate = result.fieldLong("nextOffsetDate")?.toInt() ?: 0
            val nextMessageId = result.fieldLong("nextOffsetMessageId") ?: 0L
            val nextTopicId = result.fieldLong("nextOffsetForumTopicId")
                ?: result.fieldLong("nextOffsetMessageThreadId") ?: 0L
            if (nextDate == 0 && nextMessageId == 0L && nextTopicId == 0L) {
                return all.values.toList()
            }
            if (nextDate == offsetDate && nextMessageId == offsetMessageId &&
                nextTopicId == offsetTopicId
            ) {
                return all.values.toList()
            }
            offsetDate = nextDate
            offsetMessageId = nextMessageId
            offsetTopicId = nextTopicId
        }
        return all.values.toList()
    }

    private fun parseTopic(topic: Any): TopicInfo? {
        val info = topic.fieldValue("info") ?: topic
        val name = info.fieldString("name") ?: return null
        val id = info.fieldLong("forumTopicId")
            ?: info.fieldLong("messageThreadId")
            ?: return null
        if (id == 0L) return null
        val isGeneral = info.fieldBoolean("isGeneral") == true ||
            (id == GENERAL_TOPIC_ID && RgFileRouting.normalizeTopicName(name) == "general")
        return TopicInfo(
            name = name,
            id = id,
            isGeneral = isGeneral,
            isClosed = info.fieldBoolean("isClosed") == true,
            isHidden = info.fieldBoolean("isHidden") == true
        )
    }

    /**
     * Duplicate detection: trimmed/case-insensitive name match, General and
     * legacy topics excluded, exact-name topic preferred, then lowest ID.
     * Existing topics are always reused; a second topic is never created for
     * a category that already has one.
     */
    private fun selectCategoryTopics(topics: List<TopicInfo>): Map<String, Long> {
        val byNormalizedName = topics
            .filterNot { it.isGeneral }
            .groupBy { RgFileRouting.normalizeTopicName(it.name) }
        return RgFileRouting.TOPICS.mapNotNull { category ->
            val candidates = byNormalizedName[RgFileRouting.normalizeTopicName(category)]
                .orEmpty()
            val chosen = candidates.minWithOrNull(
                compareBy<TopicInfo> { if (it.name == category) 0 else 1 }
                    .thenBy { it.id }
            ) ?: return@mapNotNull null
            category to chosen.id
        }.toMap()
    }

    private fun messageTopicForum(topicId: Long): TdApi.MessageTopic {
        val topic = newObject(
            "MessageTopicForum",
            mapOf(
                "forumTopicId" to topicId,
                "messageThreadId" to topicId
            )
        )
        val readBack = topic.fieldLong("forumTopicId") ?: topic.fieldLong("messageThreadId")
        if (readBack != topicId) {
            throw guided(
                action = "Topic ID $topicId SendMessage ke liye set nahi ho saka, upload rok diya gaya hai",
                realError = null
            )
        }
        return topic as? TdApi.MessageTopic
            ?: throw guided(
                action = "MessageTopicForum is TDLib version me nahi mila, upload rok diya gaya hai",
                realError = null
            )
    }

    private suspend fun loadPersisted(chatId: Long): Map<String, Long> = try {
        store.load(chatId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SafeLog.w(TAG, "Persisted topic cache load failed: ${e.message}")
        emptyMap()
    }

    private fun guided(action: String, realError: Throwable?, extra: String? = null): TelegramException {
        val code = (realError as? TelegramException)?.code ?: 500
        val message = buildString {
            append(action).append('.')
            if (realError != null) {
                append("\nAsal Telegram error: ")
                if (realError is TelegramException) append("[${realError.code}] ")
                append(realError.message ?: realError.javaClass.simpleName)
            }
            if (!extra.isNullOrBlank()) append('\n').append(extra)
            if (realError?.message?.contains("Manual tareeqa:") != true) {
                append('\n').append(MANUAL_STEPS)
            }
        }
        SafeLog.w(TAG, message)
        return TelegramException(code, message, (realError as? TelegramException)?.retryAfterSeconds)
    }

    // ---- Reflection helpers: named fields, converted to the field's type ----

    private fun tdClass(name: String): Class<*> =
        Class.forName("org.drinkless.tdlib.TdApi\$$name")

    private fun newObject(name: String, fields: Map<String, Any?>): Any {
        val instance = tdClass(name).getDeclaredConstructor().newInstance()
        fields.forEach { (field, value) -> instance.setField(field, value) }
        return instance
    }

    private fun newFunction(
        name: String,
        fields: Map<String, Any?>,
        requiredFields: Set<String>
    ): TdApi.Function<*> {
        val instance = tdClass(name).getDeclaredConstructor().newInstance()
        fields.forEach { (field, value) ->
            val set = instance.setField(field, value)
            if (!set && field in requiredFields) {
                throw TelegramException(
                    500,
                    "Is TDLib version me $name.$field field nahi mila; forum setup aage nahi barh sakta"
                )
            }
        }
        @Suppress("UNCHECKED_CAST")
        return instance as TdApi.Function<*>
    }

    private fun Any.setField(name: String, value: Any?): Boolean = runCatching {
        val field = javaClass.getField(name)
        val converted: Any? = when {
            value == null -> null
            field.type == Integer.TYPE || field.type == Integer::class.java ->
                (value as Number).toInt()
            field.type == java.lang.Long.TYPE || field.type == java.lang.Long::class.java ->
                (value as Number).toLong()
            field.type == java.lang.Boolean.TYPE || field.type == java.lang.Boolean::class.java ->
                value as Boolean
            field.type == String::class.java -> value as String
            field.type.isInstance(value) -> value
            else -> return@runCatching false
        }
        field.set(this, converted)
        true
    }.getOrDefault(false)

    private fun Any?.fieldValue(name: String): Any? = runCatching {
        this!!.javaClass.getField(name).get(this)
    }.getOrNull()

    private fun Any?.fieldLong(name: String): Long? =
        (fieldValue(name) as? Number)?.toLong()

    private fun Any?.fieldString(name: String): String? =
        fieldValue(name) as? String

    private fun Any?.fieldBoolean(name: String): Boolean? =
        fieldValue(name) as? Boolean

    private companion object {
        const val TAG = "RgForumTopics"
        const val VERIFY_TTL_MS = 5 * 60 * 1_000L
        const val TOPIC_PAGE_LIMIT = 100
        const val MAX_TOPIC_PAGES = 20
        const val GENERAL_TOPIC_ID = 1L
        const val DEFAULT_TOPIC_COLOR = 0x6FB9F0
        val TOPIC_COLORS = mapOf(
            RgFileRouting.PHOTOS to 0xFF93B2,
            RgFileRouting.VIDEOS to 0xCB86DB,
            RgFileRouting.AUDIO to 0x8EEE98,
            RgFileRouting.DOCUMENTS to 0x6FB9F0,
            RgFileRouting.ARCHIVES to 0xFFD67E,
            RgFileRouting.OTHER_FILES to 0xFB6F5F
        )
        val MANUAL_STEPS: String =
            "Manual tareeqa: 1) Telegram me apna private group banao (channel nahi). " +
                "2) Group settings me Topics on karo. " +
                "3) Exactly ye 6 topics banao: ${RgFileRouting.TOPICS.joinToString()}. " +
                "4) RG Drive Settings > Telegram drives me wo group select karo. " +
                "File channel ya General topic me nahi bheji gayi."
    }
}
