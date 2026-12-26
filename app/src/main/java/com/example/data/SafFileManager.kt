package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.io.BufferedReader
import java.io.InputStreamReader

data class PhoneFileItem(
    val uri: String,
    val parentTreeUri: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val isDirectory: Boolean
)

/**
 * Play-compliant Storage Access Framework (SAF) file manager operating on any
 * phone folder the user explicitly grants access to via OpenDocumentTree.
 * Supports list, open, create, read, edit, copy, move, and delete.
 */
object SafFileManager {

    fun listFiles(context: Context, treeUriString: String): List<PhoneFileItem> {
        if (treeUriString.isBlank()) return emptyList()
        return try {
            val treeUri = Uri.parse(treeUriString)
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE
            )
            val results = mutableListOf<PhoneFileItem>()
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                while (cursor.moveToNext()) {
                    val childId = cursor.getString(idIdx)
                    val name = cursor.getString(nameIdx).orEmpty()
                    val mime = cursor.getString(mimeIdx).orEmpty()
                    val size = if (cursor.isNull(sizeIdx)) 0L else cursor.getLong(sizeIdx)
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    results.add(
                        PhoneFileItem(
                            uri = docUri.toString(),
                            parentTreeUri = treeUriString,
                            name = name,
                            mimeType = mime,
                            sizeBytes = size,
                            isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR
                        )
                    )
                }
            }
            results.sortedWith(compareByDescending<PhoneFileItem> { it.isDirectory }.thenBy { it.name.lowercase() })
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun createFile(
        context: Context,
        treeUriString: String,
        fileName: String,
        mimeType: String = "text/plain",
        initialContent: String = ""
    ): Pair<PhoneFileItem?, String?> {
        if (treeUriString.isBlank()) return null to "আগে Phone Folder Access দাও।"
        return try {
            val treeUri = Uri.parse(treeUriString)
            val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            val cleanName = fileName.trim().ifBlank { "omni_note.txt" }
            val createdUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                mimeType,
                cleanName
            ) ?: return null to "ফাইল তৈরি করা যায়নি।"
            if (initialContent.isNotEmpty()) {
                context.contentResolver.openOutputStream(createdUri, "wt")?.use { out ->
                    out.write(initialContent.toByteArray(Charsets.UTF_8))
                }
            }
            PhoneFileItem(
                uri = createdUri.toString(),
                parentTreeUri = treeUriString,
                name = cleanName,
                mimeType = mimeType,
                sizeBytes = initialContent.toByteArray(Charsets.UTF_8).size.toLong(),
                isDirectory = false
            ) to null
        } catch (e: Exception) {
            null to (e.localizedMessage ?: "File create failed")
        }
    }

    fun readText(context: Context, docUriString: String): Pair<String?, String?> {
        return try {
            val uri = Uri.parse(docUriString)
            val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
            } ?: return null to "ফাইল পড়া যায়নি।"
            content to null
        } catch (e: Exception) {
            null to (e.localizedMessage ?: "Read failed")
        }
    }

    fun writeText(context: Context, docUriString: String, content: String): Pair<Boolean, String?> {
        return try {
            val uri = Uri.parse(docUriString)
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
            } ?: return false to "ফাইল এডিট করা যায়নি।"
            true to null
        } catch (e: Exception) {
            false to (e.localizedMessage ?: "Write failed")
        }
    }

    fun copyFile(
        context: Context,
        sourceDocUriString: String,
        targetTreeUriString: String,
        newName: String,
        mimeType: String
    ): Pair<Boolean, String?> {
        if (targetTreeUriString.isBlank()) return false to "টার্গেট ফোল্ডার নির্বাচন করো।"
        return try {
            val srcUri = Uri.parse(sourceDocUriString)
            val treeUri = Uri.parse(targetTreeUriString)
            val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            val safeMime = mimeType.ifBlank { "application/octet-stream" }
            val destUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                safeMime,
                newName
            ) ?: return false to "কপি তৈরি করা যায়নি।"
            context.contentResolver.openInputStream(srcUri)?.use { input ->
                context.contentResolver.openOutputStream(destUri, "w")?.use { output ->
                    input.copyTo(output)
                }
            } ?: return false to "সোর্স ফাইল খোলা যায়নি।"
            true to null
        } catch (e: Exception) {
            false to (e.localizedMessage ?: "Copy failed")
        }
    }

    fun moveFile(
        context: Context,
        sourceDocUriString: String,
        targetTreeUriString: String,
        newName: String,
        mimeType: String
    ): Pair<Boolean, String?> {
        val (copied, err) = copyFile(context, sourceDocUriString, targetTreeUriString, newName, mimeType)
        if (!copied) return false to err
        return deleteFile(context, sourceDocUriString)
    }

    fun deleteFile(context: Context, docUriString: String): Pair<Boolean, String?> {
        return try {
            val ok = DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(docUriString))
            ok to (if (ok) null else "ফাইল ডিলিট করা যায়নি।")
        } catch (e: Exception) {
            false to (e.localizedMessage ?: "Delete failed")
        }
    }

    fun openFileExternal(context: Context, docUriString: String, mimeType: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(docUriString), mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
