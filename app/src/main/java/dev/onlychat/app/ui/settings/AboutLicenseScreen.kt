package dev.onlychat.app.ui.settings

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.BuildConfig
import dev.onlychat.app.R
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.rememberCodeTextStyle
import kotlin.math.PI
import kotlin.math.sin

private val ABOUT_RAINBOW_STRIPES = listOf(
    Color(0xFFE40303),
    Color(0xFFFF8C00),
    Color(0xFFFFED00),
    Color(0xFF008026),
    Color(0xFF24408E),
    Color(0xFF732982),
)

private object OnlyChatMeta {
    const val APP_NAME = "OnlyChat"
    const val AUTHOR_NAME = "pgntgz"
    const val GITHUB_URL = "https://github.com/pgntgz/only-chat-android"
    const val ISSUES_URL = "https://github.com/pgntgz/only-chat-android/issues"
    const val MATRIX_URL = "https://matrix.to/#/@pgntgz:tchncs.de"
    const val DISCORD_URL = "https://discord.com/users/1293906307232825497"
    const val EMAIL = "2f4fsi1g6@mozmail.com"
    const val WEBSITE_URL = "https://pgntgz.org/"
    const val AGPL_URL = "https://www.gnu.org/licenses/agpl-3.0.html"
}

private data class OssDependencyItem(
    val name: String,
    val version: String,
    val license: String,
    val author: String,
    val purpose: String,
    val url: String
)

