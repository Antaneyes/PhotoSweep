package com.josh.photosweep.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.josh.photosweep.data.DeckOrder
import com.josh.photosweep.data.MediaFilter
import com.josh.photosweep.data.MediaItem
import com.josh.photosweep.data.MediaSource
import com.josh.photosweep.data.ReviewStatus
import com.josh.photosweep.gecko.GeckoBridge
import com.josh.photosweep.ui.Toss
import com.josh.photosweep.ui.Ink
import com.josh.photosweep.ui.Accent
import com.josh.photosweep.ui.AccentDim
import com.josh.photosweep.ui.Muted
import com.josh.photosweep.ui.TextHi
import com.josh.photosweep.ui.ScrimDark
import com.josh.photosweep.ui.Surface
import com.josh.photosweep.ui.SurfaceBorder
import com.josh.photosweep.ui.SurfaceHigh
import com.josh.photosweep.ui.components.DeckOptionsSheet
import com.josh.photosweep.ui.components.GradientButton
import com.josh.photosweep.ui.components.GradientCircleButton
import com.josh.photosweep.ui.components.GradientProgressBar
import com.josh.photosweep.ui.components.RoundIconButton
import com.josh.photosweep.ui.components.SoftButton
import com.josh.photosweep.ui.components.pressable
import com.josh.photosweep.ui.Amber
import com.josh.photosweep.ui.KeepGradient
import com.josh.photosweep.ui.KeepStart
import com.josh.photosweep.ui.TossGradient
import com.josh.photosweep.ui.TossStart
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import com.josh.photosweep.ui.components.InfoBadge
import com.josh.photosweep.ui.components.MediaFormatters
import com.josh.photosweep.ui.components.VideoDurationPill
import com.josh.photosweep.ui.components.VideoPlayer
import com.josh.photosweep.ui.components.rememberMediaImageRequest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign

