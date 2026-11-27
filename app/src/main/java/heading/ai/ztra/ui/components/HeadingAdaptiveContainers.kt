package heading.ai.ztra.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import heading.ai.ztra.ui.theme.LocalHeadingLayoutSpec

/**
 * Centers screen content and caps reading width on Medium/Expanded displays (tablets, foldables, desktops)
 * while expanding full-width on compact handheld phones.
 */
@Composable
fun HeadingResponsiveBody(
    modifier: Modifier = Modifier,
    verticalSpacing: Dp = 10.dp,
    overrideMaxWidth: Dp? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val layout = LocalHeadingLayoutSpec.current
    val capWidth = overrideMaxWidth ?: layout.maxContentWidth

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .then(if (capWidth != Dp.Unspecified) Modifier.widthIn(max = capWidth) else Modifier)
                .fillMaxWidth()
                .padding(horizontal = layout.horizontalPadding),
            verticalArrangement = Arrangement.spacedBy(verticalSpacing),
            content = content
        )
    }
}

/**
 * Renders any list of heterogeneous items in an adaptive multi-column row grid without nested
 * LazyVerticalGrid scrolling conflicts inside scrollable screens.
 */
@Composable
fun <T> HeadingAdaptiveGrid(
    items: List<T>,
    columns: Int,
    horizontalSpacing: Dp = 10.dp,
    verticalSpacing: Dp = 10.dp,
    modifier: Modifier = Modifier,
    itemContent: @Composable (item: T, modifier: Modifier) -> Unit
) {
    val safeCols = columns.coerceAtLeast(1)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(verticalSpacing)
    ) {
        items.chunked(safeCols).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(horizontalSpacing)
            ) {
                rowItems.forEach { item ->
                    itemContent(item, Modifier.weight(1f))
                }
                repeat(safeCols - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
