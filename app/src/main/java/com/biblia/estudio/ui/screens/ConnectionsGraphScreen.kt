package com.biblia.estudio.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.biblia.estudio.app
import com.biblia.estudio.data.content.PassageRef
import com.biblia.estudio.data.prefs.AppSettings
import com.biblia.estudio.data.user.Study
import com.biblia.estudio.domain.BibleConnection
import com.biblia.estudio.domain.BibleConnections
import com.biblia.estudio.domain.ConnectionKind
import com.biblia.estudio.domain.ConnectionNode
import com.biblia.estudio.ui.components.BackTopBar
import com.biblia.estudio.ui.openRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val refSaver = listSaver<PassageRef, Int>(
    save = { listOf(it.book, it.chapter, it.verse, it.chapterEnd, it.verseEnd) },
    restore = { PassageRef(it[0], it[1], it[2], it[3], it[4]) }
)
private const val PAGE_SIZE = 6

@Composable
fun ConnectionsGraphScreen(nav: NavController, settings: AppSettings, initial: PassageRef, preferredStudy: Long = 0L) {
    val ctx = LocalContext.current
    val c = ctx.app
    val scope = rememberCoroutineScope()
    var anchor by rememberSaveable(initial, stateSaver = refSaver) { mutableStateOf(initial) }
    var query by rememberSaveable(initial) { mutableStateOf(c.content.label(initial)) }
    var filter by rememberSaveable { mutableStateOf("") }
    var graph by rememberSaveable { mutableStateOf(true) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<PassageRef?>(null) }
    val trail = remember { mutableStateListOf<PassageRef>() }
    var relations by remember { mutableStateOf(emptyList<BibleConnection>()) }
    var loading by remember { mutableStateOf(true) }
    var problem by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    var addNode by remember { mutableStateOf<ConnectionNode?>(null) }
    var saving by remember { mutableStateOf(false) }
    var choose by remember { mutableStateOf(false) }
    val studies by c.user.dao.studies().collectAsState(initial = emptyList())

    fun focus(ref: PassageRef, back: Boolean = false) {
        if (ref == anchor) { query = c.content.label(ref); return }
        if (!back) {
            if (trail.size >= 24) trail.removeAt(0)
            trail.add(anchor)
        }
        anchor = ref; query = c.content.label(ref); page = 0; picked = null; filter = ""
        feedback = ""; problem = ""; relations = emptyList(); loading = true
    }
    fun explore() {
        val input = query.trim()
        scope.launch {
            try {
                val ref = c.refParser?.parseQuery(input)
                if (ref == null || !c.content.validRef(ref)) feedback = "Escribe una referencia bíblica válida, por ejemplo Juan 1:1."
                else focus(ref)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { feedback = "No se pudo interpretar la referencia." }
        }
    }

    LaunchedEffect(anchor, reload) {
        loading = true; problem = ""; relations = emptyList()
        try {
            val parser = c.refParser ?: error("La biblioteca aún no está preparada.")
            relations = BibleConnections.load(c.content, c.user, parser, anchor)
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { problem = e.message ?: "No se pudieron obtener las conexiones." }
        finally { loading = false }
    }

    val kind = ConnectionKind.entries.firstOrNull { it.name == filter }
    val allNodes = remember(anchor, relations) { BibleConnections.nodes(anchor, relations) }
    val nodes = remember(anchor, relations, kind) { BibleConnections.nodes(anchor, relations, kind) }
    val pageCount = ((nodes.size + PAGE_SIZE - 1) / PAGE_SIZE).coerceAtLeast(1)
    val currentPage = page.coerceIn(0, pageCount - 1)
    val visible = nodes.drop(currentPage * PAGE_SIZE).take(PAGE_SIZE)
    val selectedNode = nodes.firstOrNull { it.ref == picked } ?: visible.firstOrNull() ?: nodes.firstOrNull()
    val preview by produceState("", selectedNode?.ref, settings.version) {
        value = ""
        val r = selectedNode?.ref ?: return@produceState
        // Evita cargar capítulos enteros en la tarjeta de detalle.
        val v = maxOf(1, r.verse)
        value = c.content.verseText(settings.version, r.book, r.chapter, v)
    }
    fun addToStudy(node: ConnectionNode, id: Long?) {
        if (saving) return
        val source = anchor
        val text = c.content.label(source) + " ↔ " + c.content.label(node.ref) + " · " +
            node.evidence.joinToString("; ") { it.kind.short + ": " + it.label + " (" + it.source + ")" }
        saving = true
        scope.launch {
            try {
                if (id == null) {
                    val newId = c.user.saveStudy(Study(title = "Conexiones de " + c.content.label(source),
                        book = source.book, chapter = source.chapter, verse = source.verse, chapterEnd = source.chapterEnd, verseEnd = source.verseEnd,
                        crossReferences = text))
                    addNode = null
                    nav.navigate("studyedit/$newId")
                } else {
                    check(c.user.appendStudyConnection(id, text)) { "El estudio ya no existe." }
                    feedback = "Conexión añadida al estudio. Se conservaron tus referencias anteriores."
                    addNode = null
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { feedback = e.message ?: "No se pudo guardar la conexión."; addNode = null }
            finally { saving = false }
        }
    }

    Scaffold(topBar = { BackTopBar("Conexiones bíblicas", { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text("Explorador visual", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(query, { query = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("Pasaje central") }, singleLine = true)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { explore() }, modifier = Modifier.weight(1f)) { Text("Explorar") }
                    OutlinedButton(onClick = { choose = true }, modifier = Modifier.weight(1f)) { Text("Elegir pasaje") }
                }
                if (trail.isNotEmpty()) TextButton(onClick = {
                    val previous = trail.removeAt(trail.lastIndex); focus(previous, back = true)
                }) { Text("← Volver a " + c.content.label(trail.last())) }
                Text(c.content.label(anchor), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                Text(settings.version + " · " + allNodes.size + " pasajes relacionados", style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(graph, { graph = true }, { Text("Grafo") })
                    FilterChip(!graph, { graph = false }, { Text("Lista") })
                    TextButton(onClick = { nav.openRef(anchor) }) { Text("Leer centro") }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(filter.isEmpty(), { filter = ""; page = 0; picked = null }, { Text("Todas (${allNodes.size})") })
                    ConnectionKind.entries.forEach { type ->
                        val count = allNodes.count { node -> node.evidence.any { it.kind == type } }
                        FilterChip(filter == type.name, { filter = type.name; page = 0; picked = null }, { Text("${type.title} ($count)") })
                    }
                }
                if (feedback.isNotBlank()) Text(feedback, style = MaterialTheme.typography.bodyMedium)
                if (loading) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Consultando la biblioteca local…") }
                if (problem.isNotBlank()) {
                    Text(problem, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { reload++ }) { Text("Reintentar") }
                }
            }
            if (!loading && problem.isBlank() && nodes.isEmpty()) item {
                Text("No hay conexiones registradas para este filtro y pasaje. Prueba otro pasaje o selecciona Todas.")
            }
            if (!loading && nodes.isNotEmpty() && graph) {
                item {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        key(anchor, kind, currentPage) {
                            ConnectionMap(anchorLabel = c.content.label(anchor), nodes = visible,
                                selectedRef = selectedNode?.ref, label = { c.content.label(it) }, onSelect = { picked = it })
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        OutlinedButton(onClick = { page = currentPage - 1; picked = null }, enabled = currentPage > 0) { Text("Anterior") }
                        Text("${currentPage+1}/$pageCount", style = MaterialTheme.typography.labelMedium)
                        OutlinedButton(onClick = { page = currentPage + 1; picked = null }, enabled = currentPage + 1 < pageCount) { Text("Siguiente") }
                    }
                    Text("Las líneas muestran relaciones registradas o sugeridas; no indican fuerza, causalidad ni equivalencia doctrinal.", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (!loading && selectedNode != null) item {
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(c.content.label(selectedNode.ref), style = MaterialTheme.typography.titleLarge)
                        if (preview.isNotBlank()) Text(preview)
                        selectedNode.evidence.forEach { ev ->
                            Text(ev.kind.title + " · " + ev.label, color = kindColor(ev.kind), style = MaterialTheme.typography.titleSmall)
                            Text(ev.explanation, style = MaterialTheme.typography.bodyMedium)
                            Text("Origen: " + ev.source, style = MaterialTheme.typography.labelSmall)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = { nav.openRef(selectedNode.ref) }, modifier = Modifier.weight(1f)) { Text("Abrir") }
                            OutlinedButton(onClick = { nav.navigate("compare/${selectedNode.ref.book}/${selectedNode.ref.chapter}/${maxOf(1, selectedNode.ref.verse)}") }, modifier = Modifier.weight(1f)) { Text("Comparar") }
                        }
                        OutlinedButton(onClick = { focus(selectedNode.ref) }, modifier = Modifier.fillMaxWidth()) { Text("Explorar desde aquí") }
                        OutlinedButton(onClick = { addNode = selectedNode }, modifier = Modifier.fillMaxWidth()) { Text("Añadir al estudio") }
                        TextButton(onClick = {
                            val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Conexión bíblica", c.content.label(anchor) + " ↔ " + c.content.label(selectedNode.ref) + "\n" + preview + "\n" + selectedNode.evidence.joinToString("\n") { it.label + " · " + it.source }))
                            feedback = "Conexión copiada."
                        }) { Text("Copiar conexión") }
                    }
                }
            }
            if (!loading && !graph) items(nodes, key = { "${it.ref.book}:${it.ref.chapter}:${it.ref.verse}:${it.ref.chapterEnd}:${it.ref.verseEnd}" }) { node ->
                OutlinedCard(onClick = { picked = node.ref; graph = true; page = nodes.indexOf(node) / PAGE_SIZE }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(c.content.label(node.ref), style = MaterialTheme.typography.titleMedium)
                        Text(node.evidence.joinToString(" · ") { it.kind.short + ": " + it.label }, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (!loading && nodes.isNotEmpty()) item {
                OutlinedButton(onClick = {
                    val list = nodes.joinToString("\n") { node ->
                        c.content.label(node.ref) + " — " + node.evidence.joinToString("; ") { it.kind.short + ": " + it.label }
                    }
                    shareText(ctx, "Conexiones de " + c.content.label(anchor) + "\n\n" + list)
                }, modifier = Modifier.fillMaxWidth()) { Text("Compartir mapa como lista") }
            }
            item { Text("Exploración sin conexión. La cobertura es inicial: incluye referencias de la biblioteca, coincidencias del índice temático del primer capítulo, temas personales y una selección editorial. Lee los pasajes en su contexto.", style = MaterialTheme.typography.bodySmall) }
        }
    }

    if (choose) BookChapterPicker(c.content.books, anchor.book, { choose = false }, pickVerse = true) { book, chapter, verse ->
        choose = false; focus(PassageRef(book, chapter, verse))
    }
    addNode?.let { node ->
        AlertDialog(onDismissRequest = { if (!saving) addNode = null }, title = { Text("Añadir " + c.content.label(node.ref)) },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Se agregará la referencia y su origen, sin sobrescribir tu estudio.")
                    TextButton(onClick = { addToStudy(node, null) }, enabled = !saving) { Text("Crear un estudio nuevo") }
                    val active = studies.filterNot { it.archived }.sortedByDescending { it.id == preferredStudy }
                    active.forEach { study ->
                        TextButton(onClick = { addToStudy(node, study.id) }, enabled = !saving) {
                            Text(if (study.id == preferredStudy) "Estudio actual · " + study.title else study.title)
                        }
                    }
                    if (active.isEmpty()) Text("No tienes estudios activos.")
                }
            }, confirmButton = { TextButton(onClick = { addNode = null }, enabled = !saving) { Text("Cerrar") } })
    }
}

@Composable
private fun kindColor(kind: ConnectionKind): Color {
    val palette = MaterialTheme.colorScheme
    return when (kind) {
        ConnectionKind.CROSS_REFERENCE -> palette.primary
        ConnectionKind.THEME, ConnectionKind.PERSON -> palette.tertiary
        ConnectionKind.PARALLEL, ConnectionKind.PLACE -> palette.secondary
        ConnectionKind.QUOTATION, ConnectionKind.DOCTRINE -> palette.primary
    }
}

private val positions = listOf(0.17f to 0.17f, 0.5f to 0.14f, 0.83f to 0.17f,
    0.17f to 0.83f, 0.5f to 0.86f, 0.83f to 0.83f)

@Composable
private fun ConnectionMap(anchorLabel: String, nodes: List<ConnectionNode>, selectedRef: PassageRef?, label: (PassageRef) -> String, onSelect: (PassageRef) -> Unit) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    Column(Modifier.widthIn(max = 760.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { zoom = (zoom - .25f).coerceAtLeast(1f); if (zoom == 1f) pan = Offset.Zero }, enabled = zoom > 1f) { Text("−") }
            OutlinedButton(onClick = { zoom = (zoom + .25f).coerceAtMost(2.5f) }, enabled = zoom < 2.5f) { Text("+") }
            Text("${(zoom*100).toInt()} %", style = MaterialTheme.typography.labelMedium)
            TextButton(onClick = { zoom = 1f; pan = Offset.Zero }) { Text("Centrar") }
        }
        Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth().height(360.dp).clipToBounds()) {
                val w = maxWidth; val h = maxHeight
                val density = LocalDensity.current
                val pxW = with(density) { w.toPx() }; val pxH = with(density) { h.toPx() }
                fun bounded(value: Offset, scale: Float): Offset = Offset(
                    value.x.coerceIn(-pxW*(scale-1f)/2f, pxW*(scale-1f)/2f),
                    value.y.coerceIn(-pxH*(scale-1f)/2f, pxH*(scale-1f)/2f))
                val gesture = rememberTransformableState { zoomChange, panChange, _ ->
                    val next = (zoom * zoomChange).coerceIn(1f, 2.5f)
                    pan = bounded(pan + panChange, next); zoom = next
                }
                val colors = nodes.map { kindColor(it.evidence.first().kind) }
                val nodeWidth = (w / 3f - 8.dp).coerceIn(68.dp, 150.dp)
                val centerWidth = (w * .5f).coerceAtMost(210.dp)
                Box(Modifier.fillMaxSize().transformable(gesture)) {
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        scaleX = zoom; scaleY = zoom
                        val fixed = bounded(pan, zoom)
                        translationX = fixed.x; translationY = fixed.y
                    }) {
                        Canvas(Modifier.fillMaxSize()) {
                            val center = Offset(size.width/2, size.height/2)
                            nodes.forEachIndexed { i, node ->
                                val (x,y) = positions[i]
                                val active = node.ref == selectedRef
                                drawLine(colors[i].copy(alpha = if (active) 1f else .55f), center,
                                    Offset(size.width*x, size.height*y), strokeWidth = if (active) 3.dp.toPx() else 1.5.dp.toPx())
                            }
                        }
                        Surface(Modifier.offset(x = w/2 - centerWidth/2, y = h/2 - 40.dp).width(centerWidth).height(80.dp),
                            shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                            Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text("PASAJE CENTRAL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text(anchorLabel, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        nodes.forEachIndexed { i, node ->
                            val (x, y) = positions[i]; val active = node.ref == selectedRef
                            Surface(onClick = { onSelect(node.ref) },
                                modifier = Modifier.offset(x = w*x - nodeWidth/2, y = h*y - 40.dp).width(nodeWidth).height(80.dp)
                                    .semantics { selected = active; contentDescription = label(node.ref) + ", " + node.evidence.joinToString { it.kind.title } },
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(if (active) 2.dp else 1.dp, colors[i]),
                                color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface) {
                                Column(Modifier.padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Text(label(node.ref), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(node.evidence.first().kind.short + if (node.evidence.size > 1) " +${node.evidence.size-1}" else "", style = MaterialTheme.typography.labelSmall, color = colors[i], maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
        Text("Toca un nodo para ver sus detalles. Pellizca o usa +/− para ampliar y arrastra el mapa ampliado.", style = MaterialTheme.typography.bodySmall)
    }
}