@Composable
fun SwipeScreen(
    deck: List<MediaItem>,
    thumbnailCache: Map<String, ByteArray>,
    bridge: GeckoBridge,
    source: MediaSource,
    filter: MediaFilter,
    deckOrder: DeckOrder,
    basketCount: Int,
    sessionReviewed: Int,
    previewLoadingKey: String?,
    canUndo: Boolean,
    onBack: () -> Unit,
    onBasket: () -> Unit,
    onReview: (MediaItem, ReviewStatus) -> Unit,
    onUndo: () -> Unit,
    onPreview: (MediaItem) -> Unit,
    onVideoError: (MediaItem) -> Unit,
    onThumbnail: (MediaItem) -> Unit,
    onSelectFilter: (MediaFilter) -> Unit,
    onSelectOrder: (DeckOrder) -> Unit,
    onReshuffle: () -> Unit
) {
    val item = deck.firstOrNull()
    val nextItem = deck.getOrNull(1)
    var showOptions by remember { mutableStateOf(false) }
    var programmaticTrigger by remember(item?.mediaKey) { mutableStateOf<ReviewStatus?>(null) }
    var dragProgress by remember(item?.mediaKey) { mutableFloatStateOf(0f) }
    var cardContainerSize by remember { mutableStateOf(IntSize.Zero) }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(deck.take(4).map(MediaItem::mediaKey)) {
        deck.take(4).forEach(onThumbnail)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink)
            .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
            .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
    ) {
        // Barra superior: progreso de la sesión, mazo y cesta
        val sessionTotal = sessionReviewed + deck.size
        val sessionProgress = if (sessionTotal == 0) 0f else sessionReviewed.toFloat() / sessionTotal
        val animatedSession by animateFloatAsState(sessionProgress, tween(400), label = "session")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Volver",
                onClick = onBack,
                size = 42.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (deck.isEmpty()) "¡Mazo terminado!"
                    else "${MediaFormatters.formatCount(deck.size)} por revisar",
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp,
                    color = TextHi
                )
                Row(
                    modifier = Modifier.pressable { showOptions = true },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = Accent, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "${deckOrder.label} · ${filter.label}",
                        color = Muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (basketCount > 0) TossGradient else Brush.linearGradient(listOf(Surface, Surface)))
                    .pressable(onClick = onBasket)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "Cesta",
                    tint = if (basketCount > 0) Color.White else Muted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    MediaFormatters.formatCount(basketCount),
                    color = if (basketCount > 0) Color.White else Muted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GradientProgressBar(
                progress = animatedSession,
                brush = KeepGradient,
                height = 6.dp,
                modifier = Modifier.weight(1f)
            )
            if (sessionReviewed > 0) {
                Spacer(Modifier.width(10.dp))
                Text(
                    "+$sessionReviewed",
                    color = Accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }

        // Card Stack Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .onSizeChanged { cardContainerSize = it },
            contentAlignment = Alignment.Center
        ) {
            if (item == null) {
                EmptyDeck(
                    basketCount = basketCount,
                    sessionReviewed = sessionReviewed,
                    hasActiveFilter = filter != MediaFilter.ALL,
                    onBasket = onBasket,
                    onChangeFilter = { showOptions = true },
                    onBack = onBack
                )
            } else {
                // Background peeking next card for depth
                if (nextItem != null) {
                    val backScale = 0.94f + (0.06f * dragProgress)
                    val dimAlpha = (1f - dragProgress) * 0.30f
                    NextCardPreview(
                        item = nextItem,
                        thumbnailBytes = thumbnailCache[nextItem.mediaKey],
                        scale = backScale,
                        dimAlpha = dimAlpha
                    )
                }

                // Active top swipeable card
                SwipeCard(
                    item = item,
                    thumbnailBytes = thumbnailCache[item.mediaKey],
                    bridge = bridge,
                    cardSize = cardContainerSize,
                    isLoadingPreview = previewLoadingKey == item.mediaKey,
                    programmaticDecision = programmaticTrigger,
                    onDragProgress = { dragProgress = it },
                    onKeep = { onReview(item, ReviewStatus.KEPT) },
                    onBasket = { onReview(item, ReviewStatus.BASKET) },
                    onPreview = { onPreview(item) },
                    onVideoError = { onVideoError(item) }
                )
            }
        }

        // Acciones inferiores
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 40.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val actionsEnabled = item != null && programmaticTrigger == null
            GradientCircleButton(
                icon = Icons.Rounded.Close,
                contentDescription = "A la cesta",
                brush = TossGradient,
                enabled = actionsEnabled,
                onClick = { if (actionsEnabled) programmaticTrigger = ReviewStatus.BASKET },
                size = 70.dp,
                iconSize = 34.dp
            )
            RoundIconButton(
                icon = Icons.AutoMirrored.Rounded.Undo,
                contentDescription = "Deshacer",
                enabled = canUndo,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onUndo()
                },
                size = 50.dp,
                tint = Amber,
                container = SurfaceHigh
            )
            GradientCircleButton(
                icon = Icons.Rounded.Favorite,
                contentDescription = "Conservar",
                brush = KeepGradient,
                enabled = actionsEnabled,
                onClick = { if (actionsEnabled) programmaticTrigger = ReviewStatus.KEPT },
                size = 70.dp,
                iconSize = 32.dp,
                iconTint = Ink
            )
        }
    }

    if (showOptions) {
        DeckOptionsSheet(
            source = source,
            selectedFilter = filter,
            selectedOrder = deckOrder,
            onSelectFilter = onSelectFilter,
            onSelectOrder = onSelectOrder,
            onReshuffle = onReshuffle,
            onDismiss = { showOptions = false }
        )
    }
}

@Composable
private fun NextCardPreview(
    item: MediaItem,
    thumbnailBytes: ByteArray?,
    scale: Float,
    dimAlpha: Float
) {
    val request = rememberMediaImageRequest(item, thumbnailBytes, crossfade = false)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(30.dp))
            .background(Surface)
    ) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (dimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimAlpha))
            )
        }
    }
}

