package io.xiuusi.heimanmanga.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.xiuusi.heimanmanga.BuildConfig
import io.xiuusi.heimanmanga.R
import kotlinx.coroutines.launch

private const val REPOSITORY_URL = "https://github.com/xiuusi/heimanmanga-flutter-app"
private const val DEVELOPER_URL = "https://github.com/xiuusi"
private const val RELEASES_URL = "$REPOSITORY_URL/releases"

@Composable
fun AboutScreen(onBack: () -> Unit) {
    var showLicense by rememberSaveable { mutableStateOf(false) }
    var showOpenSourceLicenses by rememberSaveable { mutableStateOf(false) }
    if (showLicense) {
        LicenseScreen(onBack = { showLicense = false })
        return
    }
    if (showOpenSourceLicenses) {
        OpenSourceLicensesScreen(onBack = { showOpenSourceLicenses = false })
        return
    }
    AboutContent(
        onBack = onBack,
        onLicenseClick = { showLicense = true },
        onOpenSourceLicensesClick = { showOpenSourceLicenses = true },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AboutContent(
    onBack: () -> Unit,
    onLicenseClick: () -> Unit,
    onOpenSourceLicensesClick: () -> Unit,
) {
    val context = LocalContext.current
    val snackbarHost = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val openLink: (String) -> Unit = { url ->
        try {
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
            context.startActivity(intent)
        } catch (_: Exception) {
            scope.launch { snackbarHost.showSnackbar("无法打开链接，请稍后重试") }
        }
    }

    Scaffold(
        topBar = { AboutTopBar("关于", onBack) },
        snackbarHost = { SnackbarHost(snackbarHost) },
        modifier = Modifier.testTag("about_screen"),
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Column(
                    modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Image(
                        painter = painterResource(R.mipmap.ic_launcher),
                        contentDescription = "应用图标",
                        modifier = Modifier
                            .size(96.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp)),
                    )
                    Text("嘿漫 Native", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "版本 ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("about_version"),
                    )
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("应用简介", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "嘿漫 Native 是一款以简洁（漏）为主的漫画 App。本应用绝不可能有任何广告" +
                                    "（因为我也搞不来）；可能会死，但绝对不会变质，因为大概会在变质前死。",
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = MaterialTheme.typography.bodyMedium.lineHeight * 1.6f),
                                textAlign = TextAlign.Start,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "应用信息",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
                        )
                        Card(modifier = Modifier.fillMaxWidth()) {
                            AboutLinkRow("GitHub 仓库", Icons.Outlined.Code, "about_github") {
                                openLink(REPOSITORY_URL)
                            }
                            HorizontalDivider()
                            AboutLinkRow("开发者", Icons.Outlined.PersonOutline, "about_developer") {
                                openLink(DEVELOPER_URL)
                            }
                            HorizontalDivider()
                            AboutLinkRow("应用许可证", Icons.Outlined.Info, "about_license", onLicenseClick)
                            HorizontalDivider()
                            AboutLinkRow(
                                "开源许可证",
                                Icons.Outlined.Info,
                                "about_open_source_licenses",
                                onOpenSourceLicensesClick,
                            )
                            HorizontalDivider()
                            AboutLinkRow(
                                "更新日志",
                                Icons.AutoMirrored.Outlined.Article,
                                "about_releases",
                            ) { openLink(RELEASES_URL) }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LicenseScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = { AboutTopBar("应用许可证", onBack) },
        modifier = Modifier.testTag("license_screen"),
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
        ) {
            Text("MIT License", style = MaterialTheme.typography.titleLarge)
            Text(
                "Copyright (c) 2024 嘿！——漫 Flutter 漫画阅读器\n\n" +
                    "Permission is hereby granted, free of charge, to any person obtaining a copy " +
                    "of this software and associated documentation files (the \"Software\"), to deal " +
                    "in the Software without restriction, including without limitation the rights " +
                    "to use, copy, modify, merge, publish, distribute, sublicense, and/or sell " +
                    "copies of the Software, and to permit persons to whom the Software is " +
                    "furnished to do so, subject to the following conditions:\n\n" +
                    "The above copyright notice and this permission notice shall be included in all " +
                    "copies or substantial portions of the Software.\n\n" +
                    "THE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR " +
                    "IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, " +
                    "FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE " +
                    "AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER " +
                    "LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, " +
                    "OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE " +
                    "SOFTWARE.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AboutTopBar(title: String, onBack: () -> Unit) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
            }
        },
    )
}

@Composable
private fun AboutLinkRow(
    title: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).testTag(testTag).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null)
        Text(title, modifier = Modifier.weight(1f).padding(horizontal = 16.dp))
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
