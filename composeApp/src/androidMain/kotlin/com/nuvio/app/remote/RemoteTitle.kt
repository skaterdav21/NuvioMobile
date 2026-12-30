package com.nuvio.app.remote

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.external.ExternalAppCommands
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.details.isReleasedBy
import com.nuvio.app.features.details.seriesPrimaryAction
import com.nuvio.app.features.details.sortedPlayableEpisodes
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.toLibraryItem
import com.nuvio.app.features.tracking.TrackingProviderId
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watching.application.WatchingState
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesRepository
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** A title: play or resume it on the car screen, pick an episode or a source, or save it. */
@Composable
internal fun TitlePage(page: RemotePage.Title, nav: RemoteNav, actions: NuvioRemoteActions) {
    var meta by remember(page) { mutableStateOf(MetaDetailsRepository.peek(page.type, page.id)) }
    var failed by remember(page) { mutableStateOf(false) }
    var attempt by remember(page) { mutableIntStateOf(0) }
    LaunchedEffect(page, attempt) {
        if (meta != null) return@LaunchedEffect
        failed = false
        val loaded = try {
            MetaDetailsRepository.fetch(page.type, page.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        meta = loaded
        failed = loaded == null
    }

    val details = meta
    if (details != null) {
        TitleContent(details, page, nav, actions)
        return
    }
    Column(Modifier.fillMaxSize()) {
        TitleArtwork(page.artwork, page.name, nav)
        if (failed) {
            Note("Couldn't load this title's details")
            Box(Modifier.fillMaxWidth(), Alignment.Center) { Pill("Try again", selected = false) { attempt++ } }
        } else {
            Loading()
        }
    }
}

@Composable
private fun TitleContent(meta: MetaDetails, page: RemotePage.Title, nav: RemoteNav, actions: NuvioRemoteActions) {
    val progress by remember {
        WatchProgressRepository.ensureLoaded()
        WatchProgressRepository.uiState
    }.collectAsState()
    val watched by remember {
        WatchedRepository.ensureLoaded()
        WatchedRepository.uiState
    }.collectAsState()
    val preferences by remember {
        ContinueWatchingPreferencesRepository.ensureLoaded()
        ContinueWatchingPreferencesRepository.uiState
    }.collectAsState()
    val today = remember { CurrentDateProvider.todayIsoDate() }

    val episodes = remember(meta) { meta.sortedPlayableEpisodes() }
    val next = remember(meta, progress.entries, watched, preferences.upNextFromFurthestEpisode) {
        if (episodes.isEmpty()) {
            null
        } else {
            meta.seriesPrimaryAction(
                entries = progress.entries,
                watchedItems = watched.items,
                todayIsoDate = today,
                preferFurthestEpisode = preferences.upNextFromFurthestEpisode,
                watchedKeys = watched.watchedKeys,
                allowRewatch = true,
            )
        }
    }
    val seasons = remember(episodes) {
        episodes.map { it.season ?: 1 }.distinct().sortedBy { if (it <= 0) Int.MAX_VALUE else it }
    }
    var pickedSeason by remember(meta.id) { mutableStateOf<Int?>(null) }
    val season = pickedSeason ?: next?.seasonNumber?.takeIf { it in seasons } ?: seasons.firstOrNull()

    fun progressOf(video: MetaVideo): WatchProgressEntry? =
        progress.progressForVideo(meta.episodeVideoId(video), meta.id, video.season, video.episode)
            ?.takeIf { it.isResumable }

    fun playEpisode(video: MetaVideo, manual: Boolean = false, fromStart: Boolean = false) {
        val request = meta.request(video, progressOf(video)?.lastPositionMs, manual, fromStart)
        actions.send(ExternalAppCommands.Command.Play(request), "${meta.name} S${video.season ?: 1} E${video.episode ?: 0}")
    }

    fun playTitle(manual: Boolean = false) {
        val video = next?.let { action ->
            episodes.firstOrNull { it.season == action.seasonNumber && it.episode == action.episodeNumber }
        }
        when {
            video != null -> {
                val request = meta.request(video, next?.resumePositionMs, manual, false)
                actions.send(ExternalAppCommands.Command.Play(request), meta.name)
            }
            episodes.isEmpty() -> {
                val resume = progress.progressForVideo(meta.id, meta.id)?.takeIf { it.isResumable }?.lastPositionMs
                actions.send(ExternalAppCommands.Command.Play(meta.request(null, resume, manual, false)), meta.name)
            }
        }
    }

    val movieProgress = if (episodes.isEmpty()) {
        progress.progressForVideo(meta.id, meta.id)?.takeIf { it.isResumable && it.lastPositionMs > 0L }
    } else {
        null
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { TitleArtwork(meta.background ?: page.artwork ?: meta.poster, meta.name, nav) }
        item {
            Column(Modifier.padding(horizontal = PagePadding)) {
                val facts = listOfNotNull(
                    meta.releaseInfo,
                    meta.runtime,
                    meta.ageRating,
                    meta.imdbRating?.takeIf { it.isNotBlank() }?.let { "IMDb $it" },
                ).filter { it.isNotBlank() }
                if (facts.isNotEmpty()) Text(facts.joinToString("  ·  "), fontSize = 14.sp, color = Muted)
                Spacer(Modifier.height(14.dp))
                if (episodes.isEmpty() || next != null) {
                    val label = when {
                        next != null -> next.label
                        movieProgress != null -> "Resume"
                        else -> "Play"
                    }
                    PlayButton(label) { playTitle() }
                    Spacer(Modifier.height(10.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (episodes.isEmpty() || next != null) {
                        SmallAction(Icons.Rounded.Tune, "Sources", Modifier.weight(1f)) { playTitle(manual = true) }
                    }
                    SaveAction(meta, Modifier.weight(1f))
                    SmallAction(Icons.Rounded.DirectionsCar, "Show on car", Modifier.weight(1f)) {
                        actions.send(ExternalAppCommands.Command.OpenDetails(page.type, page.id, meta.name), null)
                    }
                }
                meta.description?.takeIf { it.isNotBlank() }?.let { Description(it) }
            }
        }
        if (seasons.size > 1) {
            item {
                Spacer(Modifier.height(12.dp))
                PillRow(seasons, season, { if (it <= 0) "Specials" else "Season $it" }) { pickedSeason = it }
            }
        }
        items(episodes.filter { (it.season ?: 1) == season }) { video ->
            EpisodeRow(
                video = video,
                released = video.isReleasedBy(today),
                watched = WatchingState.isEpisodeWatched(watched.watchedKeys, meta.type, meta.id, video),
                fraction = progressOf(video)?.progressFraction ?: 0f,
                fallbackArtwork = meta.background ?: meta.poster,
                onPlay = { manual, fromStart -> playEpisode(video, manual, fromStart) },
            )
        }
    }
}

@Composable
private fun TitleArtwork(url: String?, name: String, nav: RemoteNav) {
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f)) {
        Artwork(url, "", Modifier.fillMaxSize())
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Bg.copy(alpha = 0.35f), 0.4f to Color.Transparent, 1f to Bg),
            ),
        )
        Box(
            Modifier.padding(12.dp).size(48.dp).clip(CircleShape).background(Color(0x99000000)).clickable { nav.back() },
            Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
        }
        Text(
            name,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = PagePadding, vertical = 8.dp),
        )
    }
}

