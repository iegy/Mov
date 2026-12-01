@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package net.iegy.mov.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import net.iegy.mov.MovViewModel
import net.iegy.mov.core.model.Params
import net.iegy.mov.core.model.Quality
import net.iegy.mov.core.text.MARKS
import net.iegy.mov.core.text.MAX_TOTAL_CHARS
import net.iegy.mov.core.text.PART_CHARS

@Composable
fun HomeScreen(vm: MovViewModel, onSettings: () -> Unit) {
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(vm.error) { vm.error?.let { snack.showSnackbar(it, duration = SnackbarDuration.Long); vm.dismissError() } }
    LaunchedEffect(vm.message) { vm.message?.let { snack.showSnackbar(it); vm.dismissMessage() } }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snack) },
        topBar = { TopBar(vm, onSettings) },
    ) { pad ->
        BoxWithConstraints(Modifier.padding(pad).fillMaxSize()) {
            if (maxWidth >= 840.dp) {
                Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1.15f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        EditorCard(vm); Actions(vm); ResultCard(vm)
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        VoiceCard(vm); SettingsCard(vm)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    EditorCard(vm); VoiceCard(vm); SettingsCard(vm); Actions(vm); ResultCard(vm)
                }
            }
        }
    }
}

@Composable
private fun TopBar(vm: MovViewModel, onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Mov", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("صوت مصري بالذكاء الاصطناعي", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val ok = vm.info != null
        AssistChip(
            onClick = { if (!ok) vm.refreshInfo() },
            label = { Text(if (vm.infoLoading) "بيتصل…" else if (ok) "متصل · ${vm.info!!.device}" else "مش متصل · جرّب تاني") },
        )
        Spacer(Modifier.width(8.dp))
        FilledTonalButton(onClick = onSettings) { Text("الإعدادات") }
    }
}

@Composable
private fun Card2(title: String, trailing: (@Composable RowScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = MaterialTheme.shapes.large, elevation = CardDefaults.cardElevation(1.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                trailing?.invoke(this)
            }
            content()
        }
    }
}

@Composable
private fun EditorCard(vm: MovViewModel) {
    Card2("النص", trailing = {
        SingleChoiceSegmentedButtonRow {
            SegmentedButton(vm.language == "arz", { vm.chooseLanguage("arz") }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("مصري") }
            SegmentedButton(vm.language == "en", { vm.chooseLanguage("en") }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("English") }
        }
    }) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MARKS.forEach { m ->
                OutlinedButton(
                    onClick = { vm.mark(m.char) }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .4f)),
                ) { Text("◌" + m.char, fontSize = 22.sp); Spacer(Modifier.width(6.dp)); Text(m.name, style = MaterialTheme.typography.labelMedium) }
            }
        }
        val dir = if (vm.language == "en") LayoutDirection.Ltr else LayoutDirection.Rtl
        CompositionLocalProvider(LocalLayoutDirection provides dir) {
            OutlinedTextField(
                vm.text, vm::onText, Modifier.fillMaxWidth().heightIn(min = 150.dp),
                placeholder = { Text(if (vm.language == "en") "Type your text here…" else "اكتب النص هنا…") },
                textStyle = TextStyle(fontSize = 19.sp, lineHeight = 30.sp, textDirection = if (dir == LayoutDirection.Ltr) TextDirection.Ltr else TextDirection.Rtl),
                shape = MaterialTheme.shapes.medium,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val n = vm.text.text.length
            Text(if (n > PART_CHARS) "$n / $MAX_TOTAL_CHARS · هيتقسم ${(n + PART_CHARS - 1) / PART_CHARS} أجزاء" else "$n / $MAX_TOTAL_CHARS", style = MaterialTheme.typography.labelLarge, color = if (n > MAX_TOTAL_CHARS * 0.95) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            TextButton(onClick = vm::clearText, enabled = n > 0) { Text("مسح") }
            TextButton(onClick = vm::random, enabled = vm.info != null) { Text("جملة عشوائية") }
            FilledTonalButton(onClick = vm::normalize, enabled = vm.text.text.isNotBlank() && !vm.normalizing) { Text(if (vm.normalizing) "…" else "النص المقروء") }
        }
        vm.normalized?.let {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                Column(Modifier.padding(12.dp)) {
                    Text("النص بعد التطبيع (اللي هيتقري)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    Spacer(Modifier.height(4.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides dir) { Text(it, style = TextStyle(fontSize = 17.sp, lineHeight = 27.sp), color = MaterialTheme.colorScheme.onSecondaryContainer) }
                }
            }
        }
    }
}

