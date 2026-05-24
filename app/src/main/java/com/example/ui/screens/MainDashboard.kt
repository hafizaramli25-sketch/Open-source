@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.example.ui.screens

import android.widget.Toast
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.viewmodel.FileManagerViewModel
import com.example.viewmodel.StorageStats
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

// Design System Tokens (Neon ZArchiver Aesthetic)
private val GreenPrimary = Color(0xFF00E676)
private val DarkSlateBg = Color(0xFF0D0F13)
private val CardCharcoal = Color(0xFF161A22)
private val CardSelected = Color(0xFF1B2A24)
private val BorderMuted = Color(0xFF232A36)
private val AccentCyan = Color(0xFF00B0FF)
private val AccentAmber = Color(0xFFFFB300)
private val TextWhite = Color(0xFFF1F5F9)
private val TextMuted = Color(0xFF8A99AD)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MainDashboard(
    viewModel: FileManagerViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentDir by viewModel.currentDirectory.collectAsState()
    val filesList by viewModel.filesList.collectAsState()
    val selectedFiles by viewModel.selectedFiles.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val clipboard by viewModel.clipboard.collectAsState()
    val isCut by viewModel.isCut.collectAsState()
    val stats by viewModel.storageStats.collectAsState()

    // Modals & Action menu toggles
    var showCreateDirDialog by remember { mutableStateOf(false) }
    var showCreateFileDialog by remember { mutableStateOf(false) }
    var showRenameDialogTarget by remember { mutableStateOf<File?>(null) }
    var showZipConfirmTargetTarget by remember { mutableStateOf<File?>(null) }
    var showCompressDialog by remember { mutableStateOf(false) }
    var isGridView by remember { mutableStateOf(false) }

    // Dialog Input fields
    var newFolderNameInput by remember { mutableStateOf("") }
    var newFileNameInput by remember { mutableStateOf("") }
    var newFileContentInput by remember { mutableStateOf("") }
    var renameInput by remember { mutableStateOf("") }
    var compressArchiveNameInput by remember { mutableStateOf("Archive") }

    // Observed properties, txt edits & ZIP previews
    val propertiesTarget by viewModel.activePropertiesFile.collectAsState()
    val zipPreviewTarget by viewModel.activeZipPreview.collectAsState()
    val textEditTarget by viewModel.activeTextEdit.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()

    // Toast triggers
    LaunchedEffect(toastMessage) {
        toastMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearToast()
        }
    }

    // Refresh when query changes
    LaunchedEffect(searchQuery) {
        viewModel.refresh()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DarkSlateBg)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            
            // 1. ZArchiver Sleek System Header & Search
            ZArchiverHeader(
                searchQuery = searchQuery,
                onSearchChange = { viewModel.setSearchQuery(it) },
                isGridView = isGridView,
                onToggleView = { isGridView = !isGridView },
                onSelectAll = { viewModel.selectAll() },
                onClearQuery = { viewModel.setSearchQuery("") },
                onResetWorkspace = {
                    viewModel.initWorkspace(context)
                    Toast.makeText(context, "Workspace database refreshed!", Toast.LENGTH_SHORT).show()
                }
            )

            // 2. Storage Diagnostic Gauge Banner
            StorageDiagnosticBanner(stats = stats)

            Spacer(modifier = Modifier.height(4.dp))

            // 3. Current Directory Level (Breadcrumbs)
            BreadcrumbsSegmentBar(
                breadcrumbs = viewModel.getBreadcrumbs(),
                onNavigate = { viewModel.navigateTo(it) },
                onNavigateUp = { viewModel.navigateUp() },
                isAtRoot = currentDir?.parentFile == null || currentDir?.parentFile?.name == "files"
            )

            // 4. Main Explorer Pane
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                val filteredFiles = viewModel.getFilteredFiles()

                if (filteredFiles.isEmpty()) {
                    EmptyExplorerState(
                        searchQuery = searchQuery,
                        onClearSearch = { viewModel.setSearchQuery("") },
                        onCreateSampleSet = { viewModel.initWorkspace(context) }
                    )
                } else if (isGridView) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(110.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("file_explorer_grid")
                    ) {
                        items(filteredFiles) { file ->
                            FileGridCard(
                                file = file,
                                isSelected = selectedFiles.contains(file),
                                onClick = {
                                    if (selectedFiles.isNotEmpty()) {
                                        viewModel.toggleSelectFile(file)
                                    } else {
                                        handleFileClick(file, viewModel)
                                    }
                                },
                                onLongClick = { viewModel.openProperties(file) },
                                onCheckboxToggle = { viewModel.toggleSelectFile(file) }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("file_explorer_list")
                    ) {
                        items(filteredFiles) { file ->
                            FileListRow(
                                file = file,
                                isSelected = selectedFiles.contains(file),
                                onClick = {
                                    if (selectedFiles.isNotEmpty()) {
                                        viewModel.toggleSelectFile(file)
                                    } else {
                                        handleFileClick(file, viewModel)
                                    }
                                },
                                onLongClick = { viewModel.openProperties(file) },
                                onCheckboxToggle = { viewModel.toggleSelectFile(file) },
                                onActionMenu = {
                                    showRenameDialogTarget = file
                                    renameInput = file.nameWithoutExtension
                                }
                            )
                        }
                    }
                }
            }

            // 5. Active Selections Action Bar Menu (Triggers when checkmarks are active)
            AnimatedVisibility(
                visible = selectedFiles.isNotEmpty(),
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                MultiSelectActionBar(
                    selectedCount = selectedFiles.size,
                    onCompress = {
                        compressArchiveNameInput = "Archive_Backup"
                        showCompressDialog = true
                    },
                    onCopy = { viewModel.copySelected() },
                    onCut = { viewModel.cutSelected() },
                    onDelete = { viewModel.deleteSelected() },
                    onClear = { viewModel.clearSelected() }
                )
            }

            // 6. Persistent Clipboard Buffer Drawer (Floating Paste Bar)
            AnimatedVisibility(
                visible = clipboard.isNotEmpty() && selectedFiles.isEmpty(),
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                ClipboardFloatingActionBanner(
                    clipboardCount = clipboard.size,
                    isCut = isCut,
                    onPaste = { viewModel.paste() },
                    onCancel = { viewModel.clearClipboard() }
                )
            }
        }

        // 7. Floating Quick Tools Trigger
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        ) {
            FloatingActionMenu(
                onCreateFolder = {
                    newFolderNameInput = ""
                    showCreateDirDialog = true
                },
                onCreateFile = {
                    newFileNameInput = ""
                    newFileContentInput = ""
                    showCreateFileDialog = true
                }
            )
        }

        // --- Interactive Modals ---

        // A. Folder Builder Dialog
        if (showCreateDirDialog) {
            AlertDialog(
                onDismissRequest = { showCreateDirDialog = false },
                title = { Text("New Directory", color = TextWhite, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text("Enter name for the nested directory folder:", color = TextMuted, fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = newFolderNameInput,
                            onValueChange = { newFolderNameInput = it },
                            placeholder = { Text("e.g. Backups", color = TextMuted) },
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = GreenPrimary,
                                unfocusedBorderColor = BorderMuted,
                                focusedContainerColor = CardCharcoal,
                                unfocusedContainerColor = CardCharcoal,
                                focusedTextColor = TextWhite,
                                unfocusedTextColor = TextWhite
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary),
                        onClick = {
                            if (newFolderNameInput.isNotBlank()) {
                                viewModel.createFolder(newFolderNameInput.trim())
                                showCreateDirDialog = false
                            }
                        }
                    ) {
                        Text("Build", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCreateDirDialog = false }) {
                        Text("Cancel", color = TextMuted)
                    }
                },
                containerColor = CardCharcoal
            )
        }

        // B. Text Document Builder Dialog
        if (showCreateFileDialog) {
            AlertDialog(
                onDismissRequest = { showCreateFileDialog = false },
                title = { Text("New Text Document", color = TextWhite, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text("Specify name and initial paragraph structure:", color = TextMuted, fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = newFileNameInput,
                            onValueChange = { newFileNameInput = it },
                            placeholder = { Text("e.g. notes.txt", color = TextMuted) },
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = GreenPrimary,
                                unfocusedBorderColor = BorderMuted,
                                focusedContainerColor = CardCharcoal,
                                unfocusedContainerColor = CardCharcoal,
                                focusedTextColor = TextWhite,
                                unfocusedTextColor = TextWhite
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = newFileContentInput,
                            onValueChange = { newFileContentInput = it },
                            placeholder = { Text("File content paragraph...", color = TextMuted) },
                            minLines = 3,
                            maxLines = 5,
                            shape = RoundedCornerShape(8.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = GreenPrimary,
                                unfocusedBorderColor = BorderMuted,
                                focusedContainerColor = CardCharcoal,
                                unfocusedContainerColor = CardCharcoal,
                                focusedTextColor = TextWhite,
                                unfocusedTextColor = TextWhite
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary),
                        onClick = {
                            if (newFileNameInput.isNotBlank()) {
                                viewModel.createTextFile(newFileNameInput.trim(), newFileContentInput)
                                showCreateFileDialog = false
                            }
                        }
                    ) {
                        Text("Write File", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCreateFileDialog = false }) {
                        Text("Cancel", color = TextMuted)
                    }
                },
                containerColor = CardCharcoal
            )
        }

        // C. Rename Dialog Drawer
        showRenameDialogTarget?.let { file ->
            AlertDialog(
                onDismissRequest = { showRenameDialogTarget = null },
                title = { Text("Rename ${if (file.isDirectory) "Directory" else "File"}", color = TextWhite, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text("Specify a new moniker:", color = TextMuted, fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = renameInput,
                            onValueChange = { renameInput = it },
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = GreenPrimary,
                                unfocusedBorderColor = BorderMuted,
                                focusedContainerColor = CardCharcoal,
                                unfocusedContainerColor = CardCharcoal,
                                focusedTextColor = TextWhite,
                                unfocusedTextColor = TextWhite
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary),
                        onClick = {
                            if (renameInput.isNotBlank()) {
                                viewModel.renameFile(file, renameInput.trim())
                                showRenameDialogTarget = null
                            }
                        }
                    ) {
                        Text("Apply", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRenameDialogTarget = null }) {
                        Text("Cancel", color = TextMuted)
                    }
                },
                containerColor = CardCharcoal
            )
        }

        // D. Compression Archive Custom Name Builder Dialog
        if (showCompressDialog) {
            AlertDialog(
                onDismissRequest = { showCompressDialog = false },
                title = { Text("ZIP Compression Settings", color = TextWhite, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text("Target ZIP archive file name:", color = TextMuted, fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = compressArchiveNameInput,
                            onValueChange = { compressArchiveNameInput = it },
                            placeholder = { Text("Archive", color = TextMuted) },
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = GreenPrimary,
                                unfocusedBorderColor = BorderMuted,
                                focusedContainerColor = CardCharcoal,
                                unfocusedContainerColor = CardCharcoal,
                                focusedTextColor = TextWhite,
                                unfocusedTextColor = TextWhite
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary),
                        onClick = {
                            if (compressArchiveNameInput.isNotBlank()) {
                                viewModel.compressSelected(compressArchiveNameInput.trim())
                                showCompressDialog = false
                            }
                        }
                    ) {
                        Text("ZIP Compress", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCompressDialog = false }) {
                        Text("Cancel", color = TextMuted)
                    }
                },
                containerColor = CardCharcoal
            )
        }

        // E. Standard ZIP Preview & Extraction Dialog Modal
        zipPreviewTarget?.let { pair ->
            val zipFile = pair.first
            val entries = pair.second

            AlertDialog(
                onDismissRequest = { viewModel.closeZipPreview() },
                title = {
                    Column {
                        Text("Archive Manager", color = TextWhite, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(zipFile.name, color = GreenPrimary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("ARCHIVED METADATA (${entries.size} entries)", color = TextMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        // Entries Scroller box
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 160.dp),
                            colors = CardDefaults.cardColors(containerColor = DarkSlateBg),
                            border = BorderStroke(1.dp, BorderMuted)
                        ) {
                            if (entries.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                                    Text("[Empty Archive]", color = TextMuted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    items(entries) { entry ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(
                                                imageVector = if (entry.endsWith("/")) Icons.Default.Folder else Icons.Default.InsertDriveFile,
                                                contentDescription = null,
                                                tint = if (entry.endsWith("/")) GreenPrimary else AccentCyan,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = entry,
                                                color = TextWhite,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Inflate options:", color = TextWhite, fontSize = 12.sp)
                    }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = AccentCyan),
                            onClick = {
                                viewModel.extractZip(zipFile, extractHere = true)
                                viewModel.closeZipPreview()
                            }
                        ) {
                            Text("Extract Here", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary),
                            onClick = {
                                viewModel.extractZip(zipFile, extractHere = false)
                                viewModel.closeZipPreview()
                            }
                        ) {
                            Text("Extract to Folder", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.closeZipPreview() }) {
                        Text("Close", color = TextMuted)
                    }
                },
                containerColor = CardCharcoal
            )
        }

        // F. Material File Properties Drawer (Checksum + Monospace Raw HEX snippet view)
        propertiesTarget?.let { file ->
            val sizeFormatted = remember(file) { formatFileSize(file.length()) }
            val md5 = remember(file) { viewModel.calculateMD5(file) }
            val hexSnippet = remember(file) { viewModel.getHexSnippet(file) }
            val permissions = remember(file) { viewModel.formatFilePermissions(file) }
            val date = remember(file) {
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(file.lastModified()))
            }

            AlertDialog(
                onDismissRequest = { viewModel.closeProperties() },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = getFileIcon(file),
                            contentDescription = null,
                            tint = getIconColor(file),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("File Properties", color = TextWhite, fontWeight = FontWeight.Bold)
                    }
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        PropertyField("NAME", file.name)
                        PropertyField("PATH", file.absolutePath)
                        PropertyField("MODIFIED", date)
                        PropertyField("SIZE", if (file.isDirectory) "[Directory]" else "$sizeFormatted (${file.length()} bytes)")
                        PropertyField("POSIX MOCK", permissions)
                        
                        if (!file.isDirectory) {
                            PropertyField("MD5 CHECKSUM", md5)
                            Spacer(modifier = Modifier.height(10.dp))
                            
                            Text("BINARY HEX DUMP SNIPPET", color = GreenPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                            Spacer(modifier = Modifier.height(4.dp))
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, BorderMuted, RoundedCornerShape(6.dp)),
                                colors = CardDefaults.cardColors(containerColor = Color.Black)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    Text(
                                        text = hexSnippet,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        color = GreenPrimary,
                                        lineHeight = 13.sp
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                            onClick = {
                                viewModel.deleteFile(file)
                                viewModel.closeProperties()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Delete File from Storage", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { viewModel.closeProperties() }) {
                        Text("Close Inspector", color = GreenPrimary, fontWeight = FontWeight.Bold)
                    }
                },
                containerColor = CardCharcoal
            )
        }

        // G. Real Inline Text Document Editor Dialog
        textEditTarget?.let { pair ->
            val file = pair.first
            var editorContent by remember { mutableStateOf(pair.second) }

            Dialog(onDismissRequest = { viewModel.closeTextEditor() }) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.85f),
                    colors = CardDefaults.cardColors(containerColor = CardCharcoal),
                    border = BorderStroke(1.dp, GreenPrimary.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("In-App Text Editor", color = TextWhite, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(file.name, color = GreenPrimary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { viewModel.closeTextEditor() }) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = TextMuted)
                            }
                        }
                        
                        // Workspace editor box
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .background(DarkSlateBg, RoundedCornerShape(8.dp))
                                .border(1.dp, BorderMuted, RoundedCornerShape(8.dp))
                                .padding(8.dp)
                        ) {
                            BasicTextField(
                                value = editorContent,
                                onValueChange = { editorContent = it },
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    color = TextWhite,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                ),
                                cursorBrush = Brush.verticalGradient(listOf(GreenPrimary, GreenPrimary)),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .testTag("text_editor_field")
                            )
                        }
                        
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { viewModel.closeTextEditor() }) {
                                Text("Discard", color = TextMuted)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary),
                                onClick = {
                                    viewModel.saveEditedText(file, editorContent)
                                }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Save, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Save Changes", color = Color.Black, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// Dialog property field helper
