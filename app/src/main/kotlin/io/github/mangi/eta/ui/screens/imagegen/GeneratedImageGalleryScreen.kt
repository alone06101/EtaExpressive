package io.github.mangi.eta.ui.screens.imagegen

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.media.GeneratedGalleryImage
import io.github.mangi.eta.agent.media.GeneratedImageGalleryIndex
import io.github.mangi.eta.ui.adaptive.EtaDialog
import io.github.mangi.eta.ui.adaptive.EtaDimens
import io.github.mangi.eta.ui.adaptive.EtaScaffoldPage
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 本地画廊：列出模型生成过的图片。
 *
 * 数据源是聊天图片缓存里带 generated- 前缀的文件（用户上传的附件不在其列）。
 * 列表项显示缩略图与生成时间，点击后弹出全屏预览；保存与分享沿用聊天图片的既有能力。
 */
@Composable
internal fun GeneratedImageGalleryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var items by remember { mutableStateOf<List<GeneratedGalleryImage>>(emptyList()) }
    var preview by remember { mutableStateOf<GeneratedGalleryImage?>(null) }

    LaunchedEffect(Unit) {
        loading = true
        items = withContext(Dispatchers.IO) { GeneratedImageGalleryIndex.scan(context) }
        loading = false
    }

    EtaScaffoldPage(title = stringResource(R.string.settings_image_gallery), onBack = onBack) {
        if (items.isEmpty() && !loading) {
            item {
                M3Text(
                    text = stringResource(R.string.image_gallery_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(EtaDimens.SpaceLg),
                )
            }
        } else {
            items(items, key = { it.file.absolutePath }) { entry ->
                GalleryRow(entry = entry, onClick = { preview = entry })
            }
        }
    }

    preview?.let { target ->
        GalleryPreviewDialog(target = target, onDismiss = { preview = null })
    }
}

@Composable
private fun GalleryRow(entry: GeneratedGalleryImage, onClick: () -> Unit) {
    val bitmap by produceState<Bitmap?>(initialValue = null, entry.file.absolutePath) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(entry.file.absolutePath) }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = EtaDimens.SpaceLg, vertical = EtaDimens.SpaceSm),
        horizontalArrangement = Arrangement.spacedBy(EtaDimens.SpaceMd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(EtaDimens.EmptyStateHintIconSize)
                    .aspectRatio(1f),
            )
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            M3Text(
                text = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                    .format(Date(entry.modifiedAt)),
                style = MaterialTheme.typography.bodyMedium,
            )
            M3Text(
                text = (entry.sizeBytes / 1024).toString() + " KB",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        androidx.compose.material3.TextButton(onClick = onClick) {
            M3Text(text = stringResource(R.string.image_gallery_open))
        }
    }
}

@Composable
private fun GalleryPreviewDialog(target: GeneratedGalleryImage, onDismiss: () -> Unit) {
    val bitmap by produceState<Bitmap?>(initialValue = null, target.file.absolutePath) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(target.file.absolutePath) }
    }
    EtaDialog(
        show = true,
        title = stringResource(R.string.route_image_gallery),
        onDismissRequest = onDismiss,
    ) {
        Column(modifier = Modifier.padding(EtaDimens.SpaceSm)) {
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
}
