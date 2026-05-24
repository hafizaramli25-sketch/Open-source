package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.*
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class StorageStats(
    val totalBytes: Long,
    val usedBytes: Long,
    val limitBytes: Long = 2048 * 1024, // 2MB sandbox space limit for statistics
    val archivesBytes: Long,
    val docsBytes: Long,
    val imagesBytes: Long,
    val othersBytes: Long,
    val fileCount: Int,
    val folderCount: Int
)

class FileManagerViewModel : ViewModel() {

    private lateinit var workspaceRoot: File

    private val _currentDirectory = MutableStateFlow<File?>(null)
    val currentDirectory: StateFlow<File?> = _currentDirectory.asStateFlow()

    private val _filesList = MutableStateFlow<List<File>>(emptyList())
    val filesList: StateFlow<List<File>> = _filesList.asStateFlow()

    private val _selectedFiles = MutableStateFlow<Set<File>>(emptySet())
    val selectedFiles: StateFlow<Set<File>> = _selectedFiles.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _clipboard = MutableStateFlow<Set<File>>(emptySet())
    val clipboard: StateFlow<Set<File>> = _clipboard.asStateFlow()

    private val _isCut = MutableStateFlow(false)
    val isCut: StateFlow<Boolean> = _isCut.asStateFlow()

    // Dialog & UI flows
    private val _activePropertiesFile = MutableStateFlow<File?>(null)
    val activePropertiesFile: StateFlow<File?> = _activePropertiesFile.asStateFlow()

    private val _activeZipPreview = MutableStateFlow<Pair<File, List<String>>?>(null)
    val activeZipPreview: StateFlow<Pair<File, List<String>>?> = _activeZipPreview.asStateFlow()

    private val _activeTextEdit = MutableStateFlow<Pair<File, String>?>(null)
    val activeTextEdit: StateFlow<Pair<File, String>?> = _activeTextEdit.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _storageStats = MutableStateFlow(StorageStats(0, 0, 2048 * 1024, 0, 0, 0, 0, 0, 0))
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    fun initWorkspace(context: Context) {
        workspaceRoot = File(context.filesDir, "workspace")
        if (!workspaceRoot.exists()) {
            workspaceRoot.mkdirs()
        }

        // Initialize mock folders and sample files if empty
        val children = workspaceRoot.listFiles()
        if (children == null || children.isEmpty()) {
            setupSampleFiles(context)
        }

        _currentDirectory.value = workspaceRoot
        refresh()
    }

