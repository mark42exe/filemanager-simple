package com.chethan616.filemanager

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PorterDuff
import androidx.compose.ui.graphics.PorterDuffColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment.CenterVertically
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class FileItem(
    val uri: Uri,
    val name: String,
    val path: String,
    val size: Long,
    val lastModified: Long,
    val isDirectory: Boolean,
    val mimeType: String? = null
) {
    val extension: String
        get() = if (isDirectory) "" else name.substringAfterLast('.', "")
    val formattedSize: String
        get() = if (isDirectory) "" else formatSize(size)
    val formattedDate: String
        get() = java.text.SimpleDateFormat("MMM dd, yyyy").format(java.util.Date(lastModified))
    val iconRes: Int
        get() = when {
            isDirectory -> R.drawable.ic_folder
            mimeType?.startsWith("image/") == true -> R.drawable.ic_image
            mimeType?.startsWith("video/") == true -> R.drawable.ic_video
            mimeType?.startsWith("audio/") == true -> R.drawable.ic_audio
            mimeType == "application/pdf" -> R.drawable.ic_document
            extension.lowercase() in setOf("zip", "rar", "7z", "tar", "gz") -> R.drawable.ic_archive
            extension.lowercase() in setOf("kt", "java", "js", "ts", "py", "cpp", "c", "h", "html", "css", "xml", "json") -> R.drawable.ic_code
            else -> R.drawable.ic_file
        }
    companion object {
        fun formatSize(bytes: Long): String = when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format("%.1f KB", bytes / 1024.0)
            bytes < 1024 * 1024 * 1024 -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format("%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }
}

class FileRepository(private val context: Context) {
    suspend fun getRootItems(): List<FileItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<FileItem>()
        val internalStorage = Environment.getExternalStorageDirectory()
        if (internalStorage.exists() && internalStorage.canRead()) {
            items.add(FileItem(Uri.fromFile(internalStorage), "Internal Storage", internalStorage.absolutePath, 0, internalStorage.lastModified(), true))
        }
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (downloads.exists() && downloads.canRead()) {
            items.add(FileItem(Uri.fromFile(downloads), "Downloads", downloads.absolutePath, 0, downloads.lastModified(), true))
        }
        val documents = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        if (documents.exists() && documents.canRead()) {
            items.add(FileItem(Uri.fromFile(documents), "Documents", documents.absolutePath, 0, documents.lastModified(), true))
        }
        val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        if (pictures.exists() && pictures.canRead()) {
            items.add(FileItem(Uri.fromFile(pictures), "Pictures", pictures.absolutePath, 0, pictures.lastModified(), true))
        }
        val videos = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
        if (videos.exists() && videos.canRead()) {
            items.add(FileItem(Uri.fromFile(videos), "Videos", videos.absolutePath, 0, videos.lastModified(), true))
        }
        val music = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
        if (music.exists() && music.canRead()) {
            items.add(FileItem(Uri.fromFile(music), "Music", music.absolutePath, 0, music.lastModified(), true))
        }
        items
    }

    suspend fun listDirectory(uri: Uri): List<FileItem> = withContext(Dispatchers.IO) {
        val file = File(uri.path!!)
        if (!file.exists() || !file.isDirectory) return@withContext emptyList()
        val files = file.listFiles() ?: return@withContext emptyList()
        val items = mutableListOf<FileItem>()
        for (f in files) {
            if (f.isHidden) continue
            try {
                val mimeType = context.contentResolver.getType(Uri.fromFile(f))
                items.add(FileItem(Uri.fromFile(f), f.name, f.absolutePath, if (f.isFile) f.length() else 0, f.lastModified(), f.isDirectory, mimeType))
            } catch (e: Exception) { }
        }
        items.sortedWith(kotlin.Comparator { a, b ->
            when {
                a.isDirectory && !b.isDirectory -> -1
                !a.isDirectory && b.isDirectory -> 1
                else -> a.name.compareTo(b.name, true)
            }
        })
    }
}

class FileBrowserViewModel(private val repository: FileRepository) : androidx.lifecycle.ViewModel() {
    private val _currentPath = MutableStateFlow<Uri?>(null)
    val currentPath = _currentPath.asStateFlow()
    private val _items = MutableStateFlow<List<FileItem>>(emptyList())
    val items = _items.asStateFlow()
    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()
    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()
    private val _isSearching = MutableStateFlow(false)
    val isSearching = _isSearching.asStateFlow()
    private val _selectedItems = MutableStateFlow<MutableSet<FileItem>>(mutableSetOf())
    val selectedItems = _selectedItems.asStateFlow()
    private val _sortType = MutableStateFlow(SortType.Name)
    val sortType = _sortType.asStateFlow()
    private val _sortAscending = MutableStateFlow(true)
    val sortAscending = _sortAscending.asStateFlow()

    fun navigateTo(uri: Uri) {
        _currentPath.value = uri
        _selectedItems.value.clear()
        loadDirectory(uri)
    }

    fun navigateUp() {
        val current = _currentPath.value
        val parent = current?.let { Uri.parse(it.toString()).buildUpon().path(it.path?.substringBeforeLast("/") ?: "").build() }
        if (parent != null && parent != current) navigateTo(parent) else loadRoots()
    }

    fun loadRoots() {
        _currentPath.value = null
        _selectedItems.value.clear()
        viewModelScope.launch { _isLoading.value = true; try { _items.value = repository.getRootItems() } finally { _isLoading.value = false } }
    }

    private fun loadDirectory(uri: Uri) {
        viewModelScope.launch { _isLoading.value = true; try { _items.value = repository.listDirectory(uri) } finally { _isLoading.value = false } }
    }

    fun search(query: String) {
        _searchQuery.value = query
        if (query.isBlank()) { _isSearching.value = false; val current = _currentPath.value; if (current != null) loadDirectory(current) else loadRoots() }
        else { _isSearching.value = true; viewModelScope.launch { _isLoading.value = true; try { val root = _currentPath.value ?: Uri.parse("file:///"); _items.value = repository.listDirectory(root).filter { it.name.lowercase().contains(query.lowercase()) } } finally { _isLoading.value = false } } }
    }

    fun toggleSelection(item: FileItem) {
        val selected = _selectedItems.value.toMutableSet()
        if (item in selected) selected.remove(item) else selected.add(item)
        _selectedItems.value = selected
    }

    fun selectAll() {
        val all = _items.value.toMutableSet()
        if (_selectedItems.value.size == all.size) _selectedItems.value.clear() else _selectedItems.value = all
    }

    fun setSortType(type: SortType) {
        if (_sortType.value == type) _sortAscending.value = !_sortAscending.value else { _sortType.value = type; _sortAscending.value = true }
        _items.value = applySort(_items.value)
    }

    private fun applySort(items: List<FileItem>): List<FileItem> = items.sortedWith { a, b ->
        val cmp = when (_sortType.value) {
            SortType.Name -> a.name.compareTo(b.name, true)
            SortType.Size -> a.size.compareTo(b.size)
            SortType.Date -> a.lastModified.compareTo(b.lastModified)
            SortType.Type -> a.extension.compareTo(b.extension, true)
        }
        if (_sortAscending.value) cmp else -cmp
    }

    enum class SortType { Name, Size, Date, Type }
}

@Composable
fun GlassCircle(modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier, tint: Color = Color.Transparent, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(modifier = modifier.size(44.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(50)).pointerInput(Unit) {
        androidx.compose.foundation.gestures.detectTapGestures(onTap = { onClick() })
    }, contentAlignment = Alignment.Center, content = content)
}

@Composable
fun GlassPill(modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier, tint: Color = Color.Transparent, enabled: Boolean = true, onClick: () -> Unit, content: @Composable () -> Unit) {
    val backgroundColor = if (tint != Color.Transparent) tint.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.25f)
    val contentColor = if (tint != Color.Transparent) { if (tint == Color.Yellow) Color.Black else Color.White } else Color.Black
    Box(modifier = modifier.height(44.dp).fillMaxWidth().clip(RoundedCornerShape(50)).background(backgroundColor, RoundedCornerShape(50)).pointerInput(Unit) {
        androidx.compose.foundation.gestures.detectTapGestures(onTap = { if (enabled) onClick() })
    }, contentAlignment = Alignment.Center) {
        CompositionLocalProvider(LocalContentColor provides contentColor, content = content)
    }
}

