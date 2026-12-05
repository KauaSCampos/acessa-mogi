package com.acessamogi.app.ui.main

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.acessamogi.app.model.Establishment
import androidx.compose.ui.unit.sp
import androidx.core.graphics.PathParser
import com.acessamogi.app.R
import com.acessamogi.app.model.ScoreBand
import com.acessamogi.app.ui.theme.MogiColors
import com.acessamogi.app.ui.theme.Roboto

internal fun hex(value: String) = Color(value.removePrefix("#").toLong(16) or 0xFF000000)

@Composable
internal fun Label(text: String, size: Int = 14, color: Color = MogiColors.Text,
                   weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier,
                   align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE, minLines: Int = 1) {
    Text(text, modifier, color = color, fontSize = size.sp, fontFamily = Roboto,
        fontWeight = weight, lineHeight = (size * 1.4).sp, textAlign = align,
        maxLines = maxLines, minLines = minLines, overflow = if(maxLines==Int.MAX_VALUE) androidx.compose.ui.text.style.TextOverflow.Clip else androidx.compose.ui.text.style.TextOverflow.Ellipsis)
}

private val glyphs = prototypeGlyphs

@Composable
internal fun MainIcon(name: String, color: Color = MogiColors.SecondaryText, size: Dp = 20.dp, filled: Boolean = false, stroke: Float = 2f) {
    val path = remember(name) { PathParser.createPathFromPathData(glyphs.getValue(name))!! }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND } }
    Canvas(Modifier.size(size)) {
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            canvas.save()
            canvas.scale(this.size.width / 24f, this.size.height / 24f)
            paint.color = android.graphics.Color.argb((color.alpha * 255).toInt(), (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt())
            paint.style = if (filled) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
            paint.strokeWidth = stroke
            canvas.drawPath(path, paint)
            canvas.restore()
        }
    }
}

@Composable
internal fun RoundAction(icon: String, label: String, size: Dp = 40.dp, background: Color = MogiColors.Muted,
                         color: Color = MogiColors.SecondaryText, iconSize: Dp = 20.dp, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).background(background).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) { MainIcon(icon, color, iconSize) }
}

@Composable
internal fun Chip(text: String, selected: Boolean, onClick: () -> Unit, color: Color = MogiColors.Blue,
                  background: Color = MogiColors.PaleBlue, height: Dp = 34.dp, textSize: Int = 13) {
    Box(Modifier.heightIn(min = height).clip(CircleShape)
        .background(if (selected) background else Color.White)
        .border(1.5.dp, if (selected) color else MogiColors.Border, CircleShape)
        .clickable(role = Role.Checkbox, onClick = onClick)
        .semantics { this.selected = selected }
        .padding(horizontal = 14.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
        Label(text, textSize, if (selected) color else MogiColors.SecondaryText, if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
internal fun PlacePhoto(place: Establishment, name: String, modifier: Modifier, rounded: Boolean = true) {
    if(place.googlePlaceId!=null || place.remote) {
        GooglePlacePhoto(place.googlePlaceId ?: place.id,name,modifier.then(if(rounded) Modifier.clip(RoundedCornerShape(12.dp)) else Modifier))
        return
    }
    val id=place.id
    val image = when (id) { "1" -> R.drawable.place_1; "2" -> R.drawable.place_2; "3" -> R.drawable.place_3; "4" -> R.drawable.place_4; else -> R.drawable.place_5 }
    Image(painterResource(image), name, modifier.then(if (rounded) Modifier.clip(RoundedCornerShape(12.dp)) else Modifier), contentScale = ContentScale.Crop)
}

@Composable
internal fun ScoreCircle(score: Int, size: Dp = 40.dp, border: Boolean = true) {
    val band = ScoreBand.forScore(score)
    Box(Modifier.size(size).background(hex(band.background), CircleShape)
        .then(if (border) Modifier.border(2.dp, hex(band.indicatorColor), CircleShape) else Modifier), contentAlignment = Alignment.Center) {
        Label(score.toString(), 12, hex(band.indicatorColor), FontWeight.Bold)
    }
}

@Composable
internal fun VerifiedBadge() {
    Label("✓ Verificado", 11, MogiColors.Green, FontWeight.Medium,
        Modifier.background(MogiColors.PaleGreen, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
}
