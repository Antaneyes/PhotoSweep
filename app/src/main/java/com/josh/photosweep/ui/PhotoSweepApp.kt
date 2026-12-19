package com.josh.photosweep.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.josh.photosweep.PhotoSweepViewModel
import com.josh.photosweep.Screen
import com.josh.photosweep.data.MediaItem
import com.josh.photosweep.data.MediaSource
import com.josh.photosweep.gecko.BridgeStatus
import com.josh.photosweep.gecko.GeckoBridge
import com.josh.photosweep.ui.screens.BasketScreen
import com.josh.photosweep.ui.screens.HomeScreen
import com.josh.photosweep.ui.screens.KeptScreen
import com.josh.photosweep.ui.screens.LoadingScreen
import com.josh.photosweep.ui.screens.LoginScreen
import com.josh.photosweep.ui.screens.SwipeScreen
import org.mozilla.geckoview.GeckoView

@Composable
fun PhotoSweepApp(
    viewModel: PhotoSweepViewModel,
    bridge: GeckoBridge,
    onSelectDevice: () -> Unit,
    onTrashDevice: (List<MediaItem>) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    val ui by viewModel.uiState.collectAsState()
    val thumbnailCache by viewModel.thumbnailCache.collectAsState()
    val bridgeStatus by viewModel.bridgeStatus.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(ui.message) {
        ui.message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    BackHandler(
        enabled = ui.screen != Screen.HOME && ui.screen != Screen.LOADING
    ) {
        viewModel.show(Screen.HOME)
    }

    Scaffold(
        containerColor = Ink,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = SurfaceHigh,
                    contentColor = TextHi,
                    actionColor = Accent,
                    shape = RoundedCornerShape(18.dp)
                )
            }
        }
    ) { scaffoldPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(scaffoldPadding)
        ) {
            // Gecko suspende las páginas que no tienen una vista asociada. Mantener una
            // superficie mínima evita que la paginación y sus temporizadores se congelen
            // mientras mostramos la interfaz nativa.
            if (ui.screen != Screen.LOGIN) {
                AndroidView(
                    modifier = Modifier
                        .size(1.dp)
                        .align(Alignment.BottomEnd),
                    factory = { context ->
                        GeckoView(context).also(bridge::attach)
                    },
                    onRelease = bridge::detach
                )
            }

            AnimatedContent(
                targetState = ui.screen,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                label = "screenTransition"
            ) { screen ->
                when (screen) {
                    Screen.LOADING -> LoadingScreen(
                        connectionSlow = ui.connectionSlow,
                        onLogin = { viewModel.show(Screen.LOGIN) }
                    )
                    Screen.LOGIN -> LoginScreen(
                        bridge = bridge,
                        status = bridgeStatus,
                        onBack = { viewModel.show(Screen.HOME) },
                        onReload = viewModel::reloadLogin
                    )
                    Screen.HOME -> HomeScreen(
                        ui = ui,
                        googleReady = bridgeStatus == BridgeStatus.READY,
                        onScan = viewModel::startScan,
                        onStopScan = viewModel::stopScan,
                        onSyncDevice = viewModel::syncDevice,
                        onSelectGoogle = { viewModel.selectSource(MediaSource.GOOGLE_PHOTOS) },
                        onSelectDevice = onSelectDevice,
                        onSelectFilter = viewModel::setFilter,
                        onSelectOrder = viewModel::setDeckOrder,
                        onReshuffle = viewModel::reshuffleDeck,
                        onSwipe = { viewModel.show(Screen.SWIPE) },
                        onBasket = { viewModel.show(Screen.BASKET) },
                        onKept = { viewModel.show(Screen.KEPT) },
                        onLogin = { viewModel.show(Screen.LOGIN) },
                        onReset = viewModel::resetHistory,
                        onExportBackup = onExportBackup,
                        onImportBackup = onImportBackup
                    )
                    Screen.SWIPE -> SwipeScreen(
                        deck = ui.deck,
                        thumbnailCache = thumbnailCache,
                        bridge = bridge,
                        source = ui.source,
                        filter = ui.filter,
                        deckOrder = ui.deckOrder,
                        basketCount = ui.basketCount,
                        sessionReviewed = ui.sessionReviewed,
                        previewLoadingKey = ui.previewLoadingKey,
                        canUndo = ui.lastAction != null,
                        onBack = { viewModel.show(Screen.HOME) },
                        onBasket = { viewModel.show(Screen.BASKET) },
                        onReview = viewModel::review,
                        onUndo = viewModel::undo,
                        onPreview = { viewModel.requestPreview(it) },
                        onVideoError = viewModel::onVideoPlaybackError,
                        onThumbnail = viewModel::requestThumbnail,
                        onSelectFilter = viewModel::setFilter,
                        onSelectOrder = viewModel::setDeckOrder,
                        onReshuffle = viewModel::reshuffleDeck
                    )
                    Screen.BASKET -> BasketScreen(
                        items = ui.basket,
                        basketBytes = ui.basketBytes,
                        thumbnailCache = thumbnailCache,
                        bridge = bridge,
                        trashing = ui.trashing,
                        progress = ui.trashProgress,
                        onBack = { viewModel.show(Screen.HOME) },
                        onReturn = viewModel::returnToDeck,
                        onKeep = viewModel::keepItem,
                        onBulkUpdate = viewModel::updateStatusBulk,
                        onClearBasket = viewModel::clearBasket,
                        onThumbnail = viewModel::requestThumbnail,
                        onPreview = { viewModel.requestPreview(it) },
                        onTrash = {
                            if (ui.source == MediaSource.DEVICE) onTrashDevice(ui.basket)
                            else viewModel.trashGoogleBasket()
                        },
                        source = ui.source
                    )
                    Screen.KEPT -> KeptScreen(
                        items = ui.kept,
                        thumbnailCache = thumbnailCache,
                        bridge = bridge,
                        onBack = { viewModel.show(Screen.HOME) },
                        onReturnToDeck = viewModel::returnToDeck,
                        onMoveToBasket = viewModel::moveToBasket,
                        onBulkUpdate = viewModel::updateStatusBulk,
                        onThumbnail = viewModel::requestThumbnail,
                        onPreview = { viewModel.requestPreview(it) }
                    )
                }
            }
        }
    }
}
