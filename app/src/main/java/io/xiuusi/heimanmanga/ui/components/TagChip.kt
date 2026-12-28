package io.xiuusi.heimanmanga.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.xiuusi.heimanmanga.data.model.Tag

@Composable
fun TagChip(
    tag: Tag,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showCount: Boolean = true,
    testTag: String = "tag_${tag.id}",
) {
    val shape = RoundedCornerShape(8.dp)
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = shape,
        modifier = modifier
            .testTag(testTag)
            .clip(shape)
            .clickable(onClick = onClick)
            .semantics { role = Role.Button },
    ) {
        Row(
            modifier = Modifier.defaultMinSize(minHeight = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(tag.name, style = MaterialTheme.typography.labelLarge)
            if (showCount) {
                Text(
                    "${tag.count}",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}
