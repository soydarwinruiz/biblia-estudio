package com.biblia.estudio.ui.screens

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.biblia.estudio.ui.components.BackTopBar
import com.biblia.estudio.work.ApkUpdater
import com.biblia.estudio.work.UpdateCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@Composable
fun UpdatesScreen(nav: NavController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val installed = remember { UpdateCheck.currentVersion(ctx) }
    var info by remember { mutableStateOf<UpdateCheck.Info?>(null) }
    var prepared by remember { mutableStateOf<File?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var stage by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Conéctate a Internet para buscar una nueva versión.") }
    var error by remember { mutableStateOf(false) }
    var done by remember { mutableLongStateOf(0L) }
    var total by remember { mutableLongStateOf(0L) }

    fun install(file: File) {
        try {
            ctx.startActivity(ApkUpdater.installIntent(ctx, file))
            error = false
            message = "Confirma la actualización en la pantalla de Android. Si cancelas, puedes volver a pulsar Instalar."
        } catch (e: Exception) {
            error = true; message = e.message ?: "No se pudo abrir el instalador de Android."
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val file = prepared
        if (file != null && ApkUpdater.canInstall(ctx)) install(file)
        else {
            error = true
            message = "No se concedió el permiso. Puedes permitirlo al volver a pulsar Instalar."
        }
    }

    fun requestInstall(file: File) {
        try {
            if (ApkUpdater.canInstall(ctx)) install(file)
            else {
                message = "Permite instalar aplicaciones desde Códice vivo. Después confirma la actualización."
                permission.launch(ApkUpdater.permissionIntent(ctx))
            }
        } catch (e: Exception) {
            error = true; message = e.message ?: "No se pudo solicitar el permiso de instalación."
        }
    }

    fun check() {
        if (job?.isActive == true) return
        info = null; prepared = null; done = 0; total = 0; stage = "Buscando…"; message = ""; error = false
        job = scope.launch {
            try {
                val next = UpdateCheck.check(ctx.applicationContext, notify = false)
                info = next
                message = if (next == null) "Tienes la versión más reciente."
                else if (next.size == null || next.sha256 == null) {
                    error = true
                    "Esta publicación no dispone de metadatos de verificación. No se instalará un APK no verificable."
                } else "Exporta un respaldo antes de instalar. No desinstales la aplicación actual."
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = true; message = "No se pudo comprobar la actualización. ${e.message.orEmpty()}" }
            finally { stage = "" }
        }
    }

    fun download() {
        val update = info ?: return
        if (job?.isActive == true) return
        val size = update.size ?: return
        if (update.sha256 == null) return
        done = 0; total = size; stage = "Descargando…"; message = ""; error = false
        job = scope.launch {
            try {
                val file = ApkUpdater.prepare(ctx.applicationContext, update,
                    progress = { bytes, length ->
                        // Los estados de Compose se publican desde el hilo principal.
                        scope.launch(Dispatchers.Main.immediate) { done = bytes; total = length }
                    },
                    verifying = { scope.launch(Dispatchers.Main.immediate) { stage = "Verificando APK…" } }
                )
                prepared = file
                stage = ""
                requestInstall(file)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = true; message = e.message ?: "No se pudo descargar o verificar el APK." }
            finally { stage = "" }
        }
    }

    LaunchedEffect(Unit) { check() }
    Scaffold(topBar = { BackTopBar("Actualizaciones", { nav.popBackStack() }) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Códice vivo ${installed.second}", style = MaterialTheme.typography.headlineSmall)
            Text("Compilación instalada: ${installed.first}", style = MaterialTheme.typography.bodyMedium)
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val next = info
                    if (next != null) {
                        Text("Versión disponible: ${next.versionName}", style = MaterialTheme.typography.titleLarge)
                        next.size?.let { Text(String.format(Locale("es"), "%.1f MB", it / 1_000_000.0)) }
                        if (next.notes.isNotBlank()) Text(next.notes, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (stage.isNotBlank()) {
                        Text(stage)
                        if (stage == "Descargando…" && total > 0) {
                            val fraction = (done.toDouble() / total).coerceIn(0.0, 1.0).toFloat()
                            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                            Text("${(fraction * 100).toInt()} %", style = MaterialTheme.typography.labelMedium)
                        } else LinearProgressIndicator(Modifier.fillMaxWidth())
                        OutlinedButton(onClick = {
                            job?.cancel(); message = "Operación cancelada. Puedes intentarlo nuevamente."; error = false
                        }, modifier = Modifier.fillMaxWidth()) { Text("Cancelar") }
                    } else {
                        if (message.isNotBlank()) Text(message, color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                        val file = prepared
                        if (next != null && next.size != null && next.sha256 != null) {
                            Button(onClick = { if (file != null && file.exists()) requestInstall(file) else download() },
                                modifier = Modifier.fillMaxWidth()) { Text(if (file != null && file.exists()) "Instalar actualización" else "Descargar e instalar") }
                        }
                        OutlinedButton(onClick = { check() }, modifier = Modifier.fillMaxWidth()) { Text("Buscar actualizaciones") }
                    }
                }
            }
            Text("La descarga se realiza dentro de la aplicación. Se comprueba el tamaño, la huella SHA-256, el identificador, la versión y la firma. Android solicita autorización para instalar; tus datos se conservan al actualizar con la misma firma.", style = MaterialTheme.typography.bodySmall)
            Text("Si sales de esta pantalla durante la descarga, se cancela la operación. Un APK completamente verificado puede reutilizarse.", style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { nav.navigate("settings") }) { Text("Ajustes y respaldos") }
        }
    }
}