private val OSS_DEPENDENCIES = listOf(
    OssDependencyItem(
        name = "Kotlin & Kotlinx Coroutines / Serialization",
        version = "2.1.0 / 1.10.1 / 1.7.3",
        license = "Apache-2.0",
        author = "JetBrains s.r.o.",
        purpose = "语言运行时、协程并发与 JSON 序列化",
        url = "https://github.com/JetBrains/kotlin"
    ),
    OssDependencyItem(
        name = "AndroidX Jetpack Compose & Material 3",
        version = "BOM 2025.10.00 / M3 1.4.0",
        license = "Apache-2.0",
        author = "The Android Open Source Project",
        purpose = "原生声明式 UI、Material Design 3 组件与动效系统",
        url = "https://developer.android.com/jetpack/androidx/releases/compose"
    ),
    OssDependencyItem(
        name = "AndroidX Room / SQLite Bundled / WorkManager / Navigation",
        version = "2.7.2 / 2.5.2 / 2.10.0 / 2.8.3",
        license = "Apache-2.0",
        author = "The Android Open Source Project",
        purpose = "本地数据库、内置 FTS5 检索引擎、后台增量同步调度与页面导航",
        url = "https://developer.android.com/jetpack/androidx"
    ),
    OssDependencyItem(
        name = "OkHttp & OkHttp-SSE",
        version = "4.12.0",
        license = "Apache-2.0",
        author = "Square, Inc.",
        purpose = "HTTP/2 网络传输、流式 SSE 解析、远程研究 MCP 与 WebDAV / S3 同步",
        url = "https://github.com/square/okhttp"
    ),
    OssDependencyItem(
        name = "CommonMark-Java (+ GFM Tables / Strikethrough / Autolink)",
        version = "0.24.0",
        license = "BSD-2-Clause",
        author = "Atlassian / Robin Stocker",
        purpose = "标准 CommonMark + GFM 表格、删除线与自动链接解析",
        url = "https://github.com/commonmark/commonmark-java"
    ),
    OssDependencyItem(
        name = "JLaTeXMath-Android",
        version = "0.2.0",
        license = "GPL-2.0 + Classpath Exception",
        author = "Dimitry Ivanov (noties) / Scilab Enterprises",
        purpose = "纯离线 LaTeX 数学公式原生渲染（零 WebView）",
        url = "https://github.com/noties/jlatexmath-android"
    ),
    OssDependencyItem(
        name = "Bouncy Castle Crypto Provider (bcprov-jdk18on)",
        version = "1.80",
        license = "MIT (Bouncy Castle License)",
        author = "Legion of the Bouncy Castle Inc.",
        purpose = "Argon2id 口令派生与端到端加密备份 / 远端同步（.ocbe / OCB-1）",
        url = "https://www.bouncycastle.org/"
    ),
    OssDependencyItem(
        name = "Apache Commons Compress & Tukaani XZ",
        version = "1.27.1 / 1.10",
        license = "Apache-2.0 / Public Domain",
        author = "Apache Software Foundation / Lasse Collin",
        purpose = "官方字体 .7z 压缩包纯本地解包",
        url = "https://commons.apache.org/proper/commons-compress/"
    ),
    OssDependencyItem(
        name = "更纱黑体 (Sarasa Gothic) & 思源系列 (Noto CJK)",
        version = "按需下载",
        license = "SIL OFL 1.1",
        author = "be5invis / Google & Adobe",
        purpose = "可选现代中文排版与等宽代码字体套装（按需从官方 GitHub 下载）",
        url = "https://github.com/be5invis/Sarasa-Gothic"
    ),
    OssDependencyItem(
        name = "文泉驿微米黑 / 文泉驿正黑",
        version = "按需下载",
        license = "GPL + Font Exception / Apache-2.0",
        author = "WenQuanYi Project",
        purpose = "可选开源中文字体套装",
        url = "https://wenq.org/"
    ),
    OssDependencyItem(
        name = "Material Symbols & Official GNU Head Vector",
        version = "Vector Assets",
        license = "Apache-2.0 / Free Art License / GPL / CC-BY-SA",
        author = "Google / Aurelio A. Heckert",
        purpose = "应用界面矢量图标与自由软件 GNU 徽标",
        url = "https://www.gnu.org/graphics/heckert_gnu.html"
    )
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AboutLicenseScreen(
    focusKey: String?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var showLocalLicenseDialog by remember { mutableStateOf(false) }
    var selectedOss by remember { mutableStateOf<OssDependencyItem?>(null) }

    val tiltState = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || sensor == null) {
            return@DisposableEffect onDispose {}
        }
        val listener = object : SensorEventListener {
            private var smoothX = 0f
            private var smoothY = 0f
            override fun onSensorChanged(event: SensorEvent) {
                val nx = (event.values[0] / 9.81f).coerceIn(-1f, 1f)
                val ny = (event.values[1] / 9.81f).coerceIn(-1f, 1f)
                smoothX += 0.14f * (nx - smoothX)
                smoothY += 0.14f * (ny - smoothY)
                tiltState.value = Offset(smoothX, smoothY)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sensorManager.unregisterListener(listener) }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "aboutRainbowWave")
    val shimmerPhaseState: State<Float> = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    val openUrl: (String) -> Unit = { url ->
        haptics.tick()
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    val heroCardBg = MaterialTheme.colorScheme.surfaceContainerLow

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = {
                        haptics.tick()
                        onBack()
                    }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "返回",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                },
                title = {
                    Text(
                        text = "关于 OnlyChat",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Brand Presentation with tilted gyro-responsive rainbow backdrop (QuietFlow family style)
            HighlightableSettingBox("version", focusKey) {
                Surface(
                    color = heroCardBg,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.clip(RoundedCornerShape(28.dp))) {
                        AboutGyroRainbowBackdrop(
                            tiltState = tiltState,
                            phaseState = shimmerPhaseState,
                            surfaceOverlayColor = heroCardBg,
                            modifier = Modifier.matchParentSize()
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_app_glyph),
                                    contentDescription = OnlyChatMeta.APP_NAME,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(44.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = OnlyChatMeta.APP_NAME,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = "开源、零追踪、API 策略优先的 Material Design 3 原生纯粹 AI 聊天客户端。" +
                                    "不做臃肿 Agent，把完整的路由策略、思考参数、请求检视、本地 FTS5 检索与端到端加密同步交还给用户。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Free Software & Official GNU Head Vector Card
            HighlightableSettingBox("license", focusKey) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.size(58.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_gnu_head),
                                        contentDescription = "GNU",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(44.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "GNU AGPL v3.0+",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "help your neighbors！· 100% FOSS（仅依赖 google() / mavenCentral()）",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { openUrl(OnlyChatMeta.AGPL_URL) }
                            ) {
                                Text("查看 AGPL-3.0 协议全文")
                                Icon(
                                    painter = painterResource(R.drawable.ic_open_in_new),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .padding(start = 6.dp)
                                        .size(16.dp)
                                )
                            }
                            TextButton(
                                onClick = {
                                    haptics.tick()
                                    showLocalLicenseDialog = true
                                }
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_description),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(" 协议摘要与条款", modifier = Modifier.padding(start = 4.dp))
                            }
                        }
                    }
                }
            }

            // Open-source tech stack & third-party licenses declaration
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "开源技术栈与第三方许可声明（${OSS_DEPENDENCIES.size}）",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        OSS_DEPENDENCIES.forEachIndexed { idx, dep ->
                            ListItem(
                                modifier = Modifier.clickable {
                                    haptics.tick()
                                    selectedOss = dep
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                headlineContent = {
                                    Text(
                                        text = dep.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        text = "${dep.purpose} · ${dep.version}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                trailingContent = {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                                    ) {
                                        Text(
                                            text = dep.license.substringBefore(" ("),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            )
                            if (idx < OSS_DEPENDENCIES.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                )
                            }
                        }
                    }
                }
            }

            // Contact links in user's exact priority: Repo -> Issues -> Matrix -> Discord -> Email -> Blog
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "维护与联系",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        AboutCompactLinkRow(
                            iconRes = R.drawable.ic_code,
                            title = "源码仓库",
                            subtitle = "pgntgz/only-chat-android",
                            onClick = { openUrl(OnlyChatMeta.GITHUB_URL) }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                        AboutCompactLinkRow(
                            iconRes = R.drawable.ic_bug_report,
                            title = "问题反馈",
                            subtitle = "GitHub Issues",
                            onClick = { openUrl(OnlyChatMeta.ISSUES_URL) }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                        AboutCompactLinkRow(
                            iconRes = R.drawable.ic_hub,
                            title = "Matrix",
                            subtitle = "@pgntgz:tchncs.de",
                            onClick = { openUrl(OnlyChatMeta.MATRIX_URL) }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                        AboutCompactLinkRow(
                            iconRes = R.drawable.ic_forum,
                            title = "Discord",
                            subtitle = OnlyChatMeta.AUTHOR_NAME,
                            onClick = { openUrl(OnlyChatMeta.DISCORD_URL) }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                        AboutCompactLinkRow(
                            iconRes = R.drawable.ic_mail,
                            title = "邮箱",
                            subtitle = OnlyChatMeta.EMAIL,
                            onClick = { openUrl("mailto:${OnlyChatMeta.EMAIL}") }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                        AboutCompactLinkRow(
                            iconRes = R.drawable.ic_public,
                            title = "博客",
                            subtitle = "pgntgz.org",
                            onClick = { openUrl(OnlyChatMeta.WEBSITE_URL) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showLocalLicenseDialog) {
        val codeStyle = rememberCodeTextStyle()
        AlertDialog(
            onDismissRequest = { showLocalLicenseDialog = false },
            title = { Text("GNU AGPL-3.0-or-later") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = """OnlyChat - API-Policy-First Pure AI Chat Client for Android
Copyright (C) 2026 pgntgz (pgntgz.org)

This program is free software: you can redistribute it and/or modify it under the terms of the GNU Affero General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU Affero General Public License for more details.

You should have received a copy of the GNU Affero General Public License along with this program. If not, see <https://www.gnu.org/licenses/>.""",
                        style = codeStyle,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { openUrl(OnlyChatMeta.AGPL_URL) }) {
                    Text("在线全文")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLocalLicenseDialog = false }) {
                    Text("关闭")
                }
            }
        )
    }

    selectedOss?.let { dep ->
        AlertDialog(
            onDismissRequest = { selectedOss = null },
            title = { Text(dep.name, style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("协议：${dep.license}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text("版本：${dep.version}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("维护方：${dep.author}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(2.dp))
                    Text(dep.purpose, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val url = dep.url
                    selectedOss = null
                    openUrl(url)
                }) {
                    Text("访问项目主页")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedOss = null }) {
                    Text("关闭")
                }
            }
        )
    }
}

@Composable
private fun AboutGyroRainbowBackdrop(
    tiltState: State<Offset>,
    phaseState: State<Float>,
    surfaceOverlayColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val tilt = tiltState.value
        val phase = phaseState.value
        val w = size.width
        val h = size.height
        val shiftX = tilt.x * 26f
        val shiftY = tilt.y * 18f
        val angle = -20f + tilt.x * 6f

        rotate(degrees = angle, pivot = Offset(w * 0.5f, h * 0.4f)) {
            val bandHeight = h * 0.145f
            val totalHeight = bandHeight * ABOUT_RAINBOW_STRIPES.size
            val topStart = -totalHeight * 0.18f + shiftY
            val stripeLeft = -w * 0.45f + shiftX
            val stripeRight = w * 1.45f + shiftX

            ABOUT_RAINBOW_STRIPES.forEachIndexed { idx, stripeColor ->
                val y0 = topStart + idx * bandHeight
                val wave1 = sin(phase + idx * 0.65f) * 6f
                val wave2 = sin(phase + idx * 0.65f + 2.0f) * 6f
                val path = Path().apply {
                    moveTo(stripeLeft, y0 + wave1)
                    cubicTo(
                        w * 0.15f + shiftX,
                        y0 + wave2,
                        w * 0.65f + shiftX,
                        y0 - wave1,
                        stripeRight,
                        y0 + wave2
                    )
                    lineTo(stripeRight, y0 + bandHeight + 1.5f + wave2)
                    cubicTo(
                        w * 0.65f + shiftX,
                        y0 + bandHeight + 1.5f - wave1,
                        w * 0.15f + shiftX,
                        y0 + bandHeight + 1.5f + wave2,
                        stripeLeft,
                        y0 + bandHeight + 1.5f + wave1
                    )
                    close()
                }
                drawPath(
                    path = path,
                    color = stripeColor.copy(alpha = 0.24f)
                )
            }
        }

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    surfaceOverlayColor.copy(alpha = 0.46f),
                    surfaceOverlayColor.copy(alpha = 0.68f),
                    surfaceOverlayColor.copy(alpha = 0.92f)
                )
            ),
            size = size
        )
    }
}

@Composable
private fun AboutCompactLinkRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        },
        headlineContent = { Text(text = title, style = MaterialTheme.typography.bodyMedium) },
        trailingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    painter = painterResource(R.drawable.ic_open_in_new),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    )
}
