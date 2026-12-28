package io.xiuusi.heimanmanga.data.repository

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.annotations.SerializedName
import io.xiuusi.heimanmanga.data.remote.NetworkModule
import java.io.IOException
import java.math.BigInteger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

private const val RELEASES_URL =
    "https://api.github.com/repos/xiuusi/heimanmanga-flutter-app/releases?per_page=100"

data class NativeRelease(
    val tagName: String,
    val version: String,
    val htmlUrl: String,
)

sealed interface UpdateCheckResult {
    data object NoNativeRelease : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class UpdateAvailable(val release: NativeRelease) : UpdateCheckResult
}

interface UpdateRepository {
    suspend fun check(currentVersion: String): UpdateCheckResult
}

class GitHubUpdateRepository(
    private val client: OkHttpClient = NetworkModule.okHttpClient,
    private val gson: Gson = Gson(),
    private val releasesUrl: String = RELEASES_URL,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : UpdateRepository {
    override suspend fun check(currentVersion: String): UpdateCheckResult = withContext(ioDispatcher) {
        val request = Request.Builder()
            .url(releasesUrl)
            .header("Accept", "application/vnd.github+json")
            .build()
        val body = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("GitHub Releases HTTP ${response.code}")
            response.body?.string() ?: throw IOException("GitHub Releases returned an empty body")
        }
        val releases = try {
            gson.fromJson(body, Array<GitHubReleaseDto>::class.java)?.toList().orEmpty()
        } catch (error: JsonParseException) {
            throw IOException("Invalid GitHub Releases response", error)
        }
        NativeReleaseSelector.select(releases.mapNotNull { it.toRelease() }, currentVersion)
    }
}

internal data class GitHubRelease(
    val tagName: String,
    val htmlUrl: String,
    val draft: Boolean,
    val prerelease: Boolean,
)

internal object NativeReleaseSelector {
    private val nativeTag = Regex("^native-v(.+)$")

    fun select(releases: List<GitHubRelease>, currentVersion: String): UpdateCheckResult {
        val current = SemanticVersion.parseCurrent(currentVersion)
            ?: throw IllegalArgumentException("Invalid current version: $currentVersion")
        val latest = releases.asSequence()
            .filterNot { it.draft || it.prerelease }
            .mapNotNull { release ->
                val rawVersion = nativeTag.matchEntire(release.tagName)?.groupValues?.get(1)
                    ?: return@mapNotNull null
                val version = SemanticVersion.parse(rawVersion) ?: return@mapNotNull null
                Triple(version, release, rawVersion.substringBefore('+'))
            }
            .maxWithOrNull(
                compareBy<Triple<SemanticVersion, GitHubRelease, String>> { it.first }
                    .thenBy { it.second.tagName },
            )
            ?: return UpdateCheckResult.NoNativeRelease

        return if (latest.first > current) {
            UpdateCheckResult.UpdateAvailable(
                NativeRelease(
                    tagName = latest.second.tagName,
                    version = latest.third,
                    htmlUrl = latest.second.htmlUrl,
                ),
            )
        } else {
            UpdateCheckResult.UpToDate
        }
    }
}

internal data class SemanticVersion(
    val major: BigInteger,
    val minor: BigInteger,
    val patch: BigInteger,
) : Comparable<SemanticVersion> {
    override fun compareTo(other: SemanticVersion): Int =
        compareValuesBy(this, other, SemanticVersion::major, SemanticVersion::minor, SemanticVersion::patch)

    companion object {
        private val stableVersion = Regex(
            "^(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)" +
                "(?:\\+[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?$",
        )

        fun parse(value: String): SemanticVersion? = parseCore(value)

        fun parseCurrent(value: String): SemanticVersion? = parseCore(
            value.removeSuffix("-native"),
        )

        private fun parseCore(value: String): SemanticVersion? {
            val match = stableVersion.matchEntire(value) ?: return null
            return SemanticVersion(
                major = BigInteger(match.groupValues[1]),
                minor = BigInteger(match.groupValues[2]),
                patch = BigInteger(match.groupValues[3]),
            )
        }
    }
}

private data class GitHubReleaseDto(
    @SerializedName("tag_name") val tagName: String? = null,
    @SerializedName("html_url") val htmlUrl: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
) {
    fun toRelease(): GitHubRelease? {
        val tag = tagName?.takeIf { it.isNotBlank() } ?: return null
        return GitHubRelease(
            tagName = tag,
            htmlUrl = htmlUrl.orEmpty(),
            draft = draft,
            prerelease = prerelease,
        )
    }
}
