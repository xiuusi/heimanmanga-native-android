package io.xiuusi.heimanmanga.data.repository

import com.google.gson.Gson
import java.io.IOException
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class UpdateRepositoryTest {
    private lateinit var server: MockWebServer

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After fun tearDown() = server.shutdown()

    @Test
    fun selectorFiltersNativeStableReleasesAndIgnoresBuildMetadata() {
        val result = NativeReleaseSelector.select(
            releases = listOf(
                release("native-v0.1.28", draft = false, prerelease = false),
                release("native-v0.1.30", prerelease = true),
                release("native-v0.1.31", draft = true),
                release("native-v0.1.29+ci.7"),
                release("v9.0.0"),
                release("native-v1.0.0-beta"),
                release("native-v0.1.29.1"),
            ),
            currentVersion = "0.1.28-native",
        )

        val available = result as UpdateCheckResult.UpdateAvailable
        assertEquals("0.1.29", available.release.version)
        assertEquals("native-v0.1.29+ci.7", available.release.tagName)
    }

    @Test
    fun selectorDistinguishesNoNativeReleaseFromUpToDate() {
        assertEquals(
            UpdateCheckResult.NoNativeRelease,
            NativeReleaseSelector.select(listOf(release("v2.0.0")), "0.1.28"),
        )
        assertEquals(
            UpdateCheckResult.UpToDate,
            NativeReleaseSelector.select(
                listOf(release("native-v0.1.28+debug.2")),
                "0.1.28-native",
            ),
        )
    }

    @Test
    fun repositoryParsesGitHubResponseAndRequestsReleasesEndpoint() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """[
                  {"tag_name":"native-v0.2.0","html_url":"https://example.test/release","draft":false,"prerelease":false},
                  {"tag_name":"native-v9.0.0","html_url":"https://example.test/draft","draft":true,"prerelease":false}
                ]""",
            ),
        )
        val repository = GitHubUpdateRepository(
            client = OkHttpClient(),
            gson = Gson(),
            releasesUrl = server.url("/repos/xiuusi/heimanmanga-flutter-app/releases?per_page=100").toString(),
            ioDispatcher = kotlinx.coroutines.Dispatchers.Unconfined,
        )

        val result = repository.check("0.1.28") as UpdateCheckResult.UpdateAvailable
        assertEquals("0.2.0", result.release.version)
        assertEquals("https://example.test/release", result.release.htmlUrl)
        assertEquals("/repos/xiuusi/heimanmanga-flutter-app/releases?per_page=100", server.takeRequest().path)
    }

    @Test
    fun emptyReleaseListIsNotAnErrorOrUpToDate() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))
        val repository = GitHubUpdateRepository(
            client = OkHttpClient(),
            releasesUrl = server.url("/releases").toString(),
            ioDispatcher = kotlinx.coroutines.Dispatchers.Unconfined,
        )
        assertEquals(UpdateCheckResult.NoNativeRelease, repository.check("0.1.28"))
    }

    @Test
    fun httpFailureIsRetryableException() = runTest {
        server.enqueue(MockResponse().setResponseCode(503).setBody("unavailable"))
        val repository = GitHubUpdateRepository(
            client = OkHttpClient(),
            releasesUrl = server.url("/releases").toString(),
            ioDispatcher = kotlinx.coroutines.Dispatchers.Unconfined,
        )
        try {
            repository.check("0.1.28")
            fail("Expected HTTP failure")
        } catch (error: IOException) {
            assertTrue(error.message.orEmpty().contains("503"))
        }
    }

    private fun release(
        tag: String,
        draft: Boolean = false,
        prerelease: Boolean = false,
    ) = GitHubRelease(tag, "https://example.test/$tag", draft, prerelease)
}