@Composable
private fun PlayButton(label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(16.dp)).background(AccentBrush).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun SmallAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(Card).clickable(onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = Color.White)
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 12.sp, color = Muted, maxLines = 1)
    }
}

/** Saves to whichever library Nuvio uses: its own, Trakt, Simkl or MDBList. */
@Composable
private fun SaveAction(meta: MetaDetails, modifier: Modifier) {
    val library by LibraryRepository.uiState.collectAsState()
    val saved = remember(library, meta.id) { LibraryRepository.isSaved(meta.id, meta.type) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Set<TrackingProviderId>>(emptySet()) }

    fun toggle(confirmed: Set<TrackingProviderId>) {
        if (busy) return
        busy = true
        error = false
        scope.launch {
            try {
                val result = LibraryRepository.toggleSaved(meta.toLibraryItem(savedAtEpochMs = 0L), confirmed)
                confirm = result.requiredRemovalConfirmations.mapTo(mutableSetOf()) { it.providerId }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = true
            } finally {
                busy = false
            }
        }
    }

    SmallAction(
        if (saved) Icons.Rounded.Check else Icons.Rounded.Add,
        when {
            error -> "Try again"
            saved -> "Saved"
            else -> "Save"
        },
        modifier.alpha(if (busy) 0.5f else 1f),
    ) { toggle(emptySet()) }

    if (confirm.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { confirm = emptySet() },
            containerColor = CardHigh,
            title = { Text("Remove ${meta.name}?", color = Color.White) },
            text = {
                Text(
                    "This can also remove its watch history or rating on ${confirm.joinToString { it.displayName }}.",
                    color = Muted,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val providers = confirm
                    confirm = emptySet()
                    toggle(providers)
                }) { Text("Remove", color = Color.White) }
            },
            dismissButton = { TextButton(onClick = { confirm = emptySet() }) { Text("Keep", color = Color.White) } },
        )
    }
}

