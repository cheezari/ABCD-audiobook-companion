package com.cheezari.chaptercompanion

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class LibraryPartition(
    val heroBook: SavedBookRecord?,
    val playableBooks: List<SavedBookRecord>,
    val savedSummaryBooks: List<SavedBookRecord>,
    val readBooks: List<SavedBookRecord>
)

fun computeBookProgressFraction(book: SavedBookRecord): Float {
    if (book.isRead) return 1f
    val total = book.totalDurationSeconds
    if (book.audioState == AUDIO_STATE_PLAYABLE && total != null && total.isFinite() && total > 0.0) {
        return (book.currentPositionMs / (total * 1_000.0)).toFloat().coerceIn(0f, 1f)
    }
    if (book.chapters.isNotEmpty()) {
        return (book.lastListenedChapter.coerceAtLeast(1).toFloat() / book.chapters.size.toFloat()).coerceIn(0f, 1f)
    }
    return 0f
}

fun partitionLibraryBooks(
    books: List<SavedBookRecord>,
    query: String,
    filter: LibraryFilterOption,
    sort: LibrarySortOption,
    currentBookId: String? = null
): LibraryPartition {
    val normalized = query.trim().lowercase(Locale.ROOT)
    val matched = if (normalized.isEmpty()) {
        books
    } else {
        books.filter {
            it.title.lowercase(Locale.ROOT).contains(normalized) ||
                it.author.lowercase(Locale.ROOT).contains(normalized)
        }
    }
    val sorted = when (sort) {
        LibrarySortOption.RECENT -> matched.sortedByDescending { it.updatedAtMillis }
        LibrarySortOption.TITLE -> matched.sortedBy { it.title.trim().lowercase(Locale.ROOT) }
        LibrarySortOption.AUTHOR -> matched.sortedWith(
            compareBy<SavedBookRecord> { it.author.isBlank() }
                .thenBy { it.author.trim().lowercase(Locale.ROOT) }
                .thenBy { it.title.trim().lowercase(Locale.ROOT) }
        )
        LibrarySortOption.PROGRESS -> matched.sortedWith(
            compareByDescending<SavedBookRecord> { computeBookProgressFraction(it) }
                .thenByDescending { it.updatedAtMillis }
        )
    }
    val unreadPlayable = sorted.filter { !it.isRead && it.audioState == AUDIO_STATE_PLAYABLE }
    val unreadSummaries = sorted.filter { !it.isRead && it.audioState != AUDIO_STATE_PLAYABLE }
    val read = sorted.filter { it.isRead }

    val heroBook = if (normalized.isEmpty() && filter == LibraryFilterOption.ALL) {
        currentBookId?.let { id -> unreadPlayable.firstOrNull { it.id == id } }
            ?: unreadPlayable.maxByOrNull { it.updatedAtMillis }
            ?: unreadSummaries.maxByOrNull { it.updatedAtMillis }
    } else {
        null
    }
    val remainingPlayable = if (heroBook != null) unreadPlayable.filterNot { it.id == heroBook.id } else unreadPlayable
    val remainingSummaries = if (heroBook != null) unreadSummaries.filterNot { it.id == heroBook.id } else unreadSummaries

    return when (filter) {
        LibraryFilterOption.ALL -> LibraryPartition(
            heroBook = heroBook,
            playableBooks = remainingPlayable,
            savedSummaryBooks = remainingSummaries,
            readBooks = read
        )
        LibraryFilterOption.BOOKS -> LibraryPartition(
            heroBook = null,
            playableBooks = unreadPlayable,
            savedSummaryBooks = emptyList(),
            readBooks = emptyList()
        )
        LibraryFilterOption.SAVED_SUMMARIES -> LibraryPartition(
            heroBook = null,
            playableBooks = emptyList(),
            savedSummaryBooks = unreadSummaries,
            readBooks = emptyList()
        )
        LibraryFilterOption.READ -> LibraryPartition(
            heroBook = null,
            playableBooks = emptyList(),
            savedSummaryBooks = emptyList(),
            readBooks = read
        )
    }
}

