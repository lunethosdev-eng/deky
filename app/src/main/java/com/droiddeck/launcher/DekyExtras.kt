package com.droiddeck.launcher

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.droiddeck.launcher.runtime.UserApps
import com.droiddeck.launcher.store.UserAppsState

private val categories = linkedMapOf(
    "Juegos" to linkedMapOf("org.winehq.Wine" to "Wine (programas .exe)", "org.libretro.RetroArch" to "RetroArch"),
    "Internet" to linkedMapOf("org.mozilla.firefox" to "Firefox", "com.discordapp.Discord" to "Discord"),
    "Multimedia" to linkedMapOf("org.videolan.VLC" to "VLC", "org.gimp.GIMP" to "GIMP"),
    "Oficina" to linkedMapOf("org.libreoffice.LibreOffice" to "LibreOffice"))
private val names = categories.values.flatMap { it.entries }.associate { it.key to it.value }
private fun label(id: String) = names[id] ?: id.substringAfter('/')

/** Entries are Flatpak ids, or owner/repo for GitHub AppImages. */
object DekyQueue {
    var items by mutableStateOf<List<String>>(emptyList())
        private set
    var started: String? = null
    fun load(c: Context) {
        items = c.getSharedPreferences("deky", Context.MODE_PRIVATE).getString("queue2", "")!!.lines().filter { it.isNotBlank() }
    }
    fun set(c: Context, list: List<String>) {
        items = list
        c.getSharedPreferences("deky", Context.MODE_PRIVATE).edit().putString("queue2", list.joinToString("\n")).apply()
    }
}

@Composable
fun DekyAppPicker() {
    val c = LocalContext.current
    LaunchedEffect(Unit) { DekyQueue.load(c) }
    var repo by remember { mutableStateOf("") }
    categories.forEach { (category, apps) ->
        Text(category, Modifier.fillMaxWidth().padding(top = 16.dp), style = MaterialTheme.typography.titleLarge)
        apps.forEach { (id, name) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f))
                Checkbox(id in DekyQueue.items, { DekyQueue.set(c, if (it) DekyQueue.items + id else DekyQueue.items - id) })
            }
        }
    }
    OutlinedTextField(repo, { repo = it }, Modifier.fillMaxWidth().padding(top = 16.dp),
        label = { Text("GitHub: usuario/repositorio (AppImage)") }, singleLine = true)
    val clean = repo.trim().removePrefix("https://github.com/").trimEnd('/')
    TextButton({ DekyQueue.set(c, DekyQueue.items + clean); repo = "" },
        enabled = Regex("[\\w.-]+/[\\w.-]+").matches(clean) && clean !in DekyQueue.items) { Text("Agregar a la cola") }
    DekyQueue.items.filter { '/' in it }.forEach { id ->
        TextButton({ DekyQueue.set(c, DekyQueue.items - id) }) { Text("Quitar $id") }
    }
}

/** Installs the queued apps one at a time and shows which one is next. */
@Composable
fun DekyInstalls() {
    val c = LocalContext.current
    LaunchedEffect(Unit) { DekyQueue.load(c) }
    val queue = DekyQueue.items
    val busy = UserAppsState.working
    LaunchedEffect(busy, queue) {
        if (busy != null) return@LaunchedEffect
        val done = DekyQueue.started
        if (done != null) {
            DekyQueue.started = null
            DekyQueue.set(c, queue - done)
        } else queue.firstOrNull()?.let {
            DekyQueue.started = it
            val source = if ('/' in it) UserApps.Source.GitHub(it) else UserApps.Source.Flatpak(it)
            UserAppsState.add(c, UserApps.Request(source, label(it), null), label(it))
        }
    }
    if (queue.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text("Instalando ${label(queue.first())}")
        queue.getOrNull(1)?.let { Text("Sigue ${label(it)}") }
        val p = UserAppsState.percent
        if (p >= 0) LinearProgressIndicator({ p / 100f }, Modifier.fillMaxWidth())
        else LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    UserAppsState.lastError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}

/** APK files go to Android's installer; .exe files are copied to Downloads/Deky. */
@Composable
fun rememberDekyImport(): () -> Unit {
    val c = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: return@rememberLauncherForActivityResult
        fun say(t: String) = Toast.makeText(c, t, Toast.LENGTH_LONG).show()
        runCatching {
            if (name.endsWith(".apk", true)) {
                c.startActivity(Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            } else if (name.endsWith(".exe", true) && Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Deky")
                }
                val out = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
                // Large installers must not block the UI thread.
                Thread {
                    val ok = runCatching {
                        c.contentResolver.openInputStream(uri)!!.use { i -> c.contentResolver.openOutputStream(out)!!.use { i.copyTo(it) } }
                    }.isSuccess
                    android.os.Handler(c.mainLooper).post {
                        say(if (ok) "Copiado a Descargas/Deky. Ábrelo con Wine." else "No se pudo copiar el archivo.")
                    }
                }.start()
            } else say("Elige un archivo .apk o .exe (.exe requiere Android 10).")
        }.onFailure { say("No se pudo abrir el archivo.") }
    }
    return { picker.launch(arrayOf("*/*")) }
}
