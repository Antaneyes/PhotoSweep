package com.josh.photosweep.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.josh.photosweep.data.MediaFilter
import com.josh.photosweep.data.MediaItem
import com.josh.photosweep.data.MediaSource
import com.josh.photosweep.data.ReviewStatus
import com.josh.photosweep.gecko.GeckoBridge
import com.josh.photosweep.ui.Accent
import com.josh.photosweep.ui.Amber
import com.josh.photosweep.ui.Ink
import com.josh.photosweep.ui.KeepGradient
import com.josh.photosweep.ui.KeepStart
import com.josh.photosweep.ui.Muted
import com.josh.photosweep.ui.NightGradient
import com.josh.photosweep.ui.ScrimDark
import com.josh.photosweep.ui.Surface
import com.josh.photosweep.ui.SurfaceBorder
import com.josh.photosweep.ui.SurfaceHigh
import com.josh.photosweep.ui.TextHi
import com.josh.photosweep.ui.Toss
import com.josh.photosweep.ui.TossGradient
import com.josh.photosweep.ui.components.GradientButton
import com.josh.photosweep.ui.components.GradientProgressBar
import com.josh.photosweep.ui.components.MediaFormatters
import com.josh.photosweep.ui.components.RoundIconButton
import com.josh.photosweep.ui.components.SegmentedPills
import com.josh.photosweep.ui.components.VideoDurationPill
import com.josh.photosweep.ui.components.pressable
import com.josh.photosweep.ui.components.rememberMediaImageRequest

private data class GallerySection(val title: String, val items: List<MediaItem>)

private fun List<MediaItem>.filteredBy(filter: MediaFilter): List<MediaItem> = when (filter) {
    MediaFilter.ALL -> this
    MediaFilter.PHOTOS -> filterNot(MediaItem::isVideo)
    MediaFilter.VIDEOS -> filter(MediaItem::isVideo)
}

private fun groupByMonth(items: List<MediaItem>): List<GallerySection> {
    val sections = LinkedHashMap<String, MutableList<MediaItem>>()
    items.forEach { item ->
        sections.getOrPut(MediaFormatters.formatMonth(item.timestamp)) { mutableListOf() }.add(item)
    }
    return sections.map { (title, list) -> GallerySection(title, list) }
}

private val FlatSurface = Brush.linearGradient(listOf(SurfaceHigh, SurfaceHigh))

/** Acción que se aplica a la selección múltiple. */
private data class BulkAction(
    val label: String,
    val icon: ImageVector,
    val brush: Brush,
    val contentColor: Color,
    val run: (List<MediaItem>) -> Unit
)

@Composable
fun KeptScreen(
    items: List<MediaItem>,
    thumbnailCache: Map<String, ByteArray>,
    bridge: GeckoBridge,
    onBack: () -> Unit,
    onReturnToDeck: (MediaItem) -> Unit,
    onMoveToBasket: (MediaItem) -> Unit,
    onBulkUpdate: (List<MediaItem>, ReviewStatus) -> Unit,
    onThumbnail: (MediaItem) -> Unit,
    onPreview: (MediaItem) -> Unit
) {
    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    var activeFilter by remember { mutableStateOf(MediaFilter.ALL) }
    val filteredItems = remember(items, activeFilter) { items.filteredBy(activeFilter) }

    GalleryScaffold(
        title = "Conservadas",
        subtitle = "${MediaFormatters.formatCount(items.size)} recuerdos a salvo",
        accentBrush = KeepGradient,
        headerIcon = Icons.Rounded.Favorite,
        items = items,
        filteredItems = filteredItems,
        activeFilter = activeFilter,
        onFilter = { activeFilter = it },
        thumbnailCache = thumbnailCache,
        onThumbnail = onThumbnail,
        onBack = onBack,
        onOpen = { selectedIndex = it },
        emptyIcon = Icons.Rounded.Favorite,
        emptyText = if (items.isEmpty()) "Aún no has conservado nada.\nDesliza a la derecha lo que quieras guardar."
        else "No hay elementos para este filtro",
        bulkActions = listOf(
            BulkAction("A pendientes", Icons.AutoMirrored.Rounded.Undo, FlatSurface, TextHi) {
                onBulkUpdate(it, ReviewStatus.UNSEEN)
            },
            BulkAction("A la cesta", Icons.Rounded.DeleteOutline, TossGradient, Color.White) {
                onBulkUpdate(it, ReviewStatus.BASKET)
            }
        )
    )

    selectedIndex?.let { index ->
        MediaViewer(
            items = filteredItems,
            initialIndex = index,
            thumbnailCache = thumbnailCache,
            bridge = bridge,
            onThumbnail = onThumbnail,
            onPreview = onPreview,
            onDismiss = { selectedIndex = null },
            onReturnToDeck = onReturnToDeck,
            onMoveToBasket = onMoveToBasket
        )
    }
}