@Composable
fun PropertyField(label: String, valText: String) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(label, color = GreenPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        Text(valText, color = TextWhite, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

// Action selection handler
private fun handleFileClick(file: File, viewModel: FileManagerViewModel) {
    if (file.isDirectory) {
        viewModel.navigateTo(file)
    } else {
        when (file.extension.lowercase()) {
            "zip" -> viewModel.openZipPreview(file)
            "txt", "kt", "properties", "xml", "json" -> viewModel.openTextEditor(file)
            else -> viewModel.openProperties(file)
        }
    }
}

// Header Composable with Modern HUD layout
@Composable
fun ZArchiverHeader(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    isGridView: Boolean,
    onToggleView: () -> Unit,
    onSelectAll: () -> Unit,
    onClearQuery: () -> Unit,
    onResetWorkspace: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(0.dp, 0.dp, 16.dp, 16.dp))
            .border(1.dp, BorderMuted, RoundedCornerShape(0.dp, 0.dp, 16.dp, 16.dp)),
        colors = CardDefaults.cardColors(containerColor = CardCharcoal)
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            // Main Branding
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Brush.radialGradient(listOf(GreenPrimary, Color(0xFF1B5E20))))
                            .padding(6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Inventory2,
                            contentDescription = "ZArchiver Lite Pro Logo",
                            tint = Color.Black,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            "ZARCHIVER LITE",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp,
                            color = TextWhite,
                            letterSpacing = 2.sp
                        )
                        Text(
                            "Material File Engine & Archiver v2.4",
                            fontSize = 10.sp,
                            color = TextMuted,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onResetWorkspace) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reset Sandbox", tint = GreenPrimary)
                    }
                    IconButton(onClick = onToggleView) {
                        Icon(
                            imageVector = if (isGridView) Icons.Default.ViewList else Icons.Default.GridView,
                            contentDescription = "Toggle View",
                            tint = TextWhite
                        )
                    }
                    IconButton(onClick = onSelectAll) {
                        Icon(Icons.Default.SelectAll, contentDescription = "Select All", tint = TextWhite)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Inline Search box
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("file_search_bar"),
                placeholder = { Text("Search files and archives...", color = TextMuted, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = onClearQuery) {
                            Icon(Icons.Default.Close, contentDescription = "Clear Search", tint = TextMuted)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = GreenPrimary,
                    unfocusedBorderColor = BorderMuted,
                    focusedContainerColor = DarkSlateBg,
                    unfocusedContainerColor = DarkSlateBg,
                    focusedTextColor = TextWhite,
                    unfocusedTextColor = TextWhite
                )
            )
        }
    }
}

