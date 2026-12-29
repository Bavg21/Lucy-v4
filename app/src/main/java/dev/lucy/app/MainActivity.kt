package dev.lucy.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("lucy", MODE_PRIVATE) }

    private var voice: TextToSpeech? = null

    override fun onDestroy() {
        voice?.shutdown()
        super.onDestroy()
    }

    private fun say(value: String) {
        voice?.speak(value, TextToSpeech.QUEUE_FLUSH, null, "lucy")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        voice = TextToSpeech(this) { if (it == TextToSpeech.SUCCESS) voice?.language = java.util.Locale("es", "ES") }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFE0218A))) {
                Surface(Modifier.fillMaxSize()) { Home() }
            }
        }
    }

    @Composable
    private fun Home() {
        var key by remember { mutableStateOf(prefs.getString("key", "")!!) }
        var text by remember { mutableStateOf("") }
        var bond by remember { mutableIntStateOf(prefs.getInt("bond", 20)) }
        var busy by remember { mutableStateOf(false) }
        var history by remember { mutableStateOf(JSONArray(prefs.getString("history", "[]"))) }

        var tab by remember { mutableIntStateOf(0) }
        var happy by remember { mutableStateOf(false) }
        var outfit by remember { mutableStateOf(prefs.getString("outfit", "#1B1A21")!!) }
        var game by remember { mutableStateOf("Elige tu jugada") }
        val mic = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            it.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { heard -> text = heard }
        }

        fun save(list: JSONArray) {
            while (list.length() > 40) list.remove(0)
            history = JSONArray(list.toString())
            prefs.edit().putString("history", list.toString()).apply()
        }

        fun add(list: JSONArray, role: String, value: String) = list.put(
            JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", value))))

        Column(Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TabRow(tab) {
                listOf("Lucy", "Vestidor", "Juego").forEachIndexed { i, name ->
                    Tab(tab == i, { tab = i }, text = { Text(name) })
                }
            }
            androidx.compose.runtime.key(happy, outfit) {
                AndroidView(factory = { lucyView(it, happy) }, modifier = Modifier.fillMaxWidth().weight(1f))
            }
            if (tab == 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Negro" to "#1B1A21", "Vino" to "#5A1830", "Azul" to "#1E2E55").forEach { (name, color) ->
                        Button(onClick = { outfit = color; prefs.edit().putString("outfit", color).apply() }) { Text(name) }
                    }
                }
                Text("El cambio se ve en la mascota al guardarla y volver a flotar.")
            }
            if (tab == 2) {
                Text(game)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Piedra", "Papel", "Tijera").forEachIndexed { mine, name ->
                        Button(onClick = {
                            val hers = (0..2).random()
                            val result = when ((mine - hers + 3) % 3) { 0 -> "Empate"; 1 -> "Ganaste"; else -> "Gané yo" }
                            happy = result == "Gané yo"
                            game = "Yo saqué ${listOf("piedra", "papel", "tijera")[hers]}. $result."
                            say(game)
                        }) { Text(name) }
                    }
                }
            }
            if (tab == 0) {
            Text("Vínculo: $bond / 100")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    bond = minOf(100, bond + 1)
                    happy = !happy
                    say("Hola. Me alegra verte.")
                    prefs.edit().putInt("bond", bond).apply()
                }) { Text("Saludar") }
                Button(onClick = { startPet() }) { Text("Flotar") }
                OutlinedButton(onClick = { stopService(Intent(this@MainActivity, PetService::class.java)) }) { Text("Guardar") }
            }
            }
            if (tab == 1) OutlinedTextField(key, { key = it; prefs.edit().putString("key", it.trim()).apply() },
                label = { Text("Tu clave de Gemini") }, visualTransformation = PasswordVisualTransformation(),
                singleLine = true, modifier = Modifier.fillMaxWidth())
            if (tab == 0) LazyColumn(Modifier.weight(1f), reverseLayout = true) {
                items((history.length() - 1 downTo 0).toList()) { i ->
                    val m = history.getJSONObject(i)
                    val who = if (m.getString("role") == "user") "Tú" else "Lucy"
                    Text("$who: " + m.getJSONArray("parts").getJSONObject(0).getString("text"), Modifier.padding(4.dp))
                }
            }
            if (tab == 0) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    runCatching {
                        mic.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES"))
                    }
                }) { Text("🎤") }
                OutlinedTextField(text, { text = it }, Modifier.weight(1f), label = { Text("Mensaje") })
                Button(enabled = !busy && text.isNotBlank(), onClick = {
                    if (text.startsWith("busca ", ignoreCase = true)) {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(text.drop(6)))))
                        text = ""
                        return@Button
                    }
                    if (key.isBlank()) {
                        say("Pon tu clave de Gemini en Vestidor.")
                        return@Button
                    }
                    val list = JSONArray(history.toString())
                    add(list, "user", text)
                    save(list)
                    val sent = text
                    text = ""
                    busy = true
                    thread {
                        val result = runCatching { ask(key.trim(), list) }
                        runOnUiThread {
                            busy = false
                            result.onSuccess { add(list, "model", it); save(list); say(it) }
                                .onFailure {
                                    list.remove(list.length() - 1); save(list); text = sent
                                    android.widget.Toast.makeText(this@MainActivity, "Error: ${it.message}", 1).show()
                                }
                        }
                    }
                }) { Text(if (busy) "..." else "Enviar") }
            }
        }
    }

    private fun ask(key: String, history: JSONArray): String {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-latest:generateContent")
        val connection = url.openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.connectTimeout = 15000
        connection.readTimeout = 45000
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("x-goog-api-key", key)
        val persona = "Eres Lucy, una compañera virtual adulta, serena, observadora y cercana. Responde breve y en español."
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", persona))))
            .put("contents", history)
        connection.outputStream.use { it.write(body.toString().toByteArray()) }
        check(connection.responseCode == 200) { "código ${connection.responseCode}" }
        val reply = JSONObject(connection.inputStream.bufferedReader().readText())
        return reply.getJSONArray("candidates").getJSONObject(0).getJSONObject("content")
            .getJSONArray("parts").getJSONObject(0).getString("text")
    }

    private fun startPet() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } else {
            startForegroundService(Intent(this, PetService::class.java))
        }
    }
}
