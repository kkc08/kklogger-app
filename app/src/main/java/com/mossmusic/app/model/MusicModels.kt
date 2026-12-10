package com.mossmusic.app.model

/**
 * UI preview models. The repository contains no existing Android client or service layer,
 * so these records intentionally stay local and are clearly presented as sample content.
 */
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: String,
    val durationSeconds: Int,
    val genre: String,
    val addedDaysAgo: Int,
    val artworkSeed: Int,
    val licenseUrl: String = "",
    val attribution: String = "",
    val sourceUrl: String = "",
    val artworkUrl: String = "",
)

data class LocalPlaylist(
    val id: String,
    val name: String,
    val description: String,
    val trackIds: List<String>,
    val artworkSeed: Int,
)

enum class MusicDestination(val label: String, val key: String) {
    Home("Home", "home"),
    Browse("Browse", "browse"),
    Playlists("Playlists", "playlists"),
    Discover("Discover", "discover"),
}

enum class BrowseFilter(val label: String) {
    Songs("Songs"),
    Albums("Albums"),
    Artists("Artists"),
    Recent("Recently added"),
    Liked("Liked"),
}

enum class DiscoverSource(val label: String, val helper: String) {
    Deezer("Deezer", "30-second previews"),
    OpenLicense("Open license", "Full tracks · attribution included"),
    YouTubeMusic("YouTube Music", "Search results open in YouTube Music or browser"),
    Kikusan("Kikusan", "Authenticated secure gateway"),
    DiscoveryMix("Discovery mix", "A fresh mix from your search"),
}

object SampleLibrary {
    val tracks = listOf(
        Track("t01", "Afterglow", "Mara Vale", "Glasshouse", "glasshouse", 218, "Indie folk", 0, 1),
        Track("t02", "Fernlight", "Mara Vale", "Glasshouse", "glasshouse", 194, "Ambient", 8, 1),
        Track("t03", "Soft Hours", "Mara Vale", "Glasshouse", "glasshouse", 242, "Indie folk", 13, 1),
        Track("t04", "Still Water", "Theo North", "Blue Hour", "blue-hour", 206, "Downtempo", 2, 2),
        Track("t05", "Between Pines", "Theo North", "Blue Hour", "blue-hour", 231, "Ambient", 17, 2),
        Track("t06", "Low Tide", "Theo North", "Blue Hour", "blue-hour", 185, "Downtempo", 21, 2),
        Track("t07", "Paper Moons", "Harlow June", "The Quiet Between", "quiet-between", 207, "Alternative", 1, 3),
        Track("t08", "Salt Air", "Harlow June", "The Quiet Between", "quiet-between", 222, "Indie folk", 11, 3),
        Track("t09", "A Little Further", "Harlow June", "The Quiet Between", "quiet-between", 251, "Acoustic", 28, 3),
        Track("t10", "Slow Motion", "River Arcade", "Sunday Static", "sunday-static", 198, "Alternative", 3, 4),
        Track("t11", "Green Lines", "River Arcade", "Sunday Static", "sunday-static", 215, "Electronic", 6, 4),
        Track("t12", "The Long Way", "River Arcade", "Sunday Static", "sunday-static", 237, "Alternative", 34, 4),
        Track("t13", "Sunroom", "Sol Garden", "Small Hours", "small-hours", 202, "Acoustic", 4, 5),
        Track("t14", "Open Window", "Sol Garden", "Small Hours", "small-hours", 226, "Indie folk", 15, 5),
        Track("t15", "Wildflower Season", "Sol Garden", "Small Hours", "small-hours", 247, "Acoustic", 41, 5),
        Track("t16", "Northbound", "Niko Rowan", "Places We Keep", "places-we-keep", 211, "Electronic", 5, 6),
        Track("t17", "City in the Rain", "Niko Rowan", "Places We Keep", "places-we-keep", 229, "Downtempo", 9, 6),
        Track("t18", "No Map Needed", "Niko Rowan", "Places We Keep", "places-we-keep", 254, "Electronic", 53, 6),
        Track("t19", "June in Reverse", "Mara Vale", "Letters to June", "letters-to-june", 203, "Indie folk", 7, 7),
        Track("t20", "Blue Bicycle", "Mara Vale", "Letters to June", "letters-to-june", 221, "Acoustic", 19, 7),
        Track("t21", "Halfway Home", "Mara Vale", "Letters to June", "letters-to-june", 239, "Alternative", 66, 7),
        Track("t22", "Cloud Atlas", "Theo North", "Soft Focus", "soft-focus", 216, "Ambient", 12, 8),
        Track("t23", "Quietly Awake", "Theo North", "Soft Focus", "soft-focus", 244, "Downtempo", 24, 8),
        Track("t24", "The Light Stays", "Theo North", "Soft Focus", "soft-focus", 260, "Ambient", 81, 8),
        Track("t25", "Small Mercies", "Harlow June", "Kindred", "kindred", 193, "Acoustic", 16, 9),
        Track("t26", "Honey Static", "Harlow June", "Kindred", "kindred", 224, "Alternative", 31, 9),
        Track("t27", "North of Here", "River Arcade", "Night Garden", "night-garden", 208, "Electronic", 22, 10),
        Track("t28", "Everything in Bloom", "Sol Garden", "Night Garden", "night-garden", 233, "Indie folk", 102, 10),
    )

    val playlists = listOf(
        LocalPlaylist(
            id = "p-evening",
            name = "Evening unwind",
            description = "A softer landing for the day",
            trackIds = listOf("t01", "t04", "t08", "t13", "t22", "t25"),
            artworkSeed = 11,
        ),
        LocalPlaylist(
            id = "p-focus",
            name = "Quiet focus",
            description = "Room to think, room to breathe",
            trackIds = listOf("t02", "t05", "t11", "t16", "t22", "t23", "t27"),
            artworkSeed = 12,
        ),
        LocalPlaylist(
            id = "p-road",
            name = "Long way home",
            description = "The scenic route, always",
            trackIds = listOf("t03", "t06", "t09", "t12", "t18", "t24", "t28"),
            artworkSeed = 13,
        ),
        LocalPlaylist(
            id = "p-all-day",
            name = "All day rotation",
            description = "A long, easy-running preview queue",
            trackIds = tracks.map(Track::id),
            artworkSeed = 14,
        ),
    )
}

data class AlbumSummary(
    val id: String,
    val title: String,
    val artist: String,
    val trackCount: Int,
    val artworkSeed: Int,
)

data class ArtistSummary(
    val name: String,
    val trackCount: Int,
    val artworkSeed: Int,
)

fun List<Track>.toAlbums(): List<AlbumSummary> =
    groupBy(Track::albumId)
        .map { (id, albumTracks) ->
            val first = albumTracks.first()
            AlbumSummary(
                id = id,
                title = first.album,
                artist = first.artist,
                trackCount = albumTracks.size,
                artworkSeed = first.artworkSeed,
            )
        }
        .sortedBy(AlbumSummary::title)

fun List<Track>.toArtists(): List<ArtistSummary> =
    groupBy(Track::artist)
        .map { (name, artistTracks) ->
            ArtistSummary(
                name = name,
                trackCount = artistTracks.size,
                artworkSeed = artistTracks.first().artworkSeed + 20,
            )
        }
        .sortedBy(ArtistSummary::name)

fun Track.durationLabel(): String {
    val minutes = durationSeconds / 60
    val seconds = durationSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
