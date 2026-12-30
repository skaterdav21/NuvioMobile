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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.external.ExternalAppCommands
import com.nuvio.app.core.i18n.localizedMediaTypeLabel
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.collection.Collection
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.HomeRepository
import com.nuvio.app.features.home.PosterShape
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.toMetaPreview
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.isCloudLibraryContinueWatchingItem
import kotlinx.coroutines.delay

/** Nuvio's home screen in small: Continue Watching, then your catalog rows and collections, in your order. */
@Composable
internal fun HomeTab(nav: RemoteNav, actions: NuvioRemoteActions, connected: Boolean) {
    val continueWatching by ExternalAppCommands.continueWatching.collectAsState()
    val home by HomeRepository.uiState.collectAsState()
    val settings by remember {
        HomeCatalogSettingsRepository.snapshot()
        HomeCatalogSettingsRepository.uiState
    }.collectAsState()
    val collections by CollectionRepository.collections.collectAsState()

    val sections = remember(home.sections) { home.sections.associateBy { it.key } }
    val collectionsByKey = remember(collections) {
        collections.filter { it.folders.isNotEmpty() }.associateBy { "collection_${it.id}" }
    }
    val rows = remember(settings.items, sections, collectionsByKey) {
        settings.items
            .filter { it.enabled && (if (it.isCollection) it.key in collectionsByKey else it.key in sections) }
            .distinctBy { it.key }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Header(connected) }
        if (!connected) {
            item {
                Text(
                    "Not on the car screen right now. Open Nuvio in Android Auto to play what you pick.",
                    fontSize = 14.sp,
                    color = Muted,
                    modifier = Modifier
                        .padding(horizontal = PagePadding, vertical = 8.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Card)
                        .padding(14.dp),
                )
            }
        }
        if (continueWatching.isNotEmpty()) {
            item(key = "continue_watching") { ContinueWatchingRow(continueWatching, nav, actions) }
        }
        items(rows, key = { it.key }) { row ->
            if (row.isCollection) {
                collectionsByKey[row.key]?.let { CollectionRow(it, nav) }
            } else {
                sections[row.key]?.takeIf { it.items.isNotEmpty() }?.let { section ->
                    PosterRow(
                        title = section.title,
                        items = section.items.take(ROW_LIMIT),
                        onOpen = nav::open,
                        onSeeAll = if (section.hasMore || section.availableItemCount > ROW_LIMIT) {
                            { nav.open(RemotePage.Catalog(section.title, section.target)) }
                        } else {
                            null
                        },
                    )
                }
            }
        }
        when {
            home.isLoading -> item { Loading() }
            rows.isEmpty() && continueWatching.isEmpty() -> item {
                Note(
                    home.errorMessage
                        ?: if (connected) "Nuvio is still loading on the car screen" else "Your rows show up here once Nuvio is open.",
                )
            }
        }
    }
}

@Composable
private fun ContinueWatchingRow(items: List<ContinueWatchingItem>, nav: RemoteNav, actions: NuvioRemoteActions) {
    Column(Modifier.padding(bottom = 10.dp)) {
        RowTitle("Continue Watching")
        LazyRow(
            contentPadding = PaddingValues(horizontal = PagePadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items) { item -> ContinueWatchingCard(item, nav, actions) }
        }
    }
}

@Composable
private fun ContinueWatchingCard(item: ContinueWatchingItem, nav: RemoteNav, actions: NuvioRemoteActions) {
    var menu by remember { mutableStateOf(false) }
    val cloud = item.isCloudLibraryContinueWatchingItem()
    fun resume(manual: Boolean = false, fromStart: Boolean = false) {
        actions.send(ExternalAppCommands.Command.Resume(item.withLatestPosition(), manual, fromStart), item.title)
    }
    Column(
        Modifier.width(232.dp).clip(RoundedCornerShape(12.dp)).tapOrHold(onTap = { resume() }, onHold = { menu = true }),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))) {
            Artwork(item.imageUrl ?: item.background ?: item.poster, item.title, Modifier.fillMaxSize())
            Box(
                Modifier.align(Alignment.Center).size(44.dp).clip(CircleShape).background(Color(0x99000000)),
                Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(28.dp))
            }
            if (item.progressFraction > 0f) ProgressLine(item.progressFraction, Modifier.align(Alignment.BottomCenter))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(
                    item.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.subtitle.isNotBlank()) {
                    Text(item.subtitle, fontSize = 13.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box {
                Box(Modifier.size(44.dp).clip(CircleShape).clickable { menu = true }, Alignment.Center) {
                    Icon(Icons.Rounded.MoreVert, "More for ${item.title}", tint = Muted)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = CardHigh) {
                    if (!cloud) {
                        MenuItem("Episodes and details") {
                            menu = false
                            nav.open(
                                RemotePage.Title(
                                    item.parentMetaType, item.parentMetaId, item.title, item.background ?: item.imageUrl,
                                ),
                            )
                        }
                        MenuItem("Choose a source") {
                            menu = false
                            resume(manual = true)
                        }
                    }
                    MenuItem("Start from the beginning") {
                        menu = false
                        resume(fromStart = true)
                    }
                }
            }
        }
    }
}

