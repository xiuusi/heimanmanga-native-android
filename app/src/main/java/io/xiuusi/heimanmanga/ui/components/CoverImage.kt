package io.xiuusi.heimanmanga.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest

fun interface CoverHeroModifier {
    @Composable
    fun modifier(heroKey: String): Modifier
}

val LocalCoverHeroModifier = compositionLocalOf<CoverHeroModifier?> { null }

fun mangaCoverHeroKey(mangaId: String): String? = mangaId.trim()
    .takeIf(String::isNotEmpty)
    ?.let { id -> "manga-cover:$id" }

@Composable
fun CoverImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    contentScale: ContentScale = ContentScale.Crop,
    showLoading: Boolean = true,
    heroKey: String? = null,
) {
    val context = LocalContext.current
    val request = remember(context, url) {
        ImageRequest.Builder(context)
            .data(url)
            .memoryCacheKey(url)
            .placeholderMemoryCacheKey(url)
            .build()
    }
    var loading by remember(url) { mutableStateOf(showLoading) }
    var failed by remember(url) { mutableStateOf(false) }
    val normalizedHeroKey = heroKey?.trim()?.takeIf(String::isNotEmpty)
    val heroModifier = if (normalizedHeroKey == null) {
        Modifier
    } else {
        LocalCoverHeroModifier.current?.modifier(normalizedHeroKey) ?: Modifier
    }
    Box(
        modifier = modifier
            .then(heroModifier)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .semantics(mergeDescendants = true) {},
    ) {
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            modifier = Modifier.matchParentSize(),
            contentScale = contentScale,
            onLoading = {
                if (showLoading) loading = true
                failed = false
            },
            onSuccess = {
                if (loading) loading = false
                if (failed) failed = false
            },
            onError = {
                if (loading) loading = false
                failed = true
            },
        )
        if (loading && showLoading) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center).size(24.dp),
                strokeWidth = 2.dp,
            )
        }
        if (failed) {
            Icon(
                Icons.Outlined.BrokenImage,
                contentDescription = "图片加载失败",
                modifier = Modifier.align(Alignment.Center),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
