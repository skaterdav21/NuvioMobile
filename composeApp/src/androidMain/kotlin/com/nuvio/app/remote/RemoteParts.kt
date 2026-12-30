package com.nuvio.app.remote

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.home.MetaPreview

internal val Accent = Color(0xFF8B5CF6)
internal val AccentBlue = Color(0xFF3B82F6)
internal val AccentBrush = Brush.linearGradient(listOf(Accent, AccentBlue))
internal val Bg = Color(0xFF09090F)
internal val Card = Color(0xFF16161F)
internal val CardHigh = Color(0xFF20202B)
internal val Muted = Color(0xB3FFFFFF)
internal val PagePadding = 18.dp

internal enum class RemoteTab { HOME, SEARCH, LIBRARY, REMOTE }

/** A page opened on top of a tab. */
internal sealed interface RemotePage {
    data class Title(val type: String, val id: String, val name: String, val artwork: String?) : RemotePage
    data class Catalog(val title: String, val target: CatalogTarget) : RemotePage
    data class Folder(val title: String, val collectionId: String, val folderId: String) : RemotePage
}

/** Where the remote is. Kept outside the activity, so rotating or reopening it comes back to the same place. */
internal class RemoteNav {
    var tab by mutableStateOf(RemoteTab.HOME)
        private set
    var query by mutableStateOf("")
    val pages = mutableStateListOf<RemotePage>()

    val canGoBack: Boolean get() = pages.isNotEmpty() || tab != RemoteTab.HOME

    fun select(newTab: RemoteTab) {
        pages.clear()
        tab = newTab
    }

    fun open(page: RemotePage) {
        if (pages.lastOrNull() != page) pages.add(page)
    }

    fun open(item: MetaPreview) = open(
        RemotePage.Title(item.type, item.id, item.name, item.banner ?: item.landscapePoster ?: item.poster),
    )

    fun back() {
        if (pages.isNotEmpty()) pages.removeAt(pages.lastIndex) else tab = RemoteTab.HOME
    }
}

@Composable
internal fun PageHeader(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onBack), Alignment.Center) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
        }
        Spacer(Modifier.width(4.dp))
        Text(
            title,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun RowTitle(title: String, onSeeAll: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = PagePadding, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(vertical = 12.dp),
        )
        if (onSeeAll != null) {
            Text(
                "See all",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFB79CFF),
                modifier = Modifier.clip(CircleShape).clickable(onClick = onSeeAll).padding(horizontal = 12.dp, vertical = 12.dp),
            )
        }
    }
}

/** A row of posters, as on Nuvio's home screen. */
@Composable
internal fun PosterRow(
    title: String,
    items: List<MetaPreview>,
    onOpen: (MetaPreview) -> Unit,
    onSeeAll: (() -> Unit)? = null,
) {
    Column(Modifier.padding(bottom = 10.dp)) {
        RowTitle(title, onSeeAll)
        LazyRow(
            contentPadding = PaddingValues(horizontal = PagePadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items) { item -> Poster(item, Modifier.width(112.dp)) { onOpen(item) } }
        }
    }
}

@Composable
internal fun Poster(item: MetaPreview, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)) {
        Artwork(item.poster ?: item.landscapePoster ?: item.banner, item.name, Modifier.fillMaxWidth().aspectRatio(2f / 3f))
        Text(
            item.name,
            fontSize = 13.sp,
            color = Muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
        )
    }
}

/** A picture with the name underneath it, for when there's no picture or it doesn't load. */
@Composable
internal fun Artwork(url: String?, name: String, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(CardHigh), Alignment.Center) {
        Text(
            name,
            fontSize = 12.sp,
            color = Muted,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(8.dp),
        )
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

@Composable
internal fun PosterGrid(
    items: List<MetaPreview>,
    loading: Boolean,
    message: String?,
    failed: Boolean,
    pageKey: Any?,
    onLoadMore: () -> Unit,
    onOpen: (MetaPreview) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(104.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = PagePadding, end = PagePadding, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(items) { item -> Poster(item) { onOpen(item) } }
        item(span = { GridItemSpan(maxLineSpan) }) {
            // Composed only when the end of the grid is near the screen.
            LaunchedEffect(items.size, pageKey, loading) {
                // After a failed page, wait for a fresh visit instead of asking over and over.
                if (!loading && !failed && items.isNotEmpty()) onLoadMore()
            }
            when {
                loading -> Loading()
                items.isEmpty() -> Note(message ?: "Nothing here")
                else -> Spacer(Modifier.height(1.dp))
            }
        }
    }
}

@Composable
internal fun Loading() {
    Box(Modifier.fillMaxWidth().padding(28.dp), Alignment.Center) {
        CircularProgressIndicator(color = Accent, modifier = Modifier.size(32.dp))
    }
}

@Composable
internal fun Note(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        fontSize = 15.sp,
        color = Muted,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
    )
}

@Composable
internal fun Pill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(if (selected) Accent else CardHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        Alignment.Center,
    ) {
        Text(label, fontSize = 14.sp, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
internal fun <T> PillRow(options: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = PagePadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(vertical = 5.dp),
    ) {
        items(options) { option -> Pill(label(option), option == selected) { onSelect(option) } }
    }
}

@Composable
internal fun ProgressLine(fraction: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(4.dp).background(Color(0x66FFFFFF))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(Accent))
    }
}

@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.tapOrHold(onTap: () -> Unit, onHold: () -> Unit): Modifier =
    combinedClickable(onClick = onTap, onLongClick = onHold)
