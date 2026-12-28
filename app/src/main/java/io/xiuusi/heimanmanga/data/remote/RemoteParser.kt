package io.xiuusi.heimanmanga.data.remote

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import io.xiuusi.heimanmanga.data.model.CarouselItem
import io.xiuusi.heimanmanga.data.model.CarouselPage
import io.xiuusi.heimanmanga.data.model.Chapter
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.model.MangaPage
import io.xiuusi.heimanmanga.data.model.Tag
import io.xiuusi.heimanmanga.data.model.TagNamespace
import kotlin.math.ceil

object RemoteParser {
    fun mangaPage(element: JsonElement): MangaPage {
        val root = element.asObject
        return MangaPage(
            data = root.array("data")?.mapNotNull { it.asObjectOrNull?.let(::manga) }.orEmpty(),
            total = root.int("total"),
            page = root.int("page", default = 1),
            limit = root.int("limit", default = 20),
            totalPages = root.int("totalPages", "total_pages"),
        )
    }

    fun manga(element: JsonElement): Manga {
        val root = element.asObject
        return Manga(
            id = root.string("id"),
            title = root.string("title"),
            author = root.string("author"),
            description = root.string("description"),
            coverPath = root.string("cover_path", "coverPath"),
            filePath = root.string("file_path", "filePath"),
            fileName = root.string("file_name", "fileName"),
            fileSize = root.int("file_size", "fileSize"),
            uploadTime = root.string("upload_time", "uploadTime"),
            chapters = root.array("chapters")?.mapNotNull {
                it.asObjectOrNull?.let(::chapter)
            }.orEmpty(),
            tags = root.array("tags")?.mapNotNull { it.asObjectOrNull?.let(::tag) }.orEmpty(),
        )
    }

    private fun chapter(root: JsonObject): Chapter = Chapter(
        id = root.string("id"),
        mangaId = root.string("manga_id", "mangaId"),
        title = root.string("title"),
        number = root.int("number"),
        filePath = root.string("file_path", "filePath"),
        fileName = root.string("file_name", "fileName"),
        fileSize = root.int("file_size", "fileSize"),
        uploadTime = root.string("upload_time", "uploadTime"),
        imageList = root.array("image_list", "imageList")?.mapNotNull {
            it.asStringOrNull
        }.orEmpty(),
        imageIdMap = root.get("image_id_map", "imageIdMap")?.asObjectOrNull
            ?.entrySet()
            ?.mapNotNull { (key, value) -> value.asStringOrNull?.let { key to it } }
            ?.toMap(LinkedHashMap())
            .orEmpty(),
    )

    fun tagNamespaces(element: JsonElement): List<TagNamespace> =
        if (!element.isJsonArray) emptyList() else element.asJsonArray.mapNotNull {
            it.asObjectOrNull?.let(::tagNamespace)
        }

    fun tags(element: JsonElement): List<Tag> =
        if (!element.isJsonArray) emptyList() else element.asJsonArray.mapNotNull {
            it.asObjectOrNull?.let(::tag)
        }

    fun tagNamespace(root: JsonObject): TagNamespace = TagNamespace(
        id = root.int("id"),
        name = root.string("name"),
        displayName = root.string("display_name", "displayName"),
        description = root.string("description"),
    )

    fun tag(root: JsonObject): Tag = Tag(
        id = root.int("id"),
        namespaceId = root.int("namespace_id", "namespaceId"),
        namespaceName = root.string("namespace_name", "namespaceName"),
        namespaceDisplayName = root.string(
            "namespace_display_name",
            "namespaceDisplayName",
        ),
        name = root.string("name"),
        slug = root.string("slug"),
        description = root.string("description"),
        count = root.int("count"),
    )

    fun carouselPage(element: JsonElement, requestedPage: Int, requestedLimit: Int): CarouselPage {
        if (element.isJsonArray) {
            val items = element.asJsonArray.mapNotNull {
                it.asObjectOrNull?.let(::carouselItem)
            }
            return CarouselPage(
                data = items,
                total = items.size,
                page = requestedPage,
                limit = requestedLimit,
                totalPages = ceil(items.size.toDouble() / requestedLimit).toInt(),
            )
        }
        val root = element.asObject
        return CarouselPage(
            data = root.array("data")?.mapNotNull {
                it.asObjectOrNull?.let(::carouselItem)
            }.orEmpty(),
            total = root.int("total"),
            page = root.int("page", default = requestedPage),
            limit = root.int("limit", default = requestedLimit),
            totalPages = root.int("totalPages", "total_pages"),
        )
    }

    private fun carouselItem(root: JsonObject): CarouselItem = CarouselItem(
        id = root.int("id"),
        title = root.string("title"),
        linkUrl = root.string("link_url", "linkUrl"),
        imagePath = root.string("image_path", "imagePath"),
        sortOrder = root.int("sort_order", "sortOrder"),
        isActive = root.boolean("is_active", "isActive"),
        createdAt = root.string("created_at", "createdAt"),
    )

    fun chapterFiles(element: JsonElement): List<String> =
        element.asObject.array("files")?.mapNotNull { item ->
            item.asStringOrNull?.takeIf { item.isJsonPrimitive && item.asJsonPrimitive.isString }
        }.orEmpty()

    private val JsonElement.asObjectOrNull: JsonObject?
        get() = takeIf { isJsonObject }?.asJsonObject

    private val JsonElement.asStringOrNull: String?
        get() = runCatching {
            if (isJsonPrimitive) asString else null
        }.getOrNull()

    private val JsonElement.asObject: JsonObject
        get() = requireNotNull(asObjectOrNull) { "Expected a JSON object" }

    private fun JsonObject.get(vararg names: String): JsonElement? = names.firstNotNullOfOrNull { name ->
        get(name)?.takeUnless { it.isJsonNull }
    }

    private fun JsonObject.array(vararg names: String): JsonArray? =
        get(*names)?.takeIf { it.isJsonArray }?.asJsonArray

    private fun JsonObject.string(vararg names: String): String =
        get(*names)?.asStringOrNull.orEmpty()

    private fun JsonObject.int(vararg names: String, default: Int = 0): Int {
        val value = get(*names) ?: return default
        if (!value.isJsonPrimitive) return default
        return value.asStringOrNull?.toIntOrNull()
            ?: value.asStringOrNull?.toDoubleOrNull()?.toInt()
            ?: default
    }

    private fun JsonObject.boolean(vararg names: String, default: Boolean = true): Boolean {
        val value = get(*names) ?: return default
        if (!value.isJsonPrimitive) return default
        val primitive = value.asJsonPrimitive
        return when {
            primitive.isBoolean -> primitive.asBoolean
            primitive.isNumber -> primitive.asNumber.toInt() != 0
            else -> primitive.asString.trim().lowercase() in setOf("true", "1", "yes")
        }
    }
}