@Composable
private fun VoiceCard(vm: MovViewModel) {
    val ctx = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::pickRef) }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) vm.startRecording() }
    Card2("الصوت", trailing = {
        SingleChoiceSegmentedButtonRow {
            SegmentedButton(!vm.clone, { vm.chooseClone(false) }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("جاهز") }
            SegmentedButton(vm.clone, { vm.chooseClone(true) }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("استنساخ") }
        }
    }) {
        if (!vm.clone) {
            val sp = vm.info?.speakers.orEmpty()
            if (sp.isEmpty()) Text(if (vm.infoLoading) "بيحمّل الأصوات…" else "الأصوات مش متحمّلة. اتأكد من الاتصال والتوكن.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                sp.forEach { s ->
                    val sel = vm.speaker == s.id
                    Surface(
                        onClick = { vm.chooseSpeaker(s.id) }, shape = MaterialTheme.shapes.medium,
                        color = if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        border = if (sel) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    ) {
                        Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.padding(vertical = 8.dp)) {
                                Text(s.arabicName.ifBlank { s.name }, fontWeight = FontWeight.SemiBold)
                                Text(if (s.gender == "female") "أنثى" else "ذكر", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { vm.preview(s.id) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text(if (vm.previewing == s.id) "…" else "▶") }
                        }
                    }
                }
            }
        } else {
            Text("ارفع مقطع صوتي أو سجّل بالميكروفون (من ٣ لـ ١٥ ثانية، صوت واضح من غير ضوضاء).", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { picker.launch(arrayOf("audio/*")) }, enabled = !vm.recording) { Text("رفع ملف") }
                if (!vm.recording) Button(onClick = {
                    if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.startRecording() else mic.launch(Manifest.permission.RECORD_AUDIO)
                }) { Text("● تسجيل") }
                else Button(onClick = vm::stopRecording, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("■ إيقاف") }
            }
            if (vm.recording) LinearProgressIndicator(progress = { vm.recLevel.coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
            vm.ref?.let { r ->
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) {
                    Row(Modifier.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                            Text(r.name, maxLines = 1, fontWeight = FontWeight.SemiBold)
                            Text(r.seconds?.let { "%.1f ثانية".format(it) } ?: "${r.bytes.size / 1024} ك.ب", style = MaterialTheme.typography.labelMedium)
                        }
                        TextButton(onClick = vm::clearRef) { Text("إزالة") }
                    }
                }
            }
            OutlinedTextField(
                vm.refText, vm::changeRefText, Modifier.fillMaxWidth(), label = { Text("نص المقطع (اختياري)") },
                supportingText = { Text("لو سبته فاضي النموذج بيتعرّف على الكلام لوحده") }, shape = MaterialTheme.shapes.medium,
            )
        }
    }
}

@Composable
private fun SettingsCard(vm: MovViewModel) {
    val p = vm.params
    Card2("الجودة والإعدادات", trailing = { TextButton(onClick = { vm.changeParams(Params()) }, enabled = p != Params()) { Text("الافتراضي") } }) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(Quality.Fast to "سريع", Quality.Balanced to "متوازن", Quality.Best to "أعلى جودة").forEachIndexed { i, (q, l) ->
                SegmentedButton(p.quality == q, { vm.changeParams(p.withQuality(q)) }, SegmentedButtonDefaults.itemShape(i, 3)) { Text(l) }
            }
        }
        LabeledSlider("خطوات التوليد", "${p.numStep}", p.numStep.toFloat(), 8f..64f, 55) { vm.changeParams(p.copy(numStep = it.toInt())) }
        LabeledSlider("قوة الالتزام بالنص", "%.1f".format(p.guidance), p.guidance.toFloat(), 1f..4f, 29) { vm.changeParams(p.copy(guidance = it.toDouble())) }
        LabeledSlider("السرعة", "%.2f×".format(p.speed), p.speed.toFloat(), 0.6f..1.6f, 19) { vm.changeParams(p.copy(speed = it.toDouble())) }
        Row(Modifier.fillMaxWidth().clickable { vm.changeParams(p.copy(normalize = !p.normalize)) }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("تطبيع النص", fontWeight = FontWeight.SemiBold)
                Text("يحوّل الأرقام والمواعيد والإيميلات لكلام", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(p.normalize, { vm.changeParams(p.copy(normalize = it)) })
        }
    }
}

@Composable
private fun LabeledSlider(label: String, shown: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit) {
    Column {
        Row { Text(label, Modifier.weight(1f)); Text(shown, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
        Slider(value, onChange, valueRange = range, steps = steps)
    }
}

@Composable
private fun Actions(vm: MovViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { vm.generate(false) }, enabled = !vm.busy, modifier = Modifier.weight(1f).height(54.dp), shape = MaterialTheme.shapes.large) { Text("ولّد الصوت", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            FilledTonalButton(onClick = { vm.generate(true) }, enabled = !vm.busy, modifier = Modifier.weight(1f).height(54.dp), shape = MaterialTheme.shapes.large) { Text("ولّد بالبث", fontSize = 17.sp) }
        }
        if (vm.busy) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(vm.status, Modifier.weight(1f), color = MaterialTheme.colorScheme.onPrimaryContainer)
                        TextButton(onClick = vm::cancel) { Text("إلغاء") }
                    }
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun ResultCard(vm: MovViewModel) {
    val r = vm.result ?: return
    var progress by remember(r) { mutableFloatStateOf(0f) }
    var playing by remember(r) { mutableStateOf(vm.player.isPlaying) }
    LaunchedEffect(r) { while (true) { progress = vm.player.fraction(); playing = vm.player.isPlaying; delay(50) } }
    Card2("النتيجة", trailing = { TextButton(onClick = vm::save) { Text("حفظ WAV") } }) {
        Waveform(r.peaks, progress, vm.player::seek)
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledIconButton(onClick = { vm.player.toggle() }, modifier = Modifier.size(52.dp)) { Text(if (playing) "⏸" else "▶", fontSize = 20.sp) }
            Spacer(Modifier.width(12.dp))
            Text("%.1f / %.1f ث".format(progress * r.seconds, r.seconds), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            if (r.streamed) AssistChip(onClick = {}, label = { Text("بث") })
        }
        val m = r.metrics
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Metric("RTF", m.rtf?.let { "%.2f×".format(it) } ?: "—")
            Metric("مدة الصوت", "%.1f ث".format(m.audio))
            Metric("الوقت الكلي", "%.1f ث".format(m.total))
            Metric("أول صوت", m.ttfa?.let { "%.1f ث".format(it) } ?: "—")
            if (m.chunks > 1) Metric("الأجزاء", "${m.chunks}")
        }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}
