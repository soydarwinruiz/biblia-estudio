package com.biblia.estudio.work

import java.io.File
import java.io.InputStream
import java.net.URI
import java.security.MessageDigest

/** Metadatos verificables; el APK se instala únicamente mediante el instalador de Android. */
internal object ApkIntegrity {
    const val MAX_BYTES = 500L * 1024 * 1024
    private val hex = Regex("[0-9a-f]{64}")
    private val version = Regex("[0-9]+\\.[0-9]+\\.[0-9]+(?:-[A-Za-z0-9.-]+)?")
    private const val BASE = "https://github.com/soydarwinruiz/biblia-estudio/releases/download/"
    fun validMetadata(size: Long, sha256: String): Boolean = size in 1..MAX_BYTES && hex.matches(sha256)
    fun validReleaseUrl(name: String, url: String): Boolean =
        version.matches(name) && url == BASE + "v$name/codice-vivo-$name.apk"

    fun validDownloadRedirect(url: String): Boolean = runCatching {
        val uri = URI(url)
        uri.scheme == "https" && uri.userInfo == null && uri.fragment == null &&
            (uri.port == -1 || uri.port == 443) &&
            uri.host in setOf("github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com", "github-releases.githubusercontent.com")
    }.getOrDefault(false)

    fun digest(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).hex()
    fun ByteArray.hex(): String = joinToString("") { "%02x".format(java.util.Locale.ROOT, it.toInt() and 0xff) }
    fun verifyFile(file: File, size: Long, sha256: String, checkpoint: () -> Unit = {}): Boolean {
        if (!validMetadata(size, sha256) || !file.isFile || file.length() != size) return false
        val md = MessageDigest.getInstance("SHA-256")
        var read = 0L
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                checkpoint()
                val n = input.read(buffer)
                if (n < 0) break
                read += n
                if (read > size) return false
                md.update(buffer, 0, n)
            }
        }
        return read == size && md.digest().hex() == sha256
    }
}
