package com.mossmusic.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mossmusic.app.model.DiscoverSource
import com.mossmusic.app.model.Track
import com.mossmusic.app.model.durationLabel
import com.mossmusic.app.ui.theme.MossColors

private val artworkPalettes = listOf(
    listOf(Color(0xFF1E3A2C), Color(0xFFC9D9A8)),
    listOf(Color(0xFF2A3520), Color(0xFFE8DCA8)),
    listOf(Color(0xFF16241C), Color(0xFFC9A862)),
    listOf(Color(0xFF243A2C), Color(0xFFB8D4A8)),
    listOf(Color(0xFF2E3A28), Color(0xFFD4C0A8)),
    listOf(Color(0xFF1C3028), Color(0xFFA8C9B8)),
    listOf(Color(0xFF2E3A2E), Color(0xFFA8C9A8)),
    listOf(Color(0xFF3A3520), Color(0xFFD4B890)),
)

@Composable
fun ArtworkTile(
    seed: Int,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.Album,
    description: String? = null,
    shape: Shape = RoundedCornerShape(2.dp),
) {
    val colors = artworkPalettes[Math.floorMod(seed, artworkPalettes.size)]
    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = Color.White.copy(alpha = 0.78f),
            modifier = Modifier.size(26.dp),
        )
    }
}

@Composable
fun TrackArtwork(
    track: Track?,
    seed: Int,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.MusicNote,
    shape: Shape = RoundedCornerShape(2.dp),
) {
    Box(modifier = modifier.clip(shape)) {
        ArtworkTile(seed = seed, icon = icon, modifier = Modifier.fillMaxSize(), shape = shape)
        val artworkUrl = track?.artworkUrl.orEmpty()
        if (artworkUrl.isNotBlank()) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = track?.let { "Artwork for ${it.album}" },
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        }
    }
}

@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    tag: String,
    onSearch: () -> Unit = {},
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    Column(
        modifier = modifier.fillMaxWidth().drawBehind {
            drawLine(
                color = MossColors.Outline,
                start = androidx.compose.ui.geometry.Offset(0f, size.height - 1.dp.toPx()),
                end = androidx.compose.ui.geometry.Offset(size.width, size.height - 1.dp.toPx()),
                strokeWidth = 1.dp.toPx(),
            )
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(horizontal = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Search, contentDescription = "Search", tint = MossColors.MutedDark, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f).testTag(tag),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MossColors.OnSurface),
                cursorBrush = SolidColor(MossColors.Mint),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    onSearch()
                    keyboardController?.hide()
                }),
                decorationBox = { innerTextField ->
                    Box {
                        if (value.isEmpty()) Text(placeholder, color = MossColors.MutedDark, fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodyLarge)
                        innerTextField()
                    }
                },
            )
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Outlined.Close, contentDescription = "Clear search", tint = MossColors.Muted, modifier = Modifier.size(17.dp))
                }
            }
        }
    }
}

@Composable
fun FilterChipRow(
    labels: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    tag: String? = null,
) {
    EditorialTabs(
        labels = labels,
        selected = selected,
        onSelect = onSelect,
        modifier = modifier.then(if (tag != null) Modifier.testTag(tag) else Modifier),
    )
}

@Composable
fun SourceChipRow(
    selected: DiscoverSource,
    onSelect: (DiscoverSource) -> Unit,
    modifier: Modifier = Modifier,
) {
    EditorialTabs(
        labels = DiscoverSource.entries.map(DiscoverSource::label),
        selected = selected.label,
        onSelect = { label -> DiscoverSource.entries.firstOrNull { it.label == label }?.let(onSelect) },
        modifier = modifier.testTag("discover-source-row"),
    )
}

@Composable
private fun EditorialTabs(
    labels: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            labels.forEach { label ->
                val isSelected = label == selected
                Column(
                    modifier = Modifier.clickable(onClick = { onSelect(label) }, role = Role.Button)
                        .padding(end = 20.dp, top = 3.dp),
                ) {
                    Text(
                        label.uppercase(),
                        color = if (isSelected) MossColors.OnSurface else MossColors.Muted,
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 1.1.sp,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(if (isSelected) MossColors.Mint else Color.Transparent))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(MossColors.SurfaceSoft))
    }
}