@Composable
private fun Description(text: String) {
    var open by remember(text) { mutableStateOf(false) }
    Text(
        text,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        color = Muted,
        maxLines = if (open) Int.MAX_VALUE else 3,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clickable { open = !open }.padding(vertical = 14.dp),
    )
}

@Composable
private fun EpisodeRow(
    video: MetaVideo,
    released: Boolean,
    watched: Boolean,
    fraction: Float,
    fallbackArtwork: String?,
    onPlay: (manual: Boolean, fromStart: Boolean) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .tapOrHold(onTap = { onPlay(false, false) }, onHold = { menu = true })
            .alpha(if (released) 1f else 0.5f)
            .heightIn(min = 88.dp)
            .padding(start = PagePadding, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(124.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp))) {
            Artwork(video.thumbnail ?: fallbackArtwork, "", Modifier.fillMaxSize())
            if (fraction > 0f) ProgressLine(fraction, Modifier.align(Alignment.BottomCenter))
            if (watched) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    "Watched",
                    tint = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                listOfNotNull(video.episode?.let { "$it." }, video.title.takeIf { it.isNotBlank() } ?: "Episode").joinToString(" "),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val detail = if (released) video.overview else video.released?.take(10)?.let { "Airs $it" } ?: "Not out yet"
            if (!detail.isNullOrBlank()) {
                Text(detail, fontSize = 13.sp, color = Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Box {
            Box(Modifier.size(44.dp).clip(CircleShape).clickable { menu = true }, Alignment.Center) {
                Icon(Icons.Rounded.MoreVert, "More for episode ${video.episode ?: ""}", tint = Muted)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = CardHigh) {
                MenuItem("Choose a source") {
                    menu = false
                    onPlay(true, false)
                }
                MenuItem("Start from the beginning") {
                    menu = false
                    onPlay(false, true)
                }
            }
        }
    }
}

private fun MetaDetails.episodeVideoId(video: MetaVideo): String =
    video.id.takeIf { it.isNotBlank() } ?: "$id:${video.season ?: 1}:${video.episode ?: 1}"

/** What Nuvio's own details page passes along when Play is pressed there. */
private fun MetaDetails.request(
    video: MetaVideo?,
    resumePositionMs: Long?,
    manual: Boolean,
    fromStart: Boolean,
) = ExternalAppCommands.PlayRequest(
    type = type,
    videoId = video?.let { episodeVideoId(it) } ?: id,
    parentMetaId = id,
    title = name,
    logo = logo,
    poster = poster,
    background = background,
    seasonNumber = video?.season,
    episodeNumber = video?.episode,
    episodeTitle = video?.title,
    episodeThumbnail = video?.thumbnail,
    description = if (video != null) video.overview else description,
    resumePositionMs = if (fromStart) 0L else resumePositionMs,
    manualSelection = manual,
    startFromBeginning = fromStart,
)
