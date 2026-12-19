package com.josh.photosweep.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.josh.photosweep.UiState
import com.josh.photosweep.data.DeckOrder
import com.josh.photosweep.data.MediaFilter
import com.josh.photosweep.data.MediaSource
import com.josh.photosweep.ui.Accent
import com.josh.photosweep.ui.Amber
import com.josh.photosweep.ui.AmberDim
import com.josh.photosweep.ui.BrandGradient
import com.josh.photosweep.ui.Ink
import com.josh.photosweep.ui.KeepEnd
import com.josh.photosweep.ui.KeepGradient
import com.josh.photosweep.ui.KeepStart
import com.josh.photosweep.ui.Muted
import com.josh.photosweep.ui.NightGradient
import com.josh.photosweep.ui.Surface
import com.josh.photosweep.ui.SurfaceBorder
import com.josh.photosweep.ui.SurfaceHigh
import com.josh.photosweep.ui.TextHi
import com.josh.photosweep.ui.Toss
import com.josh.photosweep.ui.TossGradient
import com.josh.photosweep.ui.Violet
import com.josh.photosweep.ui.components.DeckOptionsSheet
import com.josh.photosweep.ui.components.GradientButton
import com.josh.photosweep.ui.components.MediaFormatters
import com.josh.photosweep.ui.components.RoundIconButton
import com.josh.photosweep.ui.components.SegmentedPills
import com.josh.photosweep.ui.components.pressable

private val CardShape = RoundedCornerShape(26.dp)

@Composable
fun HomeScreen(
    ui: UiState,
    googleReady: Boolean,
    onScan: () -> Unit,
    onStopScan: () -> Unit,
    onSyncDevice: () -> Unit,
    onSelectGoogle: () -> Unit,
    onSelectDevice: () -> Unit,
    onSelectFilter: (MediaFilter) -> Unit,
    onSelectOrder: (DeckOrder) -> Unit,
    onReshuffle: () -> Unit,
    onSwipe: () -> Unit,
    onBasket: () -> Unit,
    onKept: () -> Unit,
    onLogin: () -> Unit,
    onReset: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    var confirmReset by remember { mutableStateOf(false) }
    var confirmImport by remember { mutableStateOf(false) }
    var showDeckOptions by remember { mutableStateOf(false) }
    val isDevice = ui.source == MediaSource.DEVICE
    val canSync = isDevice || googleReady
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NightGradient)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(WindowInsets.statusBars.asPaddingValues())
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 120.dp + navBottom)
        ) {
            // Cabecera
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "PhotoSweep",
                        style = TextStyle(
                            brush = BrandGradient,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-0.8).sp
                        )
                    )
                    Text(
                        if (ui.sessionReviewed > 0) "Llevas ${ui.sessionReviewed} revisadas hoy. ¡Sigue así!"
                        else "Limpia tu fototeca deslizando",
                        color = Muted,
                        fontSize = 13.sp
                    )
                }
                if (canSync) {
                    RoundIconButton(
                        icon = if (isDevice) Icons.Rounded.PhotoLibrary else Icons.Rounded.AccountCircle,
                        contentDescription = if (isDevice) "Elegir fotos accesibles" else "Cuenta de Google Photos",
                        onClick = if (isDevice) onSelectDevice else onLogin
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            SegmentedPills(
                options = MediaSource.entries.toList(),
                selected = ui.source,
                label = { if (it == MediaSource.DEVICE) "Este móvil" else "Google Fotos" },
                icon = { if (it == MediaSource.DEVICE) Icons.Rounded.PhoneAndroid else Icons.Rounded.Cloud },
                onSelect = { if (it == MediaSource.DEVICE) onSelectDevice() else onSelectGoogle() },
                modifier = Modifier.fillMaxWidth(),
                height = 46.dp
            )

            if (isDevice && ui.localAccessPartial) {
                Spacer(Modifier.height(12.dp))
                NoticeRow(
                    icon = Icons.Rounded.WarningAmber,
                    text = "Acceso limitado. Toca para elegir más fotos y vídeos.",
                    onClick = onSelectDevice
                )
            }

            if (!isDevice && !googleReady) {
                Spacer(Modifier.height(14.dp))
                GradientButton(
                    text = "Iniciar sesión en Google Fotos",
                    brush = KeepGradient,
                    icon = Icons.Rounded.Cloud,
                    onClick = onLogin,
                    contentColor = Ink,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(18.dp))

            BasketHero(
                basketCount = ui.basketCount,
                basketBytes = ui.basketBytes,
                failedCount = ui.failedCount,
                onClick = onBasket
            )

            Spacer(Modifier.height(12.dp))

            ProgressCard(
                progress = ui.reviewedProgress,
                pending = ui.unseenCount,
                kept = ui.keptCount,
                total = ui.totalIndexedCount,
                onKept = onKept
            )

            Spacer(Modifier.height(12.dp))

            if (ui.scanning) {
                ScanningCard(
                    isDevice = isDevice,
                    count = ui.scanCount,
                    onStop = onStopScan
                )
                Spacer(Modifier.height(12.dp))
            }

            // Más acciones
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CardShape)
                    .background(Surface)
                    .border(1.dp, SurfaceBorder, CardShape)
                    .padding(vertical = 6.dp)
            ) {
                ActionRow(
                    icon = Icons.Rounded.Refresh,
                    tint = Accent,
                    title = when {
                        isDevice -> "Sincronizar galería"
                        ui.scanComplete -> "Volver a sincronizar"
                        else -> "Indexar toda la fototeca"
                    },
                    subtitle = if (ui.totalIndexedCount > 0) {
                        "${MediaFormatters.formatCount(ui.totalIndexedCount)} elementos indexados"
                    } else "Busca fotos y vídeos nuevos",
                    enabled = canSync && !ui.scanning,
                    onClick = if (isDevice) onSyncDevice else onScan
                )
                RowDivider()
                ActionRow(
                    icon = Icons.Rounded.Favorite,
                    tint = KeepStart,
                    title = "Conservadas",
                    subtitle = "${MediaFormatters.formatCount(ui.keptCount)} elementos",
                    onClick = onKept
                )
                RowDivider()
                ActionRow(
                    icon = Icons.Rounded.FileUpload,
                    tint = Violet,
                    title = "Exportar copia",
                    subtitle = "Guarda tus decisiones en un archivo",
                    onClick = onExportBackup
                )
                RowDivider()
                ActionRow(
                    icon = Icons.Rounded.FileDownload,
                    tint = Violet,
                    title = "Importar copia",
                    subtitle = "Restaura un archivo .db",
                    onClick = { confirmImport = true }
                )
                if (ui.keptCount > 0 || ui.failedCount > 0) {
                    RowDivider()
                    ActionRow(
                        icon = Icons.Rounded.History,
                        tint = Muted,
                        title = "Restablecer conservadas",
                        subtitle = "Vuelven a pendientes para revisarlas",
                        onClick = { confirmReset = true }
                    )
                }
            }
        }

        // CTA fija abajo
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Ink.copy(alpha = 0.92f), Ink)))
                .padding(horizontal = 20.dp)
                .padding(top = 28.dp, bottom = 16.dp + navBottom)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GradientButton(
                    text = if (ui.deck.isEmpty()) "Nada pendiente" else "¡A limpiar!",
                    subtitle = if (ui.deck.isEmpty()) {
                        if (canSync) "Sincroniza para buscar más" else "Inicia sesión para empezar"
                    } else {
                        "${MediaFormatters.formatCount(ui.deck.size)} · ${ui.deckOrder.label} · ${ui.filter.label}"
                    },
                    brush = KeepGradient,
                    icon = Icons.Rounded.AutoAwesome,
                    contentColor = Ink,
                    enabled = ui.deck.isNotEmpty(),
                    onClick = onSwipe,
                    height = 66.dp,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.weight(1f)
                )
                RoundIconButton(
                    icon = Icons.Rounded.Tune,
                    contentDescription = "Configurar mazo",
                    onClick = { showDeckOptions = true },
                    size = 66.dp,
                    tint = Accent,
                    container = SurfaceHigh
                )
            }
        }
    }

    if (confirmImport) {
        AlertDialog(
            onDismissRequest = { confirmImport = false },
            containerColor = Surface,
            icon = { Icon(Icons.Rounded.FileDownload, contentDescription = null, tint = Violet) },
            title = { Text("¿Importar copia de seguridad?") },
            text = { Text("Se reemplazará el índice y el historial actual por el archivo .db que elijas.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmImport = false
                    onImportBackup()
                }) { Text("Elegir archivo", fontWeight = FontWeight.Bold, color = Accent) }
            },
            dismissButton = {
                TextButton(onClick = { confirmImport = false }) { Text("Cancelar", color = Muted) }
            }
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = Surface,
            icon = { Icon(Icons.Rounded.History, contentDescription = null, tint = Accent) },
            title = { Text("¿Restablecer conservadas?") },
            text = {
                Text(
                    "Las ${ui.keptCount} conservadas volverán a pendientes para revisarlas de nuevo. " +
                        "La cesta no cambia."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    onReset()
                }) { Text("Restablecer", fontWeight = FontWeight.Bold, color = Accent) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text("Cancelar", color = Muted) }
            }
        )
    }

    if (showDeckOptions) {
        DeckOptionsSheet(
            source = ui.source,
            selectedFilter = ui.filter,
            selectedOrder = ui.deckOrder,
            onSelectFilter = onSelectFilter,
            onSelectOrder = onSelectOrder,
            onReshuffle = onReshuffle,
            onDismiss = { showDeckOptions = false }
        )
    }
}