internal fun resolveLibraryAudioStatusLabel(book: SavedBookRecord): String? {
    if (book.audioState != AUDIO_STATE_SUMMARY_ONLY) return null
    return if (book.sourceFileName.isNotBlank()) "File missing" else "Summary only"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    books: List<SavedBookRecord>,
    currentBookId: String?,
    defaultListeningSpeed: Float,
    matchCoverAccent: Boolean,
    libraryFilter: LibraryFilterOption,
    librarySort: LibrarySortOption,
    isBusy: Boolean,
    openLibraryCoverPicker: OpenLibraryCoverPickerState?,
    onFilterChanged: (LibraryFilterOption) -> Unit,
    onSortChanged: (LibrarySortOption) -> Unit,
    onOpenBook: (String) -> Unit,
    onPlayBook: (String) -> Unit,
    onOpenChapterInjector: (String?) -> Unit,
    onOpenSettings: () -> Unit,
    onAddFromAudiobookFile: () -> Unit,
    onAddManualBook: (title: String, author: String) -> Unit,
    onPreviewBookAccent: (bookId: String, customAccentColor: Int?, accentIntensity: Float) -> Unit,
    onCommitBookAccent: (bookId: String, customAccentColor: Int?, accentIntensity: Float) -> Unit,
    onUpdateBookMetadata: (bookId: String, title: String, author: String, customAccentColor: Int?, accentIntensity: Float) -> Unit,
    onPickBookCover: (bookId: String) -> Unit,
    onPasteBookCover: (bookId: String) -> Unit,
    onFetchBookCover: (bookId: String, title: String, author: String) -> Unit,
    onSelectOpenLibraryCover: (bookId: String, candidate: OpenLibraryCoverCandidate) -> Unit,
    onDismissOpenLibraryChoices: () -> Unit,
    onResetBookCover: (bookId: String) -> Unit,
    onRescanBookMetadata: (bookId: String) -> Unit,
    onToggleBookRead: (bookId: String, isRead: Boolean) -> Unit,
    onDeleteBook: (String) -> Unit,
    snackbarHost: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var searchActive by remember { mutableStateOf(false) }
    var showAddSheet by remember { mutableStateOf(false) }
    var showManualForm by remember { mutableStateOf(false) }
    var manualTitle by remember { mutableStateOf("") }
    var manualAuthor by remember { mutableStateOf("") }

    var actionBook by remember { mutableStateOf<SavedBookRecord?>(null) }
    var editingBookId by remember { mutableStateOf<String?>(null) }
    var confirmDeleteBook by remember { mutableStateOf<SavedBookRecord?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }

    val partition = remember(books, searchQuery, libraryFilter, librarySort, currentBookId) {
        partitionLibraryBooks(
            books = books,
            query = searchQuery,
            filter = libraryFilter,
            sort = librarySort,
            currentBookId = currentBookId
        )
    }
    val heroBook = partition.heroBook
    val hasMatches = heroBook != null ||
        partition.playableBooks.isNotEmpty() ||
        partition.savedSummaryBooks.isNotEmpty() ||
        partition.readBooks.isNotEmpty()

    val heroCoverSeed = rememberBookCoverSeedColor(heroBook, matchCoverAccent)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = snackbarHost,
        topBar = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                if (books.isNotEmpty() || searchActive) {
                    AnimatedContent(
                        targetState = searchActive,
                        transitionSpec = {
                            (fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.97f)) togetherWith
                                (fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.97f))
                        },
                        label = "library_search_toggle",
                        modifier = Modifier.weight(1f)
                    ) { isSearching ->
                        if (isSearching) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search books") },
                                singleLine = true,
                                shape = CircleShape,
                                leadingIcon = {
                                    Icon(Icons.Rounded.Search, contentDescription = null)
                                },
                                trailingIcon = {
                                    BouncyIconButton(
                                        onClick = {
                                            searchQuery = ""
                                            searchActive = false
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Close search")
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Surface(
                                onClick = { searchActive = true },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                ) {
                                    Icon(Icons.Rounded.Search, contentDescription = null)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = "Search books",
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Library",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { heading() }
                    )
                }

                BouncyIconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Open Settings"
                    )
                }
            }
        },
        floatingActionButton = {
            val fabInteraction = remember { MutableInteractionSource() }
            ExtendedFloatingActionButton(
                onClick = {
                    showManualForm = false
                    manualTitle = ""
                    manualAuthor = ""
                    showAddSheet = true
                },
                interactionSource = fabInteraction,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Add") },
                modifier = Modifier.bouncyPress(interactionSource = fabInteraction, pressedScale = 0.92f)
            )
        }
    ) { innerPadding ->
        if (books.isEmpty()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 28.dp)
            ) {
                ShapedBadge(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(24.dp),
                    size = 76.dp
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                        contentDescription = null,
                        modifier = Modifier.size(38.dp)
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "Your Library is quiet",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Add an audiobook to read spoiler-safe summaries and track chapter lengths. No audio stays in cache.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(24.dp))
                BouncyPrimaryButton(
                    text = "From Audiobook File",
                    icon = Icons.Rounded.FolderOpen,
                    enabled = !isBusy,
                    onClick = onAddFromAudiobookFile,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                BouncyTonalButton(
                    text = "Add Book Manually",
                    icon = Icons.Rounded.EditNote,
                    enabled = !isBusy,
                    onClick = {
                        showManualForm = true
                        showAddSheet = true
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = innerPadding.calculateTopPadding() + 4.dp,
                    bottom = innerPadding.calculateBottomPadding() + 92.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "filter_sort") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState())
                        ) {
                            LibraryFilterOption.entries.forEach { option ->
                                FilterChip(
                                    selected = libraryFilter == option,
                                    onClick = { onFilterChanged(option) },
                                    label = { Text(option.label, maxLines = 1) }
                                )
                            }
                        }

                        Box {
                            AssistChip(
                                onClick = { showSortMenu = true },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                label = { Text(librarySort.label, maxLines = 1) }
                            )
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                LibrarySortOption.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.label) },
                                        trailingIcon = if (librarySort == option) {
                                            { Icon(Icons.Rounded.Check, contentDescription = null) }
                                        } else {
                                            null
                                        },
                                        onClick = {
                                            showSortMenu = false
                                            onSortChanged(option)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (heroBook != null) {
                    item(key = "hero_${heroBook.id}") {
                        Box(modifier = Modifier.animateItem()) {
                            SwipeableLibraryItem(
                                book = heroBook,
                                shape = RoundedCornerShape(28.dp),
                                onToggleRead = { onToggleBookRead(heroBook.id, true) },
                                onRequestDelete = { confirmDeleteBook = heroBook }
                            ) {
                                CoverTheme(
                                    coverAccentColor = heroCoverSeed,
                                    enabled = matchCoverAccent,
                                    intensity = heroBook.accentIntensity
                                ) {
                                    LibraryHeroCard(
                                        book = heroBook,
                                        effectiveSpeed = resolveEffectiveSpeed(
                                            heroBook.listeningSpeedOverride,
                                            defaultListeningSpeed
                                        ),
                                        onClick = {
                                            if (heroBook.audioState == AUDIO_STATE_PLAYABLE) {
                                                onPlayBook(heroBook.id)
                                            } else {
                                                onOpenBook(heroBook.id)
                                            }
                                        },
                                        onLongClick = { actionBook = heroBook }
                                    )
                                }
                            }
                        }
                    }
                }

                if (partition.playableBooks.isNotEmpty()) {
                    item(key = "books_header") {
                        Text(
                            text = "Books (${partition.playableBooks.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .animateItem()
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .semantics { heading() }
                        )
                    }

                    item(key = "books_group") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.animateItem()
                        ) {
                            partition.playableBooks.forEachIndexed { index, book ->
                                val shape = segmentedShape(index = index, count = partition.playableBooks.size)
                                SwipeableLibraryItem(
                                    book = book,
                                    shape = shape,
                                    onToggleRead = { onToggleBookRead(book.id, true) },
                                    onRequestDelete = { confirmDeleteBook = book }
                                ) {
                                    LibraryBookRow(
                                        book = book,
                                        effectiveSpeed = resolveEffectiveSpeed(
                                            book.listeningSpeedOverride,
                                            defaultListeningSpeed
                                        ),
                                        shape = shape,
                                        onClick = { onPlayBook(book.id) },
                                        onLongClick = { actionBook = book },
                                        onMoreClick = { actionBook = book }
                                    )
                                }
                            }
                        }
                    }
                }

                if (partition.savedSummaryBooks.isNotEmpty()) {
                    item(key = "summaries_header") {
                        Text(
                            text = "Summaries (${partition.savedSummaryBooks.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .animateItem()
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .semantics { heading() }
                        )
                    }

                    item(key = "summaries_group") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.animateItem()
                        ) {
                            partition.savedSummaryBooks.forEachIndexed { index, book ->
                                val shape = segmentedShape(index = index, count = partition.savedSummaryBooks.size)
                                SwipeableLibraryItem(
                                    book = book,
                                    shape = shape,
                                    onToggleRead = { onToggleBookRead(book.id, true) },
                                    onRequestDelete = { confirmDeleteBook = book }
                                ) {
                                    LibraryBookRow(
                                        book = book,
                                        effectiveSpeed = resolveEffectiveSpeed(
                                            book.listeningSpeedOverride,
                                            defaultListeningSpeed
                                        ),
                                        shape = shape,
                                        onClick = { onOpenBook(book.id) },
                                        onLongClick = { actionBook = book },
                                        onMoreClick = { actionBook = book }
                                    )
                                }
                            }
                        }
                    }
                }

                if (partition.readBooks.isNotEmpty()) {
                    item(key = "read_header") {
                        Text(
                            text = "Read (${partition.readBooks.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .animateItem()
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .semantics { heading() }
                        )
                    }

                    item(key = "read_group") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.animateItem()
                        ) {
                            partition.readBooks.forEachIndexed { index, book ->
                                val shape = segmentedShape(index = index, count = partition.readBooks.size)
                                SwipeableLibraryItem(
                                    book = book,
                                    shape = shape,
                                    onToggleRead = { onToggleBookRead(book.id, false) },
                                    onRequestDelete = { confirmDeleteBook = book }
                                ) {
                                    LibraryBookRow(
                                        book = book,
                                        effectiveSpeed = resolveEffectiveSpeed(
                                            book.listeningSpeedOverride,
                                            defaultListeningSpeed
                                        ),
                                        shape = shape,
                                        onClick = {
                                            if (book.audioState == AUDIO_STATE_PLAYABLE) {
                                                onPlayBook(book.id)
                                            } else {
                                                onOpenBook(book.id)
                                            }
                                        },
                                        onLongClick = { actionBook = book },
                                        onMoreClick = { actionBook = book }
                                    )
                                }
                            }
                        }
                    }
                }

                if (!hasMatches) {
                    item(key = "no_results") {
                        Text(
                            text = if (searchQuery.isNotBlank()) "No matching books found." else "No books in this view.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .animateItem()
                                .padding(16.dp)
                        )
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = if (showManualForm) "Add Book Manually" else "Add Book",
                    style = MaterialTheme.typography.headlineSmall
                )

                if (!showManualForm) {
                    Text(
                        text = "Reads title, cover, total length, and chapters directly. Keeps zero audio in cache.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    BouncyPrimaryButton(
                        text = "From Audiobook File",
                        icon = Icons.Rounded.FolderOpen,
                        enabled = !isBusy,
                        onClick = {
                            showAddSheet = false
                            onAddFromAudiobookFile()
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    BouncyTonalButton(
                        text = "Enter Manually",
                        icon = Icons.Rounded.EditNote,
                        enabled = !isBusy,
                        onClick = { showManualForm = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = manualTitle,
                        onValueChange = { manualTitle = it },
                        label = { Text("Book Title") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = manualAuthor,
                        onValueChange = { manualAuthor = it },
                        label = { Text("Author (Optional)") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                    BouncyPrimaryButton(
                        text = "Save Book",
                        enabled = manualTitle.isNotBlank() && !isBusy,
                        onClick = {
                            val title = manualTitle.trim()
                            val author = manualAuthor.trim()
                            showAddSheet = false
                            onAddManualBook(title, author)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    actionBook?.let { target ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { actionBook = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                ) {
                    BookCoverThumbnail(
                        coverPath = target.coverFilePath,
                        refreshKey = target.updatedAtMillis,
                        size = 48.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = target.title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (target.author.isNotBlank()) {
                            Text(
                                text = target.author,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (target.audioState == AUDIO_STATE_PLAYABLE) {
                    IslandRow(
                        title = "Play",
                        leading = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                        onClick = {
                            actionBook = null
                            onPlayBook(target.id)
                        }
                    )
                }

                IslandRow(
                    title = "Edit Title & Author",
                    leading = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    onClick = {
                        editingBookId = target.id
                        actionBook = null
                    }
                )
                IslandRow(
                    title = "Scan Audio Metadata",
                    summary = { Text("Pull length and chapters without caching audio") },
                    leading = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                    onClick = {
                        actionBook = null
                        onRescanBookMetadata(target.id)
                    }
                )
                IslandRow(
                    title = "Open in Chapter Injector",
                    summary = { Text("Add missing chapters with lossless copy") },
                    leading = { Icon(Icons.Rounded.GraphicEq, contentDescription = null) },
                    onClick = {
                        actionBook = null
                        onOpenChapterInjector(target.id)
                    }
                )
                IslandRow(
                    title = if (target.isRead) "Mark as Unread" else "Mark as Read",
                    leading = {
                        Icon(
                            imageVector = if (target.isRead) {
                                Icons.AutoMirrored.Rounded.Undo
                            } else {
                                Icons.Rounded.DoneAll
                            },
                            contentDescription = null
                        )
                    },
                    onClick = {
                        actionBook = null
                        onToggleBookRead(target.id, !target.isRead)
                    }
                )
                IslandRow(
                    title = "Remove Book",
                    leading = {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    onClick = {
                        confirmDeleteBook = target
                        actionBook = null
                    }
                )
            }
        }
    }

    editingBookId?.let { targetId ->
        val target = books.firstOrNull { it.id == targetId }
        if (target == null) {
            editingBookId = null
        } else {
            EditBookDetailsSheet(
                book = target,
                isBusy = isBusy,
                openLibraryChoices = openLibraryCoverPicker
                    ?.takeIf { it.bookId == target.id }
                    ?.candidates
                    .orEmpty(),
                onPickCover = { onPickBookCover(target.id) },
                onPasteCover = { onPasteBookCover(target.id) },
                onFetchCover = { title, author -> onFetchBookCover(target.id, title, author) },
                onSelectOpenLibraryCover = { candidate -> onSelectOpenLibraryCover(target.id, candidate) },
                onDismissOpenLibraryChoices = onDismissOpenLibraryChoices,
                onResetCover = { onResetBookCover(target.id) },
                onPreviewAccent = { accent, intensity -> onPreviewBookAccent(target.id, accent, intensity) },
                onCommitAccent = { accent, intensity -> onCommitBookAccent(target.id, accent, intensity) },
                onSave = { title, author, customAccentColor, accentIntensity ->
                    onUpdateBookMetadata(target.id, title, author, customAccentColor, accentIntensity)
                    editingBookId = null
                },
                onDismiss = { editingBookId = null }
            )
        }
    }

    confirmDeleteBook?.let { target ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { confirmDeleteBook = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = "Remove Book?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = "This removes saved summaries, cover thumbnail, and bookmark progress from ABCD. Your original audio file is untouched.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { confirmDeleteBook = null },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            onDeleteBook(target.id)
                            confirmDeleteBook = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text("Remove")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableLibraryItem(
    book: SavedBookRecord,
    shape: Shape,
    onToggleRead: () -> Unit,
    onRequestDelete: () -> Unit,
    content: @Composable () -> Unit
) {
    // guard: key by id and read flag so moving sections never reuses a dismissed swipe state
    key(book.id, book.isRead) {
        val scope = rememberCoroutineScope()
        val dismissState = rememberSwipeToDismissBoxState(
            positionalThreshold = { totalDistance -> totalDistance * 0.30f }
        )

        SwipeToDismissBox(
            state = dismissState,
            enableDismissFromStartToEnd = true,
            enableDismissFromEndToStart = true,
            onDismiss = { direction ->
                when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> onToggleRead()
                    SwipeToDismissBoxValue.EndToStart -> onRequestDelete()
                    SwipeToDismissBoxValue.Settled -> Unit
                }
                scope.launch { dismissState.reset() }
            },
            backgroundContent = {
                val direction = dismissState.dismissDirection
                val isStartToEnd = direction == SwipeToDismissBoxValue.StartToEnd
                val isEndToStart = direction == SwipeToDismissBoxValue.EndToStart
                val bgColor = when {
                    isStartToEnd -> MaterialTheme.colorScheme.secondaryContainer
                    isEndToStart -> MaterialTheme.colorScheme.errorContainer
                    else -> Color.Transparent
                }
                val contentColor = when {
                    isStartToEnd -> MaterialTheme.colorScheme.onSecondaryContainer
                    isEndToStart -> MaterialTheme.colorScheme.onErrorContainer
                    else -> Color.Transparent
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(shape)
                        .background(bgColor)
                        .padding(horizontal = 20.dp)
                ) {
                    if (isStartToEnd) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.align(Alignment.CenterStart)
                        ) {
                            Icon(
                                imageVector = if (book.isRead) {
                                    Icons.AutoMirrored.Rounded.Undo
                                } else {
                                    Icons.Rounded.DoneAll
                                },
                                contentDescription = null,
                                tint = contentColor
                            )
                            Text(
                                text = if (book.isRead) "Unread" else "Mark Read",
                                style = MaterialTheme.typography.labelLarge,
                                color = contentColor
                            )
                        }
                    } else if (isEndToStart) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.align(Alignment.CenterEnd)
                        ) {
                            Text(
                                text = "Delete",
                                style = MaterialTheme.typography.labelLarge,
                                color = contentColor
                            )
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = null,
                                tint = contentColor
                            )
                        }
                    }
                }
            }
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryHeroCard(
    book: SavedBookRecord,
    effectiveSpeed: Float,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val tint = if (colors.surface.luminance() < 0.5f) 0.40f else 0.88f
    val metaLine = remember(book, effectiveSpeed) { formatBookMetaLine(book, effectiveSpeed) }
    val audioStatusLabel = remember(book.audioState, book.sourceFileName) {
        resolveLibraryAudioStatusLabel(book)
    }

    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .bouncyPress(interactionSource = interactionSource, pressedScale = 0.975f)
            .clip(RoundedCornerShape(28.dp))
            .background(colors.surfaceContainerHigh)
            .background(
                Brush.linearGradient(
                    listOf(
                        colors.primaryContainer.copy(alpha = tint),
                        colors.surfaceContainerHigh
                    )
                )
            )
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(20.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            BookCoverThumbnail(
                coverPath = book.coverFilePath,
                refreshKey = book.updatedAtMillis,
                size = 96.dp
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "CURRENT BOOK",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primary
                )
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (book.author.isNotBlank()) {
                    Text(
                        text = book.author,
                        style = MaterialTheme.typography.bodyMedium.bookText(),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (audioStatusLabel != null) {
                    Text(
                        text = audioStatusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (book.sourceFileName.isNotBlank()) {
                            colors.error
                        } else {
                            colors.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryBookRow(
    book: SavedBookRecord,
    effectiveSpeed: Float,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val metaLine = remember(book, effectiveSpeed) { formatBookMetaLine(book, effectiveSpeed) }
    val audioStatusLabel = remember(book.audioState, book.sourceFileName) {
        resolveLibraryAudioStatusLabel(book)
    }

    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = shape,
        color = if (book.isRead) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .bouncyPress(interactionSource = interactionSource, pressedScale = 0.975f)
            .clip(shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp)
        ) {
            BookCoverThumbnail(
                coverPath = book.coverFilePath,
                refreshKey = book.updatedAtMillis,
                size = 60.dp
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleMedium.bookText(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (book.author.isNotBlank()) {
                    Text(
                        text = book.author,
                        style = MaterialTheme.typography.bodySmall.bookText(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (book.isRead) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Read",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (audioStatusLabel != null) {
                    Text(
                        text = audioStatusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (book.sourceFileName.isNotBlank()) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            BouncyIconButton(
                onClick = onMoreClick,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Book actions"
                )
            }
        }
    }
}

@Composable
fun BookCoverThumbnail(
    coverPath: String,
    refreshKey: Long,
    size: Dp,
    modifier: Modifier = Modifier
) {
    // perf: decode thumbnail off the main thread and key by refreshKey for in-place cover updates
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(initialValue = null, coverPath, refreshKey) {
        value = if (coverPath.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                val file = File(coverPath)
                if (file.isFile && file.lastModified() > 0L) {
                    BitmapFactory.decodeFile(coverPath)?.asImageBitmap()
                } else {
                    null
                }
            }
        }
    }
    val shape = RoundedCornerShape(size * 0.14f)
    val currentBitmap = bitmap
    if (currentBitmap != null) {
        Image(
            bitmap = currentBitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(shape)
        )
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.primaryContainer)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(size * 0.45f)
            )
        }
    }
}

private fun formatBookMetaLine(book: SavedBookRecord, effectiveSpeed: Float): String {
    val parts = mutableListOf<String>()
    val chapterPart = if (book.chapters.isNotEmpty()) {
        "Ch. ${book.lastListenedChapter}/${book.chapters.size}"
    } else {
        "Ch. ${book.lastListenedChapter}"
    }
    parts.add(chapterPart)

    val total = book.totalDurationSeconds
    if (total != null && total > 0.0) {
        parts.add(formatCompactDuration(adjustDurationForSpeed(total, effectiveSpeed)))
    }
    return parts.joinToString(" • ")
}

@PreviewLightDark
@Composable
private fun LibraryScreenPreview() {
    val sampleBooks = listOf(
        SavedBookRecord(
            id = "hero",
            title = "Project Hail Mary",
            author = "Andy Weir",
            audioState = AUDIO_STATE_PLAYABLE,
            totalDurationSeconds = 58_200.0,
            currentPositionMs = 12_600_000L,
            lastListenedChapter = 3,
            updatedAtMillis = 500L,
            chapters = (1..10).map { FinalChapter((it - 1) * 5_820.0, "Chapter $it", 5_820.0) }
        ),
        SavedBookRecord(
            id = "book2",
            title = "Dune",
            author = "Frank Herbert",
            audioState = AUDIO_STATE_PLAYABLE,
            totalDurationSeconds = 75_600.0,
            lastListenedChapter = 7,
            updatedAtMillis = 400L,
            chapters = (1..20).map { FinalChapter((it - 1) * 3_780.0, "Chapter $it", 3_780.0) }
        ),
        SavedBookRecord(
            id = "sum1",
            title = "Ancillary Justice",
            author = "Ann Leckie",
            audioState = AUDIO_STATE_SUMMARY_ONLY,
            sourceFileName = "ancillary.m4b",
            totalDurationSeconds = 45_000.0,
            lastListenedChapter = 4,
            updatedAtMillis = 300L
        ),
        SavedBookRecord(
            id = "sum2",
            title = "The Name of the Wind",
            author = "Patrick Rothfuss",
            audioState = AUDIO_STATE_SUMMARY_ONLY,
            lastListenedChapter = 12,
            updatedAtMillis = 200L
        ),
        SavedBookRecord(
            id = "read1",
            title = "Hyperion",
            author = "Dan Simmons",
            isRead = true,
            audioState = AUDIO_STATE_PLAYABLE,
            totalDurationSeconds = 72_000.0,
            lastListenedChapter = 18,
            updatedAtMillis = 100L
        )
    )
    AbcdTheme {
        Surface {
            LibraryScreen(
                books = sampleBooks,
                currentBookId = "hero",
                defaultListeningSpeed = 1.25f,
                matchCoverAccent = true,
                libraryFilter = LibraryFilterOption.ALL,
                librarySort = LibrarySortOption.RECENT,
                isBusy = false,
                openLibraryCoverPicker = null,
                onFilterChanged = {},
                onSortChanged = {},
                onOpenBook = {},
                onPlayBook = {},
                onOpenChapterInjector = {},
                onOpenSettings = {},
                onAddFromAudiobookFile = {},
                onAddManualBook = { _, _ -> },
                onPreviewBookAccent = { _, _, _ -> },
                onCommitBookAccent = { _, _, _ -> },
                onUpdateBookMetadata = { _, _, _, _, _ -> },
                onPickBookCover = {},
                onPasteBookCover = {},
                onFetchBookCover = { _, _, _ -> },
                onSelectOpenLibraryCover = { _, _ -> },
                onDismissOpenLibraryChoices = {},
                onResetBookCover = {},
                onRescanBookMetadata = {},
                onToggleBookRead = { _, _ -> },
                onDeleteBook = {},
                snackbarHost = {}
            )
        }
    }
}
