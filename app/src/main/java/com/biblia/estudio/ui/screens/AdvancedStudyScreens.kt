package com.biblia.estudio.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.biblia.estudio.app
import com.biblia.estudio.data.content.*
import com.biblia.estudio.data.prefs.AppSettings
import com.biblia.estudio.data.user.JournalEntry
import com.biblia.estudio.ui.components.BackTopBar
import com.biblia.estudio.ui.openRef
import com.biblia.estudio.ui.newStudy
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class QuickLink(val title: String, val detail: String, val route: String)
private val links = listOf(
    QuickLink("Mesa de estudio", "Dos traducciones y comentarios", "parallel"),
    QuickLink("Academia", "Cursos y evaluación", "academy"),
    QuickLink("Conexiones", "Referencias cruzadas", "connections"),
    QuickLink("Cronología y lugares", "Panorama bíblico", "timeline"),
    QuickLink("Atlas esquemático", "Ubicación aproximada de lugares", "atlas"),
    QuickLink("Biblioteca", "Recursos autorizados", "library"),
    QuickLink("Mis estudios", "Sermones y bosquejos", "studies"),
    QuickLink("Calendario", "Agenda mensual", "calendar"),
    QuickLink("Memorizar", "Repaso espaciado", "memory")
)

@Composable
fun QuickStudyActions(nav: NavController) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        val columns = if (maxWidth >= 600.dp) 4 else 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Herramientas", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { nav.navigate("tools") }) { Text("Ver todas") }
            }
            links.take(4).chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.forEach { link ->
                        OutlinedCard(onClick = { nav.navigate(link.route) }, modifier = Modifier.weight(1f)) {
                            Column(Modifier.padding(12.dp)) {
                                Text(link.title, style = MaterialTheme.typography.titleSmall)
                                Text(link.detail, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StudyToolsScreen(nav: NavController) {
    Scaffold(topBar = { BackTopBar("Herramientas de estudio", { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(links) { link -> ElevatedCard(onClick = { nav.navigate(link.route) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) { Text(link.title, style = MaterialTheme.typography.titleMedium); Text(link.detail) }
            } }
        }
    }
}

private data class UnitLesson(val name: String, val summary: String, val ref: PassageRef, val practice: String, val answers: List<String>, val correct: Int)
private val lessons = listOf(
    UnitLesson("1. Fundamentos bíblicos", "Identifica la diversidad de géneros y examina el propósito de cada pasaje antes de extraer una aplicación.", PassageRef(42, 24, 44, 24, 49), "¿Qué debe orientar la interpretación?", listOf("El contexto del pasaje", "Una frase aislada", "Solo mis preferencias"), 0),
    UnitLesson("2. Antiguo Testamento", "Explora la creación, las alianzas, el éxodo, la monarquía y los profetas como partes de una historia. Distingue la descripción histórica de los mandatos.", PassageRef(1, 12, 1, 12, 9), "¿Qué conviene distinguir al leer una narración?", listOf("Solo fechas", "Descripción y mandato", "Todas las frases son reglas universales"), 1),
    UnitLesson("3. Nuevo Testamento", "Lee los Evangelios considerando el propósito de cada relato; estudia las cartas atendiendo a destinatarios, problemas y argumentos.", PassageRef(43, 20, 30, 20, 31), "¿Qué ayuda a comprender una carta?", listOf("Ignorar su destinatario", "Leer solo el título", "Identificar destinatarios y propósito"), 2),
    UnitLesson("4. Hermenéutica y exégesis", "Observa conectores, repetición y estructura. Formula primero el sentido contextual y después una aplicación justificada.", PassageRef(16, 8, 8), "¿Qué va primero?", listOf("Aplicar sin leer", "Observar y comprender el texto", "Buscar una conclusión preconcebida"), 1),
    UnitLesson("5. Teología sistemática", "Relaciona pasajes sobre un tema sin borrar sus diferencias. Contrasta fuentes y reconoce interpretaciones debatidas.", PassageRef(44, 17, 11), "¿Cómo estudiar una doctrina?", listOf("Comparar pasajes en contexto", "Usar un solo fragmento aislado", "Omitir las objeciones"), 0),
    UnitLesson("6. Homilética", "Formula una proposición clara derivada del pasaje, un bosquejo coherente, aplicaciones concretas y una conclusión.", PassageRef(55, 4, 1, 4, 5), "¿Qué debe sostener el bosquejo?", listOf("Una anécdota como única fuente", "El mensaje contextual del pasaje", "Una lista sin relación"), 1)
)

@Composable
fun AcademyScreen(nav: NavController) {
    val c = LocalContext.current.app
    val scope = rememberCoroutineScope()
    val completed by c.user.dao.journal("academy").collectAsState(initial = emptyList())
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var answer by rememberSaveable(selected) { mutableIntStateOf(-1) }
    var busy by remember { mutableStateOf(false) }
    val lesson = lessons[selected]
    Scaffold(topBar = { BackTopBar("Academia bíblica", { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                val n = lessons.count { l -> completed.any { it.title == l.name && it.answered } }
                Text("$n de ${lessons.size} módulos completados", style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(progress = { n.toFloat() / lessons.size }, modifier = Modifier.fillMaxWidth())
                Text("Itinerario introductorio de elaboración propia. No otorga acreditación académica.", style = MaterialTheme.typography.bodySmall)
            }
            items(lessons.indices.toList()) { i ->
                val l = lessons[i]
                ListItem(headlineContent = { Text(l.name) }, supportingContent = { Text(if (completed.any { it.title == l.name && it.answered }) "Completado" else if (selected == i) "Seleccionado" else "Abrir módulo") },
                    modifier = Modifier.clickable { selected = i })
            }
            item {
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(lesson.name, style = MaterialTheme.typography.titleLarge)
                        Text(lesson.summary)
                        OutlinedButton(onClick = { nav.openRef(lesson.ref) }) { Text("Leer " + c.content.label(lesson.ref)) }
                        Text("Actividad: escribe tres observaciones del pasaje, una pregunta de contexto y una aplicación razonada.", style = MaterialTheme.typography.bodyMedium)
                        Text(lesson.practice, style = MaterialTheme.typography.titleMedium)
                        lesson.answers.forEachIndexed { i, option ->
                            Row(Modifier.fillMaxWidth().clickable { answer = i }) {
                                RadioButton(selected = answer == i, onClick = { answer = i }); Text(option, Modifier.padding(top = 12.dp))
                            }
                        }
                        if (answer >= 0) Text(if (answer == lesson.correct) "Respuesta correcta." else "Revisa el contenido y vuelve a intentar.", color = if (answer == lesson.correct) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                        Button(onClick = {
                            busy = true
                            scope.launch { try {
                                if (completed.none { it.title == lesson.name && it.answered }) c.user.dao.upsertJournal(JournalEntry(kind = "academy", title = lesson.name, answered = true, answeredAt = System.currentTimeMillis()))
                            } finally { busy = false } }
                        }, enabled = answer == lesson.correct && !busy && completed.none { it.title == lesson.name && it.answered }) { Text(if (completed.any { it.title == lesson.name && it.answered }) "Completado" else "Completar módulo") }
                        OutlinedButton(onClick = { nav.newStudy(lesson.ref) }) { Text("Realizar estudio práctico") }
                        if (selected < lessons.lastIndex) TextButton(onClick = { selected++ }) { Text("Siguiente módulo") }
                        TextButton(onClick = { nav.navigate("quiz?p=true") }) { Text("Practicar preguntas bíblicas") }
                    }
                }
            }
        }
    }
}

private data class Era(val title: String, val desc: String, val ref: PassageRef, val places: String)
private val eras = listOf(
    Era("Orígenes y patriarcas", "Creación, relatos de los orígenes y llamado de Abraham.", PassageRef(1, 12), "Mesopotamia, Canaán"),
    Era("Éxodo y alianza", "Salida de Egipto y formación de Israel.", PassageRef(2, 19), "Egipto, Sinaí"),
    Era("Tierra y jueces", "Asentamiento y ciclos narrados en Jueces.", PassageRef(7, 2), "Canaán"),
    Era("Monarquía", "Saúl, David y Salomón; establecimiento del reino.", PassageRef(10, 7), "Jerusalén, Hebrón"),
    Era("Reinos divididos y profetas", "Israel y Judá; mensajes proféticos.", PassageRef(11, 12), "Samaria, Jerusalén"),
    Era("Exilio y retorno", "Destierro babilónico y reconstrucción.", PassageRef(15, 1), "Babilonia, Jerusalén"),
    Era("Vida y ministerio de Jesús", "Relatos de los Evangelios.", PassageRef(40, 4), "Galilea, Judea, Jerusalén"),
    Era("Iglesia primitiva", "Expansión del evangelio y viajes misioneros.", PassageRef(44, 13), "Antioquía, Asia Menor, Roma")
)
private data class Place(val name: String, val note: String, val ref: PassageRef)
private val places = listOf(
    Place("Jerusalén", "Centro religioso y político de Judá; escenario de numerosos relatos.", PassageRef(10, 5, 6, 5, 10)),
    Place("Belén", "Asociada a David y al nacimiento de Jesús en los Evangelios.", PassageRef(40, 2, 1)),
    Place("Nazaret", "Localidad de Galilea asociada a la infancia y vida de Jesús.", PassageRef(42, 4, 16)),
    Place("Capernaúm", "Localidad junto al mar de Galilea vinculada al ministerio de Jesús.", PassageRef(40, 4, 13)),
    Place("Jericó", "Ciudad próxima al valle del Jordán.", PassageRef(6, 6)),
    Place("Antioquía de Siria", "Comunidad importante en la expansión misionera.", PassageRef(44, 13, 1, 13, 4)),
    Place("Éfeso", "Ciudad de Asia Menor mencionada en Hechos.", PassageRef(44, 19)),
    Place("Roma", "Destino final del relato de Hechos.", PassageRef(44, 28))
)

@Composable
fun TimelineScreen(nav: NavController) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val c = LocalContext.current.app
    Scaffold(topBar = { BackTopBar("Cronología y lugares", { nav.popBackStack() }) }) { pad ->
        Column(Modifier.padding(pad)) {
            TabRow(tab) { Tab(tab == 0, { tab = 0 }, text = { Text("Cronología") }); Tab(tab == 1, { tab = 1 }, text = { Text("Lugares") }) }
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (tab == 0) {
                    item { Text("Secuencia narrativa introductoria; no fija fechas históricas discutidas.", style = MaterialTheme.typography.bodySmall) }
                    items(eras) { era -> ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) {
                        Text(era.title, style = MaterialTheme.typography.titleMedium); Text(era.desc); Text(era.places, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { nav.openRef(era.ref) }) { Text(c.content.label(era.ref)) }
                    } } }
                } else {
                    item { Text("Lugares vinculados a pasajes.", style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = { nav.navigate("atlas") }) { Text("Ver atlas esquemático") } }
                    items(places) { place -> ListItem(headlineContent = { Text(place.name) }, supportingContent = { Text(place.note) }, trailingContent = { TextButton(onClick = { nav.openRef(place.ref) }) { Text("Leer") } }) }
                    item { OutlinedButton(onClick = { nav.navigate("dictionary") }) { Text("Consultar todos los lugares del diccionario") } }
                }
            }
        }
    }
}

@Composable
fun ConnectionsScreen(nav: NavController, settings: AppSettings) {
    val c = LocalContext.current.app
    var raw by rememberSaveable { mutableStateOf("Juan 3:16") }
    var ref by remember { mutableStateOf<PassageRef?>(PassageRef(43, 3, 16)) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val connections by produceState(emptyList<PassageRef>(), ref) {
        value = emptyList()
        val r = ref ?: return@produceState
        value = c.content.crossRefs(r.book, r.chapter, maxOf(1, r.verse))
            .flatMap { text -> c.refParser?.parse(text, r.book, r.chapter).orEmpty().map { it.ref } }
            .distinct().filter { c.content.validRef(it) }
    }
    Scaffold(topBar = { BackTopBar("Conexiones bíblicas", { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                OutlinedTextField(raw, { raw = it }, Modifier.fillMaxWidth(), label = { Text("Referencia") }, singleLine = true)
                Button(onClick = { scope.launch {
                    val r = c.refParser?.parseQuery(raw)
                    if (r != null && c.content.validRef(r)) { ref = r; message = "" } else message = "Referencia no válida."
                } }) { Text("Explorar") }
                if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.error)
                ref?.let { r -> TextButton(onClick = { nav.openRef(r) }) { Text(c.content.label(r)) } }
                Text("Referencias cruzadas de la biblioteca incluida (${connections.size}). Las conexiones se consultan sin conexión.", style = MaterialTheme.typography.bodySmall)
            }
            if (connections.isEmpty()) item { Text("No hay referencias cruzadas registradas para este versículo.") }
            items(connections) { r ->
                val preview by produceState("", r, settings.version) { value = c.content.passageText(settings.version, r).take(300) }
                ElevatedCard(onClick = { nav.openRef(r) }, modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) { Text(c.content.label(r), style = MaterialTheme.typography.titleMedium); Text(preview) } }
            }
        }
    }
}

@Composable
fun ParallelWorkspaceScreen(nav: NavController, settings: AppSettings) {
    val c = LocalContext.current.app
    var ref by remember { mutableStateOf(PassageRef(43, 3)) }
    var choose by remember { mutableStateOf(false) }
    var second by rememberSaveable { mutableStateOf(c.content.versions.firstOrNull { it.id != settings.version }?.id ?: settings.version) }
    val left by produceState(emptyList<Verse>(), ref, settings.version) { value = c.content.chapter(settings.version, ref.book, ref.chapter) }
    val right by produceState(emptyList<Verse>(), ref, second) { value = c.content.chapter(second, ref.book, ref.chapter) }
    val notes by produceState(emptyList<StudyNote>(), ref) { value = c.content.notesForChapter(ref.book, ref.chapter) }
    Scaffold(topBar = { BackTopBar("Mesa de estudio", { nav.popBackStack() }) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(onClick = { choose = true }, modifier = Modifier.weight(1f)) { Text(c.content.label(ref)) }
                OutlinedButton(onClick = { nav.newStudy(ref) }, modifier = Modifier.weight(1f)) { Text("Nuevo estudio") }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).heightIn(max = 80.dp).horizontalScroll(androidx.compose.foundation.rememberScrollState())) {
                c.content.versions.forEach { v -> FilterChip(v.id == second, { second = v.id }, { Text(v.id) }, Modifier.padding(end = 4.dp)) }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val wide = maxWidth >= 600.dp
                val threePane = maxWidth >= 950.dp
                if (wide) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Column(Modifier.weight(1f)) { Text(settings.version, Modifier.padding(8.dp), style = MaterialTheme.typography.titleMedium); VersePane(left, nav, ref) }
                        Column(Modifier.weight(1f)) { Text(second, Modifier.padding(8.dp), style = MaterialTheme.typography.titleMedium); VersePane(right, nav, ref) }
                        if (threePane) Column(Modifier.weight(1f)) { Text("Notas de estudio", Modifier.padding(8.dp), style = MaterialTheme.typography.titleMedium); LazyColumn { items(notes) { n -> Text(n.text, Modifier.padding(8.dp)) } } }
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items((left.map { it.verse } + right.map { it.verse }).distinct().sorted()) { n ->
                            ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                                Text("Versículo $n", style = MaterialTheme.typography.titleSmall)
                                Text(settings.version, style = MaterialTheme.typography.labelMedium)
                                Text(left.firstOrNull { n in it.verse..it.verseEnd }?.text ?: "Sin texto separado en esta versión")
                                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                                Text(second, style = MaterialTheme.typography.labelMedium)
                                Text(right.firstOrNull { n in it.verse..it.verseEnd }?.text ?: "Sin texto separado en esta versión")
                                TextButton(onClick = { nav.openRef(PassageRef(ref.book, ref.chapter, n)) }) { Text("Abrir en lector") }
                            } }
                        }
                    }
                }
            }
            OutlinedButton(onClick = { nav.navigate("commentary/${ref.book}/${ref.chapter}") }, modifier = Modifier.fillMaxWidth().padding(8.dp)) { Text("Ver comentarios del capítulo") }
        }
    }
    if (choose) BookChapterPicker(c.content.books, ref.book, { choose = false }) { bk, ch -> ref = PassageRef(bk, ch); choose = false }
}
@Composable
private fun VersePane(verses: List<Verse>, nav: NavController, ref: PassageRef) {
    LazyColumn(contentPadding = PaddingValues(8.dp)) { items(verses) { v ->
        Text("${v.label}  ${v.text}", Modifier.fillMaxWidth().clickable { nav.openRef(PassageRef(ref.book, ref.chapter, v.verse)) }.padding(vertical = 6.dp))
    } }
}

