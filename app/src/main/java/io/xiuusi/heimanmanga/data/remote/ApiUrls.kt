package io.xiuusi.heimanmanga.data.remote

import java.net.URLEncoder

object ApiUrls {
    const val BASE_URL = "https://www.heiman.cc/"

    fun cover(mangaId: String): String = "${BASE_URL}api/manga/$mangaId/cover"

    fun carouselImage(carouselId: Int): String =
        "${BASE_URL}api/carousel/$carouselId/image"

    fun chapterImage(mangaId: String, chapterId: String, fileName: String): String {
        val encodedName = URLEncoder.encode(fileName, Charsets.UTF_8.name()).replace("+", "%20")
        return "${BASE_URL}api/manga/$mangaId/chapters/$chapterId/image/$encodedName"
    }
}
