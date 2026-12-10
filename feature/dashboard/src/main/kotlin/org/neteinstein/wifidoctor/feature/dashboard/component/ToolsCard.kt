package org.neteinstein.wifidoctor.feature.dashboard.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard

/**
 * A shortcut to another tool, such as the signal meter or the devices on the network. [description]
 * is read by screen readers as what the shortcut does.
 */
internal data class Tool(val icon: ImageVector, val title: String, val description: String, val onClick: () -> Unit)

/**
 * The app's tools beyond the dashboard, in rows of three: wide enough for each label to wrap between
 * words, even on a narrow phone.
 */
@Composable
internal fun ToolsCard(tools: List<Tool>, modifier: Modifier = Modifier) {
    WifiDoctorCard(modifier = modifier.fillMaxWidth(), contentPadding = 8.dp) {
        Column(Modifier.fillMaxWidth()) {
            tools.chunked(TOOLS_PER_ROW).forEach { row ->
                // A shorter last row keeps the same column width, centred under the others.
                val gap = (TOOLS_PER_ROW - row.size) / 2f
                Row(Modifier.fillMaxWidth()) {
                    if (gap > 0f) Spacer(Modifier.weight(gap))
                    row.forEach { tool -> ToolButton(tool, Modifier.weight(1f)) }
                    if (gap > 0f) Spacer(Modifier.weight(gap))
                }
            }
        }
    }
}

private const val TOOLS_PER_ROW = 3

@Composable
private fun ToolButton(tool: Tool, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = tool.description, onClick = tool.onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier.size(44.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(tool.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Text(tool.title, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2)
    }
}
