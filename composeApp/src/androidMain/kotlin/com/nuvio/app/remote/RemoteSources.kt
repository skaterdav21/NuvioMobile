package com.nuvio.app.remote

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.external.ExternalAppCommands
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamQualityCap
import com.nuvio.app.features.streams.StreamsRepository
import com.nuvio.app.features.streams.isSelectableForPlayback
import com.nuvio.app.features.streams.preferringMaxHeight

/** The source list the car screen is showing, to pick from on the phone. */
@Composable
internal fun SourcesPage(
    picker: ExternalAppCommands.SourcePicker,
    actions: NuvioRemoteActions,
    onHide: () -> Unit,
) {
    val raw by StreamsRepository.uiState.collectAsState()
    val cap by StreamQualityCap.maxHeight.collectAsState()
    val debrid by remember {
        DebridSettingsRepository.ensureLoaded()
        DebridSettingsRepository.uiState
    }.collectAsState()
    val groups = remember(raw, cap, debrid) {
        raw.preferringMaxHeight(cap).groups
            .map { group -> group.copy(streams = group.streams.filter { it.isSelectableForPlayback(debrid.canResolvePlayableLinks) }) }
            .filter { it.streams.isNotEmpty() }
    }
    var addon by remember(picker) { mutableStateOf<String?>(null) }
    val shown = groups.filter { addon == null || it.addonId == addon }.ifEmpty { groups }

    Column(Modifier.fillMaxSize().background(Bg)) {
        Row(
            Modifier.fillMaxWidth().padding(start = PagePadding, end = 8.dp, top = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Pick a source", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(
                    listOfNotNull(picker.title, picker.detail).joinToString(" · "),
                    fontSize = 14.sp,
                    color = Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Pill("Hide", selected = false, onClick = onHide)
        }
        if (groups.size > 1) {
            val options: List<String?> = listOf<String?>(null) + groups.map { it.addonId }.distinct()
            PillRow(
                options,
                addon,
                { id -> if (id == null) "All" else groups.first { it.addonId == id }.addonName },
            ) { addon = it }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = PagePadding, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(shown.flatMap { it.streams }) { stream ->
                SourceRow(stream) { actions.send(ExternalAppCommands.Command.PickStream(stream), picker.title) }
            }
            when {
                raw.isAnyLoading -> item { Loading() }
                groups.isEmpty() -> item { Note("No sources found") }
            }
        }
    }
}

@Composable
private fun SourceRow(stream: StreamItem, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Card)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(stream.streamLabel, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
        (stream.streamSubtitle ?: stream.title)?.takeIf { it.isNotBlank() }?.let {
            Text(it, fontSize = 13.sp, lineHeight = 18.sp, color = Muted, maxLines = 5, overflow = TextOverflow.Ellipsis)
        }
        val size = stream.behaviorHints.videoSize?.takeIf { it > 0L }?.let { "%.1f GB".format(it / 1_000_000_000.0) }
        Text(listOfNotNull(stream.addonName, size).joinToString("  ·  "), fontSize = 12.sp, color = Color(0xFFB79CFF))
    }
}

/** Reminder that the car is waiting for a source, after its list was hidden. */
@Composable
internal fun SourcesBanner(picker: ExternalAppCommands.SourcePicker, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(CardHigh).clickable(onClick = onOpen).padding(horizontal = PagePadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Waiting for a source: ${picker.title}",
            fontSize = 14.sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(Modifier.clip(CircleShape).background(Accent).padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text("Pick", fontSize = 14.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
        }
    }
}
