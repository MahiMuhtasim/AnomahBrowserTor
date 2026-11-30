package com.example.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.data.prefs.NewTabWallpaper

@Composable
fun AnomahWallpaperBackdrop(
    wallpaper: NewTabWallpaper,
    modifier: Modifier = Modifier
) {
    val baseBg = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = baseBg)

        when (wallpaper) {
            NewTabWallpaper.OBSIDIAN_MESH -> {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primary.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.14f),
                        radius = size.maxDimension * 0.55f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(secondary.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.12f, size.height * 0.78f),
                        radius = size.maxDimension * 0.5f
                    )
                )
            }
            NewTabWallpaper.AMETHYST_AURORA -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF1B0D34).copy(alpha = 0.55f),
                            baseBg,
                            Color(0xFF0A2422).copy(alpha = 0.45f)
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height)
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF9B5DE5).copy(alpha = 0.28f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.2f),
                        radius = size.maxDimension * 0.55f
                    )
                )
            }
            NewTabWallpaper.CYBER_GRID -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFF2A85).copy(alpha = 0.14f),
                            baseBg,
                            Color(0xFF00F5D4).copy(alpha = 0.12f)
                        )
                    )
                )
                val step = 56f
                var x = 0f
                while (x <= size.width) {
                    drawLine(
                        color = primary.copy(alpha = 0.06f),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1f
                    )
                    x += step
                }
                var y = 0f
                while (y <= size.height) {
                    drawLine(
                        color = secondary.copy(alpha = 0.05f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f
                    )
                    y += step
                }
            }
            NewTabWallpaper.EMERALD_MIST -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF062C1E).copy(alpha = 0.65f),
                            baseBg,
                            Color(0xFF0C202E).copy(alpha = 0.45f)
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height)
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF34D399).copy(alpha = 0.20f), Color.Transparent),
                        center = Offset(size.width * 0.25f, size.height * 0.22f),
                        radius = size.maxDimension * 0.52f
                    )
                )
            }
            NewTabWallpaper.SOLAR_FLARE -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFFF7B54).copy(alpha = 0.22f),
                            baseBg,
                            Color(0xFFFFB26B).copy(alpha = 0.14f)
                        ),
                        start = Offset(size.width, 0f),
                        end = Offset(0f, size.height)
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFFF5E97).copy(alpha = 0.18f), Color.Transparent),
                        center = Offset(size.width * 0.78f, size.height * 0.25f),
                        radius = size.maxDimension * 0.48f
                    )
                )
            }
            NewTabWallpaper.PURE_VOID -> {
                // Intentionally ultra-clean minimal backdrop
            }
        }
    }
}
