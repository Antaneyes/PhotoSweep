package com.josh.photosweep.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.josh.photosweep.gecko.BridgeStatus
import com.josh.photosweep.gecko.GeckoBridge
import com.josh.photosweep.ui.Amber
import com.josh.photosweep.ui.Toss
import com.josh.photosweep.ui.Accent
import com.josh.photosweep.ui.Muted
import com.josh.photosweep.ui.TextHi
import com.josh.photosweep.ui.Surface
import com.josh.photosweep.ui.SurfaceHigh
import org.mozilla.geckoview.GeckoView

@Composable
fun LoginScreen(
    bridge: GeckoBridge,
    status: BridgeStatus,
    onBack: () -> Unit,
    onReload: () -> Unit
) {
    val statusColor = when (status) {
        BridgeStatus.READY -> Accent
        BridgeStatus.ERROR -> Toss
        BridgeStatus.STARTING, BridgeStatus.PAGE_LOADED -> Amber
    }
    val statusText = when (status) {
        BridgeStatus.STARTING -> "Preparando el motor privado…"
        BridgeStatus.PAGE_LOADED -> "Inicia sesión y abre tu fototeca"
        BridgeStatus.READY -> "Sesión detectada"
        BridgeStatus.ERROR -> "No se pudo conectar el puente"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
            .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Surface)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = TextHi)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Conecta Google Photos", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextHi)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(statusColor, CircleShape)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(statusText, color = Muted, fontSize = 12.sp)
                }
            }
            IconButton(onClick = onReload) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Recargar", tint = TextHi)
            }
        }
        Text(
            "Google puede identificar este navegador interno como Linux porque usa el modo " +
                "escritorio. La sesión permanece guardada únicamente en este dispositivo.",
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceHigh)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            color = Muted,
            fontSize = 12.sp,
            lineHeight = 16.sp
        )
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.White),
            factory = { context ->
                GeckoView(context).also(bridge::attach)
            },
            onRelease = bridge::detach
        )
    }
}
