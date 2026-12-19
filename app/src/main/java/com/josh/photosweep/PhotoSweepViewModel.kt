package com.josh.photosweep

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.josh.photosweep.data.DeckOrder
import com.josh.photosweep.data.LocalMediaRepository
import com.josh.photosweep.data.MediaDatabase
import com.josh.photosweep.data.MediaFilter
import com.josh.photosweep.data.MediaItem
import com.josh.photosweep.data.MediaSource
import com.josh.photosweep.data.ReviewStatus
import com.josh.photosweep.gecko.BridgeStatus
import com.josh.photosweep.gecko.GeckoBridge
import com.josh.photosweep.gecko.GeckoRangeDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID

enum class Screen {
    LOADING, HOME, SWIPE, BASKET, KEPT, LOGIN
}

data class UiState(
    val screen: Screen = Screen.LOADING,
    val connectionSlow: Boolean = false,
    val scanning: Boolean = false,
    val scanCount: Int = 0,
    val scanComplete: Boolean = false,
    val deck: List<MediaItem> = emptyList(),
    val basket: List<MediaItem> = emptyList(),
    val kept: List<MediaItem> = emptyList(),
    val counts: Map<ReviewStatus, Int> = emptyMap(),
    val basketBytes: Long = 0L,
    val sessionReviewed: Int = 0,
    val lastAction: Pair<String, ReviewStatus>? = null,
    val trashing: Boolean = false,
    val trashProgress: Pair<Int, Int>? = null,
    val previewLoadingKey: String? = null,
    val message: String? = null,
    val source: MediaSource = MediaSource.GOOGLE_PHOTOS,
    val filter: MediaFilter = MediaFilter.ALL,
    val deckOrder: DeckOrder = DeckOrder.RANDOM,
    val localAccessPartial: Boolean = false
) {
    val unseenCount: Int get() = counts[ReviewStatus.UNSEEN] ?: 0
    val keptCount: Int get() = counts[ReviewStatus.KEPT] ?: 0
    val basketCount: Int get() = (counts[ReviewStatus.BASKET] ?: 0) + (counts[ReviewStatus.FAILED] ?: 0)
    val failedCount: Int get() = counts[ReviewStatus.FAILED] ?: 0
    val trashedCount: Int get() = counts[ReviewStatus.TRASHED] ?: 0
    val totalIndexedCount: Int get() = unseenCount + keptCount + basketCount
    val reviewedProgress: Float
        get() = if (totalIndexedCount == 0) 0f
        else ((keptCount + basketCount).toFloat() / totalIndexedCount).coerceIn(0f, 1f)
}

