package com.acessamogi.app.ui.main

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser
import com.acessamogi.app.model.Establishment
import com.acessamogi.app.model.ScoreBand
import com.acessamogi.app.model.scoreBand

@Composable
internal fun CityMap(places: List<Establishment>, selectedId: String?, onSelect: (String) -> Unit, illustrativeLocation: Boolean = true) {
    val artwork = remember { CityMapArtwork() }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND } }
    val pin = remember { PathParser.createPathFromPathData("M0,-30 C-11,-30 -19,-22 -19,-12 C-19,2 0,14 0,14 C0,14 19,2 19,-12 C19,-22 11,-30 0,-30Z")!! }
    val transition = rememberInfiniteTransition(label = "Localização ilustrativa")
    val pulse by transition.animateFloat(14f, 22f, infiniteRepeatable(tween(1000), RepeatMode.Reverse), label = "Pulso")
    val opacity by transition.animateFloat(0.2f, 0.05f, infiniteRepeatable(tween(1000), RepeatMode.Reverse), label = "Opacidade")
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val scale = minOf(maxWidth.value / 390f, maxHeight.value / 310f)
        val left = (maxWidth.value - 390f * scale) / 2f
        val top = (maxHeight.value - 310f * scale) / 2f
        Canvas(Modifier.fillMaxSize()) {
            drawIntoCanvas {
                val canvas = it.nativeCanvas
                canvas.save()
                canvas.translate(left.dp.toPx(), top.dp.toPx())
                val factor = scale * density
                canvas.scale(factor, factor)
                canvas.clipRect(0f, 0f, 390f, 310f)
                artwork.draw(canvas)
                places.forEach { place ->
                    val color = android.graphics.Color.parseColor(place.scoreBand.indicatorColor)
                    canvas.save()
                    canvas.translate(place.mapPosition.x.toFloat(), place.mapPosition.y.toFloat())
                    if (place.id == selectedId) {
                        canvas.scale(1.25f, 1.25f)
                        paint.style = Paint.Style.FILL; paint.color = color; paint.alpha = 46
                        canvas.drawCircle(0f, -10f, 22f, paint)
                    }
                    paint.alpha = 255; paint.color = color; paint.style = Paint.Style.FILL
                    paint.setShadowLayer(if (place.id == selectedId) 6f else 4f, 0f, 2f, 0x55000000)
                    canvas.drawPath(pin, paint)
                    paint.clearShadowLayer()
                    paint.style = Paint.Style.STROKE; paint.strokeWidth = 2.5f; paint.color = android.graphics.Color.WHITE
                    canvas.drawPath(pin, paint)
                    paint.style = Paint.Style.FILL; paint.textSize = 9f
                    paint.textAlign = Paint.Align.CENTER; paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
                    canvas.drawText(if(place.scoreKnown) place.score.toString() else "—", 0f, -8f, paint)
                    canvas.restore()
                }
                if(illustrativeLocation) {
                paint.style = Paint.Style.FILL; paint.color = 0xFF1A73E8.toInt(); paint.alpha = (opacity * 255).toInt()
                canvas.drawCircle(203f, 136f, pulse, paint)
                paint.alpha = 77; canvas.drawCircle(203f, 136f, 10f, paint)
                paint.alpha = 255; canvas.drawCircle(203f, 136f, 7f, paint)
                paint.style = Paint.Style.STROKE; paint.color = android.graphics.Color.WHITE; paint.strokeWidth = 2.5f
                canvas.drawCircle(203f, 136f, 7f, paint)
                }
                canvas.restore()
            }
        }
        // Individual native touch/semantics targets keep each illustrated pin accessible.
        places.forEach { place ->
            Box(Modifier.offset((left + place.mapPosition.x * scale - 24).dp, (top + (place.mapPosition.y - 8) * scale - 24).dp)
                .size(48.dp).clickable(role = Role.Button, onClick = { onSelect(place.id) })
                .semantics { contentDescription = "${place.name}, score ${place.score}" })
        }
    }
}
