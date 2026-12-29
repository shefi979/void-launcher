package com.personal.voidlauncher.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import com.personal.voidlauncher.data.DrawingStroke
import com.personal.voidlauncher.data.StrokePoint
import com.personal.voidlauncher.ui.theme.VoidColors

internal val DRAW_COLORS = listOf(
    "#F4F4F5", // Soft white
    "#FFE066", // Warm highlighter yellow
    "#34D399", // Mint green
    "#60A5FA", // Sky blue
    "#F87171", // Coral red
)

@Composable
internal fun DrawingOverlay(
    strokes: List<DrawingStroke>,
    currentPoints: List<StrokePoint>,
    currentColorHex: String,
    currentIsHighlighter: Boolean,
    drawEnabled: Boolean,
    onStrokeStart: (StrokePoint) -> Unit,
    onStrokeMove: (StrokePoint) -> Unit,
    onStrokeEnd: () -> Unit,
) {
    val gestureMod = if (drawEnabled) {
        Modifier.pointerInput(currentColorHex, currentIsHighlighter) {
            detectDragGestures(
                onDragStart = { offset ->
                    val nx = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val ny = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onStrokeStart(StrokePoint(nx, ny))
                },
                onDrag = { change, _ ->
                    change.consume()
                    val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onStrokeMove(StrokePoint(nx, ny))
                },
                onDragEnd = { onStrokeEnd() },
                onDragCancel = { onStrokeEnd() },
            )
        }
    } else {
        Modifier
    }

    Canvas(modifier = Modifier.fillMaxSize().then(gestureMod)) {
        fun drawStroke(points: List<StrokePoint>, colorHex: String, widthDp: Float, highlighter: Boolean) {
            if (points.size < 2) return
            val path = Path().apply {
                moveTo(points.first().x * size.width, points.first().y * size.height)
                for (i in 1 until points.size) {
                    lineTo(points[i].x * size.width, points[i].y * size.height)
                }
            }
            val rawColor = runCatching { Color(colorHex.toColorInt()) }.getOrDefault(Color.White)
            drawPath(
                path = path,
                color = if (highlighter) rawColor.copy(alpha = 0.35f) else rawColor,
                style = Stroke(
                    width = widthDp.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }

        strokes.forEach { st -> drawStroke(st.points, st.colorHex, st.widthDp, st.isHighlighter) }
        if (currentPoints.size >= 2) {
            drawStroke(
                currentPoints,
                currentColorHex,
                if (currentIsHighlighter) 16f else 2.8f,
                currentIsHighlighter,
            )
        }
    }
}

@Composable
internal fun DrawingToolbar(
    selectedColorHex: String,
    isHighlighter: Boolean,
    canUndo: Boolean,
    onSelectColor: (String) -> Unit,
    onToggleHighlighter: () -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(VoidColors.Card)
            .border(0.75.dp, VoidColors.Border)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            DRAW_COLORS.forEach { hex ->
                val c = Color(hex.toColorInt())
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(c)
                        .border(
                            width = if (selectedColorHex == hex) 2.dp else 0.75.dp,
                            color = if (selectedColorHex == hex) VoidColors.Background else VoidColors.Border,
                            shape = CircleShape,
                        )
                        .clickable { onSelectColor(hex) },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (isHighlighter) "Marker" else "Pen",
                style = MaterialTheme.typography.labelMedium.copy(color = VoidColors.TextPrimary),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(VoidColors.CardElevated)
                    .clickable(onClick = onToggleHighlighter)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
            IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Outlined.Undo, "Undo", tint = if (canUndo) VoidColors.TextPrimary else VoidColors.TextMuted, modifier = Modifier.size(18.dp))
            }
            TextButton(onClick = onClear) {
                Text("Clear", color = VoidColors.Danger, fontSize = 12.sp)
            }
        }
    }
}
