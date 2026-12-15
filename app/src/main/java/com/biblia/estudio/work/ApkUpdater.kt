package com.biblia.estudio.work

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Descarga privada, acotada al tamaño esperado y verificable; nunca instala en silencio. */
object ApkUpdater {
    private val mutex = Mutex()
    private fun directory(context: Context): File = File(context.cacheDir, "updates").apply {
        check(isDirectory || mkdirs()) { "No se pudo preparar la carpeta de actualizaciones." }
    }
    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()
    fun permissionIntent(context: Context) = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))

    private fun checkPackage(context: Context, info: UpdateCheck.Info, file: File) {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        @Suppress("DEPRECATION")
        val candidate = pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
            ?: error("Android no reconoce el archivo como un APK válido.")
        require(candidate.packageName == context.packageName) { "El APK no pertenece a Códice vivo." }
        require(candidate.longVersionCode == info.versionCode && candidate.versionName == info.versionName &&
            candidate.longVersionCode > installed.longVersionCode) { "El APK no coincide con la versión anunciada." }
        val old = installed.signingInfo?.apkContentsSigners?.map { ApkIntegrity.digest(it.toByteArray()) }?.toSet().orEmpty()
        val next = candidate.signingInfo?.apkContentsSigners?.map { ApkIntegrity.digest(it.toByteArray()) }?.toSet().orEmpty()
        require(old.isNotEmpty() && old == next) { "La firma del APK no coincide con la aplicación instalada." }
    }

    suspend fun prepare(context: Context, info: UpdateCheck.Info, progress: (Long, Long) -> Unit, verifying: () -> Unit): File =
        mutex.withLock {
            withContext(Dispatchers.IO) {
                val size = info.size ?: error("La publicación no incluye el tamaño verificable del APK.")
                val sha = info.sha256 ?: error("La publicación no incluye la huella SHA-256.")
                require(ApkIntegrity.validMetadata(size, sha) && ApkIntegrity.validReleaseUrl(info.versionName, info.url)) { "Publicación no válida." }
                val coroutine = currentCoroutineContext()
                val dir = directory(context)
                val dest = File(dir, "update-${info.versionCode}.apk")
                val partial = File(dir, "update-${info.versionCode}.part")
                // Solo un APK y una descarga temporal. Nunca se toca la base de datos de usuario.
                dir.listFiles()?.filter { it != dest && it != partial && it.name.matches(Regex("update-[0-9]+\\.(apk|part)")) }?.forEach { it.delete() }
                if (dest.exists()) {
                    verifying()
                    if (ApkIntegrity.verifyFile(dest, size, sha) { coroutine.ensureActive() }) {
                        checkPackage(context, info, dest)
                        return@withContext dest
                    }
                    check(dest.delete()) { "No se pudo retirar la descarga incompleta." }
                }
                partial.delete()
                check(dir.usableSpace >= size + 16L * 1024 * 1024) { "No hay suficiente espacio libre para descargar el APK." }
                try {
                    var address = info.url
                    var connection: HttpURLConnection? = null
                    repeat(7) {
                        if (connection == null) {
                            coroutine.ensureActive()
                            require(ApkIntegrity.validDownloadRedirect(address)) { "Redirección de descarga no autorizada." }
                            val con = URL(address).openConnection() as HttpURLConnection
                            con.instanceFollowRedirects = false
                            con.connectTimeout = 15000
                            con.readTimeout = 15000
                            con.useCaches = false
                            con.setRequestProperty("Accept-Encoding", "identity")
                            try {
                                when (val status = con.responseCode) {
                                    301, 302, 303, 307, 308 -> {
                                        address = URL(URL(address), con.getHeaderField("Location") ?: error("Redirección sin destino.")).toString()
                                        con.disconnect()
                                    }
                                    200 -> connection = con
                                    else -> error("No se pudo descargar la actualización (HTTP $status).")
                                }
                            } catch (e: Exception) { con.disconnect(); throw e }
                        }
                    }
                    val con = connection ?: error("Demasiadas redirecciones.")
                    try {
                        val declared = con.contentLengthLong
                        require(declared < 0 || declared == size) { "El tamaño del archivo no coincide." }
                        con.inputStream.buffered().use { input ->
                            partial.outputStream().buffered().use { out ->
                                val buffer = ByteArray(64 * 1024)
                                var done = 0L
                                var last = -1L
                                progress(0, size)
                                while (true) {
                                    coroutine.ensureActive()
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    done += n
                                    require(done <= size) { "El APK supera el tamaño anunciado." }
                                    out.write(buffer, 0, n)
                                    val percent = done * 100 / size
                                    if (percent != last) { last = percent; progress(done, size) }
                                }
                                require(done == size) { "La descarga está incompleta." }
                            }
                        }
                    } finally { con.disconnect() }
                    verifying()
                    check(ApkIntegrity.verifyFile(partial, size, sha) { coroutine.ensureActive() }) { "El archivo no coincide con la huella SHA-256 de la publicación." }
                    // El PackageManager puede depender de la extensión .apk; mover antes de inspeccionar.
                    Files.move(partial.toPath(), dest.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                    try { checkPackage(context, info, dest) } catch (e: Exception) { dest.delete(); throw e }
                    dest
                } finally { partial.delete() }
            }
        }

    /** Solo concede lectura temporal del archivo privado al instalador. */
    fun installIntent(context: Context, file: File): Intent {
        require(file.isFile && file.canonicalFile.parentFile == directory(context).canonicalFile &&
            file.name.matches(Regex("update-[0-9]+\\.apk"))) { "No hay un APK preparado." }
        check(canInstall(context)) { "Permite instalar actualizaciones desde Códice vivo." }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply {
                clipData = ClipData.newRawUri("Actualización Códice vivo", uri)
            }
    }
}
