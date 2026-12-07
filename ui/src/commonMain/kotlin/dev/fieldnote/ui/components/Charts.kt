package dev.fieldnote.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.fieldnote.ui.theme.Spacing

/**
 * Horizontal bars drawn on a Canvas, one row per item, with the count written next to each bar
 * so the numbers never depend on reading the bar length.
 */
@Composable
public fun HorizontalBarChart(items: List<Pair<String, Int>>, modifier: Modifier = Modifier) {
    val max = items.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        items.forEach { (label, count) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "$label: $count" },
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.width(150.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Canvas(Modifier.weight(1f).height(14.dp)) {
                    val radius = CornerRadius(size.height / 2)
                    drawRoundRect(trackColor, cornerRadius = radius)
                    if (count > 0) {
                        drawRoundRect(
                            barColor,
                            size = Size(size.width * count / max, size.height),
                            cornerRadius = radius
                        )
                    }
                }
                Text(
                    count.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(40.dp)
                )
            }
        }
    }
}

/** Vertical columns drawn on a Canvas, for counts over time; labels sit under the chart. */
@Composable
public fun ColumnChart(items: List<Pair<String, Int>>, modifier: Modifier = Modifier) {
    val max = items.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    val barColor = MaterialTheme.colorScheme.primary
    val axisColor = MaterialTheme.colorScheme.outlineVariant
    Column(modifier) {
        Canvas(
            Modifier.fillMaxWidth().height(140.dp).semantics {
                contentDescription = items.joinToString { "${it.first}: ${it.second}" }
            },
        ) {
            val slot = size.width / items.size.coerceAtLeast(1)
            val barWidth = slot * BAR_FILL
            drawLine(axisColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 2f)
            items.forEachIndexed { index, (_, count) ->
                val height = size.height * count / max
                drawRoundRect(
                    barColor,
                    topLeft = Offset(index * slot + (slot - barWidth) / 2, size.height - height),
                    size = Size(barWidth, height),
                    cornerRadius = CornerRadius(4f),
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            items.forEach { (label, count) ->
                Text(
                    "$label\n$count",
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                )
            }
        }
    }
}

private const val BAR_FILL = 0.6f