@Composable
private fun BasketHero(
    basketCount: Int,
    basketBytes: Long,
    failedCount: Int,
    onClick: () -> Unit
) {
    val formattedBytes = remember(basketBytes) { MediaFormatters.formatFileSize(basketBytes) }
    val empty = basketCount == 0
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(if (empty) Brush.linearGradient(listOf(Surface, SurfaceHigh)) else TossGradient)
            .then(if (empty) Modifier.border(1.dp, SurfaceBorder, CardShape) else Modifier)
            .pressable(onClick = onClick)
            .padding(20.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = if (empty) Toss else Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    when { empty -> "CESTA VACÍA"; formattedBytes.isNotEmpty() -> "ESPACIO A LIBERAR"; else -> "EN LA CESTA" },
                    color = if (empty) Muted else Color.White.copy(alpha = 0.9f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                when {
                    empty -> "Desliza a la izquierda lo que sobre"
                    formattedBytes.isNotEmpty() -> formattedBytes
                    else -> MediaFormatters.formatCount(basketCount)
                },
                color = if (empty) TextHi else Color.White,
                fontSize = if (empty) 19.sp else 40.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = if (empty) 0.sp else (-1).sp,
                lineHeight = if (empty) 24.sp else 44.sp
            )
            if (!empty) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        buildString {
                            append(if (formattedBytes.isNotEmpty()) "${MediaFormatters.formatCount(basketCount)} en la cesta" else "listos para la papelera")
                            if (failedCount > 0) append(" · $failedCount con error")
                        },
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text("Revisar", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ProgressCard(
    progress: Float,
    pending: Int,
    kept: Int,
    total: Int,
    onKept: () -> Unit
) {
    val animated by animateFloatAsState(progress, tween(700), label = "ring")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(Surface)
            .border(1.dp, SurfaceBorder, CardShape)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 11.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = SurfaceHigh,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(stroke)
                )
                if (animated > 0f) {
                    drawArc(
                        brush = Brush.sweepGradient(listOf(KeepStart, KeepEnd, KeepStart)),
                        startAngle = -90f,
                        sweepAngle = 360f * animated.coerceAtLeast(0.01f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "${(progress * 100).toInt()}%",
                    color = TextHi,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black
                )
                Text("revisado", color = Muted, fontSize = 10.sp)
            }
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            StatLine(value = pending, label = "pendientes", color = TextHi)
            Box(Modifier.pressable(onClick = onKept)) {
                StatLine(value = kept, label = "conservadas  ›", color = Accent)
            }
            if (total > 0) {
                Text(
                    "de ${MediaFormatters.formatCount(total)} en total",
                    color = Muted,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun StatLine(value: Int, label: String, color: Color) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            MediaFormatters.formatCount(value),
            color = color,
            fontSize = 24.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.5).sp
        )
        Spacer(Modifier.width(6.dp))
        Text(label, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
    }
}

@Composable
private fun ScanningCard(isDevice: Boolean, count: Int, onStop: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(Surface)
            .border(1.dp, Accent.copy(alpha = 0.45f), CardShape)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = Accent)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (isDevice) "Leyendo la galería" else "Explorando la fototeca",
                color = TextHi,
                fontWeight = FontWeight.Bold
            )
            Text("${MediaFormatters.formatCount(count)} encontrados", color = Muted, fontSize = 13.sp)
        }
        if (!isDevice) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Toss.copy(alpha = 0.16f))
                    .pressable(onClick = onStop)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = null, tint = Toss, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Detener", color = Toss, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun NoticeRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AmberDim)
            .pressable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Amber, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, color = TextHi, fontSize = 13.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = if (enabled) TextHi else Muted,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(subtitle, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = Muted.copy(alpha = 0.6f)
        )
    }
}

@Composable
private fun RowDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 68.dp, end = 16.dp)
            .height(1.dp)
            .background(SurfaceBorder.copy(alpha = 0.6f))
    )
}
