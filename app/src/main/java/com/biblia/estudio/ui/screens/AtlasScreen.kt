package com.biblia.estudio.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.biblia.estudio.app
import androidx.compose.ui.platform.LocalContext
import com.biblia.estudio.data.content.PassageRef
import com.biblia.estudio.ui.components.BackTopBar
import com.biblia.estudio.ui.openRef

private data class AtlasPoint(val name: String, val lat: Double, val lon: Double, val ref: PassageRef, val region: Int)
/** Coordenadas modernas aproximadas para orientar la lectura, sin pretender reconstruir fronteras antiguas. */
private val atlasPoints = listOf(
    AtlasPoint("Jerusalén",31.78,35.22,PassageRef(10,5,6),0),
    AtlasPoint("Belén",31.70,35.20,PassageRef(40,2,1),0),
    AtlasPoint("Jericó",31.86,35.45,PassageRef(6,6),0),
    AtlasPoint("Nazaret",32.70,35.30,PassageRef(42,4,16),0),
    AtlasPoint("Capernaúm",32.88,35.57,PassageRef(40,4,13),0),
    AtlasPoint("Antioquía de Siria",36.20,36.16,PassageRef(44,13,1),1),
    AtlasPoint("Éfeso",37.94,27.34,PassageRef(44,19),1),
    AtlasPoint("Roma",41.90,12.49,PassageRef(44,28),1),
    AtlasPoint("Jerusalén",31.78,35.22,PassageRef(44,1,8),1)
)

@Composable
fun AtlasScreen(nav: NavController) {
    val c = LocalContext.current.app
    var region by rememberSaveable { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val points = atlasPoints.filter { it.region == region }
    val chosen = points[selected.coerceIn(points.indices)]
    val lowLat = if (region == 0) 31.4 else 29.0
    val highLat = if (region == 0) 33.2 else 44.0
    val lowLon = if (region == 0) 34.7 else 10.0
    val highLon = if (region == 0) 35.9 else 39.0
    Scaffold(topBar = { BackTopBar("Atlas esquemático", { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text("Ubicación relativa aproximada de lugares bíblicos sobre una retícula geográfica moderna. No representa fronteras, distancias exactas ni rutas históricas verificadas.", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(region == 0, { region = 0; selected = 0 }, { Text("Judea y Galilea") })
                    FilterChip(region == 1, { region = 1; selected = 0 }, { Text("Mediterráneo") })
                }
                val line = MaterialTheme.colorScheme.outlineVariant
                val primary = MaterialTheme.colorScheme.primary
                val secondary = MaterialTheme.colorScheme.tertiary
                Surface(Modifier.fillMaxWidth().height(260.dp), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceVariant) {
                    BoxWithConstraints(Modifier.fillMaxSize().padding(20.dp)) {
                        Canvas(Modifier.fillMaxSize()) {
                            for (i in 0..4) {
                                val x = size.width * i / 4f; val y = size.height * i / 4f
                                drawLine(line, Offset(x,0f), Offset(x,size.height), 1.dp.toPx())
                                drawLine(line, Offset(0f,y), Offset(size.width,y), 1.dp.toPx())
                            }
                        }
                        val w = maxWidth; val h = maxHeight
                        points.forEachIndexed { i, point ->
                            val x = ((point.lon-lowLon)/(highLon-lowLon)).toFloat()
                            val y = ((highLat-point.lat)/(highLat-lowLat)).toFloat()
                            Surface(Modifier.offset(x = w*x-12.dp, y = h*y-12.dp).size(26.dp).clickable { selected = i },
                                color = if (i == selected) primary else secondary, shape = MaterialTheme.shapes.small) {
                                Box(contentAlignment = Alignment.Center) { Text("${i+1}", color = if (i == selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onTertiary, style = MaterialTheme.typography.labelSmall) }
                            }
                        }
                        Text("N ↑", Modifier.align(Alignment.TopEnd), style = MaterialTheme.typography.labelSmall)
                    }
                }
                Text(chosen.name, style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { nav.openRef(chosen.ref) }) { Text("Leer " + c.content.label(chosen.ref)) }
            }
            items(points.indices.toList()) { i ->
                val point = points[i]
                ListItem(headlineContent = { Text("${i+1}. ${point.name}") }, supportingContent = { Text(c.content.label(point.ref)) },
                    trailingContent = { RadioButton(selected == i, { selected = i }) }, modifier = Modifier.clickable { selected = i })
            }
        }
    }
}
