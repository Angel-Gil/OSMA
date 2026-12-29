package com.osma.app.data.playback

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.osma.app.data.auth.SecureSessionStore
import com.osma.app.data.repository.MusicRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Ejecuta respaldos locales JSON automaticos una vez por semana dentro de la carpeta SAF elegida.
 */
object WeeklyBackupManager {
    const val WEEK_INTERVAL_MS = 7L * 24L * 60L * 60L * 1000L
    private const val BACKUP_FILE_NAME = "osma_respaldo_semanal.json"

    fun isBackupDue(lastBackupMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean =
        lastBackupMs <= 0L || (nowMs - lastBackupMs) >= WEEK_INTERVAL_MS

    suspend fun runIfDue(
        context: Context,
        repository: MusicRepository,
        sessionStore: SecureSessionStore
    ): Boolean {
        if (!sessionStore.isWeeklyBackupEnabled()) return false
        val treeUriRaw = sessionStore.getWeeklyBackupTreeUri() ?: return false
        if (!isBackupDue(sessionStore.getLastWeeklyBackupMs())) return false
        return runBackupNow(context, repository, sessionStore, treeUriRaw).isSuccess
    }

    suspend fun runBackupNow(
        context: Context,
        repository: MusicRepository,
        sessionStore: SecureSessionStore,
        overrideTreeUri: String? = sessionStore.getWeeklyBackupTreeUri()
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val treeUriRaw = overrideTreeUri?.takeIf { it.isNotBlank() }
                ?: error("Elige primero una carpeta para el respaldo semanal")
            val treeUri = Uri.parse(treeUriRaw)
            val json = repository.exportLocalBackupJson()
            val resolver = context.contentResolver
            val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)

            val existingUri = findExistingBackupUri(context, treeUri, parentDocId)
            val targetUri = existingUri ?: DocumentsContract.createDocument(
                resolver,
                parentUri,
                "application/json",
                BACKUP_FILE_NAME
            ) ?: error("No se pudo crear el archivo de respaldo")

            resolver.openOutputStream(targetUri, "wt")?.use { output ->
                output.write(json.toByteArray(Charsets.UTF_8))
            } ?: error("No se pudo escribir en la carpeta seleccionada")

            sessionStore.setLastWeeklyBackupMs(System.currentTimeMillis())
            BACKUP_FILE_NAME
        }
    }

    private fun findExistingBackupUri(context: Context, treeUri: Uri, parentDocId: String): Uri? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME
        )
        return runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    if (cursor.getString(nameIdx) == BACKUP_FILE_NAME) {
                        val docId = cursor.getString(idIdx)
                        return@use DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    }
                }
                null
            }
        }.getOrNull()
    }
}
