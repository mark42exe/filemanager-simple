package com.chethan616.filemanager

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import java.io.File
import java.text.DateFormat
import java.util.Date

private val Ink = Color(0xFF18212B)
private val Muted = Color(0xFF758292)
private val Accent = Color(0xFF3978D4)
private val Canvas = Color(0xFFF5F7FA)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ArcFileApp() }
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArcFileApp() {
    var current by remember { mutableStateOf(Environment.getExternalStorageDirectory()) }
    var refresh by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<File>>(emptySet()) }
    var menuFile by remember { mutableStateOf<File?>(null) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var textValue by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val files = remember(current, refresh, query) {
        (current.listFiles()?.toList() ?: emptyList())
            .filter { query.isBlank() || it.name.contains(query, true) }
            .sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
    }
    val used = remember(refresh) { Environment.getExternalStorageDirectory().let { root -> root.walkTopDown().filter { it.isFile }.sumOf { it.length() } } }
    val total = remember { Environment.getExternalStorageDirectory().totalSpace }
    val snackbar = remember { SnackbarHostState() }

    MaterialTheme(
        colorScheme = lightColorScheme(primary = Accent, background = Canvas, surface = Color.White, onSurface = Ink)
    ) {
        Scaffold(
            containerColor = Canvas,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(if (selected.isEmpty()) "ArcFile" else "${selected.size} selected", fontWeight = FontWeight.Bold, fontSize = 21.sp)
                            Text(current.absolutePath.removePrefix(Environment.getExternalStorageDirectory().absolutePath).ifBlank { "Internal storage" }, fontSize = 11.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    },
                    navigationIcon = {
                        if (current.parentFile != null && current.absolutePath != Environment.getExternalStorageDirectory().absolutePath) {
                            IconButton(onClick = { current = current.parentFile!!; selected = emptySet(); query = "" }) { Icon(Icons.Default.ArrowBack, "Back") }
                        } else { Icon(Icons.Default.FolderCopy, null, modifier = Modifier.padding(start = 16.dp), tint = Accent) }
                    },
                    actions = {
                        IconButton(onClick = { searchOpen = !searchOpen; query = "" }) { Icon(Icons.Default.Search, "Search") }
                        IconButton(onClick = { dialog = "newfolder"; textValue = "" }) { Icon(Icons.Default.CreateNewFolder, "New folder") }
                        IconButton(onClick = { refresh++ }) { Icon(Icons.Default.Refresh, "Refresh") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Canvas)
                )
            },
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (selected.isNotEmpty()) {
                    Surface(shadowElevation = 8.dp, color = Color.White) {
                        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                            ActionButton("Copy", Icons.Default.ContentCopy) { dialog = "copy"; textValue = "" }
                            ActionButton("Move", Icons.Default.DriveFileMove) { dialog = "move"; textValue = "" }
                            ActionButton("Compress", Icons.Default.FolderZip) { dialog = "compress"; textValue = "" }
                            ActionButton("Delete", Icons.Default.Delete) { dialog = "delete" }
                            ActionButton("More", Icons.Default.MoreHoriz) { menuFile = selected.firstOrNull() }
                        }
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (searchOpen) {
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), placeholder = { Text("Search this folder") }, singleLine = true, leadingIcon = { Icon(Icons.Default.Search, null) })
                }
                StorageCard(used, total)
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (query.isBlank()) "Files and folders" else "Search results", fontWeight = FontWeight.SemiBold, color = Ink)
                    Text("${files.size} items", color = Muted, fontSize = 12.sp)
                }
                if (files.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.FolderOpen, null, tint = Muted, modifier = Modifier.size(52.dp))
                            Text("Nothing here", color = Muted, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        items(files, key = { it.absolutePath }) { file ->
                            FileRow(file, selected.contains(file), onClick = {
                                if (selected.isNotEmpty()) selected = if (file in selected) selected - file else selected + file
                                else if (file.isDirectory) { current = file; query = "" }
                                else if (file.extension.equals("zip", true)) { menuFile = file }
                                else menuFile = file
                            }, onLongClick = { selected = if (file in selected) selected - file else selected + file }, onMore = { menuFile = file })
                        }
                    }
                }
            }
        }
    }

    if (menuFile != null) {
        val file = menuFile!!
        AlertDialog(
            onDismissRequest = { menuFile = null },
            title = { Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (file.isDirectory) "Folder" else file.extension.uppercase().ifBlank { "File" }, color = Muted)
                    Text(if (file.isDirectory) "${file.listFiles()?.size ?: 0} items" else formatSize(file.length()))
                    Text(DateFormat.getDateTimeInstance().format(Date(file.lastModified())), color = Muted, fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = { menuFile = null; if (file.extension.equals("zip", true)) { dialog = "extract"; textValue = file.nameWithoutExtension } else if (file.isDirectory) current = file }) { Text(if (file.extension.equals("zip", true)) "Extract" else "Open") } },
            dismissButton = { TextButton(onClick = { menuFile = null; dialog = "rename"; textValue = file.name }) { Text("Rename") } },
            icon = { Icon(Icons.Default.FolderZip, null, tint = Accent) }
        )
    }

    if (dialog != null) {
        val kind = dialog!!
        val needsText = kind in setOf("newfolder", "rename", "copy", "move", "compress", "extract")
        AlertDialog(
            onDismissRequest = { dialog = null; password = "" },
            title = { Text(when(kind) { "newfolder" -> "Create folder"; "rename" -> "Rename"; "copy" -> "Copy to folder"; "move" -> "Move to folder"; "compress" -> "Create ZIP archive"; "extract" -> "Extract archive"; "delete" -> "Delete selected items?"; else -> "ArcFile" }) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (needsText) OutlinedTextField(textValue, { textValue = it }, label = { Text(when(kind) { "newfolder" -> "Folder name"; "rename" -> "New name"; "compress" -> "Archive name"; "extract" -> "Destination folder"; else -> "Destination path" }) }, singleLine = true)
                    if (kind == "compress" || kind == "extract") OutlinedTextField(password, { password = it }, label = { Text("Password (optional)") }, singleLine = true)
                    if (kind == "delete") Text("This action cannot be undone.")
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    val targets = if (selected.isNotEmpty()) selected.toList() else listOfNotNull(menuFile)
                    try {
                        when(kind) {
                            "newfolder" -> File(current, textValue.trim()).mkdirs()
                            "rename" -> targets.firstOrNull()?.let { it.renameTo(File(it.parentFile, textValue.trim())) }
                            "delete" -> targets.forEach { it.deleteRecursively() }
                            "copy", "move" -> {
                                val dest = File(textValue.ifBlank { current.absolutePath })
                                targets.forEach { source -> val target = File(dest, source.name); if (kind == "copy") copyRecursively(source, target) else if (source.renameTo(target).not()) { copyRecursively(source, target); source.deleteRecursively() } }
                            }
                            "compress" -> {
                                val archiveName = textValue.trim().ifBlank { "Archive" }.let { if (it.endsWith(".zip", true)) it else "$it.zip" }
                                val archive = File(current, archiveName)
                                val zip = ZipFile(archive, password.takeIf { it.isNotEmpty() }?.toCharArray())
                                targets.forEach { item ->
                                    val params = ZipParameters().apply {
                                        fileNameInZip = item.name
                                        if (password.isNotEmpty()) { isEncryptFiles = true; encryptionMethod = EncryptionMethod.AES }
                                        compressionMethod = CompressionMethod.DEFLATE
                                    }
                                    if (item.isDirectory) zip.addFolder(item, params) else zip.addFile(item, params)
                                }
                            }
                            "extract" -> {
                                val archive = menuFile ?: current.listFiles()?.firstOrNull { it.nameWithoutExtension == textValue && it.extension.equals("zip", true) }
                                if (archive != null) ZipFile(archive, password.takeIf { it.isNotEmpty() }?.toCharArray()).extractAll(File(current, textValue.ifBlank { archive.nameWithoutExtension }).absolutePath)
                            }
                        }
                        refresh++
                        selected = emptySet()
                        dialog = null
                        menuFile = null
                        password = ""
                    } catch (e: Exception) { message = e.message ?: "Operation failed"; dialog = null }
                }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = { dialog = null; password = "" }) { Text("Cancel") } }
        )
    }
    message?.let { msg -> AlertDialog(onDismissRequest = { message = null }, title = { Text("Operation failed") }, text = { Text(msg) }, confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } }) }
}

