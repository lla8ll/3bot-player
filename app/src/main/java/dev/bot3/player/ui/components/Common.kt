package dev.bot3.player.ui.components

import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.fillMaxSize
import dev.bot3.player.data.xtream.ContentType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import dev.bot3.player.data.library.PlaybackTarget
import dev.bot3.player.ui.theme.Bot3Colors

/** A numbered, focusable list row (middle pane of the browse layout). */
@Composable
fun NumberedRow(
    number: Int,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onFocused: () -> Unit = {},
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged {
                if (it.isFocused) {
                    focused = true
                    onFocused()
                } else {
                    focused = false
                }
            },
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Bot3Colors.NavyCard.copy(alpha = 0.65f),
            focusedContainerColor = Bot3Colors.NavyCardFocused,
            contentColor = Bot3Colors.TextPrimary,
            focusedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = androidx.tv.material3.Border(
                border = androidx.compose.foundation.BorderStroke(1.5.dp, Bot3Colors.Cyan),
                shape = RoundedCornerShape(10.dp)
            )
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = number.toString().padStart(3, '0'),
                style = MaterialTheme.typography.labelLarge,
                color = if (focused) Bot3Colors.Cyan else Bot3Colors.TextSecondary,
                modifier = Modifier.width(44.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Bot3Colors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** Category row (side pane). */
@Composable
fun CategoryRow(
    name: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Bot3Colors.Blue else Color.Transparent,
            focusedContainerColor = Bot3Colors.Cyan,
            contentColor = Bot3Colors.TextPrimary,
            focusedContentColor = Bot3Colors.Navy
        )
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        )
    }
}

/** Preview pane (poster/logo, title, actions) shown for the focused item. */
@Composable
fun PreviewPanel(
    target: PlaybackTarget?,
    isFavorite: Boolean,
    resumePositionMs: Long,
    onPlay: (PlaybackTarget) -> Unit,
    onToggleFavorite: (PlaybackTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(Bot3Colors.NavyCardFocused, Bot3Colors.NavyCard)))
            .padding(14.dp),
        verticalArrangement = Arrangement.Top
    ) {
        if (target == null) {
            Text(
                text = "اختر عنصرًا لعرض تفاصيله",
                style = MaterialTheme.typography.titleMedium,
                color = Bot3Colors.TextSecondary
            )
            return@Column
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(Bot3Colors.Navy),
            contentAlignment = Alignment.Center
        ) {
            if (target.imageUrl.isNotBlank()) {
                AsyncImage(
                    model = target.imageUrl,
                    contentDescription = target.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = "3bot",
                    style = MaterialTheme.typography.displaySmall,
                    color = Bot3Colors.Cyan
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(when (target.type) {
            ContentType.LIVE -> "●  مباشر"
            ContentType.VOD -> "فيلم"
            ContentType.SERIES -> "مسلسل"
        }, color = Bot3Colors.Cyan, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            text = target.name,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (resumePositionMs > 0) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "استكمال من ${formatDuration(resumePositionMs)}",
                style = MaterialTheme.typography.bodyMedium,
                color = Bot3Colors.Sky
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(
                onClick = { onPlay(target) },
                shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(24.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Bot3Colors.Blue,
                    focusedContainerColor = Bot3Colors.Cyan,
                    contentColor = Color.White,
                    focusedContentColor = Bot3Colors.Navy
                )
            ) {
                Text(
                    text = if (target.type == ContentType.SERIES) "الحلقات" else if (resumePositionMs > 0) "▶ استكمال" else "▶ تشغيل",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                )
            }
            Surface(
                onClick = { onToggleFavorite(target) },
                shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(24.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Bot3Colors.NavyCardFocused,
                    focusedContainerColor = Bot3Colors.Magenta,
                    contentColor = Color.White,
                    focusedContentColor = Color.White
                )
            ) {
                Text(
                    text = if (isFavorite) "★ بالمفضلة" else "☆ مفضلة",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                )
            }
        }
    }
}

fun formatDuration(ms: Long): String {
    val totalSeconds = ms / 1000
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
