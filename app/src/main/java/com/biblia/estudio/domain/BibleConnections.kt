package com.biblia.estudio.domain

import com.biblia.estudio.data.content.ContentRepository
import com.biblia.estudio.data.content.PassageRef
import com.biblia.estudio.data.user.UserRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

enum class ConnectionKind(val title: String, val short: String) {
    CROSS_REFERENCE("Referencias cruzadas", "Referencia"),
    THEME("Temas", "Tema"),
    PARALLEL("Pasajes paralelos", "Paralelo"),
    QUOTATION("Cita o cumplimiento", "Cita"),
    PERSON("Personajes", "Persona"),
    PLACE("Lugares", "Lugar"),
    DOCTRINE("Doctrina", "Doctrina")
}

data class ConnectionEvidence(val kind: ConnectionKind, val label: String, val explanation: String, val source: String)
data class BibleConnection(val target: PassageRef, val evidence: ConnectionEvidence)
data class ConnectionNode(val ref: PassageRef, val evidence: List<ConnectionEvidence>)
private data class RelationGroup(val kind: ConnectionKind, val title: String, val description: String, val refs: List<PassageRef>)

object BibleConnections {
    private fun r(b: Int, c: Int, v: Int, end: Int = v) = PassageRef(b, c, v, c, end)

