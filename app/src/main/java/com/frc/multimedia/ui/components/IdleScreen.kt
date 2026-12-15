package com.frc.multimedia.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.frc.multimedia.core.model.Backgrounds
import com.frc.multimedia.core.model.IdleMode
import java.io.File

/**
 * Pantalla de reposo: lo que se ve en el proyector cuando no hay ninguna
 * canción ni archivo proyectado. Por defecto, el logo de la iglesia.
 */
@Composable
fun IdleScreen(
    mode: IdleMode,
    logoPath: String?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (mode != IdleMode.LOGO) return@Box
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(Backgrounds.byId("celeste").colors)),
            contentAlignment = Alignment.Center
        ) {
            val titleSize = (maxWidth.value * 0.11f).coerceIn(24f, 96f).sp
            val subSize = (maxWidth.value * 0.035f).coerceIn(12f, 40f).sp
            val file = remember(logoPath) { logoPath?.let { File(it) } }
            if (file != null && file.exists()) {
                AsyncImage(
                    model = file,
                    contentDescription = "Logo de la iglesia",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(maxWidth * 0.06f),
                    contentScale = ContentScale.Fit
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Adoro",
                        fontSize = titleSize,
                        style = MaterialTheme.typography.displayMedium,
                        color = Color.White
                    )
                    Text(
                        "Proyector de iglesia",
                        fontSize = subSize,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.padding(top = (titleSize.value * 0.25f).dp)
                    )
                }
            }
        }
    }
}