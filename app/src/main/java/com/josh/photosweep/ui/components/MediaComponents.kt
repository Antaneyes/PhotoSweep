package com.josh.photosweep.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem as PlayerMediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.josh.photosweep.data.DeckOrder
import com.josh.photosweep.data.MediaFilter
import com.josh.photosweep.data.MediaItem
import com.josh.photosweep.data.MediaSource
import com.josh.photosweep.gecko.GeckoBridge
import com.josh.photosweep.gecko.GeckoRangeDataSource
import com.josh.photosweep.ui.Ink
import com.josh.photosweep.ui.Accent
import com.josh.photosweep.ui.AccentDim
import com.josh.photosweep.ui.Muted
import com.josh.photosweep.ui.TextHi
import com.josh.photosweep.ui.ScrimDark
import com.josh.photosweep.ui.Surface
import com.josh.photosweep.ui.SurfaceBorder
import com.josh.photosweep.ui.SurfaceHigh

@Composable
fun rememberMediaImageRequest(
    item: MediaItem,
    thumbnailBytes: ByteArray?,
    crossfade: Boolean = true
): ImageRequest {
    val context = LocalContext.current
    val data: Any? = thumbnailBytes ?: item.imageModel
    val cacheKey = if (thumbnailBytes != null) {
        "bridge:${item.mediaKey}"
    } else {
        "uri:${item.mediaKey}"
    }
    return remember(item.mediaKey, thumbnailBytes != null, item.imageModel, crossfade) {
        ImageRequest.Builder(context)
            .data(data)
            .memoryCacheKey(cacheKey)
            .apply { if (crossfade) crossfade(160) }
            .build()
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoPlayer(
    url: String,
    bridge: GeckoBridge,
    muted: Boolean,
    isActive: Boolean = true,
    onError: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isBuffering by remember(url) { mutableStateOf(true) }
    val player = remember(url, bridge) {
        val mediaSourceFactory = if (url.startsWith("${GeckoRangeDataSource.SCHEME}://")) {
            DefaultMediaSourceFactory(GeckoRangeDataSource.Factory(bridge))
        } else {
            DefaultMediaSourceFactory(DefaultDataSource.Factory(context))
        }
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply {
                setMediaItem(PlayerMediaItem.fromUri(url))
                repeatMode = Player.REPEAT_MODE_ONE
                volume = if (muted) 0f else 1f
                playWhenReady = isActive
                prepare()
            }
    }
    DisposableEffect(player, lifecycleOwner, onError) {
        val playerListener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                isBuffering = false
                onError?.invoke()
            }
        }
        player.addListener(playerListener)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> player.pause()
                Lifecycle.Event.ON_RESUME -> if (isActive) player.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            player.removeListener(playerListener)
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.release()
        }
    }
    LaunchedEffect(player, muted) {
        player.volume = if (muted) 0f else 1f
    }
    LaunchedEffect(player, isActive) {
        if (isActive) {
            player.playWhenReady = true
            player.play()
        } else {
            player.playWhenReady = false
            player.pause()
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    useController = true
                    this.player = player
                }
            },
            update = { it.player = player }
        )
        if (isBuffering) {
            CircularProgressIndicator(
                color = Accent,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

@Composable
fun VideoDurationPill(
    durationMs: Long,
    modifier: Modifier = Modifier
) {
    val text = remember(durationMs) { MediaFormatters.formatDuration(durationMs) }
    Row(
        modifier = modifier
            .background(ScrimDark, RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Rounded.PlayArrow,
            contentDescription = "Vídeo",
            tint = TextHi,
            modifier = Modifier.size(14.dp)
        )
        if (text.isNotEmpty()) {
            Spacer(Modifier.width(3.dp))
            Text(
                text = text,
                color = TextHi,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun InfoBadge(
    text: String,
    modifier: Modifier = Modifier,
    accent: Color = TextHi,
    container: Color = ScrimDark
) {
    Surface(
        modifier = modifier,
        color = container,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, SurfaceBorder.copy(alpha = 0.6f))
    ) {
        Text(
            text = text,
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DeckOptionsSheet(
    source: MediaSource,
    selectedFilter: MediaFilter,
    selectedOrder: DeckOrder,
    onSelectFilter: (MediaFilter) -> Unit,
    onSelectOrder: (DeckOrder) -> Unit,
    onReshuffle: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val availableOrders = remember(source) {
        if (source == MediaSource.DEVICE) DeckOrder.entries
        else DeckOrder.entries.filterNot { it == DeckOrder.LARGEST }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Surface,
        contentColor = TextHi
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            Text("Configurar mazo", fontWeight = FontWeight.Black, fontSize = 20.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                "Elige qué tipo de elementos revisar y en qué orden.",
                color = Muted,
                fontSize = 13.sp
            )

            Spacer(Modifier.height(20.dp))
            Text("TIPO DE CONTENIDO", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MediaFilter.entries.forEach { filter ->
                    val selected = filter == selectedFilter
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(filter.label) },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AccentDim,
                            selectedLabelColor = Accent,
                            selectedLeadingIconColor = Accent,
                            containerColor = SurfaceHigh,
                            labelColor = TextHi
                        )
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Text("ORDEN DEL MAZO", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                availableOrders.forEach { order ->
                    val selected = order == selectedOrder
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectOrder(order) },
                        label = { Text(order.label) },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AccentDim,
                            selectedLabelColor = Accent,
                            selectedLeadingIconColor = Accent,
                            containerColor = SurfaceHigh,
                            labelColor = TextHi
                        )
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            Button(
                onClick = {
                    onReshuffle()
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SurfaceHigh,
                    contentColor = Accent
                )
            ) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Mezclar un mazo aleatorio nuevo", fontWeight = FontWeight.Bold)
            }
        }
    }
}