    // Selección inicial propia de referencias. No sustituye el índice ni afirma una
    // identidad de significado por el mero hecho de compartir un tema.
    private val groups = listOf(
        RelationGroup(ConnectionKind.THEME, "Creación y el Verbo", "Pasajes para estudiar la creación y la relación del Verbo con ella, respetando el contexto de cada autor.",
            listOf(r(1,1,1,3),r(43,1,1,3),r(51,1,15,17),r(58,1,1,3))),
        RelationGroup(ConnectionKind.THEME, "Amor de Dios", "Textos que relacionan el amor de Dios con la entrega de su Hijo y la respuesta del creyente.",
            listOf(r(43,3,16,17),r(45,5,6,8),r(62,4,7,12),r(49,2,4,5))),
        RelationGroup(ConnectionKind.THEME, "El buen pastor", "La imagen del pastor en diferentes contextos bíblicos.",
            listOf(r(19,23,1,6),r(26,34,11,16),r(43,10,11,18),r(60,5,2,4))),
        RelationGroup(ConnectionKind.THEME, "Oración", "Distintos pasajes sobre la oración y la confianza.",
            listOf(r(40,6,9,13),r(42,11,1,4),r(50,4,6,7),r(59,5,13,16))),
        RelationGroup(ConnectionKind.THEME, "Amor al prójimo", "Mandamiento del amor y su aplicación.",
            listOf(r(3,19,18),r(40,22,34,40),r(42,10,25,37),r(45,13,8,10))),
        RelationGroup(ConnectionKind.THEME, "Perdón", "Pasajes para estudiar el perdón recibido y la responsabilidad de perdonar.",
            listOf(r(40,6,14,15),r(40,18,21,35),r(49,4,31,32),r(51,3,12,13))),
        RelationGroup(ConnectionKind.PARALLEL, "Bautismo de Jesús", "Relatos del bautismo en los Evangelios sinópticos.",
            listOf(r(40,3,13,17),r(41,1,9,11),r(42,3,21,22))),
        RelationGroup(ConnectionKind.PARALLEL, "Alimentación de los cinco mil", "Cuatro relatos evangélicos de este acontecimiento.",
            listOf(r(40,14,13,21),r(41,6,30,44),r(42,9,10,17),r(43,6,1,15))),
        RelationGroup(ConnectionKind.PARALLEL, "La transfiguración", "Relatos sinópticos de la transfiguración.",
            listOf(r(40,17,1,8),r(41,9,2,8),r(42,9,28,36))),
        RelationGroup(ConnectionKind.PARALLEL, "La oración del Señor", "Enseñanzas sobre la oración en Mateo y Lucas, con contextos propios.",
            listOf(r(40,6,9,13),r(42,11,1,4))),
        RelationGroup(ConnectionKind.PARALLEL, "La cena del Señor", "Relatos y tradición sobre la cena; compara los énfasis de cada texto.",
            listOf(r(40,26,26,29),r(41,14,22,25),r(42,22,14,20),r(46,11,23,26))),
        RelationGroup(ConnectionKind.PARALLEL, "El sepulcro vacío", "Relatos evangélicos de la visita al sepulcro; observa sus detalles propios.",
            listOf(r(40,28,1,10),r(41,16,1,8),r(42,24,1,12),r(43,20,1,18))),
        RelationGroup(ConnectionKind.QUOTATION, "Emanuel", "Mateo 1:22–23 presenta el nacimiento de Jesús en relación con Isaías 7:14. Lee también el contexto de Isaías.",
            listOf(r(23,7,14),r(40,1,22,23))),
        RelationGroup(ConnectionKind.QUOTATION, "Belén", "Mateo 2:5–6 recoge la referencia profética a Belén de Miqueas.",
            listOf(r(33,5,2),r(40,2,5,6))),
        RelationGroup(ConnectionKind.QUOTATION, "De Egipto llamé a mi hijo", "Mateo 2:15 aplica Oseas 11:1 a Jesús; Oseas evoca originalmente el éxodo de Israel.",
            listOf(r(28,11,1),r(40,2,14,15))),
        RelationGroup(ConnectionKind.QUOTATION, "Derramamiento del Espíritu", "En Hechos 2:16–21 Pedro cita el pasaje de Joel.",
            listOf(r(29,2,28,32),r(44,2,16,21))),
        RelationGroup(ConnectionKind.QUOTATION, "El ungido y las buenas nuevas", "Lucas 4:17–21 relata la lectura de Isaías y la afirmación de Jesús sobre su cumplimiento.",
            listOf(r(23,61,1,2),r(42,4,17,21))),
        RelationGroup(ConnectionKind.QUOTATION, "El justo vivirá por la fe", "Habacuc 2:4 se cita en Romanos y Gálatas, con sus respectivos argumentos.",
            listOf(r(35,2,4),r(45,1,16,17),r(48,3,10,11))),
        RelationGroup(ConnectionKind.PERSON, "Abraham", "Relatos y reflexiones acerca de Abraham.",
            listOf(r(1,12,1,9),r(1,15,1,6),r(45,4,1,12),r(58,11,8,19))),
        RelationGroup(ConnectionKind.PERSON, "Moisés", "Episodios y reflexiones acerca de Moisés.",
            listOf(r(2,3,1,15),r(2,14,21,31),r(5,34,1,12),r(58,11,23,29))),
        RelationGroup(ConnectionKind.PERSON, "Pedro", "Pasajes para seguir episodios del ministerio de Pedro.",
            listOf(r(40,16,13,20),r(42,22,54,62),r(43,21,15,19),r(44,2,14,21))),
        RelationGroup(ConnectionKind.PLACE, "Jerusalén", "Acontecimientos narrados en Jerusalén; la relación es geográfica, no una equivalencia histórica.",
            listOf(r(10,5,6,10),r(42,19,41,44),r(44,1,8),r(44,2,1,5))),
        RelationGroup(ConnectionKind.PLACE, "Belén", "Textos asociados a Belén.",
            listOf(r(8,1,19,22),r(9,16,1,13),r(33,5,2),r(40,2,1,6))),
        RelationGroup(ConnectionKind.DOCTRINE, "Gracia y fe", "Pasajes para estudiar salvación, gracia, fe y obras; compara los argumentos completos.",
            listOf(r(45,3,21,26),r(49,2,8,10),r(48,2,15,21),r(59,2,14,26))),
        RelationGroup(ConnectionKind.DOCTRINE, "Resurrección", "Textos que abordan la resurrección y su importancia en la esperanza cristiana.",
            listOf(r(43,11,25,26),r(46,15,12,22),r(52,4,13,18),r(60,1,3,5)))
    )

    fun overlaps(a: PassageRef, b: PassageRef): Boolean {
        if (a.book != b.book) return false
        fun start(r: PassageRef) = r.chapter * 1000 + r.verse
        fun end(r: PassageRef) = r.chapterEnd * 1000 + if (r.verseEnd == 0) 999 else r.verseEnd
        return start(a) <= end(b) && start(b) <= end(a)
    }