@Composable
private fun ActionButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Icon(icon, null); Text(label, fontSize = 10.sp) } }
}

@Composable
private fun StorageCard(used: Long, total: Long) {
    val fraction = if (total > 0) (used.toFloat() / total).coerceIn(0f, 1f) else 0f
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(1.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SdStorage, null, tint = Accent)
                Spacer(Modifier.width(8.dp))
                Text("Internal storage", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text("${(fraction * 100).toInt()}%", color = Accent, fontWeight = FontWeight.Bold)
            }
            LinearProgressIndicator(progress = fraction, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(7.dp), color = Accent, trackColor = Canvas)
            Text("${formatSize(used)} used · ${formatSize(total)} total", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun FileRow(file: File, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, onMore: () -> Unit) {
    val icon = when {
        file.isDirectory -> Icons.Default.Folder
        file.extension.equals("zip", true) || file.extension.equals("7z", true) || file.extension.equals("rar", true) || file.extension.equals("tar", true) -> Icons.Default.FolderZip
        file.extension.lowercase() in listOf("jpg","jpeg","png","webp","gif") -> Icons.Default.Image
        file.extension.lowercase() in listOf("mp4","mkv","mov","webm") -> Icons.Default.Movie
        file.extension.lowercase() in listOf("mp3","wav","flac","ogg") -> Icons.Default.AudioFile
        file.extension.equals("apk", true) -> Icons.Default.Android
        else -> Icons.Default.InsertDriveFile
    }
    Surface(color = if (selected) Color(0xFFE7F0FF) else Color.White, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (file.isDirectory) Accent else Muted, modifier = Modifier.size(28.dp))
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(file.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (file.isDirectory) "${file.listFiles()?.size ?: 0} items" else "${formatSize(file.length())} · ${DateFormat.getDateInstance().format(Date(file.lastModified()))}", color = Muted, fontSize = 11.sp)
            }
            if (selected) Icon(Icons.Default.CheckCircle, null, tint = Accent)
            else IconButton(onClick = onMore) { Icon(Icons.Default.MoreVert, "More", tint = Muted) }
        }
    }
}

private fun copyRecursively(source: File, target: File) {
    if (source.isDirectory) {
        target.mkdirs()
        source.listFiles()?.forEach { child -> copyRecursively(child, File(target, child.name)) }
    } else {
        target.parentFile?.mkdirs()
        source.inputStream().use { input -> target.outputStream().use { output -> input.copyTo(output) } }
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var size = bytes.toDouble()
    var index = -1
    do { size /= 1024.0; index++ } while (size >= 1024 && index < units.lastIndex)
    return String.format(java.util.Locale.getDefault(), "%.1f %s", size, units[index])
}
