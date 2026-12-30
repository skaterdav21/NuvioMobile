package com.nuvio.app.remote

import com.nuvio.app.features.catalog.CatalogLoader
import com.nuvio.app.features.collection.FolderDetailLoader
import com.nuvio.app.features.search.SearchEngine

/*
 * The phone remote's own search, catalog and folder, so browsing on the phone never changes what's on the car
 * screen. Home rows, Continue Watching, the library and progress are the app's, shared by both.
 */

internal object RemoteSearch : SearchEngine()

internal object RemoteCatalog : CatalogLoader()

internal object RemoteFolder : FolderDetailLoader()

/** Forgets what the remote loaded, when the profile or account changes. */
internal fun resetRemoteBrowsing() {
    RemoteSearch.reset()
    RemoteCatalog.clear()
    RemoteFolder.clear()
}
