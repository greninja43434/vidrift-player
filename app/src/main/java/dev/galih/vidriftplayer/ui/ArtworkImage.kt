package dev.galih.vidriftplayer.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Shows a bundled movie backdrop, or a calm branded fallback for links that
 * are not part of the curated catalog (arbitrary URLs / unknown titles).
 */
@Composable
fun ArtworkImage(
    @DrawableRes backdropRes: Int?,
    title: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    if (backdropRes != null) {
        Image(
            painter = painterResource(backdropRes),
            contentDescription = null,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(
                Brush.linearGradient(
                    listOf(Color(0xFF1B3F78), Color(0xFF0C1A33), Color(0xFF05080E))
                )
            ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = title.trim().take(1).uppercase().ifEmpty { "▶" },
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 40.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}