    fun curated(anchor: PassageRef): List<BibleConnection> = groups.filter { g -> g.refs.any { overlaps(anchor, it) } }
        .flatMap { g -> g.refs.filterNot { overlaps(anchor, it) }.map {
            BibleConnection(it, ConnectionEvidence(g.kind, g.title, g.description, "Selección editorial · referencias bíblicas"))
        } }

    fun nodes(anchor: PassageRef, relations: List<BibleConnection>, filter: ConnectionKind? = null): List<ConnectionNode> =
        relations.asSequence().filterNot { overlaps(anchor, it.target) }
            .filter { filter == null || it.evidence.kind == filter }
            .groupBy { it.target }
            .map { (ref, links) -> ConnectionNode(ref, links.map { it.evidence }.distinct().sortedBy { it.kind.ordinal }) }
            .sortedWith(compareBy<ConnectionNode>({ it.evidence.first().kind.ordinal }, { it.ref.book }, { it.ref.chapter }, { it.ref.verse }, { it.ref.chapterEnd }, { it.ref.verseEnd }))

    suspend fun load(content: ContentRepository, user: UserRepository, parser: RefParser, anchor: PassageRef): List<BibleConnection> = withContext(Dispatchers.Default) {
        require(content.validRef(anchor)) { "Referencia no válida." }
        val out = mutableListOf<BibleConnection>()
        for ((ch, text) in content.crossRefsForRange(anchor)) {
            currentCoroutineContext().ensureActive()
            for (span in parser.parse(text, anchor.book, ch)) {
                out.add(BibleConnection(span.ref, ConnectionEvidence(ConnectionKind.CROSS_REFERENCE, "Referencia cruzada", "Referencia registrada en la biblioteca del pasaje.", "Biblioteca bíblica incluida")))
            }
        }
        out.addAll(curated(anchor))
        // Coincidencias del índice del primer capítulo; la referencia se valida
        // tras analizarla, nunca solo por encontrar un número en una cadena.
        val matched = linkedMapOf<Int, String>()
        for ((id, title, text) in content.indexConnectionCandidates(anchor.chapter)) {
            currentCoroutineContext().ensureActive()
            if (matched.size >= 6) break
            if (id !in matched && parser.parse(text).any { overlaps(anchor, it.ref) }) matched[id] = title
        }
        for ((id, title) in matched) {
            val refs = content.indexTopic(id).second.asSequence().flatMap { parser.parse(it).asSequence().map { span -> span.ref } }
                .filterNot { overlaps(anchor, it) }.distinct().take(8).toList()
            refs.forEach { target -> out.add(BibleConnection(target, ConnectionEvidence(ConnectionKind.THEME, title, "Ambos pasajes aparecen vinculados al mismo tema del índice. Verifica su sentido en contexto.", "Índice temático de la biblioteca"))) }
        }
        val personal = user.dao.dumpTopicVerses()
        val topicIds = personal.filter { overlaps(anchor, PassageRef(it.book, it.chapter, it.verse, it.chapter, it.verseEnd)) }.map { it.topicId }.toSet()
        val names = user.dao.dumpTopics().associate { it.id to it.name }
        personal.filter { it.topicId in topicIds }.take(160).forEach {
            val target = PassageRef(it.book, it.chapter, it.verse, it.chapter, it.verseEnd)
            out.add(BibleConnection(target, ConnectionEvidence(ConnectionKind.THEME, names[it.topicId] ?: "Mi tema", "Los pasajes pertenecen a un tema creado por ti.", "Mis temas")))
        }
        val validated = mutableMapOf<PassageRef, Boolean>()
        val result = mutableListOf<BibleConnection>()
        for (relation in out.distinct().take(600)) {
            currentCoroutineContext().ensureActive()
            if (overlaps(anchor, relation.target)) continue
            val valid = validated[relation.target] ?: content.validRef(relation.target).also { validated[relation.target] = it }
            if (valid) result.add(relation)
        }
        result
    }
}