@Composable
fun TrackRow(
    track: Track,
    isFavorite: Boolean,
    onFavorite: () -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    sourceLabel: String? = null,
    trailingActionLabel: String? = null,
    trailingActionIcon: ImageVector = Icons.Outlined.PlayArrow,
    onTrailingAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(MossColors.SurfaceSoft, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(size.width, 0f), 1.dp.toPx())
                drawLine(MossColors.SurfaceSoft, androidx.compose.ui.geometry.Offset(0f, size.height - 1.dp.toPx()), androidx.compose.ui.geometry.Offset(size.width, size.height - 1.dp.toPx()), 1.dp.toPx())
            }
            .clickable(onClick = onPlay)
            .padding(horizontal = 4.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrackArtwork(
            track = track,
            seed = track.artworkSeed,
            modifier = Modifier.size(44.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f, fill = true)) {
            Text(
                text = track.title,
                color = MossColors.OnSurface,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (sourceLabel == null) "${track.artist} · ${track.album}" else "${track.artist} · $sourceLabel",
                color = MossColors.Muted,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (trailingActionLabel != null) {
                Text(
                    text = if (sourceLabel == DiscoverSource.OpenLicense.label) "${track.genre} · $trailingActionLabel" else "$trailingActionLabel  ·  ${track.durationLabel()}",
                    color = MossColors.MutedDark,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (sourceLabel == DiscoverSource.OpenLicense.label && track.attribution.isNotBlank()) {
                    Text(
                        text = track.attribution,
                        color = MossColors.MutedDark,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (trailingActionLabel == null) {
            Text(
                text = track.durationLabel(),
                color = MossColors.MutedDark,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(start = 4.dp, end = 2.dp),
            )
        }
        IconButton(onClick = onFavorite) {
            Icon(
                imageVector = if (isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = if (isFavorite) "Remove ${track.title} from liked songs" else "Add ${track.title} to liked songs",
                tint = if (isFavorite) MossColors.Mint else MossColors.Muted,
                modifier = Modifier.size(21.dp),
            )
        }
        if (onTrailingAction != null) {
            IconButton(onClick = onTrailingAction) {
                Icon(
                    imageVector = trailingActionIcon,
                    contentDescription = trailingActionLabel ?: "Open ${track.title}",
                    tint = MossColors.Mint,
                )
            }
        } else {
            IconButton(onClick = onPlay) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = "Play ${track.title}",
                    tint = MossColors.OnSurface,
                )
            }
        }
    }
}

@Composable
fun SectionHeading(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(bottom = 8.dp).drawBehind {
            drawLine(
                MossColors.SurfaceSoft,
                androidx.compose.ui.geometry.Offset(0f, size.height - 1.dp.toPx()),
                androidx.compose.ui.geometry.Offset(size.width, size.height - 1.dp.toPx()),
                1.dp.toPx(),
            )
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = MossColors.OnBackground)
            if (subtitle != null) {
                Text(
                    subtitle.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MossColors.MutedDark,
                    letterSpacing = 0.8.sp,
                )
            }
        }
        if (trailing != null) trailing()
    }
}

@Composable
fun ActionButtons(
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
    playLabel: String = "Play all",
) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = onPlayAll,
            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp),
            shape = RoundedCornerShape(2.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MossColors.Mint,
                contentColor = MossColors.Background,
            ),
        ) {
            Icon(Icons.Outlined.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(7.dp))
            Text(playLabel.uppercase(), maxLines = 1, style = MaterialTheme.typography.labelMedium, letterSpacing = 0.8.sp)
        }
        Button(
            onClick = onShuffle,
            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp),
            shape = RoundedCornerShape(2.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, MossColors.Outline),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = MossColors.OnSurface,
            ),
        ) {
            Icon(Icons.Outlined.Shuffle, contentDescription = null)
            Spacer(Modifier.width(7.dp))
            Text("SHUFFLE", maxLines = 1, style = MaterialTheme.typography.labelMedium, letterSpacing = 0.8.sp)
        }
    }
}

@Composable
fun InfoPill(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(MossColors.SurfaceSoft.copy(alpha = 0.72f))
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MossColors.Mint, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = MossColors.OnSurface, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.Search,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(2.dp))
            .background(MossColors.Surface)
            .drawBehind {
                drawRect(color = MossColors.Outline, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()))
            }
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MossColors.Mint, modifier = Modifier.size(30.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = MossColors.OnSurface)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MossColors.Muted)
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionLabel, color = MossColors.Mint) }
        }
    }
}

@Composable
fun MiniPlayer(
    track: Track,
    isPlaying: Boolean,
    isFavorite: Boolean,
    queuePosition: String,
    progress: Float,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onOpen: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MossColors.Background)
            .drawBehind {
                drawLine(MossColors.SurfaceSoft, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(size.width, 0f), 1.dp.toPx())
            }
            .padding(start = 14.dp, end = 8.dp, top = 7.dp, bottom = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(2.dp))
                    .clickable(onClick = onOpen, role = Role.Button)
                    .testTag("mini-player-open")
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrackArtwork(
                    track = track,
                    seed = track.artworkSeed,
                    modifier = Modifier.size(38.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        track.title,
                        color = MossColors.OnSurface,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        track.artist,
                        color = MossColors.Muted,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onToggleFavorite, modifier = Modifier.testTag("mini-player-favorite")) {
                Icon(
                    imageVector = if (isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = if (isFavorite) "Remove ${track.title} from liked songs" else "Add ${track.title} to liked songs",
                    tint = if (isFavorite) MossColors.Mint else MossColors.Muted,
                )
            }
            IconButton(onClick = onAddToPlaylist, modifier = Modifier.testTag("mini-player-add-to-playlist")) {
                Icon(Icons.Outlined.PlaylistAdd, contentDescription = "Add ${track.title} to a playlist", tint = MossColors.Mint)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                queuePosition,
                color = MossColors.MutedDark,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.width(40.dp),
                maxLines = 1,
            )
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.weight(1f).height(2.dp).padding(end = 6.dp),
                color = MossColors.MintStrong,
                trackColor = MossColors.Outline,
            )
            IconButton(onClick = onPrevious) {
                Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous track", tint = MossColors.OnSurface)
            }
            IconButton(onClick = onPlayPause) {
                Icon(
                    if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = if (isPlaying) "Pause playback" else "Resume playback",
                    tint = MossColors.Mint,
                )
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Outlined.SkipNext, contentDescription = "Next track", tint = MossColors.OnSurface)
            }
        }
    }
}

@Composable
fun LinkAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(onClick = onClick, modifier = modifier) {
        Icon(icon, contentDescription = null, tint = MossColors.Mint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, color = MossColors.Mint, maxLines = 1)
    }
}
