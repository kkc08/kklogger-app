package com.mossmusic.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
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
    listOf(Color(0xFF173F34), Color(0xFF5D9C78)),
    listOf(Color(0xFF263D5A), Color(0xFF6F9C9C)),
    listOf(Color(0xFF4B344E), Color(0xFFC08B8E)),
    listOf(Color(0xFF3F4B2E), Color(0xFF99A86B)),
    listOf(Color(0xFF5A3E2D), Color(0xFFC79768)),
    listOf(Color(0xFF25414B), Color(0xFF72A9A1)),
    listOf(Color(0xFF3D3557), Color(0xFF9A8DC2)),
    listOf(Color(0xFF4B4730), Color(0xFFB7AA6F)),
)

@Composable
fun ArtworkTile(
    seed: Int,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.Album,
    description: String? = null,
    shape: Shape = RoundedCornerShape(14.dp),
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
    shape: Shape = RoundedCornerShape(14.dp),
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
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .testTag(tag),
        singleLine = true,
        shape = RoundedCornerShape(18.dp),
        placeholder = { Text(placeholder, color = MossColors.MutedDark) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = "Search",
                tint = MossColors.Muted,
            )
        },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            onSearch()
            keyboardController?.hide()
        }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = MossColors.OnSurface,
            unfocusedTextColor = MossColors.OnSurface,
            focusedContainerColor = MossColors.SurfaceRaised,
            unfocusedContainerColor = MossColors.SurfaceRaised,
            focusedBorderColor = MossColors.MintStrong,
            unfocusedBorderColor = MossColors.Outline,
            cursorColor = MossColors.Mint,
            focusedLeadingIconColor = MossColors.Mint,
            unfocusedLeadingIconColor = MossColors.Muted,
        ),
    )
}

@Composable
fun FilterChipRow(
    labels: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    tag: String? = null,
) {
    LazyRow(
        modifier = modifier.then(if (tag != null) Modifier.testTag(tag) else Modifier),
        contentPadding = PaddingValues(end = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(labels, key = { it }) { label ->
            FilterChip(
                selected = label == selected,
                onClick = { onSelect(label) },
                label = { Text(label, maxLines = 1) },
                leadingIcon = if (label == selected) {
                    { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
fun SourceChipRow(
    selected: DiscoverSource,
    onSelect: (DiscoverSource) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.testTag("discover-source-row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(end = 4.dp),
    ) {
        items(DiscoverSource.entries, key = DiscoverSource::name) { source ->
            FilterChip(
                selected = source == selected,
                onClick = { onSelect(source) },
                label = { Text(source.label, maxLines = 1) },
                leadingIcon = if (source == selected) {
                    { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else {
                    null
                },
            )
        }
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
            .clip(RoundedCornerShape(18.dp))
            .background(MossColors.Surface)
            .clickable(onClick = onPlay)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrackArtwork(
            track = track,
            seed = track.artworkSeed,
            modifier = Modifier.size(52.dp),
        )
        Spacer(Modifier.width(11.dp))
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
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = MossColors.OnBackground)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MossColors.Muted)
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
            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MossColors.Mint,
                contentColor = Color(0xFF0B2B1A),
            ),
        ) {
            Icon(Icons.Outlined.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(7.dp))
            Text(playLabel, maxLines = 1)
        }
        Button(
            onClick = onShuffle,
            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MossColors.SurfaceRaised,
                contentColor = MossColors.OnSurface,
            ),
        ) {
            Icon(Icons.Outlined.Shuffle, contentDescription = null)
            Spacer(Modifier.width(7.dp))
            Text("Shuffle", maxLines = 1)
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
            .clip(RoundedCornerShape(22.dp))
            .background(MossColors.Surface)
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
            .background(MossColors.SurfaceRaised)
            .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpen, role = Role.Button)
                    .testTag("mini-player-open")
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrackArtwork(
                    track = track,
                    seed = track.artworkSeed,
                    modifier = Modifier.size(44.dp),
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
