package com.cheezari.chaptercompanion

import android.content.Intent
import android.database.sqlite.SQLiteConstraintException
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Bundle
import android.os.Process
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID

internal const val CMD_LOAD_BOOK = "com.cheezari.chaptercompanion.LOAD_BOOK"
internal const val CMD_APPLY_SETTINGS = "com.cheezari.chaptercompanion.APPLY_SETTINGS"
internal const val CMD_SEEK_WITH_TRIGGER = "com.cheezari.chaptercompanion.SEEK_WITH_TRIGGER"
internal const val CMD_CLEAR_ERROR = "com.cheezari.chaptercompanion.CLEAR_ERROR"
internal const val CMD_CLEAR_BOOK = "com.cheezari.chaptercompanion.CLEAR_BOOK"
internal const val CMD_UPDATE_SUMMARY_SYNC = "com.cheezari.chaptercompanion.UPDATE_SUMMARY_SYNC"

internal const val EXTRA_BOOK_ID = "book_id"
internal const val EXTRA_START_POSITION_MS = "start_position_ms"
internal const val EXTRA_SPEED = "speed"
internal const val EXTRA_AUTO_PLAY = "auto_play"
internal const val EXTRA_SKIP_SILENCE = "skip_silence"
internal const val EXTRA_VOLUME_BOOST_DB = "volume_boost_db"
internal const val EXTRA_JUMP_SECONDS = "jump_seconds"
internal const val EXTRA_AUTO_REWIND_SECONDS = "auto_rewind_seconds"
internal const val EXTRA_POSITION_MS = "position_ms"
internal const val EXTRA_TRIGGER_SOURCE = "trigger_source"
internal const val EXTRA_ERROR_MESSAGE = "error_message"
internal const val EXTRA_MISSING_AUDIO_BOOK_ID = "missing_audio_book_id"
internal const val EXTRA_SYNC_SUMMARIES_WITH_PLAYBACK = "sync_summaries_with_playback"
internal const val EXTRA_HIGHEST_UNLOCKED_CHAPTER = "highest_unlocked_chapter"
internal const val EXTRA_SUMMARY_CHAPTER_OFFSET = "summary_chapter_offset"

private data class PendingSummarySyncUpdate(
    val bookId: String,
    val syncSummariesWithPlayback: Boolean?,
    val highestUnlockedChapter: Int?,
    val summaryChapterOffset: Int?
)

private const val MAX_NOTIFICATION_ART_BYTES = 512 * 1024
private const val CHAPTER_WATCH_INTERVAL_MS = 1_000L
private const val PERIODIC_SAVE_INTERVAL_MS = 10_000L

