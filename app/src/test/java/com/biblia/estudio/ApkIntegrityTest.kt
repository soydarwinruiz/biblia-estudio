package com.biblia.estudio

import com.biblia.estudio.work.ApkIntegrity
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ApkIntegrityTest {
    @Test fun releaseUrlIsExact() {
        val valid = "https://github.com/soydarwinruiz/biblia-estudio/releases/download/v2.0.1/codice-vivo-2.0.1.apk"
        assertTrue(ApkIntegrity.validReleaseUrl("2.0.1", valid))
        assertFalse(ApkIntegrity.validReleaseUrl("2.0.2", valid))
        assertFalse(ApkIntegrity.validReleaseUrl("2.0.1", valid + "?x=1"))
        assertFalse(ApkIntegrity.validReleaseUrl("2.0.1", valid.replace("github.com", "github.com.evil.example")))
        assertTrue(ApkIntegrity.validDownloadRedirect("https://release-assets.githubusercontent.com/a?sig=x"))
        assertFalse(ApkIntegrity.validDownloadRedirect("http://github.com/a"))
        assertFalse(ApkIntegrity.validDownloadRedirect("https://github.com@evil.example/a"))
        assertFalse(ApkIntegrity.validDownloadRedirect("https://github.com:8080/a"))
    }

    @Test fun rejectsIncompleteAndModifiedFiles() {
        val file = File.createTempFile("apk-integrity", ".apk")
        try {
            file.writeText("abc")
            val digest = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
            assertTrue(ApkIntegrity.verifyFile(file, 3, digest))
            assertFalse(ApkIntegrity.verifyFile(file, 4, digest))
            file.writeText("abd")
            assertFalse(ApkIntegrity.verifyFile(file, 3, digest))
            assertFalse(ApkIntegrity.validMetadata(0, digest))
            assertFalse(ApkIntegrity.validMetadata(ApkIntegrity.MAX_BYTES + 1, digest))
            assertFalse(ApkIntegrity.validMetadata(3, "invalid"))
        } finally { file.delete() }
    }
}
