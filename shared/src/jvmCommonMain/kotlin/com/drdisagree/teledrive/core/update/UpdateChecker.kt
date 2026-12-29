package com.drdisagree.teledrive.core.update

import com.drdisagree.teledrive.core.common.SafeLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

/**
 * An anonymous read of a public endpoint, so a check reveals no more than visiting the releases
 * page.
 */
/** Resultado de uma procura: versão nova, já está na última, ou ninguém respondeu. */
sealed interface UpdateCheck {
    data class Available(val release: AppRelease) : UpdateCheck
    data object UpToDate : UpdateCheck
    data object Failed : UpdateCheck
}

class UpdateChecker(
    private val currentVersion: String,
    /**
     * Teldra: o instalador que este aparelho usa (ex.: «Teldra-Android.apk»). A versão nova só
     * é anunciada se a release o tiver, e «Transferir» abre logo esse ficheiro. Sem nome, vale
     * qualquer release e abre-se a página.
     */
    private val installerAsset: String? = null,
    /** Teldra: repositórios cujas releases contam, por ordem («dono/nome»). */
    private val repositories: List<String> = listOf(AppLinks.PC_REPOSITORY_SLUG),
    /**
     * RG Drive: sirf is variant ki releases ginni hain — Test app
     * (com.aryanrg.rgdrive.test) ko "test-v*" aur normal app ko "v*",
     * taake ek variant dusre ki APK download na kar le.
     */
    private val tagPrefix: String = "v"
) {

    private val json = Json { ignoreUnknownKeys = true }

    /** null = sem versão nova ou sem resposta (ver [check] para os distinguir). */
    suspend fun newerRelease(): AppRelease? = (check() as? UpdateCheck.Available)?.release

    /**
     * Teldra: procura nas releases do próprio repositório da app ([repositories], o primeiro
     * manda) e também no do Teldra PC, onde as versões antigas (<= 3.14.0) procuravam e onde o
     * APK também pode vir anexado. Fica a versão mais alta que tenha o instalador deste aparelho.
     * [UpdateCheck.Failed] só quando nenhum repositório respondeu, para o «Procurar atualizações»
     * não dizer «está atualizado» sem ter perguntado a ninguém.
     */
    suspend fun check(): UpdateCheck = withContext(Dispatchers.IO) {
        var answered = false
        val candidates = repositories.flatMap { repo ->
            val payload = runCatching { fetchReleases(repo) }
                .onFailure { SafeLog.w(TAG, "Update check failed for $repo", it) }
                .getOrNull() ?: return@flatMap emptyList()
            val releases = runCatching {
                json.decodeFromString(
                    kotlinx.serialization.builtins.ListSerializer(GitHubRelease.serializer()),
                    payload
                )
            }.getOrNull() ?: return@flatMap emptyList()
            answered = true
            releases
                .filter { it.tag.startsWith(tagPrefix) }
                .mapNotNull { toAppRelease(it) }
        }
        val best = candidates.fold(null as AppRelease?) { acc, r ->
            if (acc == null || isNewer(r.version, acc.version)) r else acc
        }
        when {
            best != null && isNewer(best.version, currentVersion) -> UpdateCheck.Available(best)
            answered -> UpdateCheck.UpToDate
            else -> UpdateCheck.Failed
        }
    }

    private fun toAppRelease(release: GitHubRelease): AppRelease? {
        if (release.draft || release.preRelease) return null
        val latest = release.tag.removePrefix(tagPrefix).removePrefix("v").trim()
        if (latest.numbers().isEmpty()) return null
        val installer = installerAsset?.let { wanted ->
            release.assets.firstOrNull { it.name.equals(wanted, ignoreCase = true) }
                ?: release.assets.firstOrNull { ANDROID_APK.matches(it.name) }
                ?: return null   // release só do PC: nada para este aparelho
        }
        return AppRelease(
            version = latest,
            notes = release.body.orEmpty().trim(),
            pageUrl = installer?.downloadUrl ?: release.pageUrl,
            apkUrl = installer?.downloadUrl,
            apkSize = installer?.size ?: 0,
            apkSha256 = installer?.digest?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase()
        )
    }

    /**
     * Sirf public GitHub API ki anonymous read hai — koi account, token ya
     * personal data nahi bheja jata, bas releases ki list mangi jati hai.
     */
    private fun fetchReleases(repo: String): String {
        val url = "https://api.github.com/repos/$repo/releases?per_page=20"
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        return try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                error("HTTP ${connection.responseCode}")
            }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    /** Compares dotted numbers so 1.10 counts as newer than 1.9. */
    private fun isNewer(candidate: String, current: String): Boolean {
        val left = candidate.numbers()
        val right = current.removePrefix("v").numbers()
        if (left.isEmpty()) return false
        for (index in 0 until maxOf(left.size, right.size)) {
            val a = left.getOrElse(index) { 0 }
            val b = right.getOrElse(index) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun String.numbers(): List<Int> = split('.', '-', '_')
        .mapNotNull { part -> part.takeWhile(Char::isDigit).toIntOrNull() }

    private companion object {
        const val TAG = "UpdateChecker"
        const val USER_AGENT = "RG-Drive"
        const val TIMEOUT_MS = 15_000
        /** Também aceita o nome com a versão, ex.: «Teldra-3.11.0-arm64-v8a.apk». */
        val ANDROID_APK = Regex("""RG[_-].*\.apk""", RegexOption.IGNORE_CASE)
    }
}
