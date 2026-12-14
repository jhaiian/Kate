package com.jhaiian.kate.data

import android.content.Context
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private class AppliedTrack(val track: Track, val coverMissed: Boolean)

object AutoTagEngine {
    private const val SEARCH_INTERVAL_MS = 1_200L
    private const val PUBLISH_BATCH = 20
    private val Fields = listOf(
        TagField.TITLE,
        TagField.ARTIST,
        TagField.ALBUM,
        TagField.ALBUM_ARTIST,
        TagField.GENRE,
        TagField.YEAR,
        TagField.TRACK,
        TagField.DISC
    )

    suspend fun match(context: Context, onProgress: suspend () -> Unit): Boolean {
        var lastSearch = 0L
        for (index in AutoTagStore.items.indices) {
            val item = AutoTagStore.items[index]
            if (item.status != AutoTagStatus.PENDING) continue
            currentCoroutineContext().ensureActive()
            val wait = SEARCH_INTERVAL_MS - (System.currentTimeMillis() - lastSearch)
            if (wait > 0) delay(wait)
            lastSearch = System.currentTimeMillis()
            val updated = when (val result = TagLookup.search(context, item.title, item.artist, item.album, item.durationMs)) {
                is TagLookupResult.Found -> {
                    val candidates = result.matches.zip(result.scores)
                        .take(AutoTagStore.MAX_CANDIDATES)
                        .map { (match, score) -> AutoTagCandidate(match, score) }
                    item.copy(
                        candidates = candidates,
                        chosen = 0,
                        checked = (candidates.firstOrNull()?.score ?: 0) >= AutoTagStore.AUTO_CHECK_SCORE,
                        status = AutoTagStatus.MATCHED
                    )
                }
                TagLookupResult.NotFound -> item.copy(status = AutoTagStatus.NO_MATCH)
                TagLookupResult.Offline -> return false
            }
            AutoTagStore.setItem(index, updated)
            AutoTagStore.advance()
            AutoTagStore.persist(context)
            onProgress()
        }
        return true
    }

    suspend fun apply(context: Context, onProgress: suspend () -> Unit): AutoTagResult {
        val appContext = context.applicationContext
        val overwrite = AutoTagStore.overwrite
        val library = LibraryStore.tracks.associateBy { it.id }
        val pending = ArrayList<Track>()
        var applied = 0
        var failed = 0
        var coversMissed = 0
        try {
            for (index in AutoTagStore.items.indices) {
                val item = AutoTagStore.items[index]
                if (!item.actionable) continue
                currentCoroutineContext().ensureActive()
                val match = item.candidate?.match
                val track = library[item.trackId]
                val outcome = if (match == null || track == null) null else applyOne(appContext, track, match, overwrite)
                if (outcome == null) {
                    failed++
                    AutoTagStore.setItem(index, item.copy(status = AutoTagStatus.FAILED))
                } else {
                    applied++
                    if (outcome.coverMissed) coversMissed++
                    if (outcome.track !== track) pending.add(outcome.track)
                    AutoTagStore.setItem(
                        index,
                        item.copy(status = AutoTagStatus.APPLIED, checked = false, coverMissed = outcome.coverMissed)
                    )
                }
                AutoTagStore.advance()
                AutoTagStore.persist(appContext)
                onProgress()
                if (pending.size >= PUBLISH_BATCH) {
                    TagEditor.publish(appContext, pending.toList())
                    pending.clear()
                }
            }
        } finally {
            withContext(NonCancellable) {
                TagEditor.publish(appContext, pending.toList())
            }
        }
        return AutoTagResult(applied, failed, coversMissed)
    }

    private suspend fun applyOne(context: Context, track: Track, match: TagMatch, overwrite: Boolean): AppliedTrack? {
        val snapshot = TagEditor.read(context, track.uri) ?: return null
        val changes = HashMap<TagField, String>()
        Fields.forEach { field ->
            val proposed = match.valueOf(field).trim()
            if (proposed.isEmpty()) return@forEach
            val current = snapshot.values[field].orEmpty().trim()
            if (current != proposed && (overwrite || current.isEmpty())) changes[field] = proposed
        }
        var cover: CoverEdit = CoverEdit.Keep
        var coverMissed = false
        if (match.coverUrls.isNotEmpty() && (overwrite || snapshot.cover == null)) {
            val prepared = TagLookup.downloadImage(context, match.coverUrls)?.let { TagEditor.prepareCover(it) }
            if (prepared != null) cover = CoverEdit.Replace(prepared) else coverMissed = true
        }
        if (changes.isEmpty() && cover is CoverEdit.Keep) return AppliedTrack(track, coverMissed)
        val updated = TagEditor.saveQuietly(context, track, changes, cover) ?: return null
        return AppliedTrack(updated, coverMissed)
    }
}
