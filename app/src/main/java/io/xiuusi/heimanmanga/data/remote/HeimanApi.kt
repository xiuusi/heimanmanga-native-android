package io.xiuusi.heimanmanga.data.remote

import com.google.gson.JsonElement
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface HeimanApi {
    @GET("api/manga")
    suspend fun getMangaList(
        @Query("page") page: Int,
        @Query("limit") limit: Int,
        @Query("tag") tag: Int? = null,
    ): JsonElement

    @GET("api/manga/search")
    suspend fun search(
        @Query("q") query: String,
        @Query("page") page: Int,
        @Query("limit") limit: Int,
        @Query("searchType") searchType: String,
    ): JsonElement

    @GET("api/tag/namespaces")
    suspend fun getTagNamespaces(): JsonElement

    @GET("api/tags")
    suspend fun getTags(@Query("namespace") namespace: String? = null): JsonElement

    @GET("api/tags/search")
    suspend fun searchTags(@Query("q") query: String): JsonElement

    @GET("api/manga/{id}")
    suspend fun getManga(@Path("id") id: String): JsonElement

    @GET("api/carousel")
    suspend fun getCarousel(
        @Query("page") page: Int,
        @Query("limit") limit: Int,
    ): JsonElement

    @GET("api/manga/{mangaId}/chapters/{chapterId}/files")
    suspend fun getChapterFiles(
        @Path("mangaId") mangaId: String,
        @Path("chapterId") chapterId: String,
    ): JsonElement
}
