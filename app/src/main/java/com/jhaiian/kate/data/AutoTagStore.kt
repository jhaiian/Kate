package com.jhaiian.kate.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class AutoTagPhase { IDLE, MATCHING, REVIEW, APPLYING }

enum class AutoTagStatus { PENDING, MATCHED, NO_MATCH, APPLIED, FAILED }

class AutoTagCandidate(val match: TagMatch, val score: Int)

data class AutoTagItem(
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val candidates: List<AutoTagCandidate> = emptyList(),
    val chosen: Int = 0,
    val checked: Boolean = false,
    val status: AutoTagStatus = AutoTagStatus.PENDING,
    val coverMissed: Boolean = false
) {
    val candidate: AutoTagCandidate? get() = candidates.getOrNull(chosen)
    val actionable: Boolean get() = checked && (status == AutoTagStatus.MATCHED || status == AutoTagStatus.FAILED)
}

class AutoTagResult(val applied: Int, val failed: Int, val coversMissed: Int)

object AutoTagStore {
    const val AUTO_CHECK_SCORE = 70
    const val STRONG_SCORE = 85
    const val MAX_CANDIDATES = 5
    private const val FILE_NAME = "auto_tag_run.json"
    private const val PERSIST_INTERVAL_MS = 2_000L

    var phase by mutableStateOf(AutoTagPhase.IDLE)
        private set
    var overwrite by mutableStateOf(false)
        private set
    var processed by mutableIntStateOf(0)
        private set
    var total by mutableIntStateOf(0)
        private set
    var panelVisible by mutableStateOf(false)
        private set
    var pendingTracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var result by mutableStateOf<AutoTagResult?>(null)
        private set

    private val list = mutableStateListOf<AutoTagItem>()
    val items: List<AutoTagItem> get() = list

    @Volatile
    var cancelRequested = false
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val loadMutex = Mutex()
    private val writeLock = Any()
    private var loaded = false
    private var lastPersist = 0L

    val settled: Boolean get() = list.none { it.status == AutoTagStatus.MATCHED || it.status == AutoTagStatus.FAILED }
    val matchedCount: Int get() = list.count { it.status != AutoTagStatus.NO_MATCH && it.status != AutoTagStatus.PENDING }
    val noMatchCount: Int get() = list.count { it.status == AutoTagStatus.NO_MATCH }
    val actionableCount: Int get() = list.count { it.actionable }

    fun ensureLoaded(context: Context) {
        if (loaded) return
        val appContext = context.applicationContext
        scope.launch { load(appContext) }
    }

    suspend fun load(context: Context) {
        loadMutex.withLock {
            if (loaded) return
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            val parsed = runCatching { if (file.exists()) JSONObject(file.readText()) else null }.getOrNull()
            if (parsed != null) restore(parsed)
            loaded = true
        }
    }

    fun request(tracks: List<Track>) {
        val unique = tracks.distinctBy { it.id }
        if (unique.isEmpty()) return
        when (phase) {
            AutoTagPhase.IDLE, AutoTagPhase.REVIEW -> pendingTracks = unique
            AutoTagPhase.MATCHING, AutoTagPhase.APPLYING -> Unit
        }
        panelVisible = true
    }

    fun showPanel() {
        panelVisible = true
    }

    fun hidePanel() {
        panelVisible = false
    }

    fun dismissPending() {
        pendingTracks = emptyList()
        panelVisible = false
    }

    fun resumeReview() {
        pendingTracks = emptyList()
        panelVisible = true
    }

    fun start(context: Context, overwriteExisting: Boolean) {
        val tracks = pendingTracks
        if (tracks.isEmpty()) return
        list.clear()
        list.addAll(
            tracks.map { track ->
                AutoTagItem(
                    trackId = track.id,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    durationMs = track.durationMs
                )
            }
        )
        pendingTracks = emptyList()
        overwrite = overwriteExisting
        result = null
        cancelRequested = false
        processed = 0
        total = list.size
        phase = AutoTagPhase.MATCHING
        persist(context, force = true)
        AutoTagRunner.enqueue(context, AutoTagRunner.STAGE_MATCH)
    }

