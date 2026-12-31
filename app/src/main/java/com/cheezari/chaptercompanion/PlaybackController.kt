package com.cheezari.chaptercompanion

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val POSITION_POLL_INTERVAL_MS = 500L

data class PlaybackUiState(
    val activeBookId: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f,
    val errorMessage: String? = null,
    val missingAudioBookId: String? = null
)

private data class PendingLoadRequest(
    val bookId: String,
    val startPositionMs: Long,
    val speed: Float,
    val autoPlay: Boolean
)

private data class PendingSummarySync(
    val bookId: String,
    val syncSummariesWithPlayback: Boolean? = null,
    val highestUnlockedChapter: Int? = null,
    val summaryChapterOffset: Int? = null
)

class PlaybackController(context: Context) {
    private val appContext: Context = context.applicationContext ?: context
    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()
    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private var controllerScope: CoroutineScope? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pollJob: Job? = null

    private var pendingSettings: AppPreferencesState? = null
    private var pendingLoad: PendingLoadRequest? = null
    private var pendingClearBookId: String? = null
    private val pendingSummarySyncUpdates = LinkedHashMap<String, PendingSummarySync>()

    private val controllerListener = object : MediaController.Listener {
        override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
            syncExtras(extras)
        }

        override fun onDisconnected(controller: MediaController) {
            stopPositionPolling()
            try {
                controller.removeListener(playerListener)
            } catch (_: Throwable) {
            }
            mediaController = null
            _isConnected.value = false
            // guard: clear controllerFuture so a later connect() can rebind after service teardown
            controllerFuture = null
            _state.update { it.copy(isPlaying = false, isBuffering = false) }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val controller = mediaController
            _state.update {
                it.copy(
                    isPlaying = isPlaying,
                    positionMs = controller?.currentPosition?.coerceAtLeast(0L) ?: it.positionMs,
                    durationMs = controller?.safeDurationMs() ?: it.durationMs
                )
            }
            if (isPlaying) {
                startPositionPolling()
            } else {
                stopPositionPolling()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val controller = mediaController
            _state.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    positionMs = controller?.currentPosition?.coerceAtLeast(0L) ?: it.positionMs,
                    durationMs = controller?.safeDurationMs() ?: it.durationMs
                )
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            _state.update { it.copy(speed = snapListeningSpeed(playbackParameters.speed)) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val controller = mediaController
            _state.update {
                it.copy(
                    activeBookId = mediaItem?.mediaId ?: it.activeBookId,
                    positionMs = controller?.currentPosition?.coerceAtLeast(0L) ?: it.positionMs,
                    durationMs = controller?.safeDurationMs() ?: it.durationMs
                )
            }
        }
    }

    fun connect() {
        if (mediaController != null || controllerFuture != null) return
        // guard: JVM unit tests cannot bind an Android MediaLibraryService
        try {
            val executor = ContextCompat.getMainExecutor(appContext) ?: return
            val sessionToken = SessionToken(
                appContext,
                ComponentName(appContext, PlaybackService::class.java)
            )
            val future = MediaController.Builder(appContext, sessionToken)
                .setListener(controllerListener)
                .buildAsync()
            controllerFuture = future
            future.addListener(
                {
                    if (controllerFuture !== future) {
                        releaseFutureSafely(future)
                        return@addListener
                    }
                    val controller = try {
                        future.get()
                    } catch (_: Throwable) {
                        controllerFuture = null
                        return@addListener
                    }
                    mediaController = controller
                    controller.addListener(playerListener)
                    syncFromController(controller)
                    flushPendingCommands(controller)
                    _isConnected.value = true
                },
                executor
            )
        } catch (_: Throwable) {
            controllerFuture = null
        }
    }

