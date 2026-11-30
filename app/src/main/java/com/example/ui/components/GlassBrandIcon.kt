package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun GlassBrandIcon(
    modifier: Modifier = Modifier,
    badgeLabel: String = "MAX",
    size: Dp = 48.dp,
    description: String = "Max Share"
) {
    val textMeasurer = rememberTextMeasurer()

    Canvas(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.20f))
            .semantics { contentDescription = description }
    ) {
        val w = this.size.width
        val h = this.size.height

        // 1. Exact pastel sky-blue to mint gradient matching reference image
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFC0E2F9),
                    Color(0xFFB0EDEE),
                    Color(0xFF9AF2E1)
                ),
                start = Offset.Zero,
                end = Offset(w, h * 0.7f)
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x8CA3F7E0), Color.Transparent),
                center = Offset(w * 0.92f, h * 0.08f),
                radius = w * 0.75f
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x96A4CDF9), Color.Transparent),
                center = Offset(w * 0.08f, h * 0.92f),
                radius = w * 0.75f
            )
        )

        // 2. Left tilted blue phone (exact position & size from reference image)
        drawBrandPhone(
            center = Offset(w * 0.305f, h * 0.355f),
            phoneWidth = w * 0.214f,
            phoneHeight = h * 0.336f,
            rotationDeg = -9.5f,
            isLeftPhone = true,
            bodyColors = listOf(Color(0xFF27599D), Color(0xFF163268)),
            screenColors = listOf(Color(0xFF3B86E0), Color(0xFF1D54C8), Color(0xFF0B388D)),
            detailDark = Color(0xFF0C224A)
        )

        // 3. Right tilted emerald phone (exact position & size from reference image)
        drawBrandPhone(
            center = Offset(w * 0.675f, h * 0.355f),
            phoneWidth = w * 0.214f,
            phoneHeight = h * 0.336f,
            rotationDeg = 9.5f,
            isLeftPhone = false,
            bodyColors = listOf(Color(0xFF15846C), Color(0xFF0B4F3F)),
            screenColors = listOf(Color(0xFF57D4B1), Color(0xFF1E926E), Color(0xFF0B5642)),
            detailDark = Color(0xFF083329)
        )

        // 4. Curved double-headed crimson smile arrow
        drawBrandSmileArrow(w = w, h = h)

        // 5. Label directly below center of arrow with arrow center color (#F21014) background
        val pillWidth = w * 0.32f
        val pillHeight = h * 0.092f
        val pillLeft = (w - pillWidth) * 0.5f
        val pillTop = h * 0.882f
        val pillRadius = CornerRadius(pillHeight * 0.5f, pillHeight * 0.5f)

        drawRoundRect(
            color = Color(0x50380505),
            topLeft = Offset(pillLeft, pillTop + h * 0.008f),
            size = Size(pillWidth, pillHeight),
            cornerRadius = pillRadius
        )
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color(0xFFDC1215),
                    Color(0xFFF21014),
                    Color(0xFFDC1215)
                ),
                startX = pillLeft,
                endX = pillLeft + pillWidth
            ),
            topLeft = Offset(pillLeft, pillTop),
            size = Size(pillWidth, pillHeight),
            cornerRadius = pillRadius
        )
        // Top-half frosted glass gloss on pill
        val pillPath = Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(pillLeft, pillTop, pillLeft + pillWidth, pillTop + pillHeight),
                    cornerRadius = pillRadius
                )
            )
        }
        clipPath(pillPath) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x5EFFFFFF), Color(0x0EFFFFFF)),
                    startY = pillTop,
                    endY = pillTop + pillHeight * 0.52f
                ),
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillWidth, pillHeight * 0.52f)
            )
        }
        drawRoundRect(
            color = Color(0xFF7F0D0F),
            topLeft = Offset(pillLeft, pillTop),
            size = Size(pillWidth, pillHeight),
            cornerRadius = pillRadius,
            style = Stroke(width = (w * 0.01f).coerceAtLeast(1f))
        )

        val fontSizeSp = (pillHeight * 0.62f).toSp()
        val measured = textMeasurer.measure(
            text = badgeLabel,
            style = TextStyle(
                fontSize = fontSizeSp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp,
                color = Color.White
            )
        )
        drawText(
            textLayoutResult = measured,
            topLeft = Offset(
                x = pillLeft + (pillWidth - measured.size.width) * 0.5f,
                y = pillTop + (pillHeight - measured.size.height) * 0.5f
            )
        )

        // 6. Glass UI frosted sheen, top-left bloom, bottom reflection, and specular outer rim
        val upperGlassPath = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w, h * 0.37f)
            cubicTo(
                w * 0.64f, h * 0.49f,
                w * 0.30f, h * 0.25f,
                0f, h * 0.42f
            )
            close()
        }
        drawPath(
            path = upperGlassPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0x4DFFFFFF), Color(0x16FFFFFF), Color.Transparent),
                startY = 0f,
                endY = h * 0.49f
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x36FFFFFF), Color.Transparent),
                center = Offset(w * 0.22f, h * 0.16f),
                radius = w * 0.56f
            )
        )
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color(0x1EFFFFFF)),
                startY = h * 0.85f,
                endY = h
            ),
            topLeft = Offset(0f, h * 0.85f),
            size = Size(w, h * 0.15f)
        )
        val borderStroke = (w * 0.018f).coerceAtLeast(1.2f)
        val corner = CornerRadius(w * 0.20f, w * 0.20f)
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0x94FFFFFF),
                    Color(0x28FFFFFF),
                    Color(0x52FFFFFF)
                ),
                start = Offset.Zero,
                end = Offset(w, h)
            ),
            topLeft = Offset(borderStroke * 0.5f, borderStroke * 0.5f),
            size = Size(w - borderStroke, h - borderStroke),
            cornerRadius = corner,
            style = Stroke(width = borderStroke)
        )
    }
}