    fun beginApply(context: Context) {
        val targets = actionableCount
        if (targets == 0 || phase != AutoTagPhase.REVIEW) return
        cancelRequested = false
        result = null
        processed = 0
        total = targets
        phase = AutoTagPhase.APPLYING
        persist(context, force = true)
        AutoTagRunner.enqueue(context, AutoTagRunner.STAGE_APPLY)
    }

    fun requestCancel(context: Context) {
        cancelRequested = true
        AutoTagRunner.cancel(context)
        when (phase) {
            AutoTagPhase.MATCHING -> finishMatching(context, cancelled = true)
            AutoTagPhase.APPLYING -> {
                phase = AutoTagPhase.REVIEW
                persist(context, force = true)
            }
            else -> Unit
        }
    }

    fun discard(context: Context) {
        cancelRequested = true
        AutoTagRunner.cancel(context)
        clear(context)
    }

    fun startOver(context: Context) {
        val tracks = pendingTracks
        discard(context)
        pendingTracks = tracks
        panelVisible = tracks.isNotEmpty()
    }

    fun clear(context: Context) {
        list.clear()
        pendingTracks = emptyList()
        result = null
        processed = 0
        total = 0
        phase = AutoTagPhase.IDLE
        panelVisible = false
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        synchronized(writeLock) { file.delete() }
    }

    fun clearResult(context: Context) {
        result = null
        if (settled) clear(context)
    }

    fun setItem(index: Int, item: AutoTagItem) {
        if (index in list.indices) list[index] = item
    }

    fun advance(count: Int = 1) {
        processed += count
    }

    fun toggle(context: Context, index: Int) {
        val item = list.getOrNull(index) ?: return
        if (item.status != AutoTagStatus.MATCHED && item.status != AutoTagStatus.FAILED) return
        list[index] = item.copy(checked = !item.checked)
        persist(context)
    }

    fun choose(context: Context, index: Int, candidate: Int) {
        val item = list.getOrNull(index) ?: return
        if (candidate !in item.candidates.indices) return
        if (item.status != AutoTagStatus.MATCHED && item.status != AutoTagStatus.FAILED) return
        list[index] = item.copy(chosen = candidate, checked = true)
        persist(context)
    }

    fun setAllChecked(context: Context, checked: Boolean) {
        list.indices.forEach { index ->
            val item = list[index]
            if ((item.status == AutoTagStatus.MATCHED || item.status == AutoTagStatus.FAILED) && item.checked != checked) {
                list[index] = item.copy(checked = checked)
            }
        }
        persist(context)
    }

    fun expirePending() {
        list.indices.forEach { index ->
            val item = list[index]
            if (item.status == AutoTagStatus.PENDING) list[index] = item.copy(status = AutoTagStatus.NO_MATCH)
        }
    }

    fun finishMatching(context: Context, cancelled: Boolean) {
        expirePending()
        if (cancelled && list.none { it.status == AutoTagStatus.MATCHED }) {
            clear(context)
            return
        }
        processed = total
        phase = AutoTagPhase.REVIEW
        persist(context, force = true)
    }

    fun finishApplying(context: Context, outcome: AutoTagResult) {
        result = outcome
        phase = AutoTagPhase.REVIEW
        persist(context, force = true)
    }