@Composable
fun BasketScreen(
    items: List<MediaItem>,
    basketBytes: Long,
    thumbnailCache: Map<String, ByteArray>,
    bridge: GeckoBridge,
    trashing: Boolean,
    progress: Pair<Int, Int>?,
    onBack: () -> Unit,
    onReturn: (MediaItem) -> Unit,
    onKeep: (MediaItem) -> Unit,
    onBulkUpdate: (List<MediaItem>, ReviewStatus) -> Unit,
    onClearBasket: () -> Unit,
    onThumbnail: (MediaItem) -> Unit,
    onPreview: (MediaItem) -> Unit,
    onTrash: () -> Unit,
    source: MediaSource
) {
    var confirmTrash by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    var activeFilter by remember { mutableStateOf(MediaFilter.ALL) }
    val filteredItems = remember(items, activeFilter) { items.filteredBy(activeFilter) }
    val formattedBytes = remember(basketBytes) { MediaFormatters.formatFileSize(basketBytes) }
    val failed = remember(items) { items.count { it.status == ReviewStatus.FAILED } }

    GalleryScaffold(
        title = "Cesta",
        subtitle = buildString {
            append("${MediaFormatters.formatCount(items.size)} elementos")
            if (formattedBytes.isNotEmpty() && items.isNotEmpty()) append(" · $formattedBytes")
            if (failed > 0) append(" · $failed con error")
        },
        accentBrush = TossGradient,
        headerIcon = Icons.Rounded.DeleteOutline,
        items = items,
        filteredItems = filteredItems,
        activeFilter = activeFilter,
        onFilter = { activeFilter = it },
        thumbnailCache = thumbnailCache,
        onThumbnail = onThumbnail,
        onBack = onBack,
        onOpen = { selectedIndex = it },
        emptyIcon = Icons.Rounded.DeleteSweep,
        emptyText = if (items.isEmpty()) "La cesta está vacía.\nDesliza a la izquierda lo que sobre."
        else "No hay elementos para este filtro",
        headerAction = if (items.isNotEmpty() && !trashing) {
            { HeaderChip("Vaciar", onClick = { confirmClear = true }) }
        } else null,
        bulkActions = listOf(
            BulkAction("Sacar", Icons.AutoMirrored.Rounded.Undo, FlatSurface, TextHi) {
                onBulkUpdate(it, ReviewStatus.UNSEEN)
            },
            BulkAction("Conservar", Icons.Rounded.Favorite, KeepGradient, Ink) {
                onBulkUpdate(it, ReviewStatus.KEPT)
            }
        ),
        footer = {
            BasketFooter(
                count = items.size,
                formattedBytes = formattedBytes,
                source = source,
                trashing = trashing,
                progress = progress,
                onTrash = { confirmTrash = true }
            )
        }
    )

    if (confirmTrash) {
        AlertDialog(
            onDismissRequest = { confirmTrash = false },
            containerColor = Surface,
            icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = Toss) },
            title = { Text("¿Mover ${items.size} elementos a la papelera?") },
            text = {
                Text(
                    when {
                        source == MediaSource.GOOGLE_PHOTOS ->
                            "Usa una API no oficial. Irán a la papelera de Google Fotos, desde donde se pueden recuperar."
                        Build.VERSION.SDK_INT >= 30 ->
                            "Android pedirá permiso para moverlos a su papelera." +
                                if (formattedBytes.isNotEmpty()) " Liberarás aprox. $formattedBytes." else ""
                        else ->
                            "Esta versión de Android no tiene papelera: se borrarán definitivamente."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmTrash = false
                    onTrash()
                }) { Text("Mover a la papelera", fontWeight = FontWeight.Bold, color = Toss) }
            },
            dismissButton = {
                TextButton(onClick = { confirmTrash = false }) { Text("Cancelar", color = Muted) }
            }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = Surface,
            icon = { Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, tint = Accent) },
            title = { Text("¿Vaciar la cesta?") },
            text = { Text("Los ${items.size} elementos volverán a pendientes. No se borra nada.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClearBasket()
                }) { Text("Devolver todos", fontWeight = FontWeight.Bold, color = Accent) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancelar", color = Muted) }
            }
        )
    }

    selectedIndex?.let { index ->
        MediaViewer(
            items = filteredItems,
            initialIndex = index,
            thumbnailCache = thumbnailCache,
            bridge = bridge,
            onThumbnail = onThumbnail,
            onPreview = onPreview,
            onDismiss = { selectedIndex = null },
            onReturnToDeck = onReturn,
            onKeep = onKeep
        )
    }
}