private fun DrawScope.drawBrandPhone(
    center: Offset,
    phoneWidth: Float,
    phoneHeight: Float,
    rotationDeg: Float,
    isLeftPhone: Boolean,
    bodyColors: List<Color>,
    screenColors: List<Color>,
    detailDark: Color
) {
    rotate(degrees = rotationDeg, pivot = center) {
        val left = center.x - phoneWidth * 0.5f
        val top = center.y - phoneHeight * 0.5f
        val pad = phoneWidth * 0.112f
        val bodyRadius = phoneWidth * 0.24f
        val haloRadius = bodyRadius + pad * 0.65f
        val haloTopLeft = Offset(left - pad, top - pad)
        val haloSize = Size(phoneWidth + pad * 2f, phoneHeight + pad * 2f)

        if (isLeftPhone) {
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF2563EB), Color(0xFFEF4444), Color(0xFF22C55E)),
                    start = Offset(left - pad, top + phoneHeight * 0.25f),
                    end = Offset(left + phoneWidth + pad, top + phoneHeight * 0.75f)
                ),
                topLeft = haloTopLeft,
                size = haloSize,
                cornerRadius = CornerRadius(haloRadius, haloRadius)
            )
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xEBFFDA22), Color.Transparent),
                    center = Offset(left + phoneWidth * 0.08f, top + phoneHeight * 0.92f),
                    radius = phoneWidth * 0.85f
                ),
                topLeft = haloTopLeft,
                size = haloSize,
                cornerRadius = CornerRadius(haloRadius, haloRadius)
            )
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xE1EF2828), Color.Transparent),
                    center = Offset(left + phoneWidth * 0.65f, top + phoneHeight * 0.05f),
                    radius = phoneWidth * 0.72f
                ),
                topLeft = haloTopLeft,
                size = haloSize,
                cornerRadius = CornerRadius(haloRadius, haloRadius)
            )
        } else {
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFEF4444), Color(0xFFFACC15), Color(0xFF10B981)),
                    start = Offset(left - pad, top + phoneHeight * 0.20f),
                    end = Offset(left + phoneWidth + pad, top + phoneHeight * 0.80f)
                ),
                topLeft = haloTopLeft,
                size = haloSize,
                cornerRadius = CornerRadius(haloRadius, haloRadius)
            )
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xEB2563EB), Color.Transparent),
                    center = Offset(left + phoneWidth * 0.12f, top + phoneHeight * 0.92f),
                    radius = phoneWidth * 0.82f
                ),
                topLeft = haloTopLeft,
                size = haloSize,
                cornerRadius = CornerRadius(haloRadius, haloRadius)
            )
        }

        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = bodyColors,
                startY = top,
                endY = top + phoneHeight
            ),
            topLeft = Offset(left, top),
            size = Size(phoneWidth, phoneHeight),
            cornerRadius = CornerRadius(bodyRadius, bodyRadius)
        )
        drawRoundRect(
            color = Color(0x55FFFFFF),
            topLeft = Offset(left, top),
            size = Size(phoneWidth, phoneHeight),
            cornerRadius = CornerRadius(bodyRadius, bodyRadius),
            style = Stroke(width = phoneWidth * 0.03f)
        )

        val sx = left + phoneWidth * 0.13f
        val sy = top + phoneHeight * 0.145f
        val sw = phoneWidth * 0.74f
        val sh = phoneHeight * 0.655f
        val sArc = phoneWidth * 0.09f

        val screenPath = Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(sx, sy, sx + sw, sy + sh),
                    cornerRadius = CornerRadius(sArc, sArc)
                )
            )
        }
        clipPath(screenPath) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = screenColors,
                    start = Offset(sx, sy),
                    end = Offset(sx + sw, sy + sh)
                ),
                topLeft = Offset(sx, sy),
                size = Size(sw, sh)
            )
            val sheenPath = Path().apply {
                moveTo(sx, sy)
                lineTo(sx + sw * 0.85f, sy)
                lineTo(sx, sy + sh * 0.74f)
                close()
            }
            drawPath(
                path = sheenPath,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0x76FFFFFF), Color(0x10FFFFFF)),
                    start = Offset(sx, sy),
                    end = Offset(sx + sw * 0.6f, sy + sh * 0.6f)
                )
            )
        }

        val spW = phoneWidth * 0.27f
        val spH = phoneHeight * 0.028f
        drawRoundRect(
            color = detailDark,
            topLeft = Offset(center.x - spW * 0.5f, top + phoneHeight * 0.068f),
            size = Size(spW, spH),
            cornerRadius = CornerRadius(spH * 0.5f, spH * 0.5f)
        )

        val br = phoneWidth * 0.088f
        val bCenter = Offset(center.x, top + phoneHeight * 0.90f)
        drawCircle(color = detailDark, radius = br, center = bCenter)
        drawCircle(
            color = Color(0x41FFFFFF),
            radius = br,
            center = bCenter,
            style = Stroke(width = phoneWidth * 0.016f)
        )
    }
}

