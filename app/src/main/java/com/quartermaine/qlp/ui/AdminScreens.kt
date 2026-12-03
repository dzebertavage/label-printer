package com.quartermaine.qlp.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quartermaine.qlp.QlpApplication
import com.quartermaine.qlp.data.Blend
import com.quartermaine.qlp.data.Csv
import com.quartermaine.qlp.data.CsvEntry
import com.quartermaine.qlp.label.LabelRenderer
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.runtime.mutableFloatStateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ------------------------------------------------------------------ PIN

@Composable
fun AdminLoginScreen(app: QlpApplication, onSuccess: () -> Unit) {
    val creating = remember { !app.settings.hasPin }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ScreenTitle(if (creating) "Create an admin PIN" else "Enter admin PIN")
        if (creating) Text("This PIN protects the coffee list and settings. Use at least 4 digits.", fontSize = 18.sp)
        PinField(pin, "PIN") { pin = it; error = null }
        if (creating) PinField(pin2, "Repeat PIN") { pin2 = it; error = null }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 18.sp) }
        Button(onClick = {
            if (creating) {
                when {
                    pin.length < 4 -> error = "Use at least 4 digits."
                    pin != pin2 -> error = "The PINs don't match."
                    else -> { app.settings.setPin(pin); onSuccess() }
                }
            } else {
                if (app.settings.checkPin(pin)) onSuccess() else { error = "Wrong PIN."; pin = "" }
            }
        }, modifier = Modifier.height(64.dp)) { Text("OK", fontSize = 22.sp) }
    }
}

// ------------------------------------------------------------------ Admin home

private class ImportPreview(val ok: List<CsvEntry>, val rejected: List<CsvEntry>)

