package com.schoolx.schoolxmessenger.feature.feed

// [2026-12-13] Tablets and wide windows, one rule for every screen so a teacher who uses both a phone and a tablet
// finds the same screens, the same buttons and the same words in the same order:
//  - 840 dp or wider (tablet landscape): list on the left, the chosen item on the right (Messages, Chat,
//    Student 360, Leave approvals); cards in two columns (Today, Fees)
//  - narrower (every phone, tablet portrait, split-screen with another app): exactly the phone layout
// iOS has the same rule in Feature/Feed/SXSplit.swift (900 pt).

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object SXSplit {
    /** screens at least this wide get the list + detail / two-column layout */
    val minWidth = 840.dp
    /** the list column: 38% of the screen, at most 420 dp */
    fun listWidth(total: Dp): Dp = (total * 0.38f).coerceAtMost(420.dp)
}

/** List on the left, detail on the right, a hairline between. */
@Composable
fun SXSplitPane(width: Dp, list: @Composable () -> Unit, detail: @Composable () -> Unit) {
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.width(SXSplit.listWidth(width)).fillMaxHeight()) { list() }
        VerticalDivider(color = SX.hairline)
        Box(Modifier.weight(1f).fillMaxHeight()) { detail() }
    }
}

/** The right side before anything is chosen. */
@Composable
fun SXSplitPlaceholder(icon: ImageVector, title: String, message: String) {
    Box(Modifier.fillMaxSize().background(SX.canvas), contentAlignment = Alignment.Center) { SXEmptyState(icon, title, message) }
}

// MARK: - Two columns of the same cards (Today)

private object SXFullWidthData

/** In SXCardColumns: this card spans both columns (child switcher, emergency, trial banner). */
fun Modifier.sxFullWidth(): Modifier = this.then(object : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?): Any = SXFullWidthData
})

/**
 * Like Column with spacedBy(spacing). From [twoColumnsFrom] wide, the same cards in the same order go into two
 * columns: each next card goes under the shorter column; cards with Modifier.sxFullWidth() go across both.
 */
@Composable
fun SXCardColumns(modifier: Modifier = Modifier, spacing: Dp = 22.dp, twoColumnsFrom: Dp = 800.dp, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val width = constraints.maxWidth
        val two = constraints.hasBoundedWidth && width >= twoColumnsFrom.roundToPx()
        val gap = spacing.roundToPx()
        val colW = if (two) (width - gap) / 2 else width
        val bottom = intArrayOf(0, 0)
        val used = booleanArrayOf(false, false)
        val placed = measurables.map { m ->
            val full = !two || m.parentData === SXFullWidthData
            val w = if (full) width else colW
            val p = m.measure(Constraints(maxWidth = w))
            val h = p.height
            if (full) {
                var y = maxOf(bottom[0], bottom[1])
                if ((used[0] || used[1]) && h > 0) y += gap
                if (h > 0) { bottom[0] = y + h; bottom[1] = y + h; used[0] = true; used[1] = true }
                Triple(p, 0, y)
            } else {
                val c = if (bottom[0] <= bottom[1]) 0 else 1
                var y = bottom[c]
                if (used[c] && h > 0) y += gap
                if (h > 0) { bottom[c] = y + h; used[c] = true }
                Triple(p, if (c == 0) 0 else colW + gap, y)
            }
        }
        layout(if (constraints.hasBoundedWidth) width else placed.maxOfOrNull { it.first.width } ?: 0, maxOf(bottom[0], bottom[1])) {
            placed.forEach { (p, x, y) -> p.placeRelative(x, y) }
        }
    }
}

// MARK: - Cards in a scrolling list (Fees): one column on a phone, two side by side on a tablet

/** span for headers, totals and buttons that go across both columns */
val SXFullSpan: androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> androidx.compose.foundation.lazy.grid.GridItemSpan =
    { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }

/** Like LazyColumn(contentPadding 16, spacedBy 12); from SXSplit.minWidth wide the cards go two side by side. */
@Composable
fun SXCardGrid(content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(if (maxWidth >= SXSplit.minWidth) 2 else 1),
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}