@Composable
fun GlassChip(modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier, selected: Boolean = false, tint: Color = Color.Transparent, onClick: () -> Unit, content: @Composable () -> Unit) {
    val bgColor = if (selected) (if (tint != Color.Transparent) tint else Color.Blue).copy(alpha = 0.9f) else Color.White.copy(alpha = 0.2f)
    val contentColor = if (selected) { if ((if (tint != Color.Transparent) tint else Color.Blue) == Color.Yellow) Color.Black else Color.White } else Color.Black
    Box(modifier = modifier.height(32.dp).padding(horizontal = 12.dp).clip(RoundedCornerShape(50)).background(bgColor, RoundedCornerShape(50)).pointerInput(Unit) {
        androidx.compose.foundation.gestures.detectTapGestures(onTap = { onClick() })
    }, contentAlignment = Alignment.Center) {
        CompositionLocalProvider(LocalTextColor provides contentColor, content = content)
    }
}

@Composable
fun GlassBackButton(onClick: () -> Unit) {
    GlassCircle(onClick = onClick) {
        Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = Color.Black, modifier = androidx.compose.ui.Modifier.size(24.dp))
    }
}

@Composable
fun OutlinedFileCard(modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier, name: String, size: String, date: String, icon: @Composable () -> Unit, onClick: () -> Unit, onLongClick: (() -> Unit)? = null, selected: Boolean = false) {
    androidx.compose.foundation.layout.Box(
        modifier = modifier.fillMaxWidth().height(72.dp)
            .background(if (selected) Color.Blue.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
            .border(1.dp, Color.Black.copy(alpha = 0.2f), RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .padding(16.dp)
            .pointerInput(Unit) {
                androidx.compose.foundation.gestures.detectTapGestures(onTap = { onClick() }, onLongPress = { onLongClick?.invoke() })
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Row(modifier = androidx.compose.ui.Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = CenterVertically) {
            Box(modifier = androidx.compose.ui.Modifier.size(40.dp), contentAlignment = Alignment.Center) { icon() }
            Column(modifier = androidx.compose.ui.Modifier.weight(1f)) {
                Text(name, style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp), maxLines = 1, overflow = androidx.compose.ui.text.TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(size, style = TextStyle(fontSize = 13.sp, color = Color.Gray))
                    Text("·", style = TextStyle(fontSize = 13.sp, color = Color.Gray))
                    Text(date, style = TextStyle(fontSize = 13.sp, color = Color.Gray))
                }
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = "", tint = Color.Gray, modifier = androidx.compose.ui.Modifier.size(20.dp))
        }
    )
}

@Composable
fun FileBrowserScreen(viewModel: FileBrowserViewModel, onItemClick: (FileItem) -> Unit) {
    val items by viewModel.items.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val currentPath by viewModel.currentPath.collectAsState()
    val selectedItems by viewModel.selectedItems.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val sortType by viewModel.sortType.collectAsState()
    val sortAscending by viewModel.sortAscending.collectAsState()

    val showSelection = selectedItems.isNotEmpty()
    var showSearch by androidx.compose.runtime.remember { mutableStateOf(false) }
    var searchText by androidx.compose.runtime.remember { mutableStateOf("") }
    var showSortMenu by androidx.compose.runtime.remember { mutableStateOf(false) }

    Column(modifier = androidx.compose.ui.Modifier.fillMaxSize()) {
        Box(modifier = androidx.compose.ui.Modifier.fillMaxWidth().height(56.dp).background(Color.White.copy(alpha = 0.3f)).padding(8.dp, 12.dp)) {
            Row(modifier = androidx.compose.ui.Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = CenterVertically) {
                if (currentPath != null) GlassBackButton(onClick = { viewModel.navigateUp() }) else Box(modifier = androidx.compose.ui.Modifier.size(44.dp))
                if (showSelection) Text("${selectedItems.size} selected", style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp)) else if (currentPath != null) Text(currentPath.lastPathSegment ?: "Files", style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp), maxLines = 1, overflow = androidx.compose.ui.text.TextOverflow.Ellipsis) else Text("File Manager", style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = CenterVertically) {
                    if (!showSelection && !showSearch) GlassCircle(onClick = { searchText = ""; viewModel.search(""); showSearch = true }) { Icon(Icons.Filled.Search, contentDescription = "Search", tint = Color.Black, modifier = androidx.compose.ui.Modifier.size(24.dp)) }
                    if (!showSelection && !showSearch) GlassCircle(onClick = { showSortMenu = true }) { Icon(Icons.Filled.Sort, contentDescription = "Sort", tint = Color.Black, modifier = androidx.compose.ui.Modifier.size(24.dp)) }
                    if (showSelection) GlassCircle(tint = Color.Red, onClick = { }) { Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = Color.White, modifier = androidx.compose.ui.Modifier.size(24.dp)) }
                }
            }
        }

        if (showSearch || searchQuery.isNotBlank()) {
            Box(modifier = androidx.compose.ui.Modifier.fillMaxWidth().padding(12.dp, 8.dp).background(Color.White.copy(alpha = 0.3f))) {
                Row(modifier = androidx.compose.ui.Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = CenterVertically) {
                    GlassCircle(onClick = { showSearch = false; searchText = ""; viewModel.search("") }) { Icon(Icons.Filled.ArrowBack, contentDescription = "Cancel", tint = Color.Black, modifier = androidx.compose.ui.Modifier.size(24.dp)) }
                    TextField(value = searchText, onValueChange = { searchText = it; viewModel.search(it) }, modifier = androidx.compose.ui.Modifier.fillMaxWidth().height(40.dp).background(Color.White.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).padding(12.dp), placeholder = { Text("Search...", style = TextStyle(color = Color.Gray)) }, singleLine = true, colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent, focusedTextColor = Color.Black, unfocusedTextColor = Color.Black, focusedPlaceholderColor = Color.Gray, unfocusedPlaceholderColor = Color.Gray, cursorColor = Color.Blue))
                }
            }
        }

        Box(modifier = androidx.compose.ui.Modifier.fillMaxSize()) {
            if (isLoading) Box(modifier = androidx.compose.ui.Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.Blue, modifier = androidx.compose.ui.Modifier.size(48.dp)) }
            else if (items.isEmpty()) Box(modifier = androidx.compose.ui.Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = "Empty", tint = Color.Gray, modifier = androidx.compose.ui.Modifier.size(64.dp))
                    Text(if (searchQuery.isNotBlank()) "No results found" else "This folder is empty", style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Color.Gray))
                    Text(if (searchQuery.isNotBlank()) "Try a different search term" else "Tap to create new file/folder", style = TextStyle(fontSize = 17.sp, color = Color.Gray))
                }
            } else {
                LazyColumn(modifier = androidx.compose.ui.Modifier.fillMaxSize().padding(12.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 100.dp)) {
                    items(items) { item ->
                        val isSelected = item in selectedItems
                        OutlinedFileCard(name = item.name, size = item.formattedSize, date = item.formattedDate, icon = { Icon(painterResource(id = item.iconRes), contentDescription = item.name, tint = if (isSelected) Color.Blue else Color.Black, modifier = androidx.compose.ui.Modifier.size(28.dp)) }, onClick = { if (showSelection) viewModel.toggleSelection(item) else onItemClick(item) }, onLongClick = { if (!showSelection) viewModel.toggleSelection(item) }, selected = isSelected)
                    }
                }
            }
        }

        if (showSelection) {
            Box(modifier = androidx.compose.ui.Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.3f)).padding(12.dp, 8.dp).height(72.dp)) {
                Row(modifier = androidx.compose.ui.Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = CenterVertically) {
                    GlassPill(onClick = { viewModel.selectAll() }) { Text(if (selectedItems.size == items.size) "Deselect all" else "Select all", style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassPill(tint = Color.Blue, onClick = { }) { Text("Copy", style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp)) }
                        GlassPill(tint = Color.Green, onClick = { }) { Text("Move", style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp)) }
                        GlassPill(tint = Color.Red, onClick = { }) { Text("Delete", style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp)) }
                    }
                }
            }
        }

        if (showSortMenu) {
            Box(modifier = androidx.compose.ui.Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)).pointerInput(Unit) { androidx.compose.foundation.gestures.detectTapGestures(onTap = { showSortMenu = false }) }, contentAlignment = Alignment.TopEnd) {
                Box(modifier = androidx.compose.ui.Modifier.padding(16.dp, 80.dp, 16.dp, 16.dp).background(Color.White.copy(alpha = 0.9f), RoundedCornerShape(16.dp)).padding(8.dp)) {
                    Column {
                        FileBrowserViewModel.SortType.values().forEach { type ->
                            val isActive = sortType == type
                            androidx.compose.foundation.layout.Box(modifier = androidx.compose.ui.Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.5f), RoundedCornerShape(12.dp)).padding(12.dp)) {
                                Row(modifier = androidx.compose.ui.Modifier.fillMaxWidth().padding(16.dp, 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = CenterVertically) {
                                    Text(type.name, style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp))
                                    if (isActive) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = Color.Blue, modifier = androidx.compose.ui.Modifier.size(20.dp))
                                }
                            }.pointerInput(Unit) { androidx.compose.foundation.gestures.detectTapGestures(onTap = { viewModel.setSortType(type); showSortMenu = false }) }
                        }
                    }
                }
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    private val viewModel: FileBrowserViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(FileBrowserViewModel::class.java)) {
                    return FileBrowserViewModel(FileRepository(applicationContext)) as T
                }
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
        }
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            androidx.compose.material3.MaterialTheme {
                AppNavHost(viewModel)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
            intent.data = Uri.parse("package:$packageName")
            startActivity(intent)
        } else {
            viewModel.loadRoots()
        }
    }
    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()) {
            viewModel.loadRoots()
        }
    }
}

@Composable
fun AppNavHost(viewModel: FileBrowserViewModel) {
    var currentItem by androidx.compose.runtime.remember { mutableStateOf<FileItem?>(null) }
    androidx.compose.material3.Surface(modifier = androidx.compose.ui.Modifier.fillMaxSize(), color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
        FileBrowserScreen(viewModel = viewModel, onItemClick = { item -> if (item.isDirectory) viewModel.navigateTo(item.uri) else { currentItem = item } })
    }
}