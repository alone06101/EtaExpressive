package io.github.mangi.eta.ui.markdown.rich

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.ui.components.ChatRemoteClickableImage
import io.github.mangi.eta.ui.components.previewMediaShape

/** 单图高清卡的最大高度：再高会把一条回复撑得看不到下文。 */
private val MAX_SINGLE_IMAGE_HEIGHT = 480.dp

/** 画廊每屏露出的宽度比例：留一点下一张的边缘做「可以左滑」的暗示。 */
private const val GALLERY_PAGE_SPACING = 12

/**
 * 图片画廊块。
 *
 * 一张图走高清大卡（保留原始宽高比，最高 480dp）；
 * 多张图走横向画廊，底部有页码指示。
 *
 * 加载、失败占位与「点击看大图」都交给 [ChatRemoteClickableImage]：
 * 它已经在处理防盗链、Cookie 与失败重试，这里只负责排版。
 */
@Composable
internal fun EtaImageGridCard(
    spec: ImageGridSpec,
    modifier: Modifier = Modifier,
) {
    val items = remember(spec) {
        spec.items.filter { it.url.isNotBlank() }
    }
    if (items.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val header = spec.title?.takeIf { it.isNotBlank() }
        if (header != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = header,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (items.size > 1) {
                    Text(
                        text = items.size.toString() + " 张",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (items.size == 1) {
            val item = items.first()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = MAX_SINGLE_IMAGE_HEIGHT)
                    .clip(previewMediaShape())
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = previewMediaShape(),
                    ),
            ) {
                ChatRemoteClickableImage(
                    source = item.url,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            item.aspectRatio?.takeIf { it > 0f }?.let {
                                Modifier.aspectRatio(it)
                            } ?: Modifier.heightIn(max = MAX_SINGLE_IMAGE_HEIGHT),
                        ),
                    contentScale = ContentScale.Fit,
                )
            }
            item.caption?.takeIf { it.isNotBlank() }?.let { caption ->
                Text(
                    text = caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            GalleryPager(items = items)
        }
    }
}

@Composable
private fun GalleryPager(items: List<ImageGridItemSpec>) {
    val pagerState = rememberPagerState(pageCount = { items.size })
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalPager(
            state = pagerState,
            pageSpacing = GALLERY_PAGE_SPACING.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = MAX_SINGLE_IMAGE_HEIGHT),
        ) { page ->
            val item = items[page]
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(previewMediaShape())
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = previewMediaShape(),
                    ),
            ) {
                ChatRemoteClickableImage(
                    source = item.url,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            item.aspectRatio?.takeIf { it > 0f }?.let {
                                Modifier.aspectRatio(it)
                            } ?: Modifier.heightIn(max = MAX_SINGLE_IMAGE_HEIGHT),
                        ),
                    contentScale = ContentScale.Fit,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.indices.forEach { index ->
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .size(if (index == pagerState.currentPage) 7.dp else 5.dp)
                        .clip(CircleShape)
                        .background(
                            if (index == pagerState.currentPage) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            },
                        ),
                )
            }
        }
        items.getOrNull(pagerState.currentPage)?.caption?.takeIf { it.isNotBlank() }?.let { caption ->
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