@Composable
fun AdminScreen(app: QlpApplication, onEdit: (String?) -> Unit, onChoosePrinter: () -> Unit) {
    val context = LocalContext.current
    val blends by app.blends.blends.collectAsState()
    val template by app.templates.template.collectAsState()
    val pstate by app.printer.state.collectAsState()
    val lastSend by app.printer.lastSend.collectAsState()

    var notice by remember { mutableStateOf<String?>(null) }
    var pendingImport by remember { mutableStateOf<ImportPreview?>(null) }
    var confirmDelete by remember { mutableStateOf<Blend?>(null) }
    var changingPin by remember { mutableStateOf(false) }

    val tooLong = remember(blends, template) {
        val t = template
        if (t == null) emptySet()
        else blends.filter { app.renderer.fitName(it.name, t.layout, t.image.width, it.sizePt) == null }.map { it.id }.toSet()
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = try {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            } catch (e: Exception) { null }
            if (text == null) {
                notice = "Couldn't read that file."
            } else {
                val entries = Csv.parseEntries(text)
                val t = app.templates.template.value
                val (ok, bad) = entries.partition { t == null || app.renderer.fitName(it.name, t.layout, t.image.width, it.sizePt) != null }
                pendingImport = ImportPreview(ok, bad)
            }
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            notice = try {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(Csv.export(app.blends.blends.value).toByteArray(Charsets.UTF_8))
                }
                "Exported ${app.blends.blends.value.size} coffee names."
            } catch (e: Exception) { "Export failed: ${e.message}" }
        }
    }
    val templateLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) notice = app.templates.importFrom(uri) ?: "New label background installed."
    }

    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        notice?.let { msg ->
            item {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(8.dp), onClick = { notice = null }) {
                    Text("$msg  (tap to dismiss)", modifier = Modifier.padding(12.dp), fontSize = 18.sp)
                }
            }
        }

        item { Section("Coffee names (${blends.size})") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { onEdit(null) }) { Text("Add coffee", fontSize = 18.sp) }
                OutlinedButton(onClick = { app.blends.sortAlphabetically() }) { Text("Sort A–Z", fontSize = 18.sp) }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "*/*")) }) {
                    Text("Import CSV…", fontSize = 18.sp)
                }
                OutlinedButton(onClick = { exportLauncher.launch("coffee-names.csv") }) { Text("Export CSV…", fontSize = 18.sp) }
            }
        }
        items(blends, key = { it.id }) { b ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().border(1.dp, Color.LightGray, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(b.display, fontSize = 20.sp)
                    Text(b.sizePt?.let { "Font: ${formatPt(it)} pt (fixed)" } ?: "Font: automatic", fontSize = 14.sp, color = Color.Gray)
                    if (b.id in tooLong) Text("Doesn't fit the label – edit it", color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                }
                TextButton(onClick = { app.blends.move(b.id, -1) }) { Text("▲", fontSize = 20.sp) }
                TextButton(onClick = { app.blends.move(b.id, 1) }) { Text("▼", fontSize = 20.sp) }
                TextButton(onClick = { onEdit(b.id) }) { Text("Edit", fontSize = 18.sp) }
                TextButton(onClick = { confirmDelete = b }) { Text("Delete", fontSize = 18.sp, color = MaterialTheme.colorScheme.error) }
            }
        }

        item { Section("Label background (4×6, 5 lb whole bean)") }
        item {
            val t = template
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    when {
                        t == null -> "No usable background loaded."
                        t.isCustom -> "Using your imported background."
                        else -> "Using the built-in background."
                    },
                    fontSize = 18.sp,
                )
                if (t != null) Text(
                    "Measured: logo ends at ${t.layout.logoBottom}, \"Sell by:\" top ${t.layout.sellByTop}, " +
                        "baseline ${t.layout.sellByBaseline}, colon edge ${t.layout.colonRight} (dots)",
                    fontSize = 14.sp, color = Color.Gray,
                )
                Text("Export from Illustrator at 203 ppi, whole artboard (812 × 1218 px), with the name and date areas empty.", fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { templateLauncher.launch(arrayOf("image/*")) }) { Text("Replace from file…", fontSize = 18.sp) }
                    if (t?.isCustom == true) OutlinedButton(onClick = { app.templates.resetToBuiltIn(); notice = "Back to the built-in background." }) {
                        Text("Use built-in", fontSize = 18.sp)
                    }
                }
            }
        }

        item { Section("Printer") }
        item {
            val (l1, l2, _) = describeStatus(pstate)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${pstate.deviceName ?: "No printer"} – $l1, $l2", fontSize = 18.sp)
                if (pstate.statusCode != null) Text("Last status code: '${pstate.statusCode}'", fontSize = 14.sp, color = Color.Gray)
                lastSend?.let { Text("Last transfer: $it", fontSize = 14.sp, color = Color.Gray) }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = onChoosePrinter) { Text("Choose printer…", fontSize = 18.sp) }
                    OutlinedButton(onClick = { app.printer.reconnect() }) { Text("Reconnect", fontSize = 18.sp) }
                }
            }
        }

        item { Section("About this app") }
        item {
            val version = remember {
                try { context.packageManager.getPackageInfo(context.packageName, 0).versionName } catch (e: Exception) { "?" }
            }
            Text("Version $version · Label font: ${LabelRenderer.FONT_NAME}", fontSize = 18.sp)
        }

        item { Section("Security") }
        item { OutlinedButton(onClick = { changingPin = true }) { Text("Change admin PIN", fontSize = 18.sp) } }
    }

    pendingImport?.let { p ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Import ${p.ok.size} coffee names?") },
            text = {
                Column {
                    if (p.rejected.isNotEmpty()) {
                        Text("${p.rejected.size} won't fit on the label and will be skipped:")
                        p.rejected.take(10).forEach { Text("• " + it.name.replace('\n', ' ') + (it.sizePt?.let { s -> " (${formatPt(s)} pt)" } ?: "")) }
                        if (p.rejected.size > 10) Text("…and ${p.rejected.size - 10} more")
                    } else Text("All names fit on the label.")
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { app.blends.appendAll(p.ok); notice = "Added ${p.ok.size} names."; pendingImport = null }) { Text("Add to list") }
                    TextButton(onClick = { app.blends.replaceAll(p.ok); notice = "Replaced the list with ${p.ok.size} names."; pendingImport = null }) { Text("Replace list") }
                }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Cancel") } },
        )
    }

    confirmDelete?.let { b ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete \"${b.display}\"?") },
            confirmButton = { TextButton(onClick = { app.blends.delete(b.id); confirmDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }

    if (changingPin) {
        var p1 by remember { mutableStateOf("") }
        var p2 by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { changingPin = false },
            title = { Text("New admin PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PinField(p1, "New PIN") { p1 = it }
                    PinField(p2, "Repeat PIN") { p2 = it }
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when {
                        p1.length < 4 -> err = "Use at least 4 digits."
                        p1 != p2 -> err = "The PINs don't match."
                        else -> { app.settings.setPin(p1); changingPin = false; notice = "PIN changed." }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { changingPin = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Section(title: String) {
    Column(Modifier.padding(top = 16.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        HorizontalDivider(Modifier.padding(top = 4.dp))
    }
}

// ------------------------------------------------------------------ Add / edit a name

fun formatPt(v: Float): String = if (v % 1f == 0f) v.toInt().toString() else String.format(java.util.Locale.US, "%.1f", v)

private fun snapToHalf(v: Float): Float =
    (Math.round(v * 2f) / 2f).coerceIn(LabelRenderer.NAME_MIN_PT, LabelRenderer.NAME_MAX_PT)

@Composable
fun EditBlendScreen(app: QlpApplication, id: String?, onDone: () -> Unit) {
    val existing = remember(id) { id?.let { i -> app.blends.blends.value.firstOrNull { it.id == i } } }
    var text by remember { mutableStateOf(existing?.name ?: "") }
    var manual by remember { mutableStateOf(existing?.sizePt != null) }
    var size by remember { mutableFloatStateOf(existing?.sizePt ?: 60f) }
    val template by app.templates.template.collectAsState()
    val t = template
    val normalized = app.renderer.normalizeName(text)
    val auto = remember(normalized, t) { t?.let { app.renderer.autoFit(normalized, it.layout, it.image.width) } }
    val chosenSize: Float? = if (manual) size else null
    val fit = remember(normalized, t, chosenSize) {
        t?.let { app.renderer.fitName(normalized, it.layout, it.image.width, chosenSize) }
    }
    val preview by produceState<ImageBitmap?>(null, normalized, t, chosenSize) {
        value = withContext(Dispatchers.Default) {
            t?.let {
                app.renderer.render(it.image, it.layout, normalized.ifEmpty { null }, null, chosenSize)
                    .toBitmap().asImageBitmap()
            }
        }
    }

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ScreenTitle(if (id == null) "Add a coffee" else "Edit coffee")
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Name (Enter = line break)") },
                minLines = 3,
                textStyle = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth(),
            )

            // ---- font size
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Font size", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("Set manually", fontSize = 16.sp)
                Switch(
                    checked = manual,
                    onCheckedChange = { on ->
                        if (on) size = snapToHalf(auto?.sizePt ?: 60f)
                        manual = on
                    },
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            if (!manual) {
                Text(
                    if (auto != null) "Automatic: ${formatPt(auto.sizePt)} pt (largest that fits)" else "Automatic",
                    fontSize = 18.sp,
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { size = snapToHalf(size - 0.5f) }, modifier = Modifier.height(56.dp)) { Text("−", fontSize = 26.sp) }
                    Text("${formatPt(size)} pt", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                    OutlinedButton(onClick = { size = snapToHalf(size + 0.5f) }, modifier = Modifier.height(56.dp)) { Text("+", fontSize = 26.sp) }
                }
                Slider(
                    value = size,
                    onValueChange = { size = snapToHalf(it) },
                    valueRange = LabelRenderer.NAME_MIN_PT..LabelRenderer.NAME_MAX_PT,
                    steps = ((LabelRenderer.NAME_MAX_PT - LabelRenderer.NAME_MIN_PT) / 0.5f).toInt() - 1,
                )
                if (auto != null) Text("Largest that fits: ${formatPt(auto.sizePt)} pt", fontSize = 16.sp, color = Color.Gray)
            }

            Text(
                when {
                    normalized.isEmpty() -> "Type the name as it should appear on the label."
                    auto == null -> "Too long: it doesn't fit at 30 pt in 3 lines. Shorten it or change where the lines break."
                    fit == null -> "Doesn't fit at ${formatPt(size)} pt (more than 3 lines, or too tall). Make it ${formatPt(auto.sizePt)} pt or smaller."
                    else -> "Fits: " + fit.describe()
                },
                color = if (normalized.isNotEmpty() && fit == null) MaterialTheme.colorScheme.error else Color.Unspecified,
                fontSize = 18.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onDone, modifier = Modifier.height(64.dp)) { Text("Cancel", fontSize = 20.sp) }
                Button(
                    onClick = {
                        if (id == null) app.blends.add(normalized, chosenSize) else app.blends.update(id, normalized, chosenSize)
                        onDone()
                    },
                    enabled = fit != null,
                    modifier = Modifier.height(64.dp),
                ) { Text("Save", fontSize = 20.sp) }
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            preview?.let {
                Image(
                    bitmap = it,
                    contentDescription = "Preview",
                    modifier = Modifier.fillMaxWidth().aspectRatio(it.width.toFloat() / it.height).border(1.dp, Color.Gray),
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Printer picker

@Composable
fun PrinterPickScreen(app: QlpApplication, onDone: () -> Unit) {
    val devices = remember { app.printer.pairedDevices() }
    val current = app.settings.printerAddress
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTitle("Choose the label printer")
        if (devices.isEmpty()) {
            Text("No paired Bluetooth devices. Pair the printer in the tablet's Bluetooth settings first.", fontSize = 20.sp)
        }
        devices.forEach { (name, address) ->
            Surface(
                onClick = {
                    app.settings.printerAddress = address
                    app.printer.reconnect()
                    onDone()
                },
                shape = RoundedCornerShape(12.dp),
                color = if (address == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (address == current) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(name, fontSize = 22.sp)
                    Text(address, fontSize = 14.sp)
                }
            }
        }
    }
}
