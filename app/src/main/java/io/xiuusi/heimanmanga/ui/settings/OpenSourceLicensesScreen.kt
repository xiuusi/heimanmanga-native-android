package io.xiuusi.heimanmanga.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.mikepenz.aboutlibraries.entity.Library
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer

@Composable
fun OpenSourceLicensesScreen(onBack: () -> Unit) {
    var selectedLibrary by remember { mutableStateOf<Library?>(null) }
    val library = selectedLibrary
    if (library != null) {
        LibraryLicenseDetail(
            library = library,
            onBack = { selectedLibrary = null },
        )
        return
    }

    LicensesScaffold(title = "开源许可证", onBack = onBack) { padding ->
        LibrariesContainer(
            modifier = Modifier.fillMaxSize().padding(padding).testTag("open_source_libraries"),
            onLibraryClick = { selectedLibrary = it },
        )
    }
}

@Composable
private fun LibraryLicenseDetail(library: Library, onBack: () -> Unit) {
    LicensesScaffold(title = library.name, onBack = onBack) { padding ->
        Column(
            modifier = Modifier.fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("library_license_detail"),
        ) {
            Text(library.name, style = MaterialTheme.typography.titleLarge)
            library.artifactVersion?.takeIf { it.isNotBlank() }?.let { version ->
                Text(
                    "版本 $version",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Text(
                library.uniqueId,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            library.description?.takeIf { it.isNotBlank() }?.let { description ->
                Text(description, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 16.dp))
            }
            Spacer(Modifier.height(16.dp))
            library.licenses.forEachIndexed { index, license ->
                Card(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            license.name,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        license.spdxId?.takeIf { it.isNotBlank() }?.let { spdx ->
                            Text(
                                "SPDX: $spdx",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        val content = license.licenseContent
                        if (!content.isNullOrBlank()) {
                            Text(
                                content,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(top = 16.dp).testTag("license_full_text_$index"),
                            )
                        } else {
                            Text(
                                "该依赖元数据未包含许可证全文。${license.url?.let { "\n许可证链接：$it" }.orEmpty()}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = 16.dp),
                            )
                        }
                    }
                }
            }
            if (library.licenses.isEmpty()) {
                Text("该依赖未声明许可证。", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LicensesScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        modifier = Modifier.testTag("open_source_licenses_screen"),
        content = content,
    )
}