    fun release() {
        stopPositionPolling()
        pendingLoad = null
        pendingClearBookId = null
        pendingSummarySyncUpdates.clear()
        _isConnected.value = false
        val controller = mediaController
        mediaController = null
        try {
            controller?.removeListener(playerListener)
        } catch (_: Throwable) {
        }
        val future = controllerFuture
        controllerFuture = null
        if (future != null) {
            releaseFutureSafely(future)
        } else if (controller != null) {
            try {
                controller.release()
            } catch (_: Throwable) {
            }
        }
        _state.update { it.copy(isPlaying = false, isBuffering = false) }
    }

    fun loadAndPlay(
        book: SavedBookRecord,
        startPositionMs: Long,
        speed: Float,
        autoPlay: Boolean
    ) {
        val safeStartMs = startPositionMs.coerceAtLeast(0L)
        val snappedSpeed = snapListeningSpeed(speed)
        _state.update {
            it.copy(
                activeBookId = book.id,
                positionMs = safeStartMs,
                speed = snappedSpeed,
                errorMessage = null,
                missingAudioBookId = null
            )
        }

        val request = PendingLoadRequest(
            bookId = book.id,
            startPositionMs = safeStartMs,
            speed = snappedSpeed,
            autoPlay = autoPlay
        )
        if (pendingClearBookId == book.id) {
            pendingClearBookId = null
        }
        val controller = mediaController
        if (controller == null) {
            pendingLoad = request
            connect()
            return
        }
        sendLoadBookCommand(controller, request)
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        when {
            // order: check STATE_ENDED first because ExoPlayer keeps playWhenReady true at end of track
            controller.playbackState == Player.STATE_ENDED -> {
                controller.seekTo(0L)
                controller.play()
            }
            controller.isPlaying || controller.playWhenReady -> {
                controller.pause()
            }
            else -> {
                if (controller.playbackState == Player.STATE_IDLE && controller.currentMediaItem != null) {
                    controller.prepare()
                }
                controller.play()
            }
        }
    }

    fun pause() {
        mediaController?.pause()
    }

    fun stopAndClearIfActive(bookId: String) {
        if (pendingLoad?.bookId == bookId) {
            pendingLoad = null
        }
        pendingSummarySyncUpdates.remove(bookId)
        if (_state.value.activeBookId == bookId) {
            stopPositionPolling()
            _state.update {
                it.copy(
                    activeBookId = null,
                    isPlaying = false,
                    isBuffering = false,
                    positionMs = 0L,
                    durationMs = 0L,
                    errorMessage = null,
                    missingAudioBookId = null
                )
            }
        }
        val controller = mediaController
        if (controller == null) {
            pendingClearBookId = bookId
            return
        }
        sendClearBookCommand(controller, bookId)
    }

    fun seekTo(positionMs: Long, trigger: ListeningTriggerSource) {
        val safePos = positionMs.coerceAtLeast(0L)
        _state.update { it.copy(positionMs = safePos) }
        val controller = mediaController ?: return
        val args = Bundle().apply {
            putLong(EXTRA_POSITION_MS, safePos)
            putString(EXTRA_TRIGGER_SOURCE, trigger.name)
        }
        controller.sendCustomCommand(SessionCommand(CMD_SEEK_WITH_TRIGGER, Bundle.EMPTY), args)
    }

    fun setSpeed(speed: Float) {
        val snapped = snapListeningSpeed(speed)
        _state.update { it.copy(speed = snapped) }
        mediaController?.setPlaybackSpeed(snapped)
    }

    fun applySettings(settings: AppPreferencesState) {
        pendingSettings = settings
        val controller = mediaController ?: return
        sendSettingsCommand(controller, settings)
    }

