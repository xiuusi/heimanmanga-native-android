package io.xiuusi.heimanmanga.data.remote

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteParserTest {
    @Test
    fun mangaPageAcceptsSnakeCaseAndStringNumbers() {
        val json = """
            {
              "data": [{
                "id": 42,
                "title": "测试漫画",
                "author": "作者",
                "cover_path": "cover.jpg",
                "file_size": "128",
                "chapters": [{
                  "id": "c1",
                  "manga_id": "42",
                  "number": "1",
                  "title": "第一章",
                  "image_id_map": {"1": "a.jpg", "2": "b.jpg"}
                }],
                "tags": [{"id": "3", "name": "热血", "namespace_id": 1}]
              }],
              "total": "42",
              "page": "1",
              "limit": "20",
              "totalPages": "3"
            }
        """.trimIndent()

        val page = RemoteParser.mangaPage(JsonParser.parseString(json))

        assertEquals(42, page.total)
        assertEquals(3, page.totalPages)
        assertEquals("42", page.data.single().id)
        assertEquals(128, page.data.single().fileSize)
        assertEquals(listOf("a.jpg", "b.jpg"), page.data.single().chapters.single().imageIdMap.values.toList())
        assertEquals(3, page.data.single().tags.single().id)
    }

    @Test
    fun camelCaseFieldsRemainCompatible() {
        val json = """
            {"id":"m1","title":"标题","coverPath":"cover","filePath":"file","fileName":"name","fileSize":9,"uploadTime":"today"}
        """.trimIndent()

        val manga = RemoteParser.manga(JsonParser.parseString(json))

        assertEquals("cover", manga.coverPath)
        assertEquals("file", manga.filePath)
        assertEquals(9, manga.fileSize)
    }

    @Test
    fun carouselAcceptsArrayAndBooleanValues() {
        val page = RemoteParser.carouselPage(
            JsonParser.parseString("""[{"id":1,"title":"A","is_active":0},{"id":2,"title":"B","is_active":"yes"}]"""),
            requestedPage = 1,
            requestedLimit = 10,
        )

        assertEquals(2, page.total)
        assertFalse(page.data[0].isActive)
        assertTrue(page.data[1].isActive)
    }

    @Test
    fun tagArraysAcceptStringNumbersAndSkipMalformedItems() {
        val namespaces = RemoteParser.tagNamespaces(
            JsonParser.parseString(
                """[{"id":"1","name":"type","display_name":"创作类型","description":"说明"},2]""",
            ),
        )
        val tags = RemoteParser.tags(
            JsonParser.parseString(
                """[{"id":"30","namespace_id":"4","namespace_name":"main","name":"东方","count":"8"},null]""",
            ),
        )

        assertEquals(1, namespaces.single().id)
        assertEquals("创作类型", namespaces.single().displayName)
        assertEquals(30, tags.single().id)
        assertEquals(4, tags.single().namespaceId)
        assertEquals(8, tags.single().count)
        assertTrue(RemoteParser.tags(JsonParser.parseString("""{"data":[]}""")).isEmpty())
    }

    @Test
    fun chapterFilesIgnoresMalformedItems() {
        val files = RemoteParser.chapterFiles(
            JsonParser.parseString("""{"files":["001.jpg",2,null,"002.webp"]}"""),
        )

        assertEquals(listOf("001.jpg", "002.webp"), files)
    }

    @Test
    fun chapterImageEncodesFileNameAsOnePathSegment() {
        assertEquals(
            "https://www.heiman.cc/api/manga/m1/chapters/c1/image/a%20b%2Fc.jpg",
            ApiUrls.chapterImage("m1", "c1", "a b/c.jpg"),
        )
    }
}