// Circular Gauge/Dashboard representing used storage space
@Composable
fun StorageDiagnosticBanner(stats: StorageStats) {
    val progress = remember(stats) {
        if (stats.limitBytes == 0L) 0f else (stats.usedBytes.toFloat() / stats.limitBytes.toFloat()).coerceIn(0f, 1f)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .border(1.dp, BorderMuted, RoundedCornerShape(12.dp)),
        colors = CardDefaults.cardColors(containerColor = CardCharcoal)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Analytics, contentDescription = null, tint = GreenPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "STORAGE DIAGNOSTICS & TELEMETRY",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextWhite,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = GreenPrimary.copy(alpha = 0.15f)),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        "${String.format("%.1f", progress * 100f)}% CAPACITY",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = GreenPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Progress bar indexer
            LinearProgressIndicator(
                progress = progress,
                color = GreenPrimary,
                trackColor = BorderMuted,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Multi-segment storage stats
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StorageCategoryTag("ARCHIVES", formatFileSize(stats.archivesBytes), AccentAmber)
                StorageCategoryTag("DOCUMENTS", formatFileSize(stats.docsBytes), AccentCyan)
                StorageCategoryTag("IMAGES", formatFileSize(stats.imagesBytes), GreenPrimary)
                StorageCategoryTag("DIRECTORY COUNT", "${stats.folderCount} F / ${stats.fileCount} u", TextWhite)
            }
        }
    }
}

