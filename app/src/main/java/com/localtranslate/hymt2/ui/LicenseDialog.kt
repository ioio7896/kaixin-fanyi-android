// SPDX-License-Identifier: GPL-3.0-only
package com.localtranslate.hymt2

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val REPOSITORY = "https://github.com/ioio7896/kaixin-fanyi-android"
private val documents = linkedMapOf(
    "GNU GPL 第 3 版" to "GPL-3.0-only.txt",
    "腾讯翻译模型许可" to "LICENSE.txt",
    "第三方组件声明" to "THIRD-PARTY-NOTICES.txt",
)

@Composable
internal fun LicenseDialog(close: () -> Unit) {
    val context = LocalContext.current
    var title by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = title
    val back = { if (title == null) close() else title = null }
    AlertDialog(
        onDismissRequest = back,
        title = { Text(selected ?: "开源许可与源码") },
        text = {
            if (selected == null) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        Text("本项目自有内容采用 GPL-3.0-only，仅适用 GNU 通用公共许可证第 3 版。你可以依照许可使用、修改和分发本程序。本程序不提供担保。")
                    }
                    items(documents.keys.toList()) { name ->
                        TextButton(onClick = { title = name }) { Text(name) }
                    }
                    item {
                        HorizontalDivider()
                        TextButton(onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(REPOSITORY))
                            runCatching { context.startActivity(intent) }.onFailure {
                                android.widget.Toast.makeText(context, "无法打开浏览器，请复制下方网址。", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }) { Text("在浏览器中查看源码") }
                        SelectionContainer { Text(REPOSITORY, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            } else {
                val paragraphs by produceState<List<String>?>(null, selected) {
                    value = withContext(Dispatchers.IO) {
                        try {
                            context.assets.open(documents.getValue(selected)).bufferedReader().use {
                                it.readText().trim().split(Regex("\\r?\\n\\s*\\r?\\n"))
                            }
                        } catch (_: java.io.IOException) {
                            listOf("无法读取许可文件，请查看源码仓库。")
                        }
                    }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(paragraphs ?: listOf("正在读取…")) { paragraph ->
                        SelectionContainer { Text(paragraph, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = back) { Text(if (selected == null) "完成" else "返回") } },
    )
}