class PhotoSweepViewModel(
    application: Application,
    private val bridge: GeckoBridge
) : AndroidViewModel(application) {
    private val reviewHistory = MediaSource.entries.associateWith { ArrayDeque<MediaItem>() }
    private val thumbnailRequests = mutableSetOf<String>()
    private val sessionDeckKeys = mutableMapOf<MediaSource, List<String>>()
    private val database = MediaDatabase(application)
    private val localMedia = LocalMediaRepository(application)
    private val preferences = application.getSharedPreferences("photosweep", 0)

    private val _uiState = MutableStateFlow(UiState())
    val uiState = _uiState.asStateFlow()

    // Kept separate from UiState so incoming decoded thumbnails do not trigger
    // full-screen recompositions on unrelated UI chrome.
    private val _thumbnailCache = MutableStateFlow<Map<String, ByteArray>>(emptyMap())
    val thumbnailCache: StateFlow<Map<String, ByteArray>> = _thumbnailCache.asStateFlow()

    val bridgeStatus: StateFlow<BridgeStatus> = bridge.status.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        BridgeStatus.STARTING
    )

    override fun onCleared() {
        database.close()
        super.onCleared()
    }

    init {
        val savedSource = MediaSource.from(preferences.getInt("media_source", 0))
        val savedFilter = MediaFilter.from(preferences.getInt("media_filter", 0))
        val savedOrder = DeckOrder.from(preferences.getInt("deck_order", 0))
        _uiState.value = _uiState.value.copy(
            source = savedSource,
            filter = savedFilter,
            deckOrder = savedOrder
        )
        viewModelScope.launch {
            refreshLists(Screen.HOME)
            if (savedSource == MediaSource.DEVICE && hasLocalAccess()) syncDevice()
        }
        viewModelScope.launch {
            delay(6_000)
            if (_uiState.value.screen == Screen.LOADING) {
                _uiState.value = _uiState.value.copy(connectionSlow = true)
            }
        }
        viewModelScope.launch {
            bridge.messages.collect(::handleBridgeMessage)
        }
        viewModelScope.launch {
            bridge.status.collect { status ->
                if (status == BridgeStatus.READY) {
                    // A thumbnail request can happen while Gecko is still loading
                    // the Google Photos page. Do not leave those keys permanently
                    // marked as in-flight: retry the visible part of the deck as
                    // soon as the native bridge becomes ready.
                    thumbnailRequests.clear()
                    _uiState.value.deck.take(3).forEach(::requestThumbnail)
                    if (_uiState.value.screen == Screen.LOGIN) {
                        refreshLists(Screen.HOME)
                    }
                }
            }
        }
    }

    fun show(screen: Screen) {
        if (screen == Screen.BASKET || screen == Screen.KEPT ||
            screen == Screen.SWIPE || screen == Screen.HOME
        ) {
            // Navigate immediately; the selected collection is refreshed off the
            // main thread and replaces the old rows when the query completes.
            _uiState.value = _uiState.value.copy(screen = screen)
            viewModelScope.launch { refreshLists(screen) }
        } else {
            _uiState.value = _uiState.value.copy(screen = screen)
        }
    }

    fun reloadLogin() = bridge.reload()

    fun selectSource(source: MediaSource) {
        preferences.edit { putInt("media_source", source.value) }
        val adjustedOrder = if (source == MediaSource.GOOGLE_PHOTOS &&
            _uiState.value.deckOrder == DeckOrder.LARGEST
        ) {
            DeckOrder.RANDOM
        } else {
            _uiState.value.deckOrder
        }
        // Undo history is scoped per source; carrying the previous source's
        // marker would enable an apparently valid undo button that has nothing
        // to restore after switching between Google Photos and the device.
        _uiState.value = _uiState.value.copy(
            source = source,
            deckOrder = adjustedOrder,
            scanComplete = false,
            lastAction = reviewHistory.getValue(source).lastOrNull()?.let { it.mediaKey to it.status }
        )
        viewModelScope.launch { refreshLists(Screen.HOME) }
    }

    fun setFilter(filter: MediaFilter) {
        if (_uiState.value.filter == filter) return
        preferences.edit { putInt("media_filter", filter.value) }
        sessionDeckKeys.remove(_uiState.value.source)
        _uiState.value = _uiState.value.copy(filter = filter)
        viewModelScope.launch { refreshLists(_uiState.value.screen) }
    }

    fun setDeckOrder(order: DeckOrder) {
        if (_uiState.value.deckOrder == order) return
        preferences.edit { putInt("deck_order", order.value) }
        sessionDeckKeys.remove(_uiState.value.source)
        _uiState.value = _uiState.value.copy(deckOrder = order)
        viewModelScope.launch { refreshLists(_uiState.value.screen) }
    }

    fun reshuffleDeck() {
        val source = _uiState.value.source
        sessionDeckKeys.remove(source)
        if (_uiState.value.deckOrder != DeckOrder.RANDOM) {
            preferences.edit { putInt("deck_order", DeckOrder.RANDOM.value) }
            _uiState.value = _uiState.value.copy(deckOrder = DeckOrder.RANDOM)
        }
        viewModelScope.launch {
            refreshLists(_uiState.value.screen)
            _uiState.value = _uiState.value.copy(message = "Mazo mezclado de nuevo")
        }
    }

    fun syncDevice() {
        _uiState.value = _uiState.value.copy(scanning = true, scanCount = 0, message = null)
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val scan = localMedia.scan()
                // Solo una lectura completa permite inferir que las filas ausentes
                // ya no existen. La invalidación y el upsert son atómicos; con
                // permisos parciales conservamos las antiguas.
                database.replaceDeviceItems(scan.items, scan.complete)
                sessionDeckKeys.remove(MediaSource.DEVICE)
                scan.items.size
            }.onSuccess { count ->
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(
                        scanning = false,
                        scanComplete = true,
                        scanCount = count
                    )
                    refreshLists(_uiState.value.screen)
                }
            }.onFailure { error ->
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(
                        scanning = false,
                        message = "No se pudo leer la galería: ${error.message}"
                    )
                }
            }
        }
    }

    fun startScan() {
        _uiState.value = _uiState.value.copy(
            scanning = true,
            scanCount = 0,
            scanComplete = false,
            message = null
        )
        bridge.scan()
    }

    fun stopScan() {
        if (!_uiState.value.scanning) return
        bridge.stopScan()
    }

    fun review(item: MediaItem, status: ReviewStatus) {
        viewModelScope.launch(Dispatchers.IO) {
            database.updateStatus(item.mediaKey, status)
            val source = item.source
            val counts = database.counts(source)
            val basketBytes = database.basketTotalBytes(source)
            withContext(Dispatchers.Main) {
                if (_uiState.value.source != source) return@withContext
                reviewHistory.getValue(source).addLast(item)
                val current = _uiState.value
                _uiState.value = current.copy(
                    deck = current.deck.filterNot { it.mediaKey == item.mediaKey },
                    counts = counts,
                    basketBytes = basketBytes,
                    sessionReviewed = current.sessionReviewed + 1,
                    lastAction = item.mediaKey to item.status
                )
            }
        }
    }

    fun undo() {
        val history = reviewHistory.getValue(_uiState.value.source)
        val item = history.removeLastOrNull() ?: return
        viewModelScope.launch(Dispatchers.IO) {
            database.updateStatus(item.mediaKey, item.status)
            val counts = database.counts(item.source)
            val basketBytes = database.basketTotalBytes(item.source)
            withContext(Dispatchers.Main) {
                if (_uiState.value.source != item.source) return@withContext
                val current = _uiState.value
                _uiState.value = current.copy(
                    deck = listOf(item) + current.deck.filterNot {
                        it.mediaKey == item.mediaKey
                    },
                    counts = counts,
                    basketBytes = basketBytes,
                    sessionReviewed = (current.sessionReviewed - 1).coerceAtLeast(0),
                    lastAction = history.lastOrNull()?.let {
                        it.mediaKey to it.status
                    }
                )
            }
        }
    }

    fun returnToDeck(item: MediaItem) {
        viewModelScope.launch(Dispatchers.IO) {
            database.updateStatus(item.mediaKey, ReviewStatus.UNSEEN)
            sessionDeckKeys.remove(item.source)
            refreshLists(_uiState.value.screen)
        }
    }

    fun moveToBasket(item: MediaItem) {
        viewModelScope.launch(Dispatchers.IO) {
            database.updateStatus(item.mediaKey, ReviewStatus.BASKET)
            refreshLists(_uiState.value.screen)
        }
    }

    /** Cambia el estado de varios elementos de una vez (selección múltiple en las galerías). */
    fun updateStatusBulk(items: List<MediaItem>, status: ReviewStatus) {
        if (items.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            items.forEach { database.updateStatus(it.mediaKey, status) }
            if (status == ReviewStatus.UNSEEN) {
                items.map(MediaItem::source).distinct().forEach(sessionDeckKeys::remove)
            }
            val verb = when (status) {
                ReviewStatus.UNSEEN -> "devueltos a pendientes"
                ReviewStatus.KEPT -> "conservados"
                ReviewStatus.BASKET -> "movidos a la cesta"
                else -> "actualizados"
            }
            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(message = "${items.size} elementos $verb")
            }
            refreshLists(_uiState.value.screen)
        }
    }

    fun keepItem(item: MediaItem) {
        viewModelScope.launch(Dispatchers.IO) {
            database.updateStatus(item.mediaKey, ReviewStatus.KEPT)
            refreshLists(_uiState.value.screen)
        }
    }

    fun clearBasket() {
        val source = _uiState.value.source
        viewModelScope.launch(Dispatchers.IO) {
            val restored = database.clearBasket(source)
            sessionDeckKeys.remove(source)
            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    message = if (restored > 0) {
                        "$restored elementos devueltos a pendientes"
                    } else null
                )
            }
            refreshLists(_uiState.value.screen)
        }
    }

    fun requestPreview(item: MediaItem, silent: Boolean = false) {
        if (item.source != MediaSource.GOOGLE_PHOTOS) return
        if (bridgeStatus.value != BridgeStatus.READY) {
            if (!silent) {
                _uiState.value = _uiState.value.copy(
                    message = "Conecta tu cuenta de Google Photos para reproducir vídeos"
                )
            }
            return
        }
        val streamUri = GeckoRangeDataSource.buildUri(item.mediaKey, item.thumbnailUrl)
        applyStreamUrl(item.mediaKey, streamUri, persist = false)
    }

    fun onVideoPlaybackError(item: MediaItem) {
        if (item.source != MediaSource.GOOGLE_PHOTOS) return
        applyStreamUrl(item.mediaKey, null, persist = false)
        _uiState.value = _uiState.value.copy(message = "No se pudo reproducir este vídeo")
    }

    private fun applyStreamUrl(mediaKey: String, streamUrl: String?, persist: Boolean) {
        if (persist && !streamUrl.isNullOrBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                database.updateStreamUrl(mediaKey, streamUrl)
            }
        }
        val current = _uiState.value
        _uiState.value = current.copy(
            previewLoadingKey = if (current.previewLoadingKey == mediaKey) null else current.previewLoadingKey,
            deck = current.deck.map {
                if (it.mediaKey == mediaKey) it.copy(streamUrl = streamUrl) else it
            },
            basket = current.basket.map {
                if (it.mediaKey == mediaKey) it.copy(streamUrl = streamUrl) else it
            },
            kept = current.kept.map {
                if (it.mediaKey == mediaKey) it.copy(streamUrl = streamUrl) else it
            }
        )
    }

    fun requestThumbnail(item: MediaItem) {
        if (item.source == MediaSource.DEVICE) return
        if (item.thumbnailUrl.isBlank()) return
        if (bridgeStatus.value != BridgeStatus.READY) return
        if (_thumbnailCache.value.containsKey(item.mediaKey) ||
            !thumbnailRequests.add(item.mediaKey)
        ) return
        bridge.thumbnail(item.mediaKey, item.thumbnailUrl)
    }

    fun trashGoogleBasket() {
        val basket = _uiState.value.basket
        if (basket.isEmpty() || _uiState.value.trashing) return
        _uiState.value = _uiState.value.copy(
            trashing = true,
            trashProgress = 0 to basket.size,
            message = null
        )
        bridge.moveToTrash(
            UUID.randomUUID().toString(),
            basket.map { it.mediaKey to it.dedupKey }
        )
    }

    fun completeLocalTrash(succeeded: List<String>, failed: List<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            database.updateStatuses(succeeded, ReviewStatus.TRASHED)
            database.updateStatuses(failed, ReviewStatus.FAILED)
            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    trashing = false,
                    trashProgress = null,
                    message = if (failed.isEmpty()) {
                        "${succeeded.size} elementos enviados a la papelera"
                    } else {
                        "${succeeded.size} eliminados; ${failed.size} siguen en la cesta"
                    }
                )
                refreshLists(Screen.BASKET)
            }
        }
    }

    fun setLocalTrashing(active: Boolean) {
        _uiState.value = _uiState.value.copy(
            trashing = active,
            trashProgress = if (active) 0 to _uiState.value.basket.size else null
        )
    }

    fun setLocalAccessPartial(partial: Boolean) {
        _uiState.value = _uiState.value.copy(localAccessPartial = partial)
    }

    fun showMessage(message: String) {
        _uiState.value = _uiState.value.copy(message = message)
    }

    fun clearMessage() {
        _uiState.value = _uiState.value.copy(message = null)
    }

    fun resetHistory() {
        val source = _uiState.value.source
        viewModelScope.launch(Dispatchers.IO) {
            database.resetHistory(source)
            sessionDeckKeys.remove(source)
            refreshLists(Screen.HOME, clearUndo = true)
            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    sessionReviewed = 0,
                    message = "Historial de conservadas restablecido"
                )
            }
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val stream = getApplication<Application>().contentResolver.openOutputStream(uri)
                    ?: error("No se pudo abrir el archivo de destino")
                stream.use { database.exportTo(it) }
            }.onSuccess {
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(message = "Copia de seguridad guardada")
                }
            }.onFailure { error ->
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(
                        message = "No se pudo exportar: ${error.message ?: "error"}"
                    )
                }
            }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val stream = getApplication<Application>().contentResolver.openInputStream(uri)
                    ?: error("No se pudo leer el archivo seleccionado")
                stream.use { database.importFrom(it) }
                sessionDeckKeys.clear()
            }.onSuccess {
                refreshLists(Screen.HOME, clearUndo = true)
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(
                        message = "Copia de seguridad importada correctamente"
                    )
                }
            }.onFailure { error ->
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(
                        message = "Archivo no válido: ${error.message ?: "error"}"
                    )
                }
            }
        }
    }

    private suspend fun handleBridgeMessage(message: JSONObject) {
        when (message.optString("type")) {
            "scanPage" -> {
                val jsonItems = message.optJSONArray("items") ?: return
                val items = buildList {
                    for (index in 0 until jsonItems.length()) {
                        val json = jsonItems.optJSONObject(index) ?: continue
                        if (!json.optBoolean("isOwned", true)) continue
                        val mediaKey = json.optString("mediaKey")
                        if (mediaKey.isBlank()) continue
                        add(
                            MediaItem(
                                mediaKey = mediaKey,
                                dedupKey = json.optString("dedupKey"),
                                thumbnailUrl = json.optString("thumbnailUrl"),
                                width = json.optInt("width"),
                                height = json.optInt("height"),
                                timestamp = json.optLong("timestamp"),
                                durationMs = json.optLong("durationMs"),
                                shuffleRank = MediaDatabase.shuffleRank(mediaKey),
                                status = ReviewStatus.UNSEEN
                            )
                        )
                    }
                }
                withContext(Dispatchers.IO) { database.upsert(items) }
                _uiState.value = _uiState.value.copy(scanCount = message.optInt("count"))
            }

            "scanComplete" -> {
                _uiState.value = _uiState.value.copy(
                    scanning = false,
                    scanComplete = true,
                    scanCount = message.optInt("count")
                )
                // La primera carga de HOME puede ocurrir antes de que exista ningún
                // elemento local y dejar fijado un mazo vacío para toda la sesión.
                // Tras indexar hay que sortearlo de nuevo con la fototeca actual.
                sessionDeckKeys.remove(MediaSource.GOOGLE_PHOTOS)
                refreshLists(Screen.HOME)
            }

            "scanCanceled" -> {
                sessionDeckKeys.remove(MediaSource.GOOGLE_PHOTOS)
                _uiState.value = _uiState.value.copy(
                    scanning = false,
                    scanComplete = false,
                    message = "Indexación detenida; los elementos ya encontrados se han conservado"
                )
                refreshLists(Screen.HOME)
            }

            "preview" -> {
                val mediaKey = message.optString("mediaKey")
                val streamUrl = message.optString("streamUrl")
                if (mediaKey.isNotBlank() && streamUrl.isNotBlank()) {
                    applyStreamUrl(mediaKey, streamUrl, persist = false)
                }
            }

            "thumbnail" -> {
                val mediaKey = message.optString("mediaKey")
                val dataUrl = message.optString("dataUrl")
                thumbnailRequests.remove(mediaKey)
                if (mediaKey.isNotBlank() && dataUrl.startsWith("data:")) {
                    val encoded = dataUrl.substringAfter(',', "")
                    val decoded = withContext(Dispatchers.Default) {
                        runCatching { Base64.decode(encoded, Base64.DEFAULT) }.getOrNull()
                    }
                    if (decoded != null) {
                        val cache = LinkedHashMap(_thumbnailCache.value)
                        cache[mediaKey] = decoded
                        // Keep enough recently fetched thumbnails for normal
                        // back-and-forth scrolling through a grid.
                        while (cache.size > 160) {
                            cache.remove(cache.keys.first())
                        }
                        _thumbnailCache.value = cache
                    }
                }
            }

            "trashProgress" -> {
                _uiState.value = _uiState.value.copy(
                    trashProgress = message.optInt("done") to message.optInt("total")
                )
            }

            "trashResult" -> {
                val succeeded = message.stringList("succeeded")
                val failed = message.stringList("failed")
                withContext(Dispatchers.IO) {
                    database.updateStatuses(succeeded, ReviewStatus.TRASHED)
                    database.updateStatuses(failed, ReviewStatus.FAILED)
                }
                _uiState.value = _uiState.value.copy(
                    trashing = false,
                    trashProgress = null,
                    message = if (failed.isEmpty()) {
                        "${succeeded.size} elementos movidos a la papelera"
                    } else {
                        "${succeeded.size} borrados; ${failed.size} siguen en la cesta"
                    }
                )
                refreshLists(Screen.BASKET)
            }

            "verifyAbsentResult" -> {
                val checked = message.optInt("checked")
                val present = message.stringList("present")
                _uiState.value = _uiState.value.copy(
                    message = if (present.isEmpty()) {
                        "Verificado: $checked elementos ya no están en la fototeca principal"
                    } else {
                        "Aviso: ${present.size} de $checked elementos aún aparecen en la fototeca"
                    }
                )
            }

            "bridgeError" -> {
                if (message.optString("operation") == "thumbnail") {
                    thumbnailRequests.clear()
                }
                _uiState.value = _uiState.value.copy(
                    scanning = false,
                    trashing = false,
                    previewLoadingKey = null,
                    message = message.optString("message", "Error de Google Photos")
                )
            }
        }
    }

    private suspend fun refreshLists(
        screen: Screen,
        clearUndo: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val snapshot = _uiState.value
        val source = snapshot.source
        val filter = snapshot.filter
        val order = snapshot.deckOrder
        val needsDeck = screen == Screen.HOME || screen == Screen.SWIPE
        val deck = if (needsDeck) {
            var deckKeys = sessionDeckKeys[source]
            if (deckKeys == null) {
                deckKeys = database
                    .deckList(source, ReviewStatus.UNSEEN, filter, order)
                    .map(MediaItem::mediaKey)
                sessionDeckKeys[source] = deckKeys
            }
            val activeItems = database.listByKeys(source, ReviewStatus.UNSEEN, deckKeys)
                .associateBy(MediaItem::mediaKey)
            deckKeys.mapNotNull(activeItems::get)
        } else {
            emptyList()
        }
        // Only materialize the potentially large collection that the user is
        // opening. Home and Swipe need counts, not every basket/kept row.
        val basket = if (screen == Screen.BASKET) {
            database.list(source, ReviewStatus.FAILED, order = DeckOrder.NEWEST) +
                database.list(source, ReviewStatus.BASKET, order = DeckOrder.NEWEST)
        } else emptyList()
        val kept = if (screen == Screen.KEPT) {
            database.list(source, ReviewStatus.KEPT, order = DeckOrder.NEWEST)
        } else emptyList()
        val counts = database.counts(source)
        val basketBytes = database.basketTotalBytes(source)
        withContext(Dispatchers.Main) {
            // A source switch can start another refresh before this IO query
            // finishes. Never publish stale lists for a different selected source.
            if (_uiState.value.source != source) return@withContext
            if (clearUndo) reviewHistory.getValue(source).clear()
            _uiState.value = _uiState.value.copy(
                screen = screen,
                deck = deck,
                basket = basket,
                kept = kept,
                counts = counts,
                basketBytes = basketBytes,
                lastAction = if (clearUndo) null else _uiState.value.lastAction
            )
            if (screen == Screen.HOME) {
                deck.take(3).forEach(::requestThumbnail)
            }
        }
    }

    private fun JSONObject.stringList(name: String): List<String> {
        val array = optJSONArray(name) ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                array.optString(index).takeIf(String::isNotBlank)?.let(::add)
            }
        }
    }

    private fun hasLocalAccess(): Boolean {
        val context = getApplication<Application>()
        return when {
            Build.VERSION.SDK_INT >= 34 -> listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            ).any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
            Build.VERSION.SDK_INT >= 33 -> listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            ).any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
            else -> context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }
    }
}
