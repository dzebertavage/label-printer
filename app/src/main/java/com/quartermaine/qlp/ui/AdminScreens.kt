package com.quartermaine.qlp.ui

import com.quartermaine.qlp.i18n.tr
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
import com.quartermaine.qlp.label.LabelLengthCheck
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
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
        ScreenTitle(if (creating) tr("Create an admin PIN", "Cree un PIN de administración") else tr("Enter admin PIN", "Ingrese el PIN de administración"))
        if (creating) Text(tr("This PIN protects the coffee list and settings. Use at least 4 digits.", "Este PIN protege la lista de cafés y la configuración. Use al menos 4 dígitos."), fontSize = 18.sp)
        PinField(pin, "PIN") { pin = it; error = null }
        if (creating) PinField(pin2, tr("Repeat PIN", "Repita el PIN")) { pin2 = it; error = null }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 18.sp) }
        Button(onClick = {
            if (creating) {
                when {
                    pin.length < 4 -> error = tr("Use at least 4 digits.", "Use al menos 4 dígitos.")
                    pin != pin2 -> error = tr("The PINs don't match.", "Los PIN no coinciden.")
                    else -> { app.settings.setPin(pin); onSuccess() }
                }
            } else {
                if (app.settings.checkPin(pin)) onSuccess() else { error = tr("Wrong PIN.", "PIN incorrecto."); pin = "" }
            }
        }, modifier = Modifier.height(64.dp)) { Text(tr("OK", "Aceptar"), fontSize = 22.sp) }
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
                notice = tr("Couldn't read that file.", "No se pudo leer ese archivo.")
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
                tr("Exported ${app.blends.blends.value.size} coffee names.", "Se exportaron ${app.blends.blends.value.size} nombres de café.")
            } catch (e: Exception) { tr("Export failed: ${e.message}", "Error al exportar: ${e.message}") }
        }
    }
    val templateLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) notice = app.templates.importFrom(uri) ?: "New label background installed."
    }

    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        notice?.let { msg ->
            item {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(8.dp), onClick = { notice = null }) {
                    Text("$msg  " + tr("(tap to dismiss)", "(toque para cerrar)"), modifier = Modifier.padding(12.dp), fontSize = 18.sp)
                }
            }
        }

        item { Section(tr("Coffee names (${blends.size})", "Nombres de café (${blends.size})")) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { onEdit(null) }) { Text(tr("Add coffee", "Agregar café"), fontSize = 18.sp) }
                OutlinedButton(onClick = { app.blends.sortAlphabetically() }) { Text(tr("Sort A–Z", "Ordenar A–Z"), fontSize = 18.sp) }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "*/*")) }) {
                    Text(tr("Import CSV…", "Importar CSV…"), fontSize = 18.sp)
                }
                OutlinedButton(onClick = { exportLauncher.launch("coffee-names.csv") }) { Text(tr("Export CSV…", "Exportar CSV…"), fontSize = 18.sp) }
            }
        }
        items(blends, key = { it.id }) { b ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().border(1.dp, Color.LightGray, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(b.display, fontSize = 20.sp)
                    Text(b.sizePt?.let { tr("Font: ${formatPt(it)} pt (fixed)", "Letra: ${formatPt(it)} pt (fija)") } ?: tr("Font: automatic", "Letra: automática"), fontSize = 14.sp, color = Color.Gray)
                    if (b.id in tooLong) Text(tr("Doesn't fit the label – edit it", "No cabe en la etiqueta: edítelo"), color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                }
                TextButton(onClick = { app.blends.move(b.id, -1) }) { Text("▲", fontSize = 20.sp) }
                TextButton(onClick = { app.blends.move(b.id, 1) }) { Text("▼", fontSize = 20.sp) }
                TextButton(onClick = { onEdit(b.id) }) { Text(tr("Edit", "Editar"), fontSize = 18.sp) }
                TextButton(onClick = { confirmDelete = b }) { Text(tr("Delete", "Eliminar"), fontSize = 18.sp, color = MaterialTheme.colorScheme.error) }
            }
        }

        item { Section(tr("Label background (4×6, 5 lb whole bean)", "Fondo de etiqueta (4×6, 5 lb grano entero)")) }
        item {
            val t = template
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    when {
                        t == null -> tr("No usable background loaded.", "No hay un fondo utilizable cargado.")
                        t.isCustom -> tr("Using your imported background.", "Usando su fondo importado.")
                        else -> tr("Using the built-in background.", "Usando el fondo incluido.")
                    },
                    fontSize = 18.sp,
                )
                if (t != null) Text(
                    tr("Measured: logo ends at ${t.layout.logoBottom}, \"Sell by:\" top ${t.layout.sellByTop}, " +
                        "baseline ${t.layout.sellByBaseline}, colon edge ${t.layout.colonRight} (dots)",
                        "Medido: el logo termina en ${t.layout.logoBottom}, \"Sell by:\" empieza en ${t.layout.sellByTop}, " +
                        "línea base ${t.layout.sellByBaseline}, borde de los dos puntos ${t.layout.colonRight} (puntos)"),
                    fontSize = 14.sp, color = Color.Gray,
                )
                Text(tr("Export from Illustrator at 203 ppi, whole artboard (812 × 1218 px), with the name and date areas empty.", "Exporte desde Illustrator a 203 ppi, mesa de trabajo completa (812 × 1218 px), con las áreas de nombre y fecha vacías."), fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { templateLauncher.launch(arrayOf("image/*")) }) { Text(tr("Replace from file…", "Reemplazar desde archivo…"), fontSize = 18.sp) }
                    if (t?.isCustom == true) OutlinedButton(onClick = { app.templates.resetToBuiltIn(); notice = tr("Back to the built-in background.", "Se volvió al fondo incluido.") }) {
                        Text(tr("Use built-in", "Usar el incluido"), fontSize = 18.sp)
                    }
                }
            }
        }

        item { Section(tr("Printer", "Impresora")) }
        item {
            val (l1, l2, _) = describeStatus(pstate)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${pstate.deviceName ?: tr("No printer", "Sin impresora")} – $l1, $l2", fontSize = 18.sp)
                if (pstate.statusCode != null) Text(tr("Last status code: '${pstate.statusCode}'", "Último código de estado: '${pstate.statusCode}'"), fontSize = 14.sp, color = Color.Gray)
                lastSend?.let { Text(tr("Last transfer: $it", "Última transferencia: $it"), fontSize = 14.sp, color = Color.Gray) }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = onChoosePrinter) { Text(tr("Choose printer…", "Elegir impresora…"), fontSize = 18.sp) }
                    OutlinedButton(onClick = { app.printer.reconnect() }) { Text(tr("Reconnect", "Reconectar"), fontSize = 18.sp) }
                }
                val scope = rememberCoroutineScope()
                val pitchReply by app.printer.lastPitchReply.collectAsState()
                var pitchResult by remember { mutableStateOf<String?>(null) }
                OutlinedButton(onClick = {
                    scope.launch {
                        val v = app.printer.requestLabelLength()
                        pitchResult = when (val r = LabelLengthCheck.check(v, 6f)) {
                            LabelLengthCheck.Result.Unknown -> tr("No usable reading.", "Sin lectura utilizable.")
                            LabelLengthCheck.Result.Matches -> tr("Matches 4×6 (6\" long).", "Coincide con 4×6 (6\" de largo).")
                            is LabelLengthCheck.Result.Mismatch -> tr("Not 6\" long", "No mide 6\" de largo") +
                                (r.guessInches?.let { " (≈ ${LabelLengthCheck.formatInches(it)}\")" } ?: "") + "."
                        }
                    }
                }) { Text(tr("Check loaded label length", "Revisar largo de etiqueta cargada"), fontSize = 18.sp) }
                pitchResult?.let { Text(it, fontSize = 16.sp) }
                pitchReply?.let { Text(tr("Printer reply: ", "Respuesta de la impresora: ") + it, fontSize = 14.sp, color = Color.Gray) }
            }
        }

        item { Section(tr("Sideways labels", "Etiquetas de lado")) }
        item {
            var whenUnknown by remember { mutableStateOf(app.settings.sidewaysWhenUnknown) }
            var flip by remember { mutableStateOf(app.settings.sidewaysFlip) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    tr(
                        "Landscape labels, such as the iced tea reminder on the 4×6 roll, are turned a quarter turn to print. Where a label could go either way, the app uses the printer's label measurement to decide.",
                        "Las etiquetas horizontales, como el recordatorio de té helado en el rollo de 4×6, se giran un cuarto de vuelta para imprimir. Cuando una etiqueta puede ir de las dos formas, la aplicación usa la medición de la impresora para decidir.",
                    ),
                    fontSize = 14.sp, color = Color.Gray,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("If the printer can't tell, assume sideways", "Si la impresora no lo indica, suponer de lado"), fontSize = 18.sp, modifier = Modifier.weight(1f))
                    Switch(checked = whenUnknown, onCheckedChange = { whenUnknown = it; app.settings.sidewaysWhenUnknown = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Sideways labels print upside down – turn them the other way", "Las etiquetas de lado salen al revés: girarlas al otro lado"), fontSize = 18.sp, modifier = Modifier.weight(1f))
                    Switch(checked = flip, onCheckedChange = { flip = it; app.settings.sidewaysFlip = it })
                }
            }
        }

        item { Section(tr("About this app", "Acerca de la aplicación")) }
        item {
            val version = remember {
                try { context.packageManager.getPackageInfo(context.packageName, 0).versionName } catch (e: Exception) { "?" }
            }
            Text(tr("Version $version · Label font: ${LabelRenderer.FONT_NAME}", "Versión $version · Letra de etiqueta: ${LabelRenderer.FONT_NAME}"), fontSize = 18.sp)
        }

        item { Section(tr("Security", "Seguridad")) }
        item { OutlinedButton(onClick = { changingPin = true }) { Text(tr("Change admin PIN", "Cambiar PIN de administración"), fontSize = 18.sp) } }
    }

    pendingImport?.let { p ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text(tr("Import ${p.ok.size} coffee names?", "¿Importar ${p.ok.size} nombres de café?")) },
            text = {
                Column {
                    if (p.rejected.isNotEmpty()) {
                        Text(tr("${p.rejected.size} won't fit on the label and will be skipped:", "${p.rejected.size} no caben en la etiqueta y se omitirán:"))
                        p.rejected.take(10).forEach { Text("• " + it.name.replace('\n', ' ') + (it.sizePt?.let { s -> " (${formatPt(s)} pt)" } ?: "")) }
                        if (p.rejected.size > 10) Text(tr("…and ${p.rejected.size - 10} more", "…y ${p.rejected.size - 10} más"))
                    } else Text(tr("All names fit on the label.", "Todos los nombres caben en la etiqueta."))
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { app.blends.appendAll(p.ok); notice = tr("Added ${p.ok.size} names.", "Se agregaron ${p.ok.size} nombres."); pendingImport = null }) { Text(tr("Add to list", "Agregar a la lista")) }
                    TextButton(onClick = { app.blends.replaceAll(p.ok); notice = tr("Replaced the list with ${p.ok.size} names.", "Se reemplazó la lista con ${p.ok.size} nombres."); pendingImport = null }) { Text(tr("Replace list", "Reemplazar lista")) }
                }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text(tr("Cancel", "Cancelar")) } },
        )
    }

    confirmDelete?.let { b ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(tr("Delete \"${b.display}\"?", "¿Eliminar \"${b.display}\"?")) },
            confirmButton = { TextButton(onClick = { app.blends.delete(b.id); confirmDelete = null }) { Text(tr("Delete", "Eliminar")) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(tr("Cancel", "Cancelar")) } },
        )
    }

    if (changingPin) {
        var p1 by remember { mutableStateOf("") }
        var p2 by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { changingPin = false },
            title = { Text(tr("New admin PIN", "Nuevo PIN de administración")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PinField(p1, tr("New PIN", "PIN nuevo")) { p1 = it }
                    PinField(p2, tr("Repeat PIN", "Repita el PIN")) { p2 = it }
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when {
                        p1.length < 4 -> err = tr("Use at least 4 digits.", "Use al menos 4 dígitos.")
                        p1 != p2 -> err = tr("The PINs don't match.", "Los PIN no coinciden.")
                        else -> { app.settings.setPin(p1); changingPin = false; notice = tr("PIN changed.", "PIN cambiado.") }
                    }
                }) { Text(tr("Save", "Guardar")) }
            },
            dismissButton = { TextButton(onClick = { changingPin = false }) { Text(tr("Cancel", "Cancelar")) } },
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
            ScreenTitle(if (id == null) tr("Add a coffee", "Agregar un café") else tr("Edit coffee", "Editar café"))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(tr("Name (Enter = line break)", "Nombre (Enter = salto de línea)")) },
                minLines = 3,
                textStyle = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth(),
            )

            // ---- font size
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Font size", "Tamaño de letra"), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(tr("Set manually", "Ajustar manualmente"), fontSize = 16.sp)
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
                    if (auto != null) tr("Automatic: ${formatPt(auto.sizePt)} pt (largest that fits)", "Automático: ${formatPt(auto.sizePt)} pt (el más grande que cabe)") else tr("Automatic", "Automático"),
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
                if (auto != null) Text(tr("Largest that fits: ${formatPt(auto.sizePt)} pt", "Más grande que cabe: ${formatPt(auto.sizePt)} pt"), fontSize = 16.sp, color = Color.Gray)
            }

            Text(
                when {
                    normalized.isEmpty() -> tr("Type the name as it should appear on the label.", "Escriba el nombre como debe aparecer en la etiqueta.")
                    auto == null -> tr("Too long: it doesn't fit at 30 pt in 3 lines. Shorten it or change where the lines break.", "Demasiado largo: no cabe a 30 pt en 3 líneas. Acórtelo o cambie dónde se cortan las líneas.")
                    fit == null -> tr("Doesn't fit at ${formatPt(size)} pt (more than 3 lines, or too tall). Make it ${formatPt(auto.sizePt)} pt or smaller.", "No cabe a ${formatPt(size)} pt (más de 3 líneas o demasiado alto). Use ${formatPt(auto.sizePt)} pt o menos.")
                    else -> tr("Fits: ${formatPt(fit.sizePt)} pt on ${fit.lines.size} line(s)", "Cabe: ${formatPt(fit.sizePt)} pt en ${fit.lines.size} línea(s)")
                },
                color = if (normalized.isNotEmpty() && fit == null) MaterialTheme.colorScheme.error else Color.Unspecified,
                fontSize = 18.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onDone, modifier = Modifier.height(64.dp)) { Text(tr("Cancel", "Cancelar"), fontSize = 20.sp) }
                Button(
                    onClick = {
                        if (id == null) app.blends.add(normalized, chosenSize) else app.blends.update(id, normalized, chosenSize)
                        onDone()
                    },
                    enabled = fit != null,
                    modifier = Modifier.height(64.dp),
                ) { Text(tr("Save", "Guardar"), fontSize = 20.sp) }
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            preview?.let {
                Image(
                    bitmap = it,
                    contentDescription = tr("Preview", "Vista previa"),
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
        ScreenTitle(tr("Choose the label printer", "Elija la impresora de etiquetas"))
        if (devices.isEmpty()) {
            Text(tr("No paired Bluetooth devices. Pair the printer in the tablet's Bluetooth settings first.", "No hay dispositivos Bluetooth vinculados. Primero vincule la impresora en la configuración de Bluetooth de la tableta."), fontSize = 20.sp)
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
