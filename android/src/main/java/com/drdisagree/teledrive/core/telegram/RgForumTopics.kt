package com.drdisagree.teledrive.core.telegram

import com.drdisagree.teledrive.core.common.SafeLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withLock
import org.drinkless.tdlib.TdApi

/**
 * H Drive forum setup: one private forum supergroup with exactly the six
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
     * Creates the one H Drive forum supergroup and its six topics.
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
            false, // isForum: plain supergroup first; ensure() toggles forum on
            false, // isChannel: never a channel (both false, so no order can create one)
            description,
            null, // location: ordinary supergroup
            0, // messageAutoDeleteTime: off
            false // forImport
        )
        check(!request.isForum && !request.isChannel) {
            "CreateNewSupergroupChat request was built incorrectly: isForum=${request.isForum}, isChannel=${request.isChannel}"
        }
        val chat = try {
            pacedSend(request) as? TdApi.Chat
                ?: throw TelegramException(500, "Telegram did not return the created group chat")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw guided(
                action = "The H Drive forum group could not be created automatically",
                realError = e,
                extra = "Before retrying, check Telegram in case the '$title' group was created; " +
                    "if it exists, select it instead of creating a duplicate group."
            )
        }
        try {
            val kind = chatKind(chat.id)
            if (!kind.isGroup) {
                throw TelegramException(
                    500,
                    "Telegram created a ${if (kind.isChannel) "channel" else "non-supergroup chat"} instead of a forum group " +
                        "(chatId=${chat.id}, title='${chat.title}')"
                )
            }
            // ensure() turns Topics on if needed, creates/verifies the six
            // topics, and throws a guided error if it cannot.
            ensure(chat.id, forceVerify = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw guided(
                action = "The group was created, but forum topic setup did not finish",
                realError = e,
                extra = "Created group: '${chat.title}' (chatId=${chat.id}). Do not create another group; " +
                    "finish the manual steps in this group and select it in H Drive."
            )
        }
        SafeLog.d(TAG, "Created and verified H Drive forum group #${chat.id}")
        return chat
    }

    /** Kind of a chat, for drive discovery/selection. Throws the real error. */
    suspend fun chatKind(chatId: Long): ChatKind {
        val chat = sendWithRetry(TdApi.GetChat(chatId)) as? TdApi.Chat
            ?: throw TelegramException(500, "Telegram did not return the chat information")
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
        val supergroup = sendWithRetry(TdApi.GetSupergroup(type.supergroupId)) as? TdApi.Supergroup
            ?: throw TelegramException(500, "Telegram did not return the supergroup information")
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
        // Cached verified topics are enough for an upload; live re-verification
        // on every file made a GetForumTopics timeout fail uploads repeatedly.
        ensure(chatId, forceVerify = false)
    }

    /**
     * Resolves a category name to a [TdApi.MessageTopic] for SendMessage,
     * ensuring all topics first. Legacy category names fold into Other Files.
     */
    suspend fun topicFor(chatId: Long, name: String): TdApi.MessageTopic {
        val canonical = RgFileRouting.canonicalTopicName(name)
            ?: throw guided(
                action = "Category '$name' is not one of the 6 H Drive categories; the upload was stopped",
                realError = null
            )
        val id = ensure(chatId)[canonical]
            ?: throw guided(
                action = "The topic for category '$canonical' could not be verified; the upload was stopped",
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
        val cached = completeCache(chatId)
        if (!forceVerify && cached != null) {
            val verifiedAt = verifiedByChat[chatId]?.verifiedAtMs ?: 0L
            if (System.currentTimeMillis() - verifiedAt < VERIFY_TTL_MS) return cached
            // Persisted cache from a previous session: trust it for uploads
            // and refresh live in the background paths, not per file.
            if (verifiedAt == 0L) return cached
        }
        return try {
            ensureLiveLocked(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (cached != null && isTransient(e)) {
                SafeLog.w(TAG, "Live topic verify failed transiently, using cached topic IDs: ${e.message}")
                cached
            } else throw e
        }
    }

    private suspend fun completeCache(chatId: Long): Map<String, Long>? {
        verifiedByChat[chatId]?.ids?.takeIf { it.keys.containsAll(RgFileRouting.TOPICS) }
            ?.let { return it }
        val persisted = loadPersisted(chatId)
        if (!persisted.keys.containsAll(RgFileRouting.TOPICS)) return null
        val ids = RgFileRouting.TOPICS.associateWith { persisted.getValue(it) }
        // verifiedAtMs=0 marks persisted-only; ensureLocked trusts it for
        // uploads while force-verify paths still refresh it live.
        verifiedByChat[chatId] = VerifiedTopics(ids, 0L)
        return ids
    }

    private fun isTransient(e: Throwable): Boolean {
        var cur: Throwable? = e
        while (cur != null) {
            if (cur is TelegramException && (cur.code == 408 || cur.code == 429)) return true
            val m = cur.message.orEmpty()
            if (Regex("\\[(408|429|5\\d\\d)]").containsMatchIn(m) || m.contains("did not answer", true) || m.contains("timeout", true)) return true
            cur = cur.cause
        }
        return false
    }

    /** Retry transient Telegram reads with backoff (408 timeout, 429, 5xx). */
    private suspend fun sendWithRetry(function: TdApi.Function<*>): TdApi.Object {
        var last: Exception? = null
        for (attempt in 0..RETRY_ATTEMPTS) {
            try { return send(function) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                last = e
                if (!isTransient(e) || attempt == RETRY_ATTEMPTS) throw e
                val wait = (e as? TelegramException)?.retryAfterSeconds?.times(1000L)
                    ?: (RETRY_BASE_MS shl attempt)
                SafeLog.w(TAG, "Transient Telegram read failed (attempt ${attempt+1}), retrying in ${wait}ms: ${e.message}")
                delay(wait.coerceAtMost(RETRY_MAX_MS))
            }
        }
        throw last ?: TelegramException(500, "Telegram request failed")
    }

    private suspend fun ensureLiveLocked(chatId: Long): Map<String, Long> {

        val kind = try {
            chatKind(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: TelegramException) {
            throw guided("The drive group could not be checked; the upload was stopped", e)
        }
        if (!kind.isSupergroup) {
            throw guided(
                action = "This drive is not a supergroup (chatId=$chatId, title='${kind.title}'); " +
                    "categories cannot be created and the upload was stopped",
                realError = null
            )
        }
        if (kind.isChannel) {
            throw guided(
                action = "This is a channel, not a forum group (chatId=$chatId, title='${kind.title}'). " +
                    "Channels cannot have categories/topics, so the file was not sent to the channel or General",
                realError = null
            )
        }
        if (!kind.isPrivate) {
            throw guided(
                action = "This group is public (chatId=$chatId, title='${kind.title}'). " +
                    "H Drive needs your private forum group; the upload was stopped",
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
                failures += "$name: the topic list could not be read again (${e.message})"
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
            throw guided("The final topic list could not be verified; the upload was stopped", e)
        }
        selected = selectCategoryTopics(topics)
        val missing = RgFileRouting.TOPICS.filter { it !in selected }
        if (missing.isNotEmpty()) {
            throw guided(
                action = "These category topics could not be created: ${missing.joinToString()}. The upload was stopped",
                realError = null,
                extra = failures.takeIf { it.isNotEmpty() }
                    ?.joinToString(prefix = "Original errors: ", separator = "; ")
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
                reopenFailures += "${topic.name}: the closed topic could not be reopened (${e.message})"
            }
        }
        if (reopenFailures.isNotEmpty()) {
            throw guided(
                action = "Forum topics could not be fully verified; the upload was stopped",
                realError = null,
                extra = "Original errors: ${reopenFailures.joinToString(separator = "; ")}"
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
            if (e.message?.contains("Manual setup:") == true) throw e
            if (kind.isForum == true) {
                throw guided("The forum topic list could not be read; the upload was stopped", e)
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
                action = "Topics (forum) could not be turned on automatically; the upload was stopped",
                realError = toggleError,
                extra = listError?.let { "Topic list error: ${it.message}" }
            )
        }
    }

    private suspend fun listAfterEnable(kind: ChatKind): List<TopicInfo> = try {
        listTopicsLocked(kind.chatId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw guided(
            action = "The topic list still could not be read after turning Topics on; the upload was stopped",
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
            val result = sendWithRetry(function)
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
                action = "Topic ID $topicId could not be set for SendMessage; the upload was stopped",
                realError = null
            )
        }
        return topic as? TdApi.MessageTopic
            ?: throw guided(
                action = "MessageTopicForum was not found in this TDLib version; the upload was stopped",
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
                append("\nOriginal Telegram error: ")
                if (realError is TelegramException) append("[${realError.code}] ")
                append(realError.message ?: realError.javaClass.simpleName)
            }
            if (!extra.isNullOrBlank()) append('\n').append(extra)
            if (realError?.message?.contains("Manual setup:") != true) {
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
                    "Field $name.$field was not found in this TDLib version; forum setup cannot continue"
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
        const val VERIFY_TTL_MS = 30 * 60 * 1_000L
        const val RETRY_ATTEMPTS = 3
        const val RETRY_BASE_MS = 1_000L
        const val RETRY_MAX_MS = 15_000L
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
            "Manual setup: 1) Create your private group in Telegram (not a channel). " +
                "2) Turn on Topics in the group settings. " +
                "3) Create exactly these 6 topics: ${RgFileRouting.TOPICS.joinToString()}. " +
                "4) Select that group in H Drive Settings > Telegram drives. " +
                "The file was not sent to a channel or the General topic."
    }
}