@Composable
private fun SwipeCard(
    item: MediaItem,
    thumbnailBytes: ByteArray?,
    bridge: GeckoBridge,
    cardSize: IntSize,
    isLoadingPreview: Boolean,
    programmaticDecision: ReviewStatus?,
    onDragProgress: (Float) -> Unit,
    onKeep: () -> Unit,
    onBasket: () -> Unit,
    onPreview: () -> Unit,
    onVideoError: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val offsetX = remember(item.mediaKey) { Animatable(0f) }
    val offsetY = remember(item.mediaKey) { Animatable(0f) }
    var isCommitting by remember(item.mediaKey) { mutableStateOf(false) }
    var crossedThreshold by remember(item.mediaKey) { mutableStateOf(false) }

    var viewportSize by remember { mutableStateOf(cardSize) }
    val effectiveSize = if (viewportSize != IntSize.Zero) viewportSize else cardSize
    val coverZoom = remember(item.width, item.height, effectiveSize) {
        MediaFormatters.calculateCoverZoom(
            imageWidth = item.width,
            imageHeight = item.height,
            viewportWidth = effectiveSize.width,
            viewportHeight = effectiveSize.height
        )
    }
    var zoom by remember(item.mediaKey, coverZoom) { mutableFloatStateOf(coverZoom) }
    var imagePan by remember(item.mediaKey, coverZoom) { mutableStateOf(Offset.Zero) }
    var videoMuted by remember(item.mediaKey) { mutableStateOf(false) }

    val isDefaultZoom = abs(zoom - coverZoom) < 0.04f && imagePan == Offset.Zero
    val minThresholdPx = with(density) { 96.dp.toPx() }
    val flingVelocityPx = with(density) { 750.dp.toPx() }
    val thresholdPx = max(effectiveSize.width * 0.28f, minThresholdPx)

    fun commitSwipe(keep: Boolean) {
        if (isCommitting) return
        isCommitting = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            val exitDistance = max(effectiveSize.width * 1.45f, 1100f)
            val targetX = if (keep) exitDistance else -exitDistance
            offsetX.animateTo(
                targetValue = targetX,
                animationSpec = tween(durationMillis = 210, easing = FastOutLinearInEasing)
            )
            onDragProgress(1f)
            if (keep) onKeep() else onBasket()
        }
    }

    LaunchedEffect(programmaticDecision) {
        when (programmaticDecision) {
            ReviewStatus.KEPT -> commitSwipe(keep = true)
            ReviewStatus.BASKET -> commitSwipe(keep = false)
            else -> Unit
        }
    }

    val currentX = offsetX.value
    val swipeRatio = (abs(currentX) / thresholdPx).coerceIn(0f, 1f)
    LaunchedEffect(swipeRatio) {
        onDragProgress(swipeRatio)
    }

    val isKeepDirection = currentX >= 0f
    val directionColor = if (isKeepDirection) KeepStart else TossStart
    val directionText = if (isKeepDirection) "¡ME QUEDO!" else "A LA CESTA"
    val stampAlpha = ((abs(currentX) - thresholdPx * 0.18f) / (thresholdPx * 0.65f)).coerceIn(0f, 1f)

    val formattedDate = remember(item.timestamp) { MediaFormatters.formatDate(item.timestamp) }
    val formattedSize = remember(item.sizeBytes) { MediaFormatters.formatFileSize(item.sizeBytes) }
    val formattedResolution = remember(item.width, item.height) {
        MediaFormatters.formatResolution(item.width, item.height)
    }
    val imageRequest = rememberMediaImageRequest(item, thumbnailBytes, crossfade = false)

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationX = offsetX.value
                translationY = offsetY.value * 0.18f
                rotationZ = (offsetX.value / max(effectiveSize.width.toFloat(), 1f)) * 14f
            }
            .shadow(24.dp, RoundedCornerShape(30.dp), spotColor = Color.Black)
            .pointerInput(item.mediaKey, isDefaultZoom, thresholdPx) {
                val velocityTracker = VelocityTracker()
                detectDragGestures(
                    onDragStart = {
                        velocityTracker.resetTracking()
                        crossedThreshold = false
                    },
                    onDragEnd = {
                        if (isCommitting) return@detectDragGestures
                        if (!isDefaultZoom) {
                            scope.launch {
                                offsetX.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
                                offsetY.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
                            }
                            return@detectDragGestures
                        }
                        val vx = velocityTracker.calculateVelocity().x
                        val shouldCommit = abs(offsetX.value) > thresholdPx ||
                            (abs(vx) > flingVelocityPx && abs(offsetX.value) > thresholdPx * 0.35f &&
                                sign(vx) == sign(offsetX.value))
                        if (shouldCommit) {
                            commitSwipe(keep = offsetX.value > 0f)
                        } else {
                            scope.launch {
                                launch {
                                    offsetX.animateTo(
                                        0f,
                                        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)
                                    )
                                }
                                launch {
                                    offsetY.animateTo(
                                        0f,
                                        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)
                                    )
                                }
                            }
                        }
                    },
                    onDragCancel = {
                        if (!isCommitting) {
                            scope.launch {
                                launch { offsetX.animateTo(0f, spring(Spring.DampingRatioMediumBouncy)) }
                                launch { offsetY.animateTo(0f, spring(Spring.DampingRatioMediumBouncy)) }
                            }
                        }
                    },
                    onDrag = { change, dragAmount ->
                        if (isCommitting || change.pressed.not()) return@detectDragGestures
                        if (!isDefaultZoom) {
                            // When zoomed, single finger pans the image cleanly within bounds
                            change.consume()
                            imagePan = Offset(
                                x = MediaFormatters.clampPan(imagePan.x + dragAmount.x, effectiveSize.width, zoom),
                                y = MediaFormatters.clampPan(imagePan.y + dragAmount.y, effectiveSize.height, zoom)
                            )
                            return@detectDragGestures
                        }
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val nextX = offsetX.value + dragAmount.x
                        val nextY = offsetY.value + dragAmount.y
                        val nowCrossed = abs(nextX) > thresholdPx
                        if (nowCrossed && !crossedThreshold) {
                            crossedThreshold = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } else if (!nowCrossed && crossedThreshold) {
                            crossedThreshold = false
                        }
                        scope.launch {
                            offsetX.snapTo(nextX)
                            offsetY.snapTo(nextY)
                        }
                    }
                )
            },
        shape = RoundedCornerShape(30.dp),
        color = Surface,
        border = if (stampAlpha > 0.05f) {
            BorderStroke(3.dp, directionColor.copy(alpha = stampAlpha))
        } else null
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { viewportSize = it }
        ) {
            if (item.isVideo && !item.playableUri.isNullOrBlank()) {
                VideoPlayer(
                    url = item.playableUri!!,
                    bridge = bridge,
                    muted = videoMuted,
                    isActive = true,
                    onError = onVideoError
                )
            } else {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = "Foto en revisión",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = imagePan.x
                            translationY = imagePan.y
                        }
                        .pointerInput(item.mediaKey, coverZoom) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (abs(zoom - 1f) < 0.05f) {
                                        zoom = max(coverZoom, 2.2f)
                                    } else if (abs(zoom - coverZoom) < 0.05f) {
                                        zoom = 1f
                                    } else {
                                        zoom = coverZoom
                                    }
                                    imagePan = Offset.Zero
                                }
                            )
                        }
                        .pointerInput(item.mediaKey, coverZoom) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.changes.count { it.pressed } >= 2) {
                                        val nextZoom = (zoom * event.calculateZoom())
                                            .coerceIn(1f, max(5f, coverZoom))
                                        zoom = nextZoom
                                        val rawPan = if (nextZoom <= 1.01f) {
                                            Offset.Zero
                                        } else {
                                            imagePan + event.calculatePan()
                                        }
                                        imagePan = Offset(
                                            x = MediaFormatters.clampPan(rawPan.x, effectiveSize.width, nextZoom),
                                            y = MediaFormatters.clampPan(rawPan.y, effectiveSize.height, nextZoom)
                                        )
                                        event.changes.forEach { it.consume() }
                                    }
                                    if (event.changes.none { it.pressed }) break
                                }
                            }
                        }
                )
            }

            // Subtle directional tint wash while dragging
            if (stampAlpha > 0.02f) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(directionColor.copy(alpha = stampAlpha * 0.16f))
                )
            }

            // Top-left zoom indicator when zoomed
            if (!isDefaultZoom && !item.isVideo) {
                val locale = androidx.compose.ui.platform.LocalLocale.current.platformLocale
                InfoBadge(
                    text = String.format(locale, "%.1f× · 2× toque para ajustar", zoom),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp),
                    accent = Accent
                )
            }

            // Top-right video mute button
            if (item.isVideo && !item.playableUri.isNullOrBlank()) {
                IconButton(
                    onClick = { videoMuted = !videoMuted },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp)
                        .background(ScrimDark, CircleShape)
                ) {
                    Icon(
                        if (videoMuted) Icons.AutoMirrored.Rounded.VolumeOff
                        else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = if (videoMuted) "Activar sonido" else "Silenciar",
                        tint = TextHi
                    )
                }
            }

            // Bottom gradient scrim
            Box(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.30f)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Ink.copy(alpha = 0.92f))
                        )
                    )
            )

            // Bottom metadata overlay
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                if (item.isVideo) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VideoDurationPill(item.durationMs)
                        if (item.playableUri.isNullOrBlank()) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(KeepGradient)
                                    .pressable(enabled = !isLoadingPreview, onClick = onPreview)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isLoadingPreview) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(13.dp),
                                        strokeWidth = 2.dp,
                                        color = Ink
                                    )
                                } else {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Ink, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    if (isLoadingPreview) "Cargando…" else "Reproducir",
                                    color = Ink,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (formattedDate.isNotEmpty()) {
                    Text(
                        formattedDate,
                        color = TextHi,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
                val metaParts = listOf(formattedResolution, formattedSize).filter(String::isNotEmpty)
                if (metaParts.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        metaParts.joinToString(" · "),
                        color = Muted,
                        fontSize = 12.sp
                    )
                }
            }

            // Proportional decision stamp
            if (stampAlpha > 0.02f) {
                Box(
                    modifier = Modifier
                        .align(if (isKeepDirection) Alignment.TopStart else Alignment.TopEnd)
                        .padding(24.dp)
                        .graphicsLayer {
                            val s = 0.85f + (0.15f * stampAlpha)
                            this.alpha = stampAlpha
                            scaleX = s
                            scaleY = s
                            rotationZ = if (isKeepDirection) -10f else 10f
                        }
                ) {
                    Text(
                        directionText,
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 26.sp,
                        letterSpacing = 2.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isKeepDirection) KeepGradient else TossGradient)
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyDeck(
    basketCount: Int,
    sessionReviewed: Int,
    hasActiveFilter: Boolean,
    onBasket: () -> Unit,
    onChangeFilter: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 20.dp)
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(KeepGradient),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = Ink, modifier = Modifier.size(52.dp))
        }
        Spacer(Modifier.height(22.dp))
        Text(
            "¡Mazo terminado!",
            fontSize = 28.sp,
            fontWeight = FontWeight.Black,
            color = TextHi,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (sessionReviewed > 0) "Has revisado $sessionReviewed elementos en esta sesión."
            else "Revisa la cesta, cambia el filtro o sincroniza de nuevo.",
            color = Muted,
            fontSize = 15.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(28.dp))
        if (basketCount > 0) {
            GradientButton(
                text = "Vaciar la cesta ($basketCount)",
                brush = TossGradient,
                icon = Icons.Rounded.DeleteOutline,
                onClick = onBasket,
                modifier = Modifier.fillMaxWidth(0.85f)
            )
            Spacer(Modifier.height(10.dp))
        }
        if (hasActiveFilter) {
            SoftButton(
                text = "Cambiar filtro del mazo",
                icon = Icons.Rounded.Tune,
                tint = Accent,
                onClick = onChangeFilter,
                modifier = Modifier.fillMaxWidth(0.85f)
            )
            Spacer(Modifier.height(10.dp))
        }
        SoftButton(
            text = "Volver al inicio",
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(0.85f)
        )
    }
}