@Composable
fun MonthAgendaScreen(nav: NavController) {
    val c = LocalContext.current.app
    val events by c.user.dao.events().collectAsState(initial = emptyList())
    var monthOffset by rememberSaveable { mutableIntStateOf(0) }
    val month = YearMonth.now().plusMonths(monthOffset.toLong())
    val zone = ZoneId.systemDefault()
    val first = month.atDay(1); val next = month.plusMonths(1).atDay(1)
    val occurrences = remember(events, month) {
        events.flatMap { e -> com.biblia.estudio.domain.Recurrence.occurrences(e.eventAt, e.repeatRule, e.repeatUntil,
            first.atStartOfDay(zone).toInstant().toEpochMilli(), next.atStartOfDay(zone).toInstant().toEpochMilli() - 1,
            max = 32, zone = zone).map { e to it } }.sortedBy { it.second }
    }
    var chosen by rememberSaveable { mutableStateOf("") }
    val date = chosen.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.takeIf { YearMonth.from(it) == month } ?: first
    val byDay = occurrences.groupBy { java.time.Instant.ofEpochMilli(it.second).atZone(zone).toLocalDate() }
    Scaffold(topBar = { BackTopBar("Calendario", { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { monthOffset-- }) { Text("Anterior") }
                    Text(month.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale("es"))), Modifier.padding(top = 12.dp))
                    TextButton(onClick = { monthOffset++ }) { Text("Siguiente") }
                }
                Row(Modifier.fillMaxWidth()) { listOf("L","M","M","J","V","S","D").forEach { Text(it, Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
                val cells = List(first.dayOfWeek.value - 1) { 0 } + (1..month.lengthOfMonth()).toList()
                (cells + List((7 - cells.size % 7) % 7) { 0 }).chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        week.forEach { d ->
                            if (d == 0) Spacer(Modifier.weight(1f).height(48.dp))
                            else {
                                val day = month.atDay(d); val count = byDay[day]?.size ?: 0
                                Surface(Modifier.weight(1f).height(56.dp).padding(2.dp).clickable { chosen = day.toString() },
                                    color = if (day == date) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
                                    Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { Text("$d"); if (count > 0) Text("$count", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
                                }
                            }
                        }
                    }
                }
                Text(date.format(DateTimeFormatter.ofPattern("EEEE d MMM", Locale("es"))), style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { nav.navigate("journal/0?kind=event") }) { Text("Nueva actividad") }
            }
            items(byDay[date].orEmpty()) { (event, at) ->
                ListItem(headlineContent = { Text(event.title) }, supportingContent = { Text(java.time.Instant.ofEpochMilli(at).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm")) + " · " + event.place) }, modifier = Modifier.clickable { nav.navigate("journal/${event.id}?kind=event") })
            }
            if (byDay[date].isNullOrEmpty()) item { Text("Sin actividades para esta fecha.") }
        }
    }
}

@Composable
fun SermonScreen(nav: NavController, id: Long) {
    val c = LocalContext.current.app; val view = LocalView.current
    val study by produceState<com.biblia.estudio.data.user.Study?>(null, id) { value = c.user.dao.study(id) }
    var section by rememberSaveable { mutableIntStateOf(0) }
    var size by rememberSaveable { mutableFloatStateOf(30f) }
    var running by rememberSaveable { mutableStateOf(false) }
    var seconds by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(running) { while (running) { kotlinx.coroutines.delay(1000); seconds++ } }
    DisposableEffect(Unit) { val previous = view.keepScreenOn; view.keepScreenOn = true; onDispose { view.keepScreenOn = previous } }
    Scaffold(topBar = { BackTopBar("Modo predicación", { nav.popBackStack() }) }) { pad ->
        val s = study
        if (s == null) { Text("Cargando estudio…", Modifier.padding(pad)); return@Scaffold }
        val parts = listOf("Proposición" to s.proposition, "Propósito" to s.purpose, "Bosquejo" to s.outline, "Ilustraciones" to s.illustrations, "Aplicación" to s.sermonApplication, "Conclusión" to s.conclusion).filter { it.second.isNotBlank() }
        Column(Modifier.padding(pad).fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(s.title, style = MaterialTheme.typography.titleLarge)
            if (s.series.isNotBlank() || s.sermonDate.isNotBlank() || s.sermonPlace.isNotBlank()) Text(listOf(s.series, s.sermonDate, s.sermonPlace).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            Text("%02d:%02d".format(seconds / 60, seconds % 60), style = MaterialTheme.typography.headlineMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { running = !running }) { Text(if (running) "Pausar" else "Iniciar") }
                TextButton(onClick = { running = false; seconds = 0 }) { Text("Reiniciar") }
            }
            Slider(size, { size = it }, valueRange = 20f..60f)
            if (parts.isEmpty()) Text("Añade un bosquejo en Homilética antes de usar el modo predicación.")
            else {
                val i = section.coerceIn(0, parts.lastIndex)
                Text("${i+1}/${parts.size} · ${parts[i].first}", style = MaterialTheme.typography.titleMedium)
                key(i) { Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Text(parts[i].second, fontSize = size.sp, lineHeight = (size * 1.4f).sp) } }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    OutlinedButton(onClick = { section = i-1 }, enabled = i>0) { Text("Anterior") }
                    Button(onClick = { section = i+1 }, enabled = i<parts.lastIndex) { Text("Siguiente") }
                }
            }
        }
    }
}