@Composable
fun StorageCategoryTag(label: String, valText: String, accentColor: Color) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(accentColor)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(label, fontSize = 8.sp, color = TextMuted, fontFamily = FontFamily.Monospace)
        }
        Text(valText, fontSize = 11.sp, color = TextWhite, fontWeight = FontWeight.Bold)
    }
}

// Breadcrumbs Navigator Composable
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BreadcrumbsSegmentBar(
    breadcrumbs: List<File>,
    onNavigate: (File) -> Unit,
    onNavigateUp: () -> Unit,
    isAtRoot: Boolean
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .border(1.dp, BorderMuted, RoundedCornerShape(8.dp)),
        colors = CardDefaults.cardColors(containerColor = CardCharcoal)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onNavigateUp,
                enabled = !isAtRoot,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = "Back Parent",
                    tint = if (isAtRoot) TextMuted else GreenPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
            
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    breadcrumbs.forEachIndexed { idx, segment ->
                        Text(
                            text = if (idx == 0) "ROOT" else segment.name,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (idx == breadcrumbs.size - 1) GreenPrimary else TextWhite,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onNavigate(segment) }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                .testTag("breadcrumb_segment_${idx}")
                        )
                        if (idx < breadcrumbs.size - 1) {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// List design row
@Composable
fun FileListRow(
    file: File,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCheckboxToggle: () -> Unit,
    onActionMenu: () -> Unit
) {
    val bg = if (isSelected) CardSelected else CardCharcoal
    val border = if (isSelected) GreenPrimary.copy(alpha = 0.5f) else BorderMuted
    val lastMod = remember(file) {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(file.lastModified()))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .border(1.dp, border, RoundedCornerShape(8.dp))
            .testTag("file_row_${file.name.replace(" ", "_").lowercase()}"),
        colors = CardDefaults.cardColors(containerColor = bg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Checked indicator selector box
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onCheckboxToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = GreenPrimary,
                    uncheckedColor = TextMuted,
                    checkmarkColor = Color.Black
                ),
                modifier = Modifier
                    .size(24.dp)
                    .testTag("checkbox_${file.name.replace(" ", "_").lowercase()}")
            )
            Spacer(modifier = Modifier.width(8.dp))

            // File Icon
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = getFileIcon(file),
                    contentDescription = null,
                    tint = getIconColor(file),
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))

            // File descriptor info
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    color = TextWhite,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (file.isDirectory) "Folder" else formatFileSize(file.length()),
                        fontSize = 10.sp,
                        color = TextMuted
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "•  $lastMod",
                        fontSize = 10.sp,
                        color = TextMuted
                    )
                }
            }

            // Quick Rename Trigger Button
            IconButton(onClick = onActionMenu) {
                Icon(Icons.Default.Edit, contentDescription = "Rename", tint = TextMuted, modifier = Modifier.size(16.dp))
            }
        }
    }
}

