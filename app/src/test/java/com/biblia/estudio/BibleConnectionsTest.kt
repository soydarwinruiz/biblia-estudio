package com.biblia.estudio

import com.biblia.estudio.data.content.PassageRef
import com.biblia.estudio.domain.*
import org.junit.Assert.*
import org.junit.Test

class BibleConnectionsTest {
    @Test fun rangeOverlapIsBookAware() {
        assertTrue(BibleConnections.overlaps(PassageRef(43,1,0), PassageRef(43,1,3)))
        assertTrue(BibleConnections.overlaps(PassageRef(43,1,10,2,3), PassageRef(43,2,1)))
        assertFalse(BibleConnections.overlaps(PassageRef(43,1,10,2,3), PassageRef(43,2,4)))
        assertFalse(BibleConnections.overlaps(PassageRef(43,1,1), PassageRef(1,1,1)))
    }

    @Test fun curatedConnectionsAreBidirectionalAndFilterable() {
        val anchor = PassageRef(43,1,1)
        val relations = BibleConnections.curated(anchor)
        assertTrue(relations.any { it.target.book == 1 && it.evidence.kind == ConnectionKind.THEME })
        assertTrue(BibleConnections.curated(PassageRef(1,1,1)).any { it.target.book == 43 })
        val baptism = BibleConnections.curated(PassageRef(40,3,16))
        assertTrue(baptism.any { it.target.book == 41 && it.evidence.kind == ConnectionKind.PARALLEL })
        assertTrue(BibleConnections.curated(PassageRef(40,1,23)).any { it.target.book == 23 && it.evidence.kind == ConnectionKind.QUOTATION })
        assertTrue(BibleConnections.nodes(anchor, relations, ConnectionKind.PARALLEL).isEmpty())
    }

    @Test fun nodesDeduplicateTargetsKeepSourcesAndExcludeSelf() {
        val anchor = PassageRef(43,1,1)
        val target = PassageRef(1,1,1)
        val a = ConnectionEvidence(ConnectionKind.THEME,"Creación","Contexto","Selección")
        val b = ConnectionEvidence(ConnectionKind.CROSS_REFERENCE,"Referencia","Contexto","Biblioteca")
        val nodes = BibleConnections.nodes(anchor, listOf(BibleConnection(target,a), BibleConnection(target,a),BibleConnection(target,b),BibleConnection(anchor,b)))
        assertEquals(1,nodes.size)
        assertEquals(2,nodes.single().evidence.size)
        assertEquals(listOf(a), BibleConnections.nodes(anchor,listOf(BibleConnection(target,a),BibleConnection(target,b)),ConnectionKind.THEME).single().evidence)
    }
}