@Composable
private fun GalleryScaffold(
    title: String,
    subtitle: String,
    accentBrush: Brush,
    headerIcon: ImageVector,
    items: List<MediaItem>,
    filteredItems: List<MediaItem>,
    activeFilter: MediaFilter,
    onFilter: (MediaFilter) -> Unit,
    thumbnailCache: Map<String, ByteArray>,
    onThumbnail: (MediaItem) -> Unit,
    onBack: () -> Unit,
    onOpen: (Int) -> Unit,
    emptyIcon: ImageVector,
    emptyText: String,
    bulkActions: List<BulkAction>,
    headerAction: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    var selection by remember { mutableStateOf(emptySet<String>()) }
    val validKeys = remember(items) { items.map(MediaItem::mediaKey).toSet() }
    // Quitar de la selección lo que ya no está (tras aplicar una acción).
    val activeSelection = selection intersect validKeys
    val selecting = activeSelection.isNotEmpty()

    val sections = remember(filteredItems) { groupByMonth(filteredItems) }
    val indexByKey = remember(filteredItems) {
        filteredItems.withIndex().associate { (i, item) -> item.mediaKey to i }
    }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BackHandler(enabled = selecting) { selection = emptySet() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NightGradient)
            .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selecting) {
                RoundIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Cancelar selección",
                    onClick = { selection = emptySet() },
                    size = 42.dp
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    if (activeSelection.size == 1) "1 seleccionado" else "${activeSelection.size} seleccionados",
                    color = TextHi,
                    fontWeight = FontWeight.Black,
                    fontSize = 20.sp,
                    modifier = Modifier.weight(1f)
                )
                HeaderChip("Todos", icon = Icons.Rounded.SelectAll, onClick = {
                    selection = filteredItems.map(MediaItem::mediaKey).toSet()
                })
            } else {
                RoundIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Volver",
                    onClick = onBack,
                    size = 42.dp
                )
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(accentBrush),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(headerIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = TextHi, fontWeight = FontWeight.Black, fontSize = 24.sp, lineHeight = 26.sp)
                    Text(subtitle, color = Muted, fontSize = 12.sp, maxLines = 1)
                }
                headerAction?.invoke()
            }
        }

        if (items.isNotEmpty()) {
            SegmentedPills(
                options = MediaFilter.entries.toList(),
                selected = activeFilter,
                label = { it.label },
                onSelect = onFilter,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                height = 40.dp
            )
            if (!selecting) {
                Text(
                    "Mantén pulsado para seleccionar varios",
                    color = Muted.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }
        }

        Box(Modifier.weight(1f)) {
            if (filteredItems.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(CircleShape)
                            .background(SurfaceHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(emptyIcon, contentDescription = null, tint = Muted, modifier = Modifier.size(40.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(emptyText, color = Muted, textAlign = TextAlign.Center, fontSize = 15.sp, lineHeight = 21.sp)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 84.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = 4.dp,
                        bottom = if (footer == null) navBottom + 24.dp else 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    sections.forEach { section ->
                        item(
                            key = "header-${section.title}",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "header"
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Text(section.title, color = TextHi, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                                Spacer(Modifier.width(8.dp))
                                Text("${section.items.size}", color = Muted, fontSize = 12.sp)
                            }
                        }
                        items(section.items, key = { it.mediaKey }, contentType = { "tile" }) { item ->
                            val key = item.mediaKey
                            GalleryTile(
                                item = item,
                                thumbnailBytes = thumbnailCache[key],
                                selecting = selecting,
                                selected = key in activeSelection,
                                onThumbnail = onThumbnail,
                                onClick = {
                                    if (selecting) {
                                        selection = if (key in activeSelection) activeSelection - key
                                        else activeSelection + key
                                    } else {
                                        indexByKey[key]?.let(onOpen)
                                    }
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    selection = activeSelection + key
                                }
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = selecting,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(Surface)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .padding(bottom = navBottom),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                bulkActions.forEach { action ->
                    GradientButton(
                        text = action.label,
                        icon = action.icon,
                        brush = action.brush,
                        contentColor = action.contentColor,
                        height = 52.dp,
                        onClick = {
                            val chosen = items.filter { it.mediaKey in activeSelection }
                            selection = emptySet()
                            action.run(chosen)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (!selecting && footer != null) footer()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalleryTile(
    item: MediaItem,
    thumbnailBytes: ByteArray?,
    selecting: Boolean,
    selected: Boolean,
    onThumbnail: (MediaItem) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val request = rememberMediaImageRequest(item, thumbnailBytes, crossfade = true)
    val scale by animateFloatAsState(if (selected) 0.86f else 1f, label = "tileScale")
    val shape = RoundedCornerShape(if (selected) 16.dp else 6.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .scale(scale)
                .clip(shape)
                .background(Surface)
        ) {
            AsyncImage(
                model = request,
                onError = { onThumbnail(item) },
                contentDescription = if (item.isVideo) "Vídeo" else "Foto",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (item.isVideo) {
                VideoDurationPill(
                    durationMs = item.durationMs,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(5.dp)
                )
            }
            if (item.status == ReviewStatus.FAILED) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .size(22.dp)
                        .background(ScrimDark, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.WarningAmber,
                        contentDescription = "Falló el último intento",
                        tint = Amber,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        if (selecting) {
            Icon(
                if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (selected) "Seleccionado" else "No seleccionado",
                tint = if (selected) KeepStart else Color.White.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(24.dp)
                    .background(if (selected) Ink else ScrimDark, CircleShape)
            )
        }
    }
}

@Composable
private fun HeaderChip(text: String, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Surface)
            .border(1.dp, SurfaceBorder, RoundedCornerShape(999.dp))
            .pressable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(text, color = TextHi, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun BasketFooter(
    count: Int,
    formattedBytes: String,
    source: MediaSource,
    trashing: Boolean,
    progress: Pair<Int, Int>?,
    onTrash: () -> Unit
) {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface)
            .border(1.dp, SurfaceBorder, shape)
            .padding(horizontal = 18.dp, vertical = 16.dp)
            .padding(bottom = navBottom)
    ) {
        if (trashing && progress != null) {
            Text(
                "Moviendo a la papelera… ${progress.first}/${progress.second}",
                color = TextHi,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            GradientProgressBar(
                progress = if (progress.second == 0) 0f else progress.first.toFloat() / progress.second,
                brush = TossGradient,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            GradientButton(
                text = if (formattedBytes.isNotEmpty() && count > 0) "Liberar $formattedBytes"
                else "Mover $count a la papelera",
                subtitle = if (count > 0) {
                    when {
                        source == MediaSource.GOOGLE_PHOTOS -> "$count elementos · a la papelera de Google Fotos"
                        Build.VERSION.SDK_INT >= 30 -> "$count elementos · a la papelera de Android"
                        else -> "$count elementos · se borran definitivamente"
                    }
                } else null,
                brush = TossGradient,
                icon = Icons.Rounded.DeleteOutline,
                enabled = count > 0,
                onClick = onTrash,
                height = 62.dp,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Nada se borra hasta que confirmes.",
                color = Muted,
                fontSize = 11.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}
