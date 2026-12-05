package io.github.mangi.eta.ui.screens.imagegen

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.media.GeneratedGalleryImage
import io.github.mangi.eta.agent.media.GeneratedImageGalleryIndex
import io.github.mangi.eta.ui.adaptive.EtaDialog
import io.github.mangi.eta.ui.adaptive.EtaDimens
import io.github.mangi.eta.ui.adaptive.EtaScaffold
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.lazy.grid.GridItemSpan
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import io.github.mangi.eta.ui.components.ChatImageGallery
import io.github.mangi.eta.ui.adaptive.EtaTextButton
import androidx.compose.foundation.layout.RowScope

/** 网格单格最小边长；宽屏自适应列数。 */
private val TileMinSize = 108.dp

/**
 * 本地画廊：只列模型生成的图片。
 *
 * 网格缩略图按修改时间倒序；点开全屏预览，长按删除（先确认，再删文件并刷新）。
 * 数据源是聊天图片缓存里带 generated- 前缀的文件，用户上传的附件不在其列。
 */
@Composable
internal fun GeneratedImageGalleryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var items by remember { mutableStateOf<List<GeneratedGalleryImage>>(emptyList()) }
    var preview by remember { mutableStateOf<GeneratedGalleryImage?>(null) }
    var pendingDelete by remember { mutableStateOf<GeneratedGalleryImage?>(null) }
    var showClearAll by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val todayLabel = stringResource(R.string.image_gallery_today)
    val yesterdayLabel = stringResource(R.string.image_gallery_yesterday)
    val groups = remember(items, todayLabel, yesterdayLabel) {
        galleryGroups(items, todayLabel, yesterdayLabel)
    }

    suspend fun reload() {
        items = withContext(Dispatchers.IO) { GeneratedImageGalleryIndex.scan(context) }
    }

    LaunchedEffect(Unit) {
        loading = true
        reload()
        loading = false
    }

    EtaScaffold(
        title = stringResource(R.string.settings_image_gallery),
        onBack = onBack,
        actions = {
            if (items.isNotEmpty()) {
                EtaTextButton(
                    text = stringResource(R.string.image_gallery_clear),
                    onClick = { showClearAll = true },
                )
            }
        },
    ) { padding, scrollConnection, sidePadding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (items.isEmpty() && !loading) {
                M3Text(
                    text = stringResource(R.string.image_gallery_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center).padding(EtaDimens.SpaceLg),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = TileMinSize),
                    modifier = Modifier.fillMaxSize().nestedScroll(scrollConnection),
                    contentPadding = PaddingValues(
                        start = EtaDimens.SpaceLg + sidePadding,
                        end = EtaDimens.SpaceLg + sidePadding,
                        top = EtaDimens.SpaceSm,
                        bottom = EtaDimens.SpaceLg,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm),
                    verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm),
                ) {
                    groups.forEach { (label, entries) ->
                        item(key = "header-" + label, span = { GridItemSpan(maxLineSpan) }) {
                            M3Text(
                                text = label,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(
                                    top = EtaDimens.SpaceMd,
                                    bottom = EtaDimens.SpaceSm,
                                ),
                            )
                        }
                        items(entries, key = { it.file.absolutePath }) { entry ->
                            GalleryTile(
                                entry = entry,
                                onClick = { preview = entry },
                                onLongClick = { pendingDelete = entry },
                            )
                        }
                    }
                }
            }
        }
    }

    preview?.let { target ->
        GalleryPreviewDialog(target = target, onDismiss = { preview = null })
    }

    if (showClearAll) {
        val totalMb = items.sumOf { it.sizeBytes } / (1024.0 * 1024.0)
        EtaDialog(
            show = true,
            title = stringResource(R.string.image_gallery_clear),
            summary = stringResource(
                R.string.image_gallery_clear_confirm,
                items.size,
                String.format("%.1f", totalMb),
            ),
            onDismissRequest = { showClearAll = false },
            actions = {
                EtaTextButton(
                    text = stringResource(R.string.action_cancel),
                    onClick = { showClearAll = false },
                )
                EtaTextButton(
                    text = stringResource(R.string.action_delete),
                    onClick = {
                        showClearAll = false
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                items.forEach { entry -> runCatching { entry.file.delete() } }
                            }
                            reload()
                        }
                    },
                )
            },
        ) {}
    }

    pendingDelete?.let { target ->
        EtaDialog(
            show = true,
            title = stringResource(R.string.image_gallery_delete_title),
            summary = stringResource(R.string.image_gallery_delete_message),
            onDismissRequest = { pendingDelete = null },
            actions = {
                TextButton(onClick = { pendingDelete = null }) {
                    M3Text(text = stringResource(R.string.action_cancel))
                }
                TextButton(
                    onClick = {
                        pendingDelete = null
                        scope.launch {
                            withContext(Dispatchers.IO) { runCatching { target.file.delete() } }
                            reload()
                        }
                    },
                ) {
                    M3Text(text = stringResource(R.string.action_delete))
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalleryTile(entry: GeneratedGalleryImage, onClick: () -> Unit, onLongClick: () -> Unit) {
    val bitmap by produceState<Bitmap?>(initialValue = null, entry.file.absolutePath) {
        value = withContext(Dispatchers.IO) { decodeThumbnail(entry.file.absolutePath) }
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        ) {
            val image = bitmap
            if (image != null) {
                Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        M3Text(
            text = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(Date(entry.modifiedAt)),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = EtaDimens.SpaceSm),
        )
    }
}

@Composable
private fun GalleryPreviewDialog(target: GeneratedGalleryImage, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(initialValue = null, target.file.absolutePath) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(target.file.absolutePath) }
    }
    val mime = when (target.file.extension.lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        else -> "image/png"
    }
    EtaDialog(
        show = true,
        title = stringResource(R.string.route_image_gallery),
        onDismissRequest = onDismiss,
        actions = {
            TextButton(
                enabled = !saving,
                onClick = {
                    scope.launch {
                        saving = true
                        val ok = withContext(Dispatchers.IO) {
                            runCatching {
                                ChatImageGallery.save(
                                    context = context,
                                    bytes = target.file.readBytes(),
                                    mimeType = mime,
                                    displayName = target.file.name,
                                ) != null
                            }.getOrDefault(false)
                        }
                        saving = false
                        Toast.makeText(
                            context,
                            context.getString(
                                if (ok) R.string.chat_image_saved else R.string.chat_image_save_failed,
                            ),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
            ) {
                M3Text(text = stringResource(R.string.action_save))
            }
            TextButton(
                onClick = {
                    scope.launch {
                        val launched = withContext(Dispatchers.IO) {
                            runCatching {
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    context.packageName + ".fileprovider",
                                    target.file,
                                )
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = mime
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(
                                    Intent.createChooser(intent, null)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                                true
                            }.getOrDefault(false)
                        }
                        if (!launched) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.chat_image_share_failed),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                },
            ) {
                M3Text(text = stringResource(R.string.chat_image_share))
            }
            TextButton(onClick = onDismiss) {
                M3Text(text = stringResource(R.string.action_cancel))
            }
        },
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 按生成日期分组：今天、昨天，再往前的显示具体日期；组内保持时间倒序。 */
private fun galleryGroups(
    items: List<GeneratedGalleryImage>,
    todayLabel: String,
    yesterdayLabel: String,
): List<Pair<String, List<GeneratedGalleryImage>>> {
    if (items.isEmpty()) return emptyList()
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val dateFormat = DateTimeFormatter.ofPattern("M/d")
    val groups = LinkedHashMap<String, MutableList<GeneratedGalleryImage>>()
    items.forEach { entry ->
        val date = Instant.ofEpochMilli(entry.modifiedAt).atZone(zone).toLocalDate()
        val label = when {
            date == today -> todayLabel
            date == today.minusDays(1) -> yesterdayLabel
            else -> date.format(dateFormat)
        }
        groups.getOrPut(label) { mutableListOf() }.add(entry)
    }
    return groups.map { it.key to it.value }
}

/** 目标缩略图边长（dp×3 屏密度，略留余量）。 */
private const val ThumbnailTargetPx = 360

/**
 * 网格缩略图按目标边长降采样解码：原图动辄 2MB、边长上千，
 * 直接全尺寸解码会在滚动时把堆吃满。
 */
private fun decodeThumbnail(path: String, targetPx: Int = ThumbnailTargetPx): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= targetPx && bounds.outHeight / (sample * 2) >= targetPx) {
        sample *= 2
    }
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}
