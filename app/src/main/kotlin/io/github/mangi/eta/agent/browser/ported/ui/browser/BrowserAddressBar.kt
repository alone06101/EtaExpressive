package io.github.mangi.eta.agent.browser.ported.ui.browser

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 浏览器地址栏（单行）：左侧点按进入编辑，右侧前进 / 后退 / 刷新（加载中变停止）。
 *
 * 放在标签栏上方独立一行，不塞进 TopAppBar 的 title 槽——title 槽的点击会被
 * TopAppBar 自身消费，放在那里点不开输入框。
 */
@Composable
internal fun BrowserAddressBar(
    currentUrl: String,
    isLoading: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    enabled: Boolean,
    onGo: (String) -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onRefreshOrStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var editing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val display = remember(currentUrl) { prettify(currentUrl) }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (editing) {
                LaunchedEffect(Unit) { focusRequester.requestFocus() }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    placeholder = {
                        Text(text = "输入网址或搜索", style = MaterialTheme.typography.bodyMedium)
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go,
                    ),
                    keyboardActions = KeyboardActions(onGo = {
                        val target = draft.trim()
                        editing = false
                        keyboard?.hide()
                        if (target.isNotEmpty()) onGo(target)
                    }),
                    trailingIcon = {
                        IconButton(onClick = { editing = false; keyboard?.hide() }) {
                            Icon(imageVector = Icons.Rounded.Close, contentDescription = "取消")
                        }
                    },
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = enabled) {
                            draft = currentUrl
                            editing = true
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (currentUrl.startsWith("https://")) {
                            Icons.Rounded.Lock
                        } else {
                            Icons.Rounded.Public
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = display.ifEmpty { "地址栏" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        IconButton(onClick = onBack, enabled = enabled && canGoBack) {
            Icon(imageVector = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "后退")
        }
        IconButton(onClick = onForward, enabled = enabled && canGoForward) {
            Icon(imageVector = Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "前进")
        }
        IconButton(onClick = onRefreshOrStop, enabled = enabled) {
            Icon(
                imageVector = if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                contentDescription = if (isLoading) "停止" else "刷新",
            )
        }
    }
}

/** 地址栏只显示 host + path，省略 scheme 与末尾斜杠。 */
private fun prettify(url: String): String = url
    .removePrefix("https://")
    .removePrefix("http://")
    .trimEnd('/')

/** 用户输入规范化：有 scheme 原样；像域名就补 https；其余当搜索词。 */
internal fun normalizeAddressInput(input: String): String {
    val value = input.trim()
    if (value.isEmpty()) return value
    if (value.contains("://")) return value
    if (value.contains(' ') || !value.contains('.')) {
        return "https://www.bing.com/search?q=" + java.net.URLEncoder.encode(value, "UTF-8")
    }
    return "https://" + value
}
