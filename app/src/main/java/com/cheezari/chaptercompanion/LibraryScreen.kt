package com.cheezari.chaptercompanion

import android.graphics.BitmapFactory
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.io.File

data class LibraryPartition(
    val heroBook: SavedBookRecord?,
    val savedUnreadBooks: List<SavedBookRecord>,
    val readBooks: List<SavedBookRecord>
)

fun partitionLibraryBooks(books: List<SavedBookRecord>, query: String): LibraryPartition {
    val normalized = query.trim().lowercase()
    val filtered = if (normalized.isEmpty()) {
        books
    } else {
        books.filter {
            it.title.lowercase().contains(normalized) || it.author.lowercase().contains(normalized)
        }
    }
    val unread = filtered.filter { !it.isRead }
    val read = filtered.filter { it.isRead }
    val heroBook = if (normalized.isEmpty() && unread.isNotEmpty()) unread.first() else null
    val savedUnreadBooks = if (heroBook != null) unread.drop(1) else unread
    return LibraryPartition(
        heroBook = heroBook,
        savedUnreadBooks = savedUnreadBooks,
        readBooks = read
    )
}

internal fun resolveLibraryAudioStatusLabel(book: SavedBookRecord): String? {
    if (book.audioState != AUDIO_STATE_SUMMARY_ONLY) return null
    return if (book.sourceFileName.isNotBlank()) "File missing" else "Summary only"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    books: List<SavedBookRecord>,
    defaultListeningSpeed: Float,
    matchCoverAccent: Boolean,
    isBusy: Boolean,
    onOpenBook: (String) -> Unit,
    onPlayBook: (String) -> Unit,
    onOpenChapterInjector: (String?) -> Unit,
    onOpenSettings: () -> Unit,
    onAddFromAudiobookFile: () -> Unit,
    onAddManualBook: (title: String, author: String) -> Unit,
    onUpdateBookMetadata: (bookId: String, title: String, author: String) -> Unit,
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
    var editingBook by remember { mutableStateOf<SavedBookRecord?>(null) }
    var editTitle by remember { mutableStateOf("") }
    var editAuthor by remember { mutableStateOf("") }
    var confirmDeleteBook by remember { mutableStateOf<SavedBookRecord?>(null) }

    val partition = remember(books, searchQuery) {
        partitionLibraryBooks(books, searchQuery)
    }
    val heroBook = partition.heroBook
    val hasMatches = heroBook != null || partition.savedUnreadBooks.isNotEmpty() || partition.readBooks.isNotEmpty()

    val heroCoverSeed = remember(heroBook?.coverFilePath, matchCoverAccent) {
        if (matchCoverAccent) loadCachedCoverSeedColor(heroBook?.coverFilePath.orEmpty()) else null
    }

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
                    if (searchActive) {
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
                                IconButton(
                                    onClick = {
                                        searchQuery = ""
                                        searchActive = false
                                    }
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Close search")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Surface(
                            onClick = { searchActive = true },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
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
                } else {
                    Text(
                        text = "Library",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { heading() }
                    )
                }

                IconButton(
                    onClick = { onOpenChapterInjector(null) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Open Chapter Injector"
                    )
                }
                IconButton(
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
            ExtendedFloatingActionButton(
                onClick = {
                    showManualForm = false
                    manualTitle = ""
                    manualAuthor = ""
                    showAddSheet = true
                },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Add") }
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
                if (heroBook != null) {
                    item(key = "hero_${heroBook.id}") {
                        SwipeableLibraryItem(
                            book = heroBook,
                            shape = RoundedCornerShape(28.dp),
                            onToggleRead = { onToggleBookRead(heroBook.id, true) },
                            onRequestDelete = { confirmDeleteBook = heroBook }
                        ) {
                            CoverTheme(
                                coverAccentColor = heroCoverSeed,
                                enabled = matchCoverAccent
                            ) {
                                LibraryHeroCard(
                                    book = heroBook,
                                    effectiveSpeed = resolveEffectiveSpeed(
                                        heroBook.listeningSpeedOverride,
                                        defaultListeningSpeed
                                    ),
                                    onOpen = { onOpenBook(heroBook.id) },
                                    onPlay = { onPlayBook(heroBook.id) },
                                    onLongClick = { actionBook = heroBook }
                                )
                            }
                        }
                    }
                }

                if (partition.savedUnreadBooks.isNotEmpty()) {
                    item(key = "saved_header") {
                        Text(
                            text = if (heroBook != null) "Saved Books" else "Results",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .semantics { heading() }
                        )
                    }

                    item(key = "saved_group") {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            partition.savedUnreadBooks.forEachIndexed { index, book ->
                                val shape = segmentedShape(index = index, count = partition.savedUnreadBooks.size)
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
                                        onPlay = { onPlayBook(book.id) },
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
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .semantics { heading() }
                        )
                    }

                    item(key = "read_group") {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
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
                                        onClick = { onOpenBook(book.id) },
                                        onPlay = { onPlayBook(book.id) },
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
                            text = "No matching books found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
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
                    BookCoverThumbnail(coverPath = target.coverFilePath, size = 48.dp)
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
                        editTitle = target.title
                        editAuthor = target.author
                        editingBook = target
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

    editingBook?.let { target ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { editingBook = null },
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
                Text("Edit Book Details", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(
                    value = editTitle,
                    onValueChange = { editTitle = it },
                    label = { Text("Title") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = editAuthor,
                    onValueChange = { editAuthor = it },
                    label = { Text("Author") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )
                BouncyPrimaryButton(
                    text = "Save",
                    enabled = editTitle.isNotBlank(),
                    onClick = {
                        onUpdateBookMetadata(target.id, editTitle.trim(), editAuthor.trim())
                        editingBook = null
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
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
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val tint = if (colors.surface.luminance() < 0.5f) 0.40f else 0.88f
    val metaLine = remember(book, effectiveSpeed) { formatBookMetaLine(book, effectiveSpeed) }
    val audioStatusLabel = remember(book.audioState, book.sourceFileName) {
        resolveLibraryAudioStatusLabel(book)
    }
    val isPlayable = book.audioState == AUDIO_STATE_PLAYABLE

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(colors.surfaceContainerHigh)
            .background(
                Brush.linearGradient(
                    listOf(
                        colors.primaryContainer.copy(alpha = tint),
                        colors.tertiaryContainer.copy(alpha = tint)
                    )
                )
            )
            .combinedClickable(
                onClick = onOpen,
                onLongClick = onLongClick
            )
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                BookCoverThumbnail(coverPath = book.coverFilePath, size = 96.dp)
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

            if (isPlayable) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    BouncyPrimaryButton(
                        text = "Play",
                        icon = Icons.Rounded.PlayArrow,
                        onClick = onPlay,
                        modifier = Modifier.weight(1f)
                    )
                    BouncyTonalButton(
                        text = "Summaries",
                        icon = Icons.AutoMirrored.Rounded.MenuBook,
                        onClick = onOpen,
                        height = 56.dp,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                BouncyPrimaryButton(
                    text = "Open Summaries",
                    icon = Icons.AutoMirrored.Rounded.ArrowForward,
                    onClick = onOpen,
                    modifier = Modifier.fillMaxWidth()
                )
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
    onPlay: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val metaLine = remember(book, effectiveSpeed) { formatBookMetaLine(book, effectiveSpeed) }
    val audioStatusLabel = remember(book.audioState, book.sourceFileName) {
        resolveLibraryAudioStatusLabel(book)
    }
    val isPlayable = book.audioState == AUDIO_STATE_PLAYABLE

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
            .clip(shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp)
        ) {
            BookCoverThumbnail(coverPath = book.coverFilePath, size = 60.dp)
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
            if (isPlayable) {
                IconButton(
                    onClick = onPlay,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play"
                    )
                }
            }
            IconButton(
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
    size: Dp,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(coverPath) {
        if (coverPath.isNotBlank() && File(coverPath).exists()) {
            BitmapFactory.decodeFile(coverPath)?.asImageBitmap()
        } else {
            null
        }
    }
    val shape = RoundedCornerShape(size * 0.14f)
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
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