@Composable
internal fun MenuItem(label: String, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(label, color = Color.White, fontSize = 15.sp) }, onClick = onClick)
}

/** The row is from when the car's home screen was last showing; the position may have moved since. */
private fun ContinueWatchingItem.withLatestPosition(): ContinueWatchingItem {
    val latest = WatchProgressRepository.progressForVideo(videoId, parentMetaId, seasonNumber, episodeNumber)
        ?.takeIf { it.isResumable && it.lastPositionMs > 0L }
        ?: return this
    return copy(resumePositionMs = latest.lastPositionMs, resumeProgressFraction = null)
}

@Composable
private fun CollectionRow(collection: Collection, nav: RemoteNav) {
    Column(Modifier.padding(bottom = 10.dp)) {
        RowTitle(collection.title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = PagePadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(collection.folders) { folder ->
                val shape = when (folder.posterShape) {
                    PosterShape.Poster -> Modifier.width(112.dp).aspectRatio(2f / 3f)
                    PosterShape.Square -> Modifier.width(112.dp).aspectRatio(1f)
                    PosterShape.Landscape -> Modifier.width(176.dp).aspectRatio(16f / 9f)
                }
                Column(
                    Modifier.clip(RoundedCornerShape(12.dp)).clickable {
                        nav.open(RemotePage.Folder(folder.title, collection.id, folder.id))
                    },
                ) {
                    Artwork(
                        folder.coverImageUrl,
                        listOfNotNull(folder.coverEmoji?.takeIf { it.isNotBlank() }, folder.title).joinToString("\n"),
                        shape,
                    )
                }
            }
        }
    }
}

/** Search as you type; with nothing typed, Discover. */
@Composable
internal fun SearchTab(nav: RemoteNav, actions: NuvioRemoteActions) {
    val addons by AddonRepository.uiState.collectAsState()
    val query = nav.query.trim()
    LaunchedEffect(query, addons.addons) {
        if (query.length < 2) {
            RemoteSearch.clear()
        } else {
            delay(400)
            RemoteSearch.search(query, addons.addons)
        }
    }
    Column(Modifier.fillMaxSize()) {
        SearchBar(nav, actions)
        if (query.length < 2) Discover(nav) else SearchResults(query, nav, actions)
    }
}

@Composable
private fun SearchBar(nav: RemoteNav, actions: NuvioRemoteActions) {
    val focus = LocalFocusManager.current
    Row(
        Modifier
            .padding(horizontal = PagePadding, vertical = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Card)
            .padding(start = 4.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextField(
            value = nav.query,
            onValueChange = { nav.query = it },
            placeholder = { Text("Search movies and shows", color = Muted) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Muted) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                cursorColor = Accent,
            ),
            modifier = Modifier.weight(1f),
        )
        if (nav.query.isNotEmpty()) {
            Box(Modifier.size(46.dp).clip(CircleShape).clickable { nav.query = "" }, Alignment.Center) {
                Icon(Icons.Rounded.Close, "Clear", tint = Muted)
            }
        }
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(AccentBrush).clickable { actions.voiceSearch() },
            Alignment.Center,
        ) {
            Icon(Icons.Rounded.Mic, "Voice search", tint = Color.White)
        }
    }
}

@Composable
private fun SearchResults(query: String, nav: RemoteNav, actions: NuvioRemoteActions) {
    val state by RemoteSearch.uiState.collectAsState()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        items(state.sections) { section ->
            PosterRow(title = section.title, items = section.items, onOpen = nav::open)
        }
        when {
            state.isLoading -> item { Loading() }
            state.sections.isEmpty() && state.emptyStateReason != null ->
                item { Note(state.errorMessage ?: "Nothing found for \"$query\"") }
        }
        if (state.sections.isNotEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().padding(top = 8.dp), Alignment.Center) {
                    Pill("Show this search on the car screen", selected = false) { actions.search(query) }
                }
            }
        }
    }
}

