package com.biblia.estudio

import com.biblia.estudio.ui.screens.LocalModules
import org.junit.Assert.*
import org.junit.Test

class LocalModulesTest {
    @Test fun legitimateModuleFormat() {
        val text = """{"id":"propio","title":"Mis notas","source":"Autor","license":"Propia","entries":[{"title":"Ejemplo","text":"Nota original","reference":"Juan 3:16"}]}"""
        val module = LocalModules.parse(text)
        assertEquals("propio", module.id)
        assertEquals("Juan 3:16", module.entries.single().reference)
    }
    @Test fun rejectUnsafeFileNameAndMissingSource() {
        val bad = """{"id":"../foo","title":"A","source":"Autor","license":"Propia","entries":[{"title":"B","text":"C"}]}"""
        assertTrue(runCatching { LocalModules.parse(bad) }.isFailure)
        assertTrue(runCatching { LocalModules.parse(bad.replace("../foo", "ok").replace("Autor", "")) }.isFailure)
    }
}
