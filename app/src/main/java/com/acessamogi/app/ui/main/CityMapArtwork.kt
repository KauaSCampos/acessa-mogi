package com.acessamogi.app.ui.main

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.graphics.PathParser

// Geometry and drawing order transcribed directly from CityMapSVG.tsx (390 x 310).
// Road/river/park positions are illustration coordinates, never GPS data.
internal class CityMapArtwork {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paths = mutableMapOf<String, android.graphics.Path>()
    fun draw(canvas: Canvas) {
        rect(canvas, 0f, 0f, 390f, 310f, "#E8EAE6", 0f)
        rect(canvas, 0f, 0f, 98f, 78f, "#D4D0CB", 2f)
        rect(canvas, 5f, 5f, 40f, 35f, "#CBC8C3", 1f)
        rect(canvas, 50f, 5f, 43f, 35f, "#D0CCC7", 1f)
        rect(canvas, 5f, 45f, 88f, 28f, "#CDCAC5", 1f)
        rect(canvas, 108f, 0f, 86f, 78f, "#CBCAC5", 2f)
        rect(canvas, 113f, 5f, 35f, 35f, "#D0CCC7", 1f)
        rect(canvas, 153f, 5f, 36f, 35f, "#C8C5C0", 1f)
        rect(canvas, 113f, 45f, 76f, 28f, "#CCC9C4", 1f)
        rect(canvas, 210f, 0f, 82f, 38f, "#D4D0CB", 2f)
        rect(canvas, 215f, 5f, 72f, 28f, "#CECBC6", 1f)
        rect(canvas, 210f, 44f, 82f, 30f, "#CCC9C4", 2f)
        rect(canvas, 302f, 0f, 88f, 78f, "#D0CCC7", 2f)
        rect(canvas, 307f, 5f, 38f, 35f, "#CBCAC5", 1f)
        rect(canvas, 350f, 5f, 35f, 35f, "#D0CCC7", 1f)
        rect(canvas, 307f, 45f, 78f, 28f, "#CEC9C4", 1f)
        rect(canvas, 0f, 145f, 82f, 58f, "#C8D8B4", 4f)
        rect(canvas, 8f, 152f, 20f, 20f, "#B8CC9F", 3f)
        rect(canvas, 32f, 152f, 20f, 20f, "#B8CC9F", 3f)
        rect(canvas, 56f, 152f, 20f, 20f, "#B8CC9F", 3f)
        rect(canvas, 20f, 175f, 20f, 20f, "#B8CC9F", 3f)
        rect(canvas, 44f, 175f, 20f, 20f, "#B8CC9F", 3f)
        text(canvas, "Pq. das Paineiras", 41f, 214f, 9f, "#5D8A4F", 0f)
        rect(canvas, 8f, 206f, 66f, 14f, "#C8D8B4", 2f)
        text(canvas, "Parque", 41f, 217f, 8f, "#3D6B33", 0f)
        rect(canvas, 210f, 145f, 82f, 56f, "#D4D0CB", 2f)
        rect(canvas, 215f, 150f, 36f, 46f, "#CFCBC6", 1f)
        rect(canvas, 256f, 150f, 31f, 46f, "#CBCAC5", 1f)
        rect(canvas, 302f, 145f, 88f, 56f, "#CBCAC5", 2f)
        rect(canvas, 307f, 150f, 78f, 46f, "#CEC9C4", 1f)
        rect(canvas, 108f, 217f, 86f, 58f, "#CFCCC7", 2f)
        rect(canvas, 113f, 222f, 76f, 48f, "#CBCAC5", 1f)
        rect(canvas, 210f, 217f, 82f, 58f, "#D0CCC7", 2f)
        rect(canvas, 302f, 217f, 88f, 58f, "#CBCAC5", 2f)
        path(canvas, "M -5 278 C 60 265 130 290 220 275 C 300 260 350 282 395 268", "#ACD4E4", 32f)
        path(canvas, "M -5 278 C 60 265 130 290 220 275 C 300 260 350 282 395 268", "#B8DDE8", 26f)
        path(canvas, "M -5 278 C 60 265 130 290 220 275 C 300 260 350 282 395 268", "#C4E5ED", 18f)
        text(canvas, "Rio Tietê", 195f, 288f, 9f, "#5B9EB5", 0f)
        rect(canvas, 0f, 129f, 390f, 14f, "#FFFFFF", 0f)
        rect(canvas, 0f, 133f, 390f, 2f, "#E8E8E8", 0f)
        text(canvas, "Av. Cândido Xavier de Almeida e Souza", 195f, 140f, 7.5f, "#9AA0A6", 0f)
        rect(canvas, 0f, 80f, 390f, 8f, "#F0EFED", 0f)
        rect(canvas, 0f, 207f, 390f, 8f, "#F0EFED", 0f)
        rect(canvas, 196f, 0f, 14f, 310f, "#FFFFFF", 0f)
        rect(canvas, 200f, 0f, 2f, 310f, "#E8E8E8", 0f)
        rect(canvas, 100f, 0f, 8f, 310f, "#F0EFED", 0f)
        rect(canvas, 296f, 0f, 8f, 310f, "#F0EFED", 0f)
        circle(canvas, 203f, 136f, 5f, "#E8E8E8")
        circle(canvas, 104f, 136f, 4f, "#EEEEED")
        circle(canvas, 300f, 136f, 4f, "#EEEEED")
        text(canvas, "R. Voluntários da Pátria", 50f, 77f, 7f, "#9AA0A6", 0f)
        text(canvas, "R. José Bonifácio", 50f, 218f, 7f, "#9AA0A6", 0f)
        text(canvas, "R. Ten. Marcelino", 105f, 125f, 7f, "#9AA0A6", -90f)
        rect(canvas, 14f, 290f, 50f, 2f, "#9AA0A6", 0f)
        rect(canvas, 14f, 288f, 2f, 6f, "#9AA0A6", 0f)
        rect(canvas, 62f, 288f, 2f, 6f, "#9AA0A6", 0f)
        text(canvas, "200 m", 38f, 302f, 7.5f, "#9AA0A6", 0f)
    }
    private fun rect(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, color: String, radius: Float) {
        paint.style = Paint.Style.FILL
        paint.color = android.graphics.Color.parseColor(color)
        canvas.drawRoundRect(x, y, x + w, y + h, radius, radius, paint)
    }
    private fun circle(canvas: Canvas, x: Float, y: Float, radius: Float, color: String) {
        paint.style = Paint.Style.FILL
        paint.color = android.graphics.Color.parseColor(color)
        canvas.drawCircle(x, y, radius, paint)
    }
    private fun path(canvas: Canvas, data: String, color: String, width: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = android.graphics.Color.parseColor(color)
        paint.strokeWidth = width
        canvas.drawPath(paths.getOrPut(data) { PathParser.createPathFromPathData(data)!! }, paint)
    }
    private fun text(canvas: Canvas, value: String, x: Float, y: Float, size: Float, color: String, rotation: Float) {
        paint.style = Paint.Style.FILL
        paint.color = android.graphics.Color.parseColor(color)
        paint.textSize = size
        paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        paint.textAlign = Paint.Align.CENTER
        canvas.save()
        if (rotation != 0f) canvas.rotate(rotation, 105f, 110f)
        canvas.drawText(value, x, y, paint)
        canvas.restore()
    }
}