// Alternate Grid Card Design representation
@Composable
fun FileGridCard(
    file: File,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCheckboxToggle: () -> Unit
) {
    val bg = if (isSelected) CardSelected else CardCharcoal
    val border = if (isSelected) GreenPrimary.copy(alpha = 0.5f) else BorderMuted

    Card(
        modifier = Modifier
            .width(110.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .border(1.dp, border, RoundedCornerShape(10.dp)),
        colors = CardDefaults.cardColors(containerColor = bg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onCheckboxToggle() },
                    colors = CheckboxDefaults.colors(checkedColor = GreenPrimary),
                    modifier = Modifier.size(20.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = getFileIcon(file),
                    contentDescription = null,
                    tint = getIconColor(file),
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = file.name,
                color = TextWhite,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = if (file.isDirectory) "Folder" else formatFileSize(file.length()),
                fontSize = 9.sp,
                color = TextMuted,
                maxLines = 1
            )
        }
    }
}

// Custom FAB with nested builder operations
@Composable
fun FloatingActionMenu(
    onCreateFolder: () -> Unit,
    onCreateFile: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.End) {
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier.padding(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End
            ) {
                FloatingActionButton(
                    onClick = {
                        onCreateFolder()
                        expanded = false
                    },
                    containerColor = CardCharcoal,
                    contentColor = GreenPrimary,
                    modifier = Modifier.size(44.dp),
                    shape = RoundedCornerShape(50)
                ) {
                    Icon(Icons.Default.CreateNewFolder, contentDescription = "Create Directory", modifier = Modifier.size(20.dp))
                }
                FloatingActionButton(
                    onClick = {
                        onCreateFile()
                        expanded = false
                    },
                    containerColor = CardCharcoal,
                    contentColor = AccentCyan,
                    modifier = Modifier.size(44.dp),
                    shape = RoundedCornerShape(50)
                ) {
                    Icon(Icons.Default.NoteAdd, contentDescription = "Create File", modifier = Modifier.size(20.dp))
                }
            }
        }

        FloatingActionButton(
            onClick = { expanded = !expanded },
            containerColor = GreenPrimary,
            contentColor = Color.Black,
            modifier = Modifier.testTag("floating_add_action"),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(
                imageVector = if (expanded) Icons.Default.Close else Icons.Default.Add,
                contentDescription = "Trigger Quick Tools",
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

// Checked Multi select actionable footer bar
@Composable
fun MultiSelectActionBar(
    selectedCount: Int,
    onCompress: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .border(1.dp, GreenPrimary.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .testTag("multi_select_bar"),
        colors = CardDefaults.cardColors(containerColor = CardCharcoal)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "$selectedCount Selected",
                    color = GreenPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    "Launch operations on entries",
                    color = TextMuted,
                    fontSize = 9.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onCompress) {
                    Icon(Icons.Default.Archive, contentDescription = "ZIP Compress", tint = AccentAmber)
                }
                IconButton(onClick = onCopy) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy Items", tint = AccentCyan)
                }
                IconButton(onClick = onCut) {
                    Icon(Icons.Default.ContentCut, contentDescription = "Cut Items", tint = TextWhite)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Items", tint = Color(0xFFEF5350))
                }
                IconButton(onClick = onClear) {
                    Icon(Icons.Default.Clear, contentDescription = "Clear Selected Selection", tint = TextMuted)
                }
            }
        }
    }
}