    fun persist(context: Context, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastPersist < PERSIST_INTERVAL_MS) return
        lastPersist = now
        val appContext = context.applicationContext
        val snapshot = list.toList()
        val currentPhase = phase
        val currentOverwrite = overwrite
        val done = processed
        val all = total
        scope.launch {
            val file = File(appContext.filesDir, FILE_NAME)
            val temp = File(appContext.filesDir, "$FILE_NAME.tmp")
            synchronized(writeLock) {
                if (currentPhase == AutoTagPhase.IDLE) {
                    file.delete()
                } else {
                    try {
                        temp.writeText(encode(currentPhase, currentOverwrite, done, all, snapshot).toString())
                        if (!temp.renameTo(file)) {
                            file.delete()
                            temp.renameTo(file)
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    private fun restore(json: JSONObject) {
        val restoredPhase = runCatching { AutoTagPhase.valueOf(json.optString("phase")) }.getOrDefault(AutoTagPhase.IDLE)
        if (restoredPhase == AutoTagPhase.IDLE) return
        val array = json.optJSONArray("items") ?: return
        val restored = (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let(::decodeItem) }
        if (restored.isEmpty()) return
        list.clear()
        list.addAll(restored)
        overwrite = json.optBoolean("overwrite", false)
        total = json.optInt("total", restored.size)
        processed = json.optInt("processed", 0)
        phase = restoredPhase
    }

    private fun encode(phase: AutoTagPhase, overwrite: Boolean, processed: Int, total: Int, items: List<AutoTagItem>): JSONObject =
        JSONObject().apply {
            put("phase", phase.name)
            put("overwrite", overwrite)
            put("processed", processed)
            put("total", total)
            put("items", JSONArray().also { array -> items.forEach { array.put(encodeItem(it)) } })
        }

    private fun encodeItem(item: AutoTagItem): JSONObject = JSONObject().apply {
        put("id", item.trackId)
        put("title", item.title)
        put("artist", item.artist)
        put("album", item.album)
        put("duration", item.durationMs)
        put("chosen", item.chosen)
        put("checked", item.checked)
        put("status", item.status.name)
        put("coverMissed", item.coverMissed)
        put("candidates", JSONArray().also { array ->
            item.candidates.forEach { candidate ->
                array.put(JSONObject().apply {
                    put("score", candidate.score)
                    put("match", encodeMatch(candidate.match))
                })
            }
        })
    }

    private fun encodeMatch(match: TagMatch): JSONObject = JSONObject().apply {
        put("source", match.source.name)
        put("id", match.id)
        put("title", match.title)
        put("artist", match.artist)
        put("album", match.album)
        put("albumArtist", match.albumArtist)
        put("year", match.year)
        match.trackNumber?.let { put("track", it) }
        match.discNumber?.let { put("disc", it) }
        put("genre", match.genre)
        put("duration", match.durationMs)
        match.thumbUrl?.let { put("thumb", it) }
        put("covers", JSONArray(match.coverUrls))
        put("compilation", match.compilation)
    }

    private fun decodeItem(json: JSONObject): AutoTagItem? {
        val id = json.optString("id").takeIf { it.isNotEmpty() } ?: return null
        val status = runCatching { AutoTagStatus.valueOf(json.optString("status")) }.getOrNull() ?: return null
        val candidates = json.optJSONArray("candidates")?.let { array ->
            (0 until array.length()).mapNotNull { index ->
                val entry = array.optJSONObject(index) ?: return@mapNotNull null
                val match = entry.optJSONObject("match")?.let(::decodeMatch) ?: return@mapNotNull null
                AutoTagCandidate(match, entry.optInt("score"))
            }
        }.orEmpty()
        return AutoTagItem(
            trackId = id,
            title = json.optString("title"),
            artist = json.optString("artist"),
            album = json.optString("album"),
            durationMs = json.optLong("duration"),
            candidates = candidates,
            chosen = json.optInt("chosen"),
            checked = json.optBoolean("checked"),
            status = status,
            coverMissed = json.optBoolean("coverMissed")
        )
    }

    private fun decodeMatch(json: JSONObject): TagMatch? {
        val source = runCatching { TagSource.valueOf(json.optString("source")) }.getOrNull() ?: return null
        val covers = json.optJSONArray("covers")?.let { array -> (0 until array.length()).map { array.optString(it) } }.orEmpty()
        return TagMatch(
            source = source,
            id = json.optString("id"),
            title = json.optString("title"),
            artist = json.optString("artist"),
            album = json.optString("album"),
            albumArtist = json.optString("albumArtist"),
            year = json.optString("year"),
            trackNumber = if (json.has("track")) json.optInt("track") else null,
            discNumber = if (json.has("disc")) json.optInt("disc") else null,
            genre = json.optString("genre"),
            durationMs = json.optLong("duration"),
            thumbUrl = json.optString("thumb").takeIf { it.isNotEmpty() },
            coverUrls = covers,
            compilation = json.optBoolean("compilation")
        )
    }
}