private fun DrawScope.drawBrandSmileArrow(w: Float, h: Float) {
    val arcPath = Path().apply {
        moveTo(w * 0.172f, h * 0.652f)
        quadraticTo(w * 0.490f, h * 1.002f, w * 0.808f, h * 0.652f)
    }

    drawPath(
        path = arcPath,
        color = Color(0x30F01014),
        style = Stroke(width = w * 0.095f, cap = StrokeCap.Butt)
    )
    drawPath(
        path = arcPath,
        color = Color(0xFF3D0606),
        style = Stroke(width = w * 0.086f, cap = StrokeCap.Butt)
    )
    drawPath(
        path = arcPath,
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color(0xFF3A0606),
                Color(0xFF9E0F12),
                Color(0xFFF21014),
                Color(0xFF9E0F12),
                Color(0xFF3A0606)
            ),
            startX = w * 0.14f,
            endX = w * 0.84f
        ),
        style = Stroke(width = w * 0.062f, cap = StrokeCap.Butt)
    )

    val leftHead = Path().apply {
        moveTo(w * 0.094f, h * 0.576f)
        lineTo(w * 0.232f, h * 0.625f)
        lineTo(w * 0.128f, h * 0.722f)
        close()
    }
    drawPath(
        path = leftHead,
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF1C0303), Color(0xFF6E0B0C)),
            start = Offset(w * 0.094f, h * 0.576f),
            end = Offset(w * 0.22f, h * 0.68f)
        )
    )

    val rightHead = Path().apply {
        moveTo(w * 0.885f, h * 0.576f)
        lineTo(w * 0.852f, h * 0.722f)
        lineTo(w * 0.748f, h * 0.625f)
        close()
    }
    drawPath(
        path = rightHead,
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF6E0B0C), Color(0xFF1C0303)),
            start = Offset(w * 0.76f, h * 0.68f),
            end = Offset(w * 0.885f, h * 0.576f)
        )
    )
}