    private fun setupSampleFiles(context: Context) {
        try {
            val docs = File(workspaceRoot, "Documents").apply { mkdirs() }
            File(docs, "project_notes.txt").writeText("""
                ===== ZARCHIVER LITE PRO =====
                User Session: Active
                Device Directory: Internal Sandbox
                
                Welcome to ZArchiver Lite - a professional material-design file archive manager built in Jetpack Compose.
                
                This workspace represents a fully simulated virtual file system running inside the Android Sandboxed Filesystem (context.filesDir). It conducts REAL local file creations, directory trees, file writes, direct ZIP compressions, and ZIP inflations.
                
                Features to Try:
                1. Navigating: Click on folders to transition through nested breadcrumbs.
                2. Real Compressor: Multi-select some files, click "Compress to ZIP", enter a name, and observe the ZIP output!
                3. Direct Extractor: Select "Archives / sample_source.zip". Click "Extract Here" to real-time unzip its payload!
                4. Built-In Text Editor: Click this TXT file. You can read it, edit contents directly in a text editor, and click Save.
                5. Checksum Hex Inspector: Long-press any file to see standard file attributes, Drwxr Unix permissions, MD5 checksum hashes, and custom Hex output snippets.
                
                Utilize the (+) Floating Action Button at the bottom-right to build new file ecosystems or folder paths dynamically!
            """.trimIndent())

            File(docs, "todo.txt").writeText("""
                - [x] Integrate high contrast dark slate visual style
                - [ ] Run real-time multi-file compression test
                - [ ] Edit a text file in-app and confirm writes
                - [ ] Perform recursive ZIP archive extraction
                - [ ] Enjoy Material 3 design ergonomics!
            """.trimIndent())

            val downloads = File(workspaceRoot, "Downloads").apply { mkdirs() }
            File(downloads, "invoice.pdf").writeText("[PDF-1.4 Mock Binary Object Stream] Total: \$142.50. MD5 Checksum correct.")
            File(downloads, "script_runner.kt").writeText("""
                package com.example.scripts
                
                fun getStatus(): String {
                    return "ZArchiver Engine Online: Live Sync Active"
                }
            """.trimIndent())

            val pictures = File(workspaceRoot, "Pictures").apply { mkdirs() }
            File(pictures, "mountains.png").writeText("[PNG-Image Octet Standard Chunk Payload]")
            File(pictures, "avatar.jpg").writeText("[JFIF JPEG compressed image payload bytes]")

            val archives = File(workspaceRoot, "Archives").apply { mkdirs() }
            val zipFile = File(archives, "sample_source.zip")
            
            // Generate a REAL zip archive! Let's zip a mini txt file so users can extract it immediately!
            val readmeTemp = File(context.cacheDir, "unzipped_readme.txt").apply {
                writeText("Congratulations! This read_me file was successfully extracted from a real ZIP archive using physical Kotlin ZipInputStream/Inflator Streams!")
            }
            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                val entry = ZipEntry("unzipped_readme.txt")
                zos.putNextEntry(entry)
                val bytes = readmeTemp.readBytes()
                zos.write(bytes, 0, bytes.size)
                zos.closeEntry()
            }
            readmeTemp.delete()

        } catch (e: Exception) {
            e.printStackTrace()
            showToast("Error pre-populating storage: ${e.localizedMessage}")
        }
    }

    fun refresh() {
        val dir = _currentDirectory.value ?: return
        val list = dir.listFiles()?.toList() ?: emptyList()
        _filesList.value = list.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
        recalculateStats()
    }

    fun navigateTo(dir: File) {
        if (dir.isDirectory) {
            _currentDirectory.value = dir
            clearSelected()
            _searchQuery.value = ""
            refresh()
        }
    }

    fun navigateUp() {
        val dir = _currentDirectory.value ?: return
        if (dir.absolutePath != workspaceRoot.absolutePath) {
            navigateTo(dir.parentFile ?: workspaceRoot)
        }
    }

    fun getBreadcrumbs(): List<File> {
        val crumbs = mutableListOf<File>()
        var current: File? = _currentDirectory.value ?: return emptyList()
        while (current != null && current.absolutePath.startsWith(workspaceRoot.absolutePath)) {
            crumbs.add(0, current)
            if (current.absolutePath == workspaceRoot.absolutePath) break
            current = current.parentFile
        }
        return crumbs
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleSelectFile(file: File) {
        val current = _selectedFiles.value.toMutableSet()
        if (current.contains(file)) {
            current.remove(file)
        } else {
            current.add(file)
        }
        _selectedFiles.value = current
    }

    fun selectAll() {
        _selectedFiles.value = _filesList.value.toSet()
    }

    fun clearSelected() {
        _selectedFiles.value = emptySet()
    }

    fun getFilteredFiles(): List<File> {
        val q = _searchQuery.value
        val list = _filesList.value
        if (q.isBlank()) return list
        return list.filter { it.name.contains(q, ignoreCase = true) }
    }

    // --- File Operations ---

    fun createFolder(name: String) {
        val current = _currentDirectory.value ?: return
        val newFolder = File(current, name)
        if (newFolder.exists()) {
            showToast("Directory already exists!")
            return
        }
        if (newFolder.mkdirs()) {
            showToast("Folder created: $name")
            refresh()
        } else {
            showToast("Failed to create folder.")
        }
    }

    fun createTextFile(name: String, content: String) {
        val current = _currentDirectory.value ?: return
        val formattedName = if (name.endsWith(".txt")) name else "$name.txt"
        val newFile = File(current, formattedName)
        if (newFile.exists()) {
            showToast("File already exists!")
            return
        }
        try {
            newFile.writeText(content)
            showToast("File created: $formattedName")
            refresh()
        } catch (e: Exception) {
            showToast("Error creating file: ${e.localizedMessage}")
        }
    }

    fun renameFile(file: File, newName: String) {
        val parent = file.parentFile ?: return
        val extension = file.extension
        val finalName = if (file.isDirectory || extension.isBlank() || newName.endsWith(".$extension")) {
            newName
        } else {
            "$newName.$extension"
        }
        val target = File(parent, finalName)
        if (target.exists()) {
            showToast("Target name already exists!")
            return
        }
        if (file.renameTo(target)) {
            showToast("Renamed successfully")
            refresh()
        } else {
            showToast("Failed to rename")
        }
    }

    fun deleteFile(file: File) {
        viewModelScope.launch {
            val success = file.deleteRecursively()
            if (success) {
                showToast("Deleted ${file.name}")
                removeSelected(file)
                refresh()
            } else {
                showToast("Failed to delete ${file.name}")
            }
        }
    }

    fun deleteSelected() {
        viewModelScope.launch {
            val selected = _selectedFiles.value
            var successCount = 0
            for (file in selected) {
                if (file.deleteRecursively()) {
                    successCount++
                }
            }
            showToast("Deleted $successCount entries")
            clearSelected()
            refresh()
        }
    }

    private fun removeSelected(file: File) {
        val current = _selectedFiles.value.toMutableSet()
        current.remove(file)
        _selectedFiles.value = current
    }

    // --- Clipboard ---

    fun copySelected() {
        _clipboard.value = _selectedFiles.value.toSet()
        _isCut.value = false
        showToast("Copied ${_clipboard.value.size} items to clipboard")
        clearSelected()
    }

    fun cutSelected() {
        _clipboard.value = _selectedFiles.value.toSet()
        _isCut.value = true
        showToast("Cut ${_clipboard.value.size} items to clipboard")
        clearSelected()
    }

    fun paste() {
        val current = _currentDirectory.value ?: return
        val items = _clipboard.value
        val cut = _isCut.value

        viewModelScope.launch {
            try {
                var count = 0
                for (src in items) {
                    if (!src.exists()) continue
                    // Skip pasting folder into itself
                    if (current.absolutePath.startsWith(src.absolutePath + File.separator) || current.absolutePath == src.absolutePath) {
                        showToast("Cannot copy folder to containing subdirectory or itself")
                        continue
                    }

                    val dest = File(current, src.name)
                    if (dest.exists()) {
                        showToast("'${src.name}' already exists in target folder, skipping")
                        continue
                    }

                    if (cut) {
                        if (src.renameTo(dest)) {
                            count++
                        } else {
                            // Fallback to copy and delete
                            src.copyRecursively(dest)
                            src.deleteRecursively()
                            count++
                        }
                    } else {
                        src.copyRecursively(dest)
                        count++
                    }
                }
                showToast("Pasted $count items successfully")
                if (cut) {
                    _clipboard.value = emptySet()
                }
                refresh()
            } catch (e: Exception) {
                showToast("Paste operation error: ${e.localizedMessage}")
            }
        }
    }

    fun clearClipboard() {
        _clipboard.value = emptySet()
    }

    // --- Real ZIP Compression & Extraction (Pro ZArchiver engine) ---

    fun compressSelected(archiveName: String) {
        val current = _currentDirectory.value ?: return
        val selected = _selectedFiles.value.toList()
        if (selected.isEmpty()) {
            showToast("No files selected to compress!")
            return
        }

        val nameFormatted = if (archiveName.endsWith(".zip")) archiveName else "$archiveName.zip"
        val zipFile = File(current, nameFormatted)

        if (zipFile.exists()) {
            showToast("Archive with this name already exists!")
            return
        }

        viewModelScope.launch {
            try {
                ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                    for (file in selected) {
                        zipFileOrDirectory(file, file.name, zos)
                    }
                }
                showToast("Archive created: $nameFormatted")
                clearSelected()
                refresh()
            } catch (e: Exception) {
                showToast("Compression failed: ${e.localizedMessage}")
            }
        }
    }

    private fun zipFileOrDirectory(file: File, relativePath: String, zos: ZipOutputStream) {
        if (file.isDirectory) {
            val children = file.listFiles()
            if (children == null || children.isEmpty()) {
                // Generate directory entry
                val zipEntry = ZipEntry("$relativePath/")
                zos.putNextEntry(zipEntry)
                zos.closeEntry()
            } else {
                for (child in children) {
                    zipFileOrDirectory(child, "$relativePath/${child.name}", zos)
                }
            }
        } else {
            FileInputStream(file).use { fis ->
                val zipEntry = ZipEntry(relativePath)
                zos.putNextEntry(zipEntry)
                val buffer = ByteArray(4096)
                var len: Int
                while (fis.read(buffer).also { len = it } > 0) {
                    zos.write(buffer, 0, len)
                }
                zos.closeEntry()
            }
        }
    }

    fun extractZip(zipFile: File, extractHere: Boolean) {
        val current = _currentDirectory.value ?: return
        val targetFolder = if (extractHere) {
            current
        } else {
            // Extract into a subfolder named after the ZIP
            File(current, zipFile.nameWithoutExtension).apply { mkdirs() }
        }

        viewModelScope.launch {
            try {
                ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
                    var entry = zis.nextEntry
                    val buffer = ByteArray(4096)
                    while (entry != null) {
                        val file = File(targetFolder, entry.name)
                        // Safety: prevent Zip Slip vulnerability
                        if (!file.canonicalPath.startsWith(targetFolder.canonicalPath)) {
                            throw SecurityException("Zip entry lies outside target directory footprint!")
                        }

                        if (entry.isDirectory) {
                            file.mkdirs()
                        } else {
                            file.parentFile?.mkdirs()
                            FileOutputStream(file).use { fos ->
                                var len: Int
                                while (zis.read(buffer).also { len = it } > 0) {
                                    fos.write(buffer, 0, len)
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
                showToast("Successfully extracted: ${zipFile.name}")
                refresh()
            } catch (e: Exception) {
                showToast("Extraction failed: ${e.localizedMessage}")
            }
        }
    }

    fun openZipPreview(zipFile: File) {
        viewModelScope.launch {
            val entries = mutableListOf<String>()
            try {
                ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        entries.add(entry.name)
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
                _activeZipPreview.value = Pair(zipFile, entries)
            } catch (e: Exception) {
                showToast("Cannot read zip: ${e.localizedMessage}")
            }
        }
    }

    fun closeZipPreview() {
        _activeZipPreview.value = null
    }

    // --- In-app Inline Text Editor ---

    fun openTextEditor(file: File) {
        viewModelScope.launch {
            try {
                val content = file.readText()
                _activeTextEdit.value = Pair(file, content)
            } catch (e: Exception) {
                showToast("Cannot load text file: ${e.localizedMessage}")
            }
        }
    }

    fun closeTextEditor() {
        _activeTextEdit.value = null
    }

    fun saveEditedText(file: File, newContent: String) {
        viewModelScope.launch {
            try {
                file.writeText(newContent)
                showToast("File saved: ${file.name}")
                closeTextEditor()
                refresh()
            } catch (e: Exception) {
                showToast("Save failed: ${e.localizedMessage}")
            }
        }
    }

    // --- Properties dialog & Hex inspector ---

    fun openProperties(file: File) {
        _activePropertiesFile.value = file
    }

    fun closeProperties() {
        _activePropertiesFile.value = null
    }

    fun calculateMD5(file: File): String {
        if (file.isDirectory) return "N/A"
        return try {
            val digest = MessageDigest.getInstance("MD5")
            val buffer = ByteArray(1024)
            var read: Int
            FileInputStream(file).use { fis ->
                while (fis.read(buffer).also { read = it } > 0) {
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { String.format("%02x", it) }.uppercase()
        } catch (e: Exception) {
            "Error hashing"
        }
    }

    fun getHexSnippet(file: File): String {
        if (file.isDirectory) return "[Directory cannot be byte-read]"
        return try {
            val bytes = file.readBytes()
            if (bytes.isEmpty()) return "[Empty File]"
            val sb = StringBuilder()
            val limit = bytes.size.coerceAtMost(96)
            for (i in 0 until limit step 8) {
                val lineLimit = (i + 8).coerceAtMost(limit)
                sb.append(String.format("%04X  ", i))
                for (j in i until lineLimit) {
                    sb.append(String.format("%02X ", bytes[j]))
                }
                val padding = (8 - (lineLimit - i)) * 3
                if (padding > 0) sb.append(" ".repeat(padding))
                sb.append(" |")
                for (j in i until lineLimit) {
                    val ch = bytes[j].toInt().toChar()
                    if (ch in ' '..'~') sb.append(ch) else sb.append('.')
                }
                sb.append("|\n")
            }
            if (bytes.size > 96) sb.append("... [truncated to 96 bytes] ...")
            sb.toString()
        } catch (e: Exception) {
            "[Binary hex parsing exception]"
        }
    }

    fun formatFilePermissions(file: File): String {
        val sb = StringBuilder()
        sb.append(if (file.isDirectory) "d" else "-")
        sb.append(if (file.canRead()) "r" else "-")
        sb.append(if (file.canWrite()) "w" else "-")
        sb.append(if (file.canExecute()) "x" else "-")
        sb.append("r-xr-x (POSIX mock)")
        return sb.toString()
    }

    fun getBookmarks(): List<File> {
        if (!::workspaceRoot.isInitialized) return emptyList()
        val bookmarksList = mutableListOf(workspaceRoot)
        val docFolder = File(workspaceRoot, "Documents")
        val dlFolder = File(workspaceRoot, "Downloads")
        val picFolder = File(workspaceRoot, "Pictures")
        val archFolder = File(workspaceRoot, "Archives")

        if (docFolder.exists()) bookmarksList.add(docFolder)
        if (dlFolder.exists()) bookmarksList.add(dlFolder)
        if (picFolder.exists()) bookmarksList.add(picFolder)
        if (archFolder.exists()) bookmarksList.add(archFolder)

        return bookmarksList
    }

    // --- Statistics Helper ---

    private fun recalculateStats() {
        if (!::workspaceRoot.isInitialized) return
        viewModelScope.launch {
            var totalBytes: Long = 0
            var archivesBytes: Long = 0
            var docsBytes: Long = 0
            var imagesBytes: Long = 0
            var othersBytes: Long = 0
            var fileCount = 0
            var folderCount = 0

            fun scanDir(dir: File) {
                val list = dir.listFiles() ?: return
                for (file in list) {
                    if (file.isDirectory) {
                        folderCount++
                        scanDir(file)
                    } else {
                        fileCount++
                        val length = file.length()
                        totalBytes += length
                        when (file.extension.lowercase()) {
                            "zip", "rar", "7z", "tar", "gz" -> archivesBytes += length
                            "txt", "pdf", "doc", "docx", "kt", "properties", "xml", "json" -> docsBytes += length
                            "png", "jpg", "jpeg", "webp", "gif" -> imagesBytes += length
                            else -> othersBytes += length
                        }
                    }
                }
            }

            scanDir(workspaceRoot)
            _storageStats.value = StorageStats(
                totalBytes = totalBytes,
                usedBytes = totalBytes,
                archivesBytes = archivesBytes,
                docsBytes = docsBytes,
                imagesBytes = imagesBytes,
                othersBytes = othersBytes,
                fileCount = fileCount,
                folderCount = folderCount
            )
        }
    }

    private fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun clearToast() {
        _toastMessage.value = null
    }
}
