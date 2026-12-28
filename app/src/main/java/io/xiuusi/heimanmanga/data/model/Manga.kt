package io.xiuusi.heimanmanga.data.model

data class Manga(
    val id: String = "",
    val title: String = "",
    val author: String = "",
    val description: String = "",
    val coverPath: String = "",
    val filePath: String = "",
    val fileName: String = "",
    val fileSize: Int = 0,
    val uploadTime: String = "",
    val chapters: List<Chapter> = emptyList(),
    val tags: List<Tag> = emptyList(),
)

data class Chapter(
    val id: String = "",
    val mangaId: String = "",
    val title: String = "",
    val number: Int = 0,
    val filePath: String = "",
    val fileName: String = "",
    val fileSize: Int = 0,
    val uploadTime: String = "",
    val imageList: List<String> = emptyList(),
    val imageIdMap: Map<String, String> = emptyMap(),
) {
    val totalPages: Int
        get() = when {
            imageList.isNotEmpty() -> imageList.size
            else -> imageIdMap.size
        }

    val displayTitle: String
        get() = title.trim().ifEmpty { "第 ${number.coerceAtLeast(1)} 章" }
}

data class TagNamespace(
    val id: Int = 0,
    val name: String = "",
    val displayName: String = "",
    val description: String = "",
)

data class Tag(
    val id: Int = 0,
    val namespaceId: Int = 0,
    val namespaceName: String = "",
    val namespaceDisplayName: String = "",
    val name: String = "",
    val slug: String = "",
    val description: String = "",
    val count: Int = 0,
)

data class MangaPage(
    val data: List<Manga> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    val limit: Int = 20,
    val totalPages: Int = 0,
)

data class CarouselItem(
    val id: Int = 0,
    val title: String = "",
    val linkUrl: String = "",
    val imagePath: String = "",
    val sortOrder: Int = 0,
    val isActive: Boolean = true,
    val createdAt: String = "",
)

data class CarouselPage(
    val data: List<CarouselItem> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    val limit: Int = 10,
    val totalPages: Int = 0,
)

enum class SearchType(val apiValue: String, val label: String) {
    TITLE("title", "标题"),
    AUTHOR("author", "作者"),
    TAG("tag", "标签"),
}