@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    // order: serialize Room progress writes on a single-lane scope so teardown and rapid seeks never reorder
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val persistenceMutex = Mutex()

    private lateinit var libraryRepository: LibraryRepository
    private lateinit var exoPlayer: ExoPlayer
    private var mediaLibrarySession: MediaLibrarySession? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    private var watcherJob: Job? = null
    private var loadRequestToken: Long = 0L
    private var loadingBookId: String? = null
    private var pendingSummarySyncUpdate: PendingSummarySyncUpdate? = null

    private var activeBookId: String? = null
    private var activeChapters: List<FinalChapter> = emptyList()
    private var activeLastListenedChapter: Int = 1
    private var activeHighestUnlockedChapter: Int = 0
    private var activeSyncSummariesWithPlayback: Boolean = true
    private var activeSummaryChapterOffset: Int = 0
    private var hasLoadedAudio: Boolean = false
    private var lastErrorMessage: String? = null
    private var missingAudioBookId: String? = null
    private var lastProgressSaveMs: Long = 0L

    private var skipSilenceEnabled: Boolean = false
    private var volumeBoostDb: Int = 0
    private var jumpSeconds: Int = 15
    private var autoRewindSeconds: Int = 3

    private var pausedAtMs: Long? = null
    private var pendingSeekTriggerSource: ListeningTriggerSource? = null
    private var pendingPlayPauseTriggerSource: ListeningTriggerSource? = null

    private val playerListener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            attachLoudnessEnhancer(audioSessionId)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            val bookId = activeBookId ?: return
            if (!hasLoadedAudio) return
            val nowMs = System.currentTimeMillis()
            val posMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (playWhenReady) {
                pausedAtMs = null
                val trigger = consumePlayPauseTrigger() ?: ListeningTriggerSource.UI
                persistEventAndProgress(
                    bookId = bookId,
                    eventType = ListeningEventType.PLAY,
                    fromPositionMs = posMs,
                    toPositionMs = posMs,
                    trigger = trigger,
                    nowMs = nowMs
                )
            } else {
                pausedAtMs = nowMs
                val trigger = when (reason) {
                    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY ->
                        ListeningTriggerSource.HEADSET_UNPLUG
                    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS ->
                        ListeningTriggerSource.AUDIO_FOCUS
                    Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE ->
                        ListeningTriggerSource.BLUETOOTH
                    else -> consumePlayPauseTrigger() ?: ListeningTriggerSource.UI
                }
                persistEventAndProgress(
                    bookId = bookId,
                    eventType = ListeningEventType.PAUSE,
                    fromPositionMs = posMs,
                    toPositionMs = posMs,
                    trigger = trigger,
                    nowMs = nowMs
                )
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                startChapterWatcher()
            } else {
                stopChapterWatcher()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState != Player.STATE_ENDED || !hasLoadedAudio) return
            val bookId = activeBookId ?: return
            val nextUnlocked = computeSyncedUnlockOnBookCompletion(
                currentHighestUnlocked = activeHighestUnlockedChapter,
                totalAudioChapters = activeChapters.size,
                syncEnabled = activeSyncSummariesWithPlayback,
                summaryChapterOffset = activeSummaryChapterOffset
            )
            if (nextUnlocked > activeHighestUnlockedChapter) {
                activeHighestUnlockedChapter = nextUnlocked
                val nowMs = System.currentTimeMillis()
                enqueueWrite { repo ->
                    repo.updateSummaryBookmarkState(
                        bookId = bookId,
                        highestUnlockedChapter = nextUnlocked,
                        lastListenedChapter = null,
                        updatedAtMillis = nowMs
                    )
                }
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (
                reason != Player.DISCONTINUITY_REASON_SEEK &&
                reason != Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT
            ) {
                return
            }
            val bookId = activeBookId ?: return
            if (!hasLoadedAudio) return
            val fromMs = oldPosition.positionMs.coerceAtLeast(0L)
            val toMs = newPosition.positionMs.coerceAtLeast(0L)
            val trigger = consumeSeekTrigger() ?: resolveTriggerFromCurrentController()
            persistEventAndProgress(
                bookId = bookId,
                eventType = ListeningEventType.SEEK,
                fromPositionMs = fromMs,
                toPositionMs = toMs,
                trigger = trigger,
                nowMs = System.currentTimeMillis()
            )
        }

        override fun onPlayerError(error: PlaybackException) {
            val bookId = activeBookId
            if (bookId != null && isMissingOrUnreadableAudioError(error)) {
                val posMs = if (hasLoadedAudio) exoPlayer.currentPosition.coerceAtLeast(0L) else 0L
                handleMissingAudio(bookId, posMs, ListeningTriggerSource.UI)
            } else {
                // guard: surface only the error code name because exception text may include SAF URIs
                lastErrorMessage = "Playback failed (${error.errorCodeName})."
                missingAudioBookId = null
                publishSessionExtras()
            }
        }
    }

    private val sessionCallback = object : MediaLibrarySession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val baseCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
            val isTrusted = isTrustedInternalController(controller)
            val commands = if (isTrusted) {
                baseCommands.buildUpon()
                    .add(SessionCommand(CMD_LOAD_BOOK, Bundle.EMPTY))
                    .add(SessionCommand(CMD_APPLY_SETTINGS, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SEEK_WITH_TRIGGER, Bundle.EMPTY))
                    .add(SessionCommand(CMD_CLEAR_ERROR, Bundle.EMPTY))
                    .add(SessionCommand(CMD_CLEAR_BOOK, Bundle.EMPTY))
                    .add(SessionCommand(CMD_UPDATE_SUMMARY_SYNC, Bundle.EMPTY))
                    .build()
            } else {
                baseCommands
            }
            val playerCommands = if (isTrusted) {
                MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
            } else {
                // guard: strip media-item mutations from untrusted callers while keeping transport controls open
                MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                    .remove(Player.COMMAND_SET_MEDIA_ITEM)
                    .remove(Player.COMMAND_CHANGE_MEDIA_ITEMS)
                    .remove(Player.COMMAND_SET_PLAYLIST_METADATA)
                    .build()
            }
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .setAvailablePlayerCommands(playerCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            // guard: reject custom commands from external packages on this exported MediaLibraryService
            if (!isTrustedInternalController(controller)) {
                return Futures.immediateFuture(
                    SessionResult(SessionError.ERROR_PERMISSION_DENIED)
                )
            }
            return when (customCommand.customAction) {
                CMD_LOAD_BOOK -> {
                    val bookId = args.getString(EXTRA_BOOK_ID)?.takeIf { it.isNotBlank() }
                        ?: return Futures.immediateFuture(
                            SessionResult(SessionError.ERROR_BAD_VALUE)
                        )
                    applyOptionalSettingsFromBundle(args)
                    val startPositionMs = args.getLong(EXTRA_START_POSITION_MS, 0L).coerceAtLeast(0L)
                    val speed = snapListeningSpeed(args.getFloat(EXTRA_SPEED, 1.0f))
                    val autoPlay = args.getBoolean(EXTRA_AUTO_PLAY, false)
                    loadBook(bookId, startPositionMs, speed, autoPlay)
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                CMD_APPLY_SETTINGS -> {
                    applyOptionalSettingsFromBundle(args)
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                CMD_SEEK_WITH_TRIGGER -> {
                    val positionMs = args.getLong(EXTRA_POSITION_MS, 0L).coerceAtLeast(0L)
                    val triggerName = args.getString(EXTRA_TRIGGER_SOURCE)
                    val trigger = runCatching {
                        ListeningTriggerSource.valueOf(triggerName.orEmpty())
                    }.getOrDefault(ListeningTriggerSource.UI)
                    pendingSeekTriggerSource = trigger
                    exoPlayer.seekTo(positionMs)
                    pendingSeekTriggerSource = null
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                CMD_CLEAR_ERROR -> {
                    lastErrorMessage = null
                    missingAudioBookId = null
                    publishSessionExtras()
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                CMD_CLEAR_BOOK -> {
                    val bookId = args.getString(EXTRA_BOOK_ID)?.takeIf { it.isNotBlank() }
                        ?: return Futures.immediateFuture(
                            SessionResult(SessionError.ERROR_BAD_VALUE)
                        )
                    clearBookIfActive(bookId)
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                CMD_UPDATE_SUMMARY_SYNC -> {
                    val bookId = args.getString(EXTRA_BOOK_ID)?.takeIf { it.isNotBlank() }
                        ?: return Futures.immediateFuture(
                            SessionResult(SessionError.ERROR_BAD_VALUE)
                        )
                    val syncUpdate = if (args.containsKey(EXTRA_SYNC_SUMMARIES_WITH_PLAYBACK)) {
                        args.getBoolean(EXTRA_SYNC_SUMMARIES_WITH_PLAYBACK)
                    } else {
                        null
                    }
                    val highestUpdate = if (args.containsKey(EXTRA_HIGHEST_UNLOCKED_CHAPTER)) {
                        args.getInt(EXTRA_HIGHEST_UNLOCKED_CHAPTER).coerceAtLeast(0)
                    } else {
                        null
                    }
                    val offsetUpdate = if (args.containsKey(EXTRA_SUMMARY_CHAPTER_OFFSET)) {
                        clampSummaryChapterOffset(args.getInt(EXTRA_SUMMARY_CHAPTER_OFFSET))
                    } else {
                        null
                    }
                    if (activeBookId == bookId) {
                        syncUpdate?.let { activeSyncSummariesWithPlayback = it }
                        highestUpdate?.let { activeHighestUnlockedChapter = it }
                        offsetUpdate?.let { activeSummaryChapterOffset = it }
                    }
                    if (loadingBookId == bookId) {
                        val current = pendingSummarySyncUpdate?.takeIf { it.bookId == bookId }
                        pendingSummarySyncUpdate = PendingSummarySyncUpdate(
                            bookId = bookId,
                            syncSummariesWithPlayback = syncUpdate ?: current?.syncSummariesWithPlayback,
                            highestUnlockedChapter = highestUpdate ?: current?.highestUnlockedChapter,
                            summaryChapterOffset = offsetUpdate ?: current?.summaryChapterOffset
                        )
                    }
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                else -> Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            // guard: reject media-item injection from untrusted controllers on this exported service
            if (!isTrustedInternalController(controller)) {
                return Futures.immediateFuture(mutableListOf())
            }
            val needsResolution = mediaItems.any { it.localConfiguration == null }
            if (!needsResolution) {
                return Futures.immediateFuture(mediaItems)
            }
            val future = SettableFuture.create<MutableList<MediaItem>>()
            serviceScope.launch {
                try {
                    val booksById = libraryRepository.loadAllBooks().associateBy { it.id }
                    val resolved = mediaItems.mapNotNull { item ->
                        if (item.localConfiguration != null) {
                            item
                        } else {
                            val book = booksById[item.mediaId] ?: return@mapNotNull null
                            val uriString = book.audioFileUri?.takeIf { it.isNotBlank() }
                                ?: return@mapNotNull null
                            buildMediaItem(book, uriString)
                        }
                    }.toMutableList()
                    future.set(resolved)
                } catch (t: Throwable) {
                    future.setException(t)
                }
            }
            return future
        }
    }

    override fun onCreate() {
        super.onCreate()
        val settings = loadAppPreferences(applicationContext)
        skipSilenceEnabled = settings.skipSilenceEnabled
        volumeBoostDb = clampVolumeBoostDb(settings.volumeBoostDb)
        jumpSeconds = normalizeJumpSeconds(settings.jumpSeconds)
        autoRewindSeconds = clampAutoRewindSeconds(settings.autoRewindSeconds)

        libraryRepository = LibraryRepository(
            context = applicationContext,
            database = AbcdDatabase.getInstance(applicationContext)
        )

        val extractorsFactory = DefaultExtractorsFactory()
            .setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING)
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .setUsage(C.USAGE_MEDIA)
            .build()

        exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this, extractorsFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        exoPlayer.skipSilenceEnabled = skipSilenceEnabled
        exoPlayer.addListener(playerListener)
        attachLoudnessEnhancer(exoPlayer.audioSessionId)

        val sessionPlayer = createSessionPlayer(exoPlayer)
        mediaLibrarySession = MediaLibrarySession.Builder(this, sessionPlayer, sessionCallback)
            .build()
        publishSessionExtras()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!::exoPlayer.isInitialized) return
        persistCurrentProgressDetached()
        if (!exoPlayer.playWhenReady || exoPlayer.mediaItemCount == 0 || exoPlayer.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        stopChapterWatcher()
        if (::exoPlayer.isInitialized) {
            persistCurrentProgressDetached()
        }
        serviceScope.cancel()
        releaseLoudnessEnhancer()
        // order: release mediaLibrarySession before exoPlayer so callbacks never touch a released player
        mediaLibrarySession?.release()
        mediaLibrarySession = null
        if (::exoPlayer.isInitialized) {
            exoPlayer.removeListener(playerListener)
            exoPlayer.release()
        }
        super.onDestroy()
    }

    private fun createSessionPlayer(wrapped: ExoPlayer): Player {
        return object : ForwardingPlayer(wrapped) {
            override fun getSeekBackIncrement(): Long = jumpSeconds.toLong() * 1_000L

            override fun getSeekForwardIncrement(): Long = jumpSeconds.toLong() * 1_000L

            override fun play() {
                pendingPlayPauseTriggerSource = resolveTriggerFromCurrentController()
                maybeApplyAutoRewind(wrapped)
                super.play()
                // guard: clear immediately so no-op calls never leak a stale trigger source
                pendingPlayPauseTriggerSource = null
            }

            override fun pause() {
                pendingPlayPauseTriggerSource = resolveTriggerFromCurrentController()
                super.pause()
                pendingPlayPauseTriggerSource = null
            }

            override fun seekBack() {
                seekByDelta(wrapped, -(jumpSeconds.toLong() * 1_000L))
            }

            override fun seekForward() {
                seekByDelta(wrapped, jumpSeconds.toLong() * 1_000L)
            }
        }
    }

    private fun seekByDelta(player: ExoPlayer, deltaMs: Long) {
        val currentMs = player.currentPosition.coerceAtLeast(0L)
        val durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        val targetMs = if (durationMs > 0L) {
            computeSeekTargetMs(currentMs, deltaMs, durationMs)
        } else {
            (currentMs + deltaMs).coerceAtLeast(0L)
        }
        pendingSeekTriggerSource = resolveTriggerFromCurrentController()
        player.seekTo(targetMs)
        pendingSeekTriggerSource = null
    }

    private fun maybeApplyAutoRewind(player: ExoPlayer) {
        val pausedTimestamp = pausedAtMs ?: return
        pausedAtMs = null
        if (activeBookId == null) return
        val pausedDurationMs = (System.currentTimeMillis() - pausedTimestamp).coerceAtLeast(0L)
        val currentMs = player.currentPosition.coerceAtLeast(0L)
        val targetMs = computeAutoRewindPositionMs(
            positionMs = currentMs,
            pausedDurationMs = pausedDurationMs,
            autoRewindSeconds = autoRewindSeconds
        )
        if (targetMs < currentMs) {
            pendingSeekTriggerSource = ListeningTriggerSource.AUTO_REWIND
            player.seekTo(targetMs)
            pendingSeekTriggerSource = null
        }
    }

    private fun loadBook(
        bookId: String,
        startPositionMs: Long,
        speed: Float,
        autoPlay: Boolean
    ) {
        val requestToken = ++loadRequestToken
        loadingBookId = bookId
        serviceScope.launch {
            try {
                val previousBookId = activeBookId
                if (previousBookId != null && previousBookId != bookId && hasLoadedAudio) {
                    persistProgressOnly(previousBookId, exoPlayer.currentPosition.coerceAtLeast(0L))
                }

                val book = libraryRepository.loadAllBooks().firstOrNull { it.id == bookId }
                if (requestToken != loadRequestToken) return@launch
                if (book == null) {
                    stopAndClearPlayer()
                    activeBookId = null
                    activeChapters = emptyList()
                    lastErrorMessage = "Book not found in library."
                    missingAudioBookId = null
                    publishSessionExtras()
                    return@launch
                }

                val audioUri = book.audioFileUri?.takeIf { it.isNotBlank() }
                if (audioUri == null) {
                    stopAndClearPlayer()
                    activeBookId = book.id
                    activeChapters = book.chapters
                    activeLastListenedChapter = book.lastListenedChapter.coerceAtLeast(1)
                    activeHighestUnlockedChapter = book.highestUnlockedChapter.coerceAtLeast(0)
                    activeSyncSummariesWithPlayback = book.syncSummariesWithPlayback
                    activeSummaryChapterOffset = clampSummaryChapterOffset(book.summaryChapterOffset)
                    handleMissingAudio(book.id, startPositionMs, ListeningTriggerSource.UI)
                    return@launch
                }

                val mediaItem = buildMediaItem(book, audioUri)
                if (requestToken != loadRequestToken) return@launch

                val wasAlreadyPlayWhenReady = exoPlayer.playWhenReady
                if (wasAlreadyPlayWhenReady && !autoPlay) {
                    // order: pause before swapping activeBookId so the PAUSE event belongs to the previous book
                    exoPlayer.playWhenReady = false
                }
                activeBookId = book.id
                activeChapters = book.chapters
                activeLastListenedChapter = resolveChapterIndexForPosition(book.chapters, startPositionMs)
                // product: preserve saved highestUnlockedChapter on load so re-enabling sync requires Match Chapter N
                activeHighestUnlockedChapter = book.highestUnlockedChapter.coerceAtLeast(0)
                activeSyncSummariesWithPlayback = book.syncSummariesWithPlayback
                activeSummaryChapterOffset = clampSummaryChapterOffset(book.summaryChapterOffset)
                val pendingSync = pendingSummarySyncUpdate?.takeIf { it.bookId == book.id }
                pendingSummarySyncUpdate = null
                if (pendingSync != null) {
                    pendingSync.syncSummariesWithPlayback?.let { activeSyncSummariesWithPlayback = it }
                    pendingSync.highestUnlockedChapter?.let {
                        activeHighestUnlockedChapter = it.coerceAtLeast(0)
                    }
                    pendingSync.summaryChapterOffset?.let {
                        activeSummaryChapterOffset = clampSummaryChapterOffset(it)
                    }
                }
                // order: clear pausedAtMs before prepare/play so fresh loads never trigger auto-rewind
                pausedAtMs = null
                lastErrorMessage = null
                missingAudioBookId = null
                lastProgressSaveMs = 0L
                hasLoadedAudio = true
                publishSessionExtras()

                exoPlayer.setMediaItem(mediaItem, startPositionMs)
                exoPlayer.setPlaybackSpeed(speed)
                exoPlayer.skipSilenceEnabled = skipSilenceEnabled
                exoPlayer.prepare()
                exoPlayer.playWhenReady = autoPlay
                if (autoPlay && wasAlreadyPlayWhenReady) {
                    persistEventAndProgress(
                        bookId = book.id,
                        eventType = ListeningEventType.PLAY,
                        fromPositionMs = startPositionMs,
                        toPositionMs = startPositionMs,
                        trigger = ListeningTriggerSource.UI,
                        nowMs = System.currentTimeMillis()
                    )
                }
            } finally {
                if (requestToken == loadRequestToken) {
                    loadingBookId = null
                    if (pendingSummarySyncUpdate?.bookId == bookId) {
                        pendingSummarySyncUpdate = null
                    }
                }
            }
        }
    }

    private suspend fun buildMediaItem(book: SavedBookRecord, audioUri: String): MediaItem {
        val artworkBytes = withContext(Dispatchers.IO) {
            loadArtworkBytes(book.coverFilePath)
        }
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(book.title)
            .setArtist(book.author.ifBlank { null })
        if (artworkBytes != null) {
            metadataBuilder.setArtworkData(artworkBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }
        return MediaItem.Builder()
            .setMediaId(book.id)
            .setUri(Uri.parse(audioUri))
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    private fun loadArtworkBytes(coverFilePath: String): ByteArray? {
        if (coverFilePath.isBlank()) return null
        val file = File(coverFilePath)
        if (!file.isFile || file.length() !in 1..MAX_NOTIFICATION_ART_BYTES) return null
        return runCatching { file.readBytes() }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    private fun applyOptionalSettingsFromBundle(args: Bundle) {
        if (args.containsKey(EXTRA_SKIP_SILENCE)) {
            skipSilenceEnabled = args.getBoolean(EXTRA_SKIP_SILENCE)
            exoPlayer.skipSilenceEnabled = skipSilenceEnabled
        }
        if (args.containsKey(EXTRA_VOLUME_BOOST_DB)) {
            volumeBoostDb = clampVolumeBoostDb(args.getInt(EXTRA_VOLUME_BOOST_DB))
            applyVolumeBoost()
        }
        if (args.containsKey(EXTRA_JUMP_SECONDS)) {
            jumpSeconds = normalizeJumpSeconds(args.getInt(EXTRA_JUMP_SECONDS))
        }
        if (args.containsKey(EXTRA_AUTO_REWIND_SECONDS)) {
            autoRewindSeconds = clampAutoRewindSeconds(args.getInt(EXTRA_AUTO_REWIND_SECONDS))
        }
    }

    private fun attachLoudnessEnhancer(audioSessionId: Int) {
        releaseLoudnessEnhancer()
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) return
        // compat: some Android devices throw when creating or configuring LoudnessEnhancer
        try {
            val enhancer = LoudnessEnhancer(audioSessionId)
            enhancer.setTargetGain(volumeBoostDb * 100)
            enhancer.enabled = volumeBoostDb > 0
            loudnessEnhancer = enhancer
        } catch (_: Throwable) {
            loudnessEnhancer = null
        }
    }

    private fun applyVolumeBoost() {
        val current = loudnessEnhancer
        if (current == null) {
            if (volumeBoostDb > 0) {
                attachLoudnessEnhancer(exoPlayer.audioSessionId)
            }
            return
        }
        // compat: guard gain updates against devices whose audio effect HAL fails at runtime
        try {
            current.setTargetGain(volumeBoostDb * 100)
            current.enabled = volumeBoostDb > 0
        } catch (_: Throwable) {
            releaseLoudnessEnhancer()
        }
    }

    private fun releaseLoudnessEnhancer() {
        // compat: release may throw if the underlying audio session was already torn down
        try {
            loudnessEnhancer?.release()
        } catch (_: Throwable) {
        } finally {
            loudnessEnhancer = null
        }
    }

    private fun startChapterWatcher() {
        if (watcherJob?.isActive == true) return
        watcherJob = serviceScope.launch {
            while (isActive && exoPlayer.isPlaying) {
                val bookId = activeBookId
                if (bookId != null && hasLoadedAudio) {
                    val posMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                    val chapter = resolveChapterIndexForPosition(activeChapters, posMs)
                    val nowMs = System.currentTimeMillis()
                    if (chapter != activeLastListenedChapter) {
                        persistEventAndProgress(
                            bookId = bookId,
                            eventType = ListeningEventType.CHAPTER_CHANGE,
                            fromPositionMs = posMs,
                            toPositionMs = posMs,
                            trigger = ListeningTriggerSource.UI,
                            nowMs = nowMs
                        )
                    } else if (nowMs - lastProgressSaveMs >= PERIODIC_SAVE_INTERVAL_MS) {
                        persistProgressOnly(bookId, posMs, nowMs)
                    }
                }
                delay(CHAPTER_WATCH_INTERVAL_MS)
            }
        }
    }

    private fun stopChapterWatcher() {
        watcherJob?.cancel()
        watcherJob = null
    }

    private fun clearBookIfActive(bookId: String) {
        val isLoading = loadingBookId == bookId
        val isActive = activeBookId == bookId
        if (!isLoading && !isActive) return
        if (isLoading) {
            // order: invalidate only the matching in-flight load so another book loading can finish
            loadRequestToken += 1
            loadingBookId = null
        }
        if (pendingSummarySyncUpdate?.bookId == bookId) {
            pendingSummarySyncUpdate = null
        }
        if (!isActive) return
        // order: clear activeBookId and hasLoadedAudio before stopping so no PAUSE event writes for a deleted book
        activeBookId = null
        activeChapters = emptyList()
        activeLastListenedChapter = 1
        activeHighestUnlockedChapter = 0
        activeSummaryChapterOffset = 0
        hasLoadedAudio = false
        pausedAtMs = null
        lastErrorMessage = null
        missingAudioBookId = null
        lastProgressSaveMs = 0L
        stopAndClearPlayer()
        publishSessionExtras()
    }

    private fun stopAndClearPlayer() {
        stopChapterWatcher()
        // order: pause before clearing hasLoadedAudio so any PAUSE event belongs to the outgoing book
        exoPlayer.playWhenReady = false
        hasLoadedAudio = false
        pausedAtMs = null
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
    }

    private fun enqueueWrite(block: suspend (LibraryRepository) -> Unit) {
        val repo = libraryRepository
        writeScope.launch {
            persistenceMutex.withLock {
                try {
                    block(repo)
                } catch (_: SQLiteConstraintException) {
                    // guard: skip orphaned listening events if the parent book was deleted concurrently
                }
            }
        }
    }

    private fun persistEventAndProgress(
        bookId: String,
        eventType: ListeningEventType,
        fromPositionMs: Long,
        toPositionMs: Long,
        trigger: ListeningTriggerSource,
        nowMs: Long
    ) {
        val safeFrom = fromPositionMs.coerceAtLeast(0L)
        val safeTo = toPositionMs.coerceAtLeast(0L)
        val previousChapter = activeLastListenedChapter
        val nextChapter = resolveChapterIndexForPosition(activeChapters, safeTo)
        val nextUnlocked = computeSyncedUnlockOnChapterTransition(
            currentHighestUnlocked = activeHighestUnlockedChapter,
            previousChapter = previousChapter,
            playbackChapter = nextChapter,
            syncEnabled = activeSyncSummariesWithPlayback,
            summaryChapterOffset = activeSummaryChapterOffset
        )
        activeLastListenedChapter = nextChapter
        activeHighestUnlockedChapter = nextUnlocked
        lastProgressSaveMs = nowMs

        val mainEvent = ListeningEventEntity(
            id = UUID.randomUUID().toString(),
            bookId = bookId,
            eventType = eventType.name,
            fromPositionMs = safeFrom,
            toPositionMs = safeTo,
            timestampMs = nowMs,
            triggerSource = trigger.name
        )
        val chapterChangeEvent = if (
            eventType != ListeningEventType.CHAPTER_CHANGE && nextChapter != previousChapter
        ) {
            ListeningEventEntity(
                id = UUID.randomUUID().toString(),
                bookId = bookId,
                eventType = ListeningEventType.CHAPTER_CHANGE.name,
                fromPositionMs = safeFrom,
                toPositionMs = safeTo,
                timestampMs = nowMs,
                triggerSource = trigger.name
            )
        } else {
            null
        }

        enqueueWrite { repo ->
            repo.updatePlaybackProgress(
                bookId = bookId,
                currentPositionMs = safeTo,
                lastListenedChapter = nextChapter,
                highestUnlockedChapter = nextUnlocked,
                updatedAtMillis = nowMs
            )
            repo.recordListeningEvent(mainEvent)
            if (chapterChangeEvent != null) {
                repo.recordListeningEvent(chapterChangeEvent)
            }
        }
    }

    private fun persistProgressOnly(
        bookId: String,
        positionMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val safePos = positionMs.coerceAtLeast(0L)
        val previousChapter = activeLastListenedChapter
        val nextChapter = resolveChapterIndexForPosition(activeChapters, safePos)
        val nextUnlocked = computeSyncedUnlockOnChapterTransition(
            currentHighestUnlocked = activeHighestUnlockedChapter,
            previousChapter = previousChapter,
            playbackChapter = nextChapter,
            syncEnabled = activeSyncSummariesWithPlayback,
            summaryChapterOffset = activeSummaryChapterOffset
        )
        activeLastListenedChapter = nextChapter
        activeHighestUnlockedChapter = nextUnlocked
        lastProgressSaveMs = nowMs

        enqueueWrite { repo ->
            repo.updatePlaybackProgress(
                bookId = bookId,
                currentPositionMs = safePos,
                lastListenedChapter = nextChapter,
                highestUnlockedChapter = nextUnlocked,
                updatedAtMillis = nowMs
            )
        }
    }

    private fun persistCurrentProgressDetached() {
        val bookId = activeBookId ?: return
        // guard: skip teardown writes when no playable media is loaded so missing-audio books keep saved progress
        if (!hasLoadedAudio) return
        val posMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        val nowMs = System.currentTimeMillis()
        val previousChapter = activeLastListenedChapter
        val nextChapter = resolveChapterIndexForPosition(activeChapters, posMs)
        val nextUnlocked = computeSyncedUnlockOnChapterTransition(
            currentHighestUnlocked = activeHighestUnlockedChapter,
            previousChapter = previousChapter,
            playbackChapter = nextChapter,
            syncEnabled = activeSyncSummariesWithPlayback,
            summaryChapterOffset = activeSummaryChapterOffset
        )
        enqueueWrite { repo ->
            repo.updatePlaybackProgress(
                bookId = bookId,
                currentPositionMs = posMs,
                lastListenedChapter = nextChapter,
                highestUnlockedChapter = nextUnlocked,
                updatedAtMillis = nowMs
            )
        }
    }

    private fun handleMissingAudio(
        bookId: String,
        positionMs: Long,
        trigger: ListeningTriggerSource
    ) {
        hasLoadedAudio = false
        val nowMs = System.currentTimeMillis()
        val safePos = positionMs.coerceAtLeast(0L)
        missingAudioBookId = bookId
        lastErrorMessage = "Audio file could not be opened. Link it again to continue listening."
        publishSessionExtras()

        val event = ListeningEventEntity(
            id = UUID.randomUUID().toString(),
            bookId = bookId,
            eventType = ListeningEventType.AUDIO_MISSING.name,
            fromPositionMs = safePos,
            toPositionMs = safePos,
            timestampMs = nowMs,
            triggerSource = trigger.name
        )
        enqueueWrite { repo ->
            repo.markBookAudioMissing(bookId, nowMs)
            repo.recordListeningEvent(event)
        }
    }

    private fun isMissingOrUnreadableAudioError(error: PlaybackException): Boolean {
        if (
            error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NO_PERMISSION
        ) {
            return true
        }
        return hasMissingOrPermissionCause(error.cause)
    }

    private fun hasMissingOrPermissionCause(rootCause: Throwable?): Boolean {
        var cause: Throwable? = rootCause
        var depth = 0
        while (cause != null && depth < 5) {
            if (cause is FileNotFoundException || cause is SecurityException) {
                return true
            }
            cause = cause.cause
            depth += 1
        }
        return false
    }

    private fun isTrustedInternalController(controller: MediaSession.ControllerInfo): Boolean {
        return controller.packageName == packageName && controller.uid == Process.myUid()
    }

    private fun publishSessionExtras() {
        val extras = Bundle().apply {
            // format: send empty string when cleared so IPC bundles distinguish cleared from omitted
            putString(EXTRA_BOOK_ID, activeBookId.orEmpty())
            lastErrorMessage?.let { putString(EXTRA_ERROR_MESSAGE, it) }
            missingAudioBookId?.let { putString(EXTRA_MISSING_AUDIO_BOOK_ID, it) }
        }
        mediaLibrarySession?.setSessionExtras(extras)
    }

    private fun resolveTriggerFromCurrentController(): ListeningTriggerSource {
        val session = mediaLibrarySession ?: return ListeningTriggerSource.UI
        val info = session.controllerForCurrentRequest ?: return ListeningTriggerSource.UI
        if (isTrustedInternalController(info)) return ListeningTriggerSource.UI
        if (session.isMediaNotificationController(info)) return ListeningTriggerSource.NOTIFICATION
        if (info.packageName.contains("bluetooth", ignoreCase = true)) {
            return ListeningTriggerSource.BLUETOOTH
        }
        return ListeningTriggerSource.NOTIFICATION
    }

    private fun consumeSeekTrigger(): ListeningTriggerSource? {
        val trigger = pendingSeekTriggerSource
        pendingSeekTriggerSource = null
        return trigger
    }

    private fun consumePlayPauseTrigger(): ListeningTriggerSource? {
        val trigger = pendingPlayPauseTriggerSource
        pendingPlayPauseTriggerSource = null
        return trigger
    }
}
