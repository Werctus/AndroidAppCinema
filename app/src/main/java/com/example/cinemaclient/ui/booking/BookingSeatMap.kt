package com.example.cinemaclient.ui.booking

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cinemaclient.data.model.SeatDto

private val SeatCellSize = 36.dp
private const val MaximumSeatScale = 2.5f

private data class SeatMapTransform(val zoom: Float = 1f, val offset: Offset = Offset.Zero)

@Composable
internal fun BookingSeatMap(
    seats: List<SeatDto>,
    selectedSeatIds: Set<Long>,
    onSeatClick: (SeatDto) -> Unit,
    modifier: Modifier = Modifier
) {
    if (seats.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Схема мест для этого зала не настроена")
        }
        return
    }

    val grid = remember(seats) {
        seats.groupBy { it.layoutRow ?: it.rowNumber }
            .mapValues { (_, row) -> row.associateBy { it.layoutColumn ?: it.seatNumber } }
    }
    val rowCount = grid.keys.max()
    val columnCount = grid.values.maxOf { it.keys.max() }
    var measuredGrid by remember { mutableStateOf(IntSize.Zero) }
    var transform by remember(rowCount, columnCount) { mutableStateOf(SeatMapTransform()) }

    Layout(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clipToBounds()
            .pointerInput(rowCount, columnCount) {
                detectTransformGestures(panZoomLock = true) { centroid, pan, zoomChange, _ ->
                    val gridSize = measuredGrid
                    if (size.width == 0 || size.height == 0 || gridSize.width == 0 || gridSize.height == 0) {
                        return@detectTransformGestures
                    }
                    val fitScale = fitSeatMap(size, gridSize)
                    val oldScale = (fitScale * transform.zoom).coerceAtMost(MaximumSeatScale)
                    val newScale = (oldScale * zoomChange).coerceIn(fitScale, MaximumSeatScale)
                    val oldOffset = constrainSeatMap(transform.offset, size, gridSize, oldScale)
                    val newOffset = centroid + pan - (centroid - oldOffset) * (newScale / oldScale)
                    transform = SeatMapTransform(newScale / fitScale, constrainSeatMap(newOffset, size, gridSize, newScale))
                }
            },
        content = {
            Column(
                modifier = Modifier.onSizeChanged { measuredGrid = it },
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (row in 1..rowCount) {
                    val rowSeats = grid[row]
                    val rowNumber = rowSeats?.values?.firstOrNull()?.rowNumber
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = rowNumber?.let { "Р$it" }.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(28.dp),
                            textAlign = TextAlign.End
                        )
                        for (column in 1..columnCount) {
                            val seat = rowSeats?.get(column)
                            if (seat == null) {
                                Spacer(Modifier.size(SeatCellSize))
                            } else {
                                SeatItem(seat, seat.id in selectedSeatIds) { onSeatClick(seat) }
                            }
                        }
                    }
                }
            }
        }
    ) { measurables, constraints ->
        val gridPlaceable = measurables.single().measure(Constraints())
        val gridSize = IntSize(gridPlaceable.width, gridPlaceable.height)
        val viewport = IntSize(constraints.maxWidth, constraints.maxHeight)
        val fitScale = fitSeatMap(viewport, gridSize)
        layout(viewport.width, viewport.height) {
            val scale = (fitScale * transform.zoom).coerceAtMost(MaximumSeatScale)
            val offset = constrainSeatMap(transform.offset, viewport, gridSize, scale)
            gridPlaceable.placeWithLayer(0, 0) {
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            }
        }
    }
}

private fun fitSeatMap(viewport: IntSize, grid: IntSize): Float =
    minOf(1f, viewport.width.toFloat() / grid.width, viewport.height.toFloat() / grid.height)

private fun constrainSeatMap(offset: Offset, viewport: IntSize, grid: IntSize, scale: Float): Offset {
    val freeWidth = viewport.width - grid.width * scale
    val freeHeight = viewport.height - grid.height * scale
    return Offset(
        x = if (freeWidth >= 0) freeWidth / 2f else offset.x.coerceIn(freeWidth, 0f),
        y = offset.y.coerceIn(minOf(0f, freeHeight), 0f)
    )
}

@Composable
private fun SeatItem(seat: SeatDto, isSelected: Boolean, onClick: () -> Unit) {
    val isVip = seat.seatType.equals("VIP", ignoreCase = true)
    val backgroundColor = when {
        !seat.isAvailable -> MaterialTheme.colorScheme.surfaceVariant
        isSelected -> MaterialTheme.colorScheme.primary
        isVip -> Color(0xFFFFF8E1)
        else -> MaterialTheme.colorScheme.surface
    }
    val contentColor = when {
        !seat.isAvailable -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        isSelected -> MaterialTheme.colorScheme.onPrimary
        isVip -> Color(0xFF8D6E00)
        else -> MaterialTheme.colorScheme.onSurface
    }
    val border = when {
        !seat.isAvailable -> null
        isSelected -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        isVip -> BorderStroke(1.5.dp, Color(0xFFFFB300))
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    }

    Surface(
        modifier = Modifier
            .size(SeatCellSize)
            .clip(RoundedCornerShape(8.dp))
            .selectable(selected = isSelected, enabled = seat.isAvailable, onClick = onClick)
            .semantics { contentDescription = "Ряд ${seat.rowNumber}, место ${seat.seatNumber}" },
        shape = RoundedCornerShape(8.dp),
        color = backgroundColor,
        border = border
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = if (seat.isAvailable) seat.seatNumber.toString() else "✕",
                color = contentColor,
                fontSize = 12.sp,
                fontWeight = if (isSelected || isVip) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}
