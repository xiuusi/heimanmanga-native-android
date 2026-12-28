package io.xiuusi.heimanmanga.data.repository

import io.xiuusi.heimanmanga.data.remote.HeimanApi
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class TagRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repository: RemoteTagRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(HeimanApi::class.java)
        repository = RemoteTagRepository(api)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun tagEndpointsUseExpectedPathsAndParseResponses() = runTest {
        server.enqueue(MockResponse().setBody("[{\"id\":1,\"name\":\"type\",\"display_name\":\"创作类型\"}]"))
        server.enqueue(MockResponse().setBody("[{\"id\":2,\"namespace_id\":1,\"name\":\"同人\",\"count\":\"3\"}]"))
        server.enqueue(MockResponse().setBody("[{\"id\":30,\"namespace_id\":4,\"name\":\"东方Project\",\"count\":8}]"))
        server.enqueue(
            MockResponse().setBody(
                "{\"data\":[{\"id\":\"m1\",\"title\":\"漫画\"}],\"total\":8,\"page\":2,\"limit\":6,\"totalPages\":2}",
            ),
        )

        assertEquals("创作类型", repository.getNamespaces().single().displayName)
        assertEquals("/api/tag/namespaces", server.takeRequest().path)

        assertEquals(3, repository.getTags().single().count)
        assertEquals("/api/tags", server.takeRequest().path)

        assertEquals("东方Project", repository.searchTags("东方").single().name)
        assertEquals("/api/tags/search?q=%E4%B8%9C%E6%96%B9", server.takeRequest().path)

        val page = repository.getMangaByTag(30, page = 2, limit = 6)
        assertEquals("m1", page.data.single().id)
        assertEquals(8, page.total)
        assertEquals("/api/manga?page=2&limit=6&tag=30", server.takeRequest().path)
    }
}
