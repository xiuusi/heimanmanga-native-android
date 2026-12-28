package io.xiuusi.heimanmanga.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

@Composable
fun SkeletonBox(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(12.dp)) {
    Box(
        modifier.clearAndSetSemantics {}
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, shape),
    )
}

@Composable
fun MangaCardSkeleton() {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    Card(
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("manga_skeleton_card"),
    ) {
        Column {
            SkeletonBox(
                modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f),
                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
            )
            Column(
                Modifier.fillMaxWidth()
                    .height((78 * fontScale).dp)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                SkeletonBox(Modifier.fillMaxWidth().height(16.dp))
                SkeletonBox(
                    Modifier.padding(top = 12.dp).fillMaxWidth(0.6f).height(12.dp),
                )
            }
        }
    }
}
