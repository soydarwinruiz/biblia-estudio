package com.biblia.estudio.ui.screens

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.biblia.estudio.ui.components.BackTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.ByteArrayOutputStream

@Serializable
data class LibraryEntry(val title: String, val text: String, val strong: String = "", val original: String = "", val transliteration: String = "", val morphology: String = "", val reference: String = "", val literal: String = "")
@Serializable
data class LibraryModule(val id: String, val title: String, val source: String, val license: String, val entries: List<LibraryEntry>, val format: Int = 1)

object LocalModules {
    private val json = Json { ignoreUnknownKeys = true }
    private const val LIMIT = 20 * 1024 * 1024
    private fun directory(context: Context) = File(context.filesDir, "study-modules").apply { mkdirs() }
    fun parse(text: String): LibraryModule = json.decodeFromString(LibraryModule.serializer(), text).also { m ->
        require(m.format == 1 && m.id.matches(Regex("[a-zA-Z0-9_-]{1,64}"))) { "Identificador o formato inválido" }
        require(m.title.isNotBlank() && m.source.isNotBlank() && m.license.isNotBlank()) { "Indica título, fuente y licencia" }
        require(m.entries.isNotEmpty() && m.entries.size <= 100_000) { "El módulo debe contener entre 1 y 100000 entradas" }
        require(m.entries.all { it.title.isNotBlank() && (it.text.isNotBlank() || it.original.isNotBlank()) && (it.strong.isBlank() || it.strong.matches(Regex("[HGhg][0-9]{1,5}[a-zA-Z]?"))) }) { "Hay entradas inválidas" }
    }
    suspend fun list(context: Context): List<LibraryModule> = withContext(Dispatchers.IO) {
        directory(context).listFiles().orEmpty().filter { it.extension == "json" }.mapNotNull { runCatching { parse(it.readText()) }.getOrNull() }.sortedBy { it.title }
    }
    suspend fun read(context: Context, uri: Uri): Pair<LibraryModule, String> = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream(); val buf = ByteArray(8192)
            while (true) { val n = input.read(buf); if (n < 0) break; require(out.size() + n <= LIMIT) { "Módulo demasiado grande (20 MB máximo)" }; out.write(buf, 0, n) }
            out.toByteArray()
        } ?: error("No se pudo abrir el archivo")
        val text = bytes.decodeToString()
        parse(text) to text
    }
    suspend fun save(context: Context, module: LibraryModule, text: String) = withContext(Dispatchers.IO) {
        val f = AtomicFile(File(directory(context), module.id + ".json"))
        val stream = f.startWrite()
        try { stream.write(text.toByteArray()); f.finishWrite(stream) } catch (e: Exception) { f.failWrite(stream); throw e }
    }
    suspend fun delete(context: Context, id: String) = withContext(Dispatchers.IO) { AtomicFile(File(directory(context), "$id.json")).delete() }
}

@Composable
fun LocalLibraryScreen(nav: NavController) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var modules by remember { mutableStateOf(emptyList<LibraryModule>()) }
    var pending by remember { mutableStateOf<Pair<LibraryModule, String>?>(null) }
    var remove by remember { mutableStateOf<LibraryModule?>(null) }
    var selected by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var visible by rememberSaveable { mutableIntStateOf(50) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { modules = LocalModules.list(ctx) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { busy = true; try { pending = LocalModules.read(ctx, uri); message = "" } catch (e: Exception) { message = e.message ?: "Archivo inválido" } finally { busy = false } }
    }
    val module = modules.firstOrNull { it.id == selected }
    val found by produceState(emptyList<LibraryEntry>(), module, query) {
        value = emptyList()
        kotlinx.coroutines.delay(150)
        value = withContext(Dispatchers.Default) {
            module?.entries?.asSequence()?.filter { e -> query.isBlank() || listOf(e.title, e.strong, e.original, e.transliteration, e.reference, e.text).any { it.contains(query, ignoreCase = true) } }?.take(5000)?.toList().orEmpty()
        }
    }
    Scaffold(topBar = { BackTopBar("Biblioteca personal", { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text("Importa comentarios, léxicos Strong o textos interlineales en JSON con permiso de uso. Los datos quedan en este dispositivo. Conserva el archivo original: los módulos no están incluidos en el respaldo JSON de datos personales.")
                Button(onClick = { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }, enabled = !busy) { Text("Importar módulo") }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (message.isNotBlank()) Text(message)
                if (modules.isEmpty()) Text("No hay módulos instalados. No se incluyen léxicos ni traducciones originales sin una fuente autorizada.")
            }
            items(modules) { m ->
                ListItem(headlineContent = { Text(m.title) }, supportingContent = { Text("${m.source} · ${m.license} · ${m.entries.size} entradas") }, trailingContent = { TextButton(onClick = { remove = m }) { Text("Quitar") } }, modifier = Modifier.clickable { selected = m.id; query = ""; visible = 50 })
            }
            if (module != null) {
                item {
                    HorizontalDivider()
                    Text(module.title, style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(query, { query = it; visible = 50 }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Buscar Strong, término o referencia") })
                    Text("${found.size} coincidencias${if (found.size == 5000) " (límite; afina la consulta)" else ""}")
                }
                items(found.take(visible)) { e ->
                    ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(e.title + if (e.strong.isNotBlank()) " · ${e.strong}" else "", style = MaterialTheme.typography.titleMedium)
                        if (e.reference.isNotBlank()) Text(e.reference, style = MaterialTheme.typography.labelMedium)
                        if (e.original.isNotBlank()) Text(e.original, style = MaterialTheme.typography.headlineSmall)
                        if (e.transliteration.isNotBlank()) Text("Transliteración: ${e.transliteration}")
                        if (e.morphology.isNotBlank()) Text("Morfología: ${e.morphology}")
                        if (e.literal.isNotBlank()) Text("Traducción literal: ${e.literal}")
                        if (e.text.isNotBlank()) Text(e.text)
                    } }
                }
                if (visible < found.size) item { OutlinedButton(onClick = { visible += 50 }) { Text("Cargar más") } }
            }
        }
    }
    pending?.let { (m, text) -> AlertDialog(onDismissRequest = { pending = null }, title = { Text("Importar ${m.title}") },
        text = { Text("Fuente: ${m.source}\nLicencia declarada: ${m.license}\nEntradas: ${m.entries.size}\nAl confirmar declaras tener permiso para usar este material. Un módulo con el mismo identificador se reemplazará.") },
        confirmButton = { TextButton(onClick = { pending = null; busy = true; scope.launch { try { LocalModules.save(ctx, m, text); modules = LocalModules.list(ctx); selected = m.id; query = ""; message = "Módulo importado" } catch (e: Exception) { message = e.message ?: "No se pudo guardar" } finally { busy = false } } }) { Text("Confirmar") } },
        dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancelar") } }) }
    remove?.let { m -> AlertDialog(onDismissRequest = { remove = null }, title = { Text("Quitar módulo") }, text = { Text("Se eliminará ${m.title} de este dispositivo, no el archivo original.") },
        confirmButton = { TextButton(onClick = { remove = null; scope.launch { LocalModules.delete(ctx, m.id); modules = LocalModules.list(ctx); if (selected == m.id) selected = "" } }) { Text("Quitar") } },
        dismissButton = { TextButton(onClick = { remove = null }) { Text("Cancelar") } }) }
}
