package dev.fieldnote.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.alexzhirkevich.qrose.rememberQrCodePainter

/** A QR code drawn as dark modules on a white quiet zone, which scanners need in any theme. */
@Composable
public fun QrCode(data: String, contentDescription: String, modifier: Modifier = Modifier, size: Dp = 240.dp) {
    Box(modifier.background(Color.White).padding(16.dp)) {
        Image(rememberQrCodePainter(data), contentDescription = contentDescription, modifier = Modifier.size(size))
    }
}