@Composable
private fun Discover(nav: RemoteNav) {
    val addons by AddonRepository.uiState.collectAsState()
    val state by RemoteSearch.discoverUiState.collectAsState()
    LaunchedEffect(addons.addons) { RemoteSearch.refreshDiscover(addons.addons) }
    Column(Modifier.fillMaxSize()) {
        if (state.typeOptions.size > 1) {
            PillRow(state.typeOptions, state.selectedType, ::localizedMediaTypeLabel, RemoteSearch::selectDiscoverType)
        }
        if (state.catalogOptions.size > 1) {
            PillRow(state.catalogOptions, state.selectedCatalog, { it.catalogName }) { RemoteSearch.selectDiscoverCatalog(it.key) }
        }
        val genres = state.genreOptions
        if (genres.isNotEmpty()) {
            val options: List<String?> = if (state.selectedCatalog?.genreRequired == true) genres else listOf<String?>(null) + genres
            PillRow(options, state.selectedGenre, { it ?: "All genres" }, RemoteSearch::selectDiscoverGenre)
        }
        PosterGrid(
            items = state.items,
            loading = state.isLoading,
            message = state.errorMessage ?: "Type a movie or show to search",
            failed = state.errorMessage != null,
            pageKey = state.nextSkip,
            onLoadMore = RemoteSearch::loadMoreDiscover,
            onOpen = nav::open,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
internal fun LibraryTab(nav: RemoteNav) {
    val library by remember {
        LibraryRepository.ensureLoaded()
        LibraryRepository.uiState
    }.collectAsState()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Text(
                "Library",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = PagePadding, vertical = 16.dp),
            )
        }
        items(library.sections.filter { it.items.isNotEmpty() }) { section ->
            val previews = remember(section) { section.items.take(ROW_LIMIT).map { it.toMetaPreview() } }
            PosterRow(
                title = section.displayTitle,
                items = previews,
                onOpen = nav::open,
                onSeeAll = if (section.items.size > ROW_LIMIT) {
                    {
                        nav.open(
                            RemotePage.Catalog(
                                section.displayTitle,
                                CatalogTarget.Library(section.items.first().type, section.type),
                            ),
                        )
                    }
                } else {
                    null
                },
            )
        }
        when {
            library.isLoading -> item { Loading() }
            library.sections.all { it.items.isEmpty() } ->
                item { Note(library.errorMessage ?: "Titles you save show up here") }
        }
    }
}

@Composable
internal fun CatalogPage(page: RemotePage.Catalog, nav: RemoteNav) {
    val state by RemoteCatalog.uiState.collectAsState()
    LaunchedEffect(page) { RemoteCatalog.load(page.target) }
    Column(Modifier.fillMaxSize()) {
        PageHeader(page.title, nav::back)
        PosterGrid(
            items = state.items,
            loading = state.isLoading,
            message = state.errorMessage,
            failed = state.errorMessage != null,
            pageKey = state.nextSkip,
            onLoadMore = RemoteCatalog::loadMore,
            onOpen = nav::open,
        )
    }
}

@Composable
internal fun FolderPage(page: RemotePage.Folder, nav: RemoteNav) {
    val state by RemoteFolder.uiState.collectAsState()
    LaunchedEffect(page) { RemoteFolder.initialize(page.collectionId, page.folderId) }
    val tab = state.selectedTab
    Column(Modifier.fillMaxSize()) {
        PageHeader(page.title, nav::back)
        if (state.tabs.size > 1) {
            PillRow(state.tabs.indices.toList(), state.selectedTabIndex, { state.tabs[it].label }, RemoteFolder::selectTab)
            Spacer(Modifier.height(8.dp))
        }
        PosterGrid(
            items = tab?.items.orEmpty(),
            loading = (tab?.isLoading ?: state.isLoading) || state.selectedTabIsLoadingMore,
            message = tab?.error,
            failed = state.tabs.any { it.error != null },
            pageKey = state.selectedTabIndex to tab?.nextSkip,
            onLoadMore = RemoteFolder::loadMoreSelectedTab,
            onOpen = nav::open,
        )
    }
}

private const val ROW_LIMIT = 20
