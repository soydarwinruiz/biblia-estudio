package com.biblia.estudio.work

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Una copia previa a importar, privada y excluida de las copias del sistema. */
object BackupRecovery {
    private fun file(context: Context) = AtomicFile(File(context.noBackupFilesDir, "before-import.json"))
    fun exists(context: Context): Boolean = file(context).baseFile.exists()
    suspend fun save(context: Context, json: String) = withContext(Dispatchers.IO) {
        val f = file(context)
        val out = f.startWrite()
        try { out.write(json.toByteArray()); f.finishWrite(out) }
        catch (e: Exception) { f.failWrite(out); throw e }
    }
    suspend fun read(context: Context): String = withContext(Dispatchers.IO) {
        file(context).openRead().use { it.readBytes().decodeToString() }
    }
}