    fun updateSummarySyncState(
        bookId: String,
        syncSummariesWithPlayback: Boolean? = null,
        highestUnlockedChapter: Int? = null,
        summaryChapterOffset: Int? = null
    ) {
        if (syncSummariesWithPlayback == null && highestUnlockedChapter == null && summaryChapterOffset == null) return
        val controller = mediaController
        val clampedOffset = summaryChapterOffset?.let { clampSummaryChapterOffset(it) }
        if (controller == null) {
            // guard: retain updates by bookId even with no pending load so reconnecting flushes them
            val current = pendingSummarySyncUpdates[bookId]
            pendingSummarySyncUpdates[bookId] = PendingSummarySync(
                bookId = bookId,
                syncSummariesWithPlayback = syncSummariesWithPlayback ?: current?.syncSummariesWithPlayback,
                highestUnlockedChapter = highestUnlockedChapter?.coerceAtLeast(0)
                    ?: current?.highestUnlockedChapter,
                summaryChapterOffset = clampedOffset ?: current?.summaryChapterOffset
            )
            return
        }
        sendSummarySyncCommand(
            controller = controller,
            update = PendingSummarySync(
                bookId = bookId,
                syncSummariesWithPlayback = syncSummariesWithPlayback,
                highestUnlockedChapter = highestUnlockedChapter?.coerceAtLeast(0),
                summaryChapterOffset = clampedOffset
            )
        )
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null, missingAudioBookId = null) }
        val controller = mediaController ?: return
        controller.sendCustomCommand(SessionCommand(CMD_CLEAR_ERROR, Bundle.EMPTY), Bundle.EMPTY)
    }

    private fun flushPendingCommands(controller: MediaController) {
        pendingSettings?.let { sendSettingsCommand(controller, it) }
        val clearBookId = pendingClearBookId
        pendingClearBookId = null
        if (clearBookId != null) {
            // order: clear a deleted book before running any later queued load
            sendClearBookCommand(controller, clearBookId)
        }
        val load = pendingLoad
        pendingLoad = null
        val summaryUpdates = pendingSummarySyncUpdates.values.toList()
        pendingSummarySyncUpdates.clear()
        if (load != null) {
            // order: restore activeBookId before marking connected so restored screens do not send a paused duplicate load
            _state.update {
                it.copy(
                    activeBookId = load.bookId,
                    errorMessage = null,
                    missingAudioBookId = null
                )
            }
            sendLoadBookCommand(controller, load)
        }
        summaryUpdates.forEach { update ->
            // order: apply queued summary-sync edits after any pending book load command
            sendSummarySyncCommand(controller, update)
        }
    }

    private fun sendSummarySyncCommand(controller: MediaController, update: PendingSummarySync) {
        val args = Bundle().apply {
            putString(EXTRA_BOOK_ID, update.bookId)
            update.syncSummariesWithPlayback?.let {
                putBoolean(EXTRA_SYNC_SUMMARIES_WITH_PLAYBACK, it)
            }
            update.highestUnlockedChapter?.let {
                putInt(EXTRA_HIGHEST_UNLOCKED_CHAPTER, it.coerceAtLeast(0))
            }
            update.summaryChapterOffset?.let {
                putInt(EXTRA_SUMMARY_CHAPTER_OFFSET, clampSummaryChapterOffset(it))
            }
        }
        controller.sendCustomCommand(SessionCommand(CMD_UPDATE_SUMMARY_SYNC, Bundle.EMPTY), args)
    }

    private fun sendClearBookCommand(controller: MediaController, bookId: String) {
        val args = Bundle().apply {
            putString(EXTRA_BOOK_ID, bookId)
        }
        controller.sendCustomCommand(SessionCommand(CMD_CLEAR_BOOK, Bundle.EMPTY), args)
    }

    private fun sendLoadBookCommand(controller: MediaController, request: PendingLoadRequest) {
        val args = Bundle().apply {
            putString(EXTRA_BOOK_ID, request.bookId)
            putLong(EXTRA_START_POSITION_MS, request.startPositionMs)
            putFloat(EXTRA_SPEED, request.speed)
            putBoolean(EXTRA_AUTO_PLAY, request.autoPlay)
            pendingSettings?.let { putSettingsExtras(this, it) }
        }
        controller.sendCustomCommand(SessionCommand(CMD_LOAD_BOOK, Bundle.EMPTY), args)
    }

    private fun sendSettingsCommand(controller: MediaController, settings: AppPreferencesState) {
        val args = Bundle().apply {
            putSettingsExtras(this, settings)
        }
        controller.sendCustomCommand(SessionCommand(CMD_APPLY_SETTINGS, Bundle.EMPTY), args)
    }

    private fun putSettingsExtras(bundle: Bundle, settings: AppPreferencesState) {
        bundle.putBoolean(EXTRA_SKIP_SILENCE, settings.skipSilenceEnabled)
        bundle.putInt(EXTRA_VOLUME_BOOST_DB, clampVolumeBoostDb(settings.volumeBoostDb))
        bundle.putInt(EXTRA_JUMP_SECONDS, normalizeJumpSeconds(settings.jumpSeconds))
        bundle.putInt(EXTRA_AUTO_REWIND_SECONDS, clampAutoRewindSeconds(settings.autoRewindSeconds))
    }

    private fun syncFromController(controller: MediaController) {
        val extras = controller.sessionExtras
        val resolvedBookId = if (extras.containsKey(EXTRA_BOOK_ID)) {
            extras.getString(EXTRA_BOOK_ID)?.takeIf { it.isNotBlank() }
        } else {
            controller.currentMediaItem?.mediaId ?: _state.value.activeBookId
        }
        _state.update {
            it.copy(
                activeBookId = resolvedBookId,
                isPlaying = controller.isPlaying,
                isBuffering = controller.playbackState == Player.STATE_BUFFERING,
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = controller.safeDurationMs(),
                speed = snapListeningSpeed(controller.playbackParameters.speed),
                errorMessage = extras.getString(EXTRA_ERROR_MESSAGE),
                missingAudioBookId = extras.getString(EXTRA_MISSING_AUDIO_BOOK_ID)
            )
        }
        if (controller.isPlaying) {
            startPositionPolling()
        } else {
            stopPositionPolling()
        }
    }

    private fun syncExtras(extras: Bundle) {
        val hasBookKey = extras.containsKey(EXTRA_BOOK_ID)
        val bookId = if (hasBookKey) {
            extras.getString(EXTRA_BOOK_ID)?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val errorMessage = extras.getString(EXTRA_ERROR_MESSAGE)
        val missingBookId = extras.getString(EXTRA_MISSING_AUDIO_BOOK_ID)
        if (hasBookKey && bookId == null) {
            stopPositionPolling()
        }
        _state.update {
            val nextBookId = if (hasBookKey) bookId else it.activeBookId
            if (hasBookKey && bookId == null) {
                it.copy(
                    activeBookId = null,
                    isPlaying = false,
                    isBuffering = false,
                    positionMs = 0L,
                    durationMs = 0L,
                    errorMessage = errorMessage,
                    missingAudioBookId = missingBookId
                )
            } else {
                it.copy(
                    activeBookId = nextBookId,
                    errorMessage = errorMessage,
                    missingAudioBookId = missingBookId
                )
            }
        }
    }

    private fun startPositionPolling() {
        if (pollJob?.isActive == true) return
        val scope = controllerScope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            .also { controllerScope = it }
        pollJob = scope.launch {
            while (isActive) {
                val controller = mediaController ?: break
                if (!controller.isPlaying) break
                _state.update {
                    it.copy(
                        positionMs = controller.currentPosition.coerceAtLeast(0L),
                        durationMs = controller.safeDurationMs()
                    )
                }
                delay(POSITION_POLL_INTERVAL_MS)
            }
        }
    }

    private fun stopPositionPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    private fun releaseFutureSafely(future: ListenableFuture<MediaController>) {
        try {
            MediaController.releaseFuture(future)
        } catch (_: Throwable) {
        }
    }

    private fun MediaController.safeDurationMs(): Long {
        return duration.takeIf { it != C.TIME_UNSET && it >= 0L } ?: 0L
    }
}