// Clipboard Paste Actions floating overlay HUD
@Composable
fun ClipboardFloatingActionBanner(
    clipboardCount: Int,
    isCut: Boolean,
    onPaste: () -> Unit,
    onCancel: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .border(1.dp, AccentCyan, RoundedCornerShape(12.dp)),
        colors = CardDefaults.cardColors(containerColor = CardCharcoal)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isCut) Icons.Default.ContentCut else Icons.Default.ContentCopy,
                    contentDescription = null,
                    tint = AccentCyan
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Clipboard Buffer: $clipboardCount items",
                        color = TextWhite,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    Text(
                        text = if (isCut) "Paste cuts to relocate" else "Paste copies to replicate",
                        color = TextMuted,
                        fontSize = 9.sp
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = AccentCyan),
                    onClick = onPaste
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Paste Here", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
                OutlinedButton(
                    border = BorderStroke(1.dp, BorderMuted),
                    onClick = onCancel
                ) {
                    Text("Clear", color = TextWhite, fontSize = 11.sp)
                }
            }
        }
    }
}

// Empty explorer fallback
@Composable
fun EmptyExplorerState(
    searchQuery: String,
    onClearSearch: () -> Unit,
    onCreateSampleSet: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(50))
                    .background(BorderMuted),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (searchQuery.isNotEmpty()) Icons.Default.SearchOff else Icons.Default.FolderOff,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = if (searchQuery.isNotEmpty()) "NO MATCHING SIGNALS" else "DIRECTORY IS EMPTY",
                color = TextWhite,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (searchQuery.isNotEmpty()) {
                    "Your search query '$searchQuery' didn't yield matches. Adjust filters."
                } else {
                    "No physical payload resides here yet. Populate with new folders/files using the FAB."
                },
                color = TextMuted,
                fontSize = 12.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            if (searchQuery.isNotEmpty()) {
                OutlinedButton(
                    onClick = onClearSearch,
                    border = BorderStroke(1.dp, BorderMuted)
                ) {
                    Text("Clear Filter Query", color = GreenPrimary)
                }
            } else {
                Button(
                    onClick = { onCreateSampleSet() },
                    colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoMode, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Preload ZArchiver Sample Set", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// Helper methods for presentation sizing and rich icon assignments
fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = listOf("B", "KB", "MB", "GB", "TB")
    val digitGroups = (Math.log10(bytes.toDouble()) / Math.log10(1024.0)).toInt()
    return String.format(Locale.US, "%.1f %s", bytes / Math.pow(1024.0, digitGroups.toDouble()), units[digitGroups])
}

fun getFileIcon(file: File): androidx.compose.ui.graphics.vector.ImageVector {
    if (file.isDirectory) return Icons.Default.FolderOpen
    return when (file.extension.lowercase()) {
        "zip", "rar", "7z", "tar", "gz" -> Icons.Default.FolderZip
        "txt", "pdf", "doc", "docx" -> Icons.Default.Description
        "png", "jpg", "jpeg", "webp", "gif" -> Icons.Default.Image
        "kt", "properties", "xml", "json" -> Icons.Default.Terminal
        else -> Icons.Default.InsertDriveFile
    }
}

fun getIconColor(file: File): Color {
    if (file.isDirectory) return GreenPrimary
    return when (file.extension.lowercase()) {
        "zip", "rar", "7z", "tar", "gz" -> AccentAmber
        "txt" -> TextWhite
        "pdf" -> Color(0xFFEF5350)
        "png", "jpg", "jpeg", "webp", "gif" -> AccentCyan
        "kt", "properties", "xml", "json" -> Color(0xFFCE93D8)
        else -> TextMuted
    }
}
