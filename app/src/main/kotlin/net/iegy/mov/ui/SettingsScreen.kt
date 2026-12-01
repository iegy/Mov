package net.iegy.mov.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import net.iegy.mov.MovViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MovViewModel, canClose: Boolean, onClose: () -> Unit) {
    BackHandler(enabled = canClose) { onClose() }
    var token by remember { mutableStateOf("") }
    var url by remember { mutableStateOf(vm.url) }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(20.dp).widthIn(max = 640.dp).align(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("الإعدادات", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            if (canClose) TextButton(onClick = onClose) { Text("رجوع") }
        }
        if (!vm.hasToken) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Text(
                    "أهلاً بيك في Mov. التطبيق بيكلّم الـSpace الخاص بيك على Hugging Face، فمحتاج التوكن مرة واحدة.",
                    Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        Section("توكن Hugging Face") {
            Text(
                if (vm.hasToken) "التوكن محفوظ ومشفّر على الجهاز." else "الصق التوكن (نوع Read) هنا. بيتخزّن مشفّر ومبيظهرش في أي مكان.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                token, { token = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("hf_…") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.saveToken(token); token = "" }, enabled = token.isNotBlank()) { Text("حفظ واختبار الاتصال") }
                if (vm.hasToken) OutlinedButton(onClick = { vm.clearToken() }) { Text("مسح التوكن") }
            }
            if (vm.infoLoading) Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)); Text("بيتصل…")
            }
            vm.info?.let { Text("متصل ✓ ${it.name} ${it.version} · ${it.device} · ${it.speakers.size} صوت", color = MaterialTheme.colorScheme.primary) }
            vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        Section("رابط الـSpace") {
            OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr))
            OutlinedButton(onClick = { vm.saveUrl(url) }) { Text("حفظ الرابط") }
        }
        Section("المظهر") {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("تلقائي", "فاتح", "داكن").forEachIndexed { i, l ->
                    SegmentedButton(vm.theme == i, { vm.chooseTheme(i) }, SegmentedButtonDefaults.itemShape(i, 3)) { Text(l) }
                }
            }
        }
        Text("Mov 0.2 · عميل خاص لـVoiceTut-TTS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
}

private fun Modifier.align(): Modifier = this.fillMaxWidth()

@Composable
internal fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}
