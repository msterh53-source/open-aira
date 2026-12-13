package com.example.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.example.data.model.GeneratedImageFile
import com.example.data.model.WorkspaceFileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets

class SafeFileManager(private val context: Context) {

    fun takePersistablePermission(treeUri: Uri) {
        val resolver = context.contentResolver
        val rwFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            resolver.takePersistableUriPermission(treeUri, rwFlags)
        } catch (_: SecurityException) {
            runCatching {
                resolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    fun releasePersistablePermission(treeUri: Uri) {
        val rwFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.releasePersistableUriPermission(treeUri, rwFlags)
        }
    }

    fun hasPersistedAccess(treeUriStr: String): Boolean {
        val target = treeUriStr.trim()
        if (target.isEmpty()) return false
        return context.contentResolver.persistedUriPermissions.any {
            it.uri.toString() == target && it.isReadPermission
        }
    }

    fun rootDocumentUri(treeUri: Uri): Uri {
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        return DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
    }

    fun resolveTreeDisplayName(treeUri: Uri): String {
        val docUri = runCatching { rootDocumentUri(treeUri) }.getOrNull()
        if (docUri != null) {
            runCatching {
                context.contentResolver.query(
                    docUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val name = cursor.getString(0)?.trim().orEmpty()
                        if (name.isNotEmpty()) return name
                    }
                }
            }
        }
        return treeUri.lastPathSegment?.substringAfterLast(':')?.ifBlank { "Folder" } ?: "Folder"
    }

    suspend fun listChildren(folderDocUri: Uri, treeUri: Uri): Result<List<WorkspaceFileItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val parentDocId = runCatching { DocumentsContract.getDocumentId(folderDocUri) }
                    .getOrElse { DocumentsContract.getTreeDocumentId(treeUri) }
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED
                )
                val items = mutableListOf<WorkspaceFileItem>()
                val cursor = try {
                    resolver.query(childrenUri, projection, null, null, null)
                } catch (_: IllegalArgumentException) {
                    resolver.query(childrenUri, null, null, null, null)
                } catch (_: UnsupportedOperationException) {
                    resolver.query(childrenUri, null, null, null, null)
                }
                cursor?.use { c ->
                    val idCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    val modCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    if (idCol < 0) return@use
                    while (c.moveToNext()) {
                        val docId = c.getString(idCol) ?: continue
                        val name = if (nameCol >= 0) c.getString(nameCol) ?: "Unnamed" else "Unnamed"
                        val mime = if (mimeCol >= 0) c.getString(mimeCol) ?: "application/octet-stream" else "application/octet-stream"
                        val size = if (sizeCol >= 0 && !c.isNull(sizeCol)) c.getLong(sizeCol) else 0L
                        val mod = if (modCol >= 0 && !c.isNull(modCol)) c.getLong(modCol) else 0L
                        val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                        val childDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        items.add(
                            WorkspaceFileItem(
                                documentUri = childDocUri.toString(),
                                name = name,
                                mimeType = mime,
                                isDirectory = isDir,
                                sizeBytes = size,
                                lastModifiedMillis = mod
                            )
                        )
                    }
                }
                items.sortedWith(
                    compareByDescending<WorkspaceFileItem> { it.isDirectory }
                        .thenBy { it.name.lowercase() }
                )
            }
        }

    suspend fun readTextDocument(docUri: Uri, maxBytes: Int = 131_072): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(docUri)?.use { input ->
                    val buffer = ByteArray(maxBytes)
                    var total = 0
                    while (total < maxBytes) {
                        val read = input.read(buffer, total, maxBytes - total)
                        if (read <= 0) break
                        total += read
                    }
                    String(buffer, 0, total, StandardCharsets.UTF_8)
                } ?: throw IllegalStateException("Cannot open document stream.")
            }
        }

    suspend fun createTextDocument(
        parentDocUri: Uri,
        rawName: String,
        content: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = sanitizeFileName(rawName, ".txt")
            val mime = if (safeName.endsWith(".md", ignoreCase = true)) {
                "text/markdown"
            } else if (safeName.endsWith(".json", ignoreCase = true)) {
                "application/json"
            } else {
                "text/plain"
            }
            val createdUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                mime,
                safeName
            ) ?: throw IllegalStateException("Folder did not allow creating this file.")
            context.contentResolver.openOutputStream(createdUri, "wt")?.use { out ->
                out.write(content.toByteArray(StandardCharsets.UTF_8))
                out.flush()
            }
            createdUri
        }
    }

    suspend fun renameDocument(docUri: Uri, newRawName: String): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeName = sanitizeFileName(newRawName, "")
                DocumentsContract.renameDocument(context.contentResolver, docUri, safeName)
                    ?: throw IllegalStateException("Rename is not supported by this folder provider.")
            }
        }

    suspend fun deleteDocument(docUri: Uri): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                DocumentsContract.deleteDocument(context.contentResolver, docUri)
            }
        }

    suspend fun listGeneratedImages(): List<GeneratedImageFile> =
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "generated_images")
            if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
            dir.listFiles()
                ?.filter { it.isFile && (it.name.endsWith(".png", true) || it.name.endsWith(".jpg", true) || it.name.endsWith(".jpeg", true)) }
                ?.sortedByDescending { it.lastModified() }
                ?.map {
                    GeneratedImageFile(
                        filePath = it.absolutePath,
                        name = it.name,
                        sizeBytes = it.length(),
                        lastModifiedMillis = it.lastModified()
                    )
                }
                .orEmpty()
        }

    suspend fun deleteGeneratedImage(path: String): Boolean =
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "generated_images").canonicalFile
            val target = File(path).canonicalFile
            if (!target.path.startsWith(dir.path)) return@withContext false
            target.delete()
        }

    companion object {
        private val textExtensions = setOf(
            "txt", "md", "markdown", "json", "csv", "xml", "yaml", "yml",
            "kt", "java", "py", "js", "ts", "html", "css", "log", "ini"
        )

        fun isReadableTextFile(name: String, mimeType: String?): Boolean {
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext in textExtensions) return true
            val mime = mimeType?.lowercase().orEmpty()
            return mime.startsWith("text/") || mime == "application/json" || mime == "application/xml"
        }

        fun sanitizeFileName(raw: String, defaultExt: String = ".txt"): String {
            val cleaned = raw.trim()
                .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_")
                .trim('.')
                .ifBlank { "aira_note_${System.currentTimeMillis()}" }
            return if (defaultExt.isNotEmpty() && !cleaned.contains('.')) {
                "$cleaned$defaultExt"
            } else {
                cleaned
            }
        }

        fun formatFileSize(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(java.util.Locale.ENGLISH, "%.1f KB", kb)
            val mb = kb / 1024.0
            return String.format(java.util.Locale.ENGLISH, "%.1f MB", mb)
        }

        fun truncateForAi(text: String, maxChars: Int = 8000): String {
            if (text.length <= maxChars) return text
            return text.take(maxChars) + "\n\n...[truncated ${text.length - maxChars} chars]"
        }
    }
}
