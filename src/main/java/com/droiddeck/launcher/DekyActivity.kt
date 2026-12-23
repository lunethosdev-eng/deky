package com.droiddeck.launcher

import android.content.Intent
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.Icons
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.droiddeck.launcher.session.SessionService
import kotlinx.coroutines.delay
import java.io.File

private val themes = listOf("Grafito" to Color(0xFFE8E8EC), "Rosa pastel" to Color(0xFFF4B8CC),
    "Menta" to Color(0xFFABDCC6), "Cielo" to Color(0xFFAFCBF2), "Lavanda" to Color(0xFFC9BCEF))

class DekyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("deky", MODE_PRIVATE)
        setContent {
            var theme by remember { mutableIntStateOf(prefs.getInt("theme", 0)) }
            var name by remember { mutableStateOf(prefs.getString("name", "")!!) }
            var glass by remember { mutableStateOf(prefs.getBoolean("glass", true)) }
            var step by remember { mutableIntStateOf(if (prefs.getBoolean("done", false)) 6 else 0) }
            val photo = remember { File(filesDir, "deky_photo") }
            var photoVersion by remember { mutableLongStateOf(photo.lastModified()) }
            val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
                uri?.let { contentResolver.openInputStream(it)?.use { i -> photo.outputStream().use { o -> i.copyTo(o) } } }
                photoVersion = photo.lastModified()
            }
            val choosePhoto = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            val stores = { startActivity(Intent(this, FrontEndActivity::class.java)) }
            val accent = themes[theme].second
            val bg = lerp(Color.Black, accent, .07f)

            MaterialTheme(darkColorScheme(primary = accent, onPrimary = Color.Black, background = bg, surface = bg)) {
                Surface(Modifier.fillMaxSize(), color = bg) {
                    Box(if (step < 6) Modifier.systemBarsPadding().padding(24.dp) else Modifier) {
                        BackHandler(step in 1..5) { step-- }
                        AnimatedContent(step, transitionSpec = {
                            (slideInHorizontally(spring(.85f, 300f)) { it / 3 } + fadeIn()) togetherWith
                                (scaleOut(targetScale = .94f) + fadeOut())
                        }, label = "step") { s ->
                            when (s) {
                                0 -> {
                                    val t = remember { Animatable(0f) }
                                    LaunchedEffect(Unit) {
                                        t.animateTo(1f, tween(1800, easing = FastOutSlowInEasing))
                                        delay(3200); step = 1
                                    }
                                    Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                                        Image(painterResource(R.drawable.deky_logo), "Deky", Modifier.size(260.dp)
                                            .graphicsLayer { alpha = t.value; scaleX = 1.6f - .6f * t.value; scaleY = scaleX; rotationZ = -18f * (1 - t.value) })
                                        Text("Bienvenido a Deky", fontSize = 34.sp, fontWeight = FontWeight.Bold,
                                            modifier = Modifier.graphicsLayer { alpha = t.value })
                                        Text("Tu escritorio Linux y tus juegos, en el teléfono.", textAlign = TextAlign.Center,
                                            modifier = Modifier.graphicsLayer { alpha = t.value })
                                    }
                                }
                                1 -> Step("¿Quieres elegir un nombre?", { step = 2 }) {
                                    OutlinedTextField(name, { name = it.take(20); prefs.edit().putString("name", name).apply() },
                                        label = { Text("Nombre") }, singleLine = true, shape = RoundedCornerShape(20.dp))
                                }
                                2 -> Step("Elige tu tema", { step = 3 }) {
                                    themes.forEachIndexed { i, (label, color) ->
                                        Row(Modifier.fillMaxWidth().clip(CircleShape).clickable { theme = i; prefs.edit().putInt("theme", i).apply() }
                                            .padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Box(Modifier.size(32.dp).background(color, CircleShape))
                                            Text(label, Modifier.padding(start = 16.dp).weight(1f))
                                            RadioButton(theme == i, null)
                                        }
                                    }
                                }
                                3 -> Step("Tu foto de perfil", { step = 4 }) {
                                    Avatar(name, photo, photoVersion, 120, choosePhoto)
                                    TextButton(choosePhoto) { Text("Subir desde la galería") }
                                }
                                4 -> Step("Conecta tus tiendas", { step = 5 }) {
                                    Text("Inicia sesión en Steam, Epic y las demás tiendas. Al terminar, vuelve atrás.", textAlign = TextAlign.Center)
                                    Button(stores) { Text("Abrir tiendas") }
                                }
                                5 -> Step("Elige tus apps", { step = 6; prefs.edit().putBoolean("done", true).apply() }) { DekyAppPicker() }
                                else -> Box(Modifier.fillMaxSize()) {
                                    val importFile = rememberDekyImport()
                                    val wall = remember { File(filesDir, "deky_wall") }
                                    var wallVersion by remember { mutableLongStateOf(wall.lastModified()) }
                                    val pickWall = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
                                        uri?.let { contentResolver.openInputStream(it)?.use { i -> wall.outputStream().use { o -> i.copyTo(o) } } }
                                        wallVersion = wall.lastModified()
                                    }
                                    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }.dekyBackdrop(backdrop)) {
                                    if (wallVersion > 0) key(wallVersion) {
                                        AsyncImage(wall, null, Modifier.fillMaxSize(), alpha = .65f, contentScale = ContentScale.Crop)
                                    }
                                    var menu by remember { mutableStateOf(false) }
                                    var store by remember { mutableStateOf(false) }
                                    val backdrop = rememberGraphicsLayer()
                                    var origin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
                                    Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Image(painterResource(R.drawable.deky_logo), "Deky", Modifier.size(56.dp))
                                            Text(name.ifBlank { "Deky" }, Modifier.padding(start = 12.dp).weight(1f))
                                            IconButton({ menu = true }) { Icon(Icons.Rounded.Menu, "Abrir menú") }
                                        }
                                        DekyHero(Modifier.padding(vertical = 20.dp).fillMaxWidth().weight(1f).clip(RoundedCornerShape(36.dp)).background(lerp(bg, accent, .18f).copy(alpha = .6f)))
                                        DekyInstalls()
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Button({ startActivity(Intent(this@DekyActivity, SessionActivity::class.java)
                                                .putExtra(SessionService.EXTRA_MODE, SessionService.MODE_DESKTOP)) },
                                                Modifier.weight(1f).height(60.dp)) { Text("Iniciar", fontSize = 18.sp) }
                                            FilledTonalButton({ store = true }, Modifier.height(60.dp)) { Text("Tienda") }
                                        }
                                    }
                                    }
                                    AnimatedVisibility(store, enter = slideInVertically(spring(.85f, 300f)) { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                                        BackHandler { store = false }
                                        Column(Modifier.fillMaxSize().background(bg).verticalScroll(rememberScrollState())) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text("Tienda", Modifier.weight(1f), fontSize = 30.sp)
                                                TextButton({ store = false }) { Text("Cerrar") }
                                            }
                                            FilledTonalButton(stores) { Text("Tiendas de juegos") }
                                            DekyAppPicker()
                                        }
                                    }
                                    BackHandler(menu) { menu = false }
                                    if (menu) Box(Modifier.fillMaxSize().background(Color.Black.copy(.4f)).clickable { menu = false })
                                    val open by animateFloatAsState(if (menu) 1f else 0f, spring(.72f, 260f), label = "morph")
                                    if (open > .01f) Box(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp), Alignment.TopEnd) {
                                        val p = open.coerceIn(0f, 1f)
                                        val shape = RoundedCornerShape((24 + 8 * p).dp)
                                        Column(Modifier.width((48 + 232 * open.coerceAtLeast(0f)).dp).fillMaxHeight((.07f + .93f * p))
                                            .clip(shape).dekyGlass(backdrop, { origin }, glass, bg)
                                            .graphicsLayer { alpha = p }.verticalScroll(rememberScrollState()).padding(16.dp)) {
                                            Avatar(name, photo, photoVersion, 64, choosePhoto)
                                            Text(name.ifBlank { "Deky" }, Modifier.padding(vertical = 12.dp), fontSize = 22.sp)
                                            TextButton({ menu = false; step = 1 }) { Text("Personalizar y cuenta") }
                                            TextButton(stores) { Text("Ajustes y rendimiento") }
                                            TextButton({ menu = false; pickWall.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Cambiar fondo") }
                                            TextButton({ menu = false; importFile() }) { Text("Agregar .exe o APK") }
                                            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text("Liquid Glass", Modifier.weight(1f))
                                                Switch(glass, { glass = it; prefs.edit().putBoolean("glass", it).apply() })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Step(title: String, next: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally, content = content)
        Button(next, Modifier.fillMaxWidth().height(56.dp)) { Text("Continuar") }
        TextButton(next) { Text("Omitir") }
    }

@Composable
private fun Avatar(name: String, photo: File, version: Long, size: Int, onClick: () -> Unit) =
    Box(Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable(onClick = onClick), Alignment.Center) {
        if (version > 0) key(version) { AsyncImage(photo, "Perfil", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        else Text(name.take(1).uppercase().ifEmpty { "D" }, color = Color.Black, fontSize = (size / 2.4f).sp)
    }
