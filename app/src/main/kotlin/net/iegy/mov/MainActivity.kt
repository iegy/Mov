package net.iegy.mov

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.iegy.mov.core.bench.BenchConfig
import net.iegy.mov.core.bench.BenchRunner
import net.iegy.mov.core.bench.toJson
import net.iegy.mov.core.models.ModelStore
import java.io.File

/** Milestone-0 build: measures real on-device speed. Replaced by the real UI later. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { MaterialTheme { BenchScreen() } }
    }

    @androidx.compose.runtime.Composable
    private fun BenchScreen() {
        var url by remember { mutableStateOf("https://github.com/iegy/Mov/releases/download/bench-v1/manifest.json") }
        var log by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        fun add(s: String) { log += s + "\n" }
        val modelsDir = File(getExternalFilesDir(null), "models")
        val picker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            scope.launch(Dispatchers.IO) {
                modelsDir.mkdirs()
                for (u in uris) {
                    val name = contentResolver.query(u, null, null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(c.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME)) else null
                    } ?: continue
                    contentResolver.openInputStream(u)?.use { i -> File(modelsDir, name).outputStream().use { o -> i.copyTo(o) } }
                    add("imported $name")
                }
            }
        }
        fun localVariants(): List<String> = modelsDir.list().orEmpty().filter { it.startsWith("coreA_") && it.endsWith(".onnx") }
            .map { it.removePrefix("coreA_").removeSuffix(".onnx") }
            .filter { v -> listOf("coreA_$v.onnx", "coreA_$v.onnx.data", "coreB_$v.onnx", "coreB_$v.onnx.data").all { File(modelsDir, it).isFile } }.sorted()
        Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Mov — قياس السرعة", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(url, { url = it }, label = { Text("manifest URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Button(enabled = !busy, onClick = { picker.launch(arrayOf("*/*")) }) { Text("استيراد ملفات الموديل من الجهاز") }
            Button(enabled = !busy, onClick = {
                busy = true; log = ""
                scope.launch {
                    withContext(Dispatchers.Default) {
                        try {
                            val dir = modelsDir
                            if (localVariants().isEmpty()) {
                                val store = ModelStore(dir, url)
                                var lastPct = -1
                                val r = store.ensureModels { d, t -> val p = if (t > 0) (d * 100 / t).toInt() else 0; if (p != lastPct && p % 5 == 0) { lastPct = p; add("download $p%") } }
                                if (r.isFailure) { add("download failed: ${r.exceptionOrNull()}"); return@withContext }
                            }
                            val variants = localVariants()
                            add("variants: $variants")
                            val configs = variants.flatMap { v -> listOf(4, 6, 8).flatMap { t -> listOf(422, 300).map { BenchConfig(v, t, it) } } }
                            val results = BenchRunner(dir) { add(it) }.run(configs)
                            val json = results.toJson("${Build.MANUFACTURER} ${Build.MODEL} (${Build.SOC_MODEL}, Android ${Build.VERSION.RELEASE})")
                            File(getExternalFilesDir(null), "bench_results.json").writeText(json)
                            add("\n=== DONE — copy this JSON and send it back ===\n$json")
                        } catch (t: Throwable) { add("ERROR: $t") }
                    }
                    busy = false
                }
            }) { Text(if (busy) "شغّال…" else "ابدأ القياس") }
            Text(log, style = MaterialTheme.typography.bodySmall)
        }
    }
}
