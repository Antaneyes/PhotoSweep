package com.josh.photosweep.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.josh.photosweep.data.MediaItem
import com.josh.photosweep.gecko.GeckoBridge
import com.josh.photosweep.ui.Toss
import com.josh.photosweep.ui.Ink
import com.josh.photosweep.ui.KeepGradient
import com.josh.photosweep.ui.SurfaceHigh
import com.josh.photosweep.ui.TossGradient
import com.josh.photosweep.ui.components.GradientButton
import androidx.compose.material.icons.rounded.Favorite
import com.josh.photosweep.ui.Ink
import com.josh.photosweep.ui.Accent
import com.josh.photosweep.ui.Muted
import com.josh.photosweep.ui.TextHi
import com.josh.photosweep.ui.ScrimDark
import com.josh.photosweep.ui.SurfaceBorder
import com.josh.photosweep.ui.components.MediaFormatters
import com.josh.photosweep.ui.components.VideoPlayer
import com.josh.photosweep.ui.components.rememberMediaImageRequest

@Composable
fun MediaViewer(
    items: List<MediaItem>,
    initialIndex: Int,
    thumbnailCache: Map<String, ByteArray>,
    bridge: GeckoBridge,
    onThumbnail: (MediaItem) -> Unit,
    onPreview: (MediaItem) -> Unit,
    onDismiss: () -> Unit,
    onReturnToDeck: ((MediaItem) -> Unit)? = null,
    onKeep: ((MediaItem) -> Unit)? = null,
    onMoveToBasket: ((MediaItem) -> Unit)? = null
) {
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(items.indices),
        pageCount = { items.size }
    )
    val safeIndex = pagerState.currentPage.coerceIn(items.indices)
    val currentItem = items[safeIndex]

    LaunchedEffect(safeIndex, items) {
        onThumbnail(currentItem)
        if (currentItem.isVideo && currentItem.playableUri.isNullOrBlank()) onPreview(currentItem)
        listOf(safeIndex - 1, safeIndex + 1)
            .filter { it in items.indices }
            .forEach { onThumbnail(items[it]) }
    }

    val formattedDate = remember(currentItem.timestamp) { MediaFormatters.formatDate(currentItem.timestamp) }
    val metaLine = remember(currentItem.width, currentItem.height, currentItem.sizeBytes, currentItem.durationMs) {
        listOf(
            MediaFormatters.formatResolution(currentItem.width, currentItem.height),
            MediaFormatters.formatFileSize(currentItem.sizeBytes),
            MediaFormatters.formatDuration(currentItem.durationMs)
        ).filter(String::isNotEmpty).joinToString(" · ")
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Ink)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val pageItem = items.getOrNull(page) ?: return@HorizontalPager
                ViewerPage(
                    item = pageItem,
                    thumbnailBytes = thumbnailCache[pageItem.mediaKey],
                    bridge = bridge,
                    isActive = page == pagerState.currentPage
                )
            }

            // Top overlay bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(listOf(Ink.copy(alpha = 0.85f), Color.Transparent))
                    )
                    .padding(WindowInsets.statusBars.asPaddingValues())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${safeIndex + 1} / ${items.size}",
                        color = TextHi,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    if (formattedDate.isNotEmpty()) {
                        Text(formattedDate, color = Muted, fontSize = 12.sp)
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.background(ScrimDark, CircleShape)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = TextHi)
                }
            }

            // Bottom metadata + contextual actions bar
            val hasActions = onReturnToDeck != null || onKeep != null || onMoveToBasket != null
            if (metaLine.isNotEmpty() || hasActions) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Ink.copy(alpha = 0.92f)))
                        )
                        .padding(WindowInsets.navigationBars.asPaddingValues())
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    if (metaLine.isNotEmpty()) {
                        Text(metaLine, color = Muted, fontSize = 12.sp)
                        if (hasActions) Spacer(Modifier.height(10.dp))
                    }
                    if (hasActions) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (onReturnToDeck != null) {
                                GradientButton(
                                    text = "Pendientes",
                                    icon = Icons.AutoMirrored.Rounded.Undo,
                                    brush = Brush.linearGradient(listOf(SurfaceHigh, SurfaceHigh)),
                                    onClick = { onReturnToDeck(currentItem) },
                                    height = 50.dp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (onKeep != null) {
                                GradientButton(
                                    text = "Conservar",
                                    icon = Icons.Rounded.Favorite,
                                    brush = KeepGradient,
                                    contentColor = Ink,
                                    onClick = { onKeep(currentItem) },
                                    height = 50.dp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (onMoveToBasket != null) {
                                GradientButton(
                                    text = "Cesta",
                                    icon = Icons.Rounded.DeleteOutline,
                                    brush = TossGradient,
                                    onClick = { onMoveToBasket(currentItem) },
                                    height = 50.dp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerPage(
    item: MediaItem,
    thumbnailBytes: ByteArray?,
    bridge: GeckoBridge,
    isActive: Boolean
) {
    var zoom by remember(item.mediaKey) { mutableFloatStateOf(1f) }
    var pan by remember(item.mediaKey) { mutableStateOf(Offset.Zero) }
    var viewportSize by remember(item.mediaKey) { mutableStateOf(IntSize.Zero) }
    val request = rememberMediaImageRequest(item, thumbnailBytes, crossfade = false)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { viewportSize = it }
            .pointerInput(item.mediaKey) {
                detectTapGestures(
                    onDoubleTap = {
                        if (zoom > 1.05f) {
                            zoom = 1f
                            pan = Offset.Zero
                        } else {
                            zoom = 2.5f
                            pan = Offset.Zero
                        }
                    }
                )
            }
            .pointerInput(item.mediaKey) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } >= 2) {
                            val nextZoom = (zoom * event.calculateZoom()).coerceIn(1f, 5f)
                            zoom = nextZoom
                            val rawPan = if (nextZoom <= 1.01f) Offset.Zero else pan + event.calculatePan()
                            pan = Offset(
                                x = MediaFormatters.clampPan(rawPan.x, viewportSize.width, nextZoom),
                                y = MediaFormatters.clampPan(rawPan.y, viewportSize.height, nextZoom)
                            )
                            event.changes.forEach { it.consume() }
                        }
                        if (event.changes.none { it.pressed }) break
                    }
                }
            }
    ) {
        if (item.isVideo && !item.playableUri.isNullOrBlank()) {
            VideoPlayer(
                url = item.playableUri!!,
                bridge = bridge,
                muted = false,
                isActive = isActive
            )
        } else {
            AsyncImage(
                model = request,
                contentDescription = if (item.isVideo) "Vídeo" else "Foto",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = pan.x
                        translationY = pan.y
                    }
            )
            if (item.isVideo) {
                CircularProgressIndicator(
                    color = Accent,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }
}
