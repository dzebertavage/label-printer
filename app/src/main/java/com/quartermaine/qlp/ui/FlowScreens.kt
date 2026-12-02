package com.quartermaine.qlp.ui

import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quartermaine.qlp.QlpApplication
import com.quartermaine.qlp.label.LabelRenderer
import com.quartermaine.qlp.printer.PrinterManager
import com.quartermaine.qlp.printer.Sbpl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

data class Choice(val label: String, val enabled: Boolean = true, val onClick: () -> Unit = {})

@Composable
fun ChoiceScreen(prompt: String, choices: List<Choice>, onAdmin: (() -> Unit)? = null) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        ScreenTitle(prompt)
        choices.forEach { c ->
            BigButton(c.label, enabled = c.enabled, height = 120, onClick = c.onClick)
        }
        Spacer(Modifier.weight(1f))
        if (onAdmin != null) {
            TextButton(onClick = onAdmin, modifier = Modifier.align(Alignment.End)) {
                Text("Admin", fontSize = 18.sp)
            }
        }
    }
}

@Composable
fun BlendPickScreen(app: QlpApplication, flow: FlowState, onOk: () -> Unit) {
    val blends by app.blends.blends.collectAsState()
    var query by remember { mutableStateOf("") }
    var selectedId by remember { mutableStateOf(flow.blend?.id) }
    val filtered = blends.filter { it.display.contains(query.trim(), ignoreCase = true) }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTitle("Which coffee?")
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (blends.isEmpty()) {
            Text("No coffees in the list yet. Add them in Admin.", fontSize = 20.sp)
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(filtered, key = { it.id }) { b ->
                val selected = b.id == selectedId
                Surface(
                    onClick = { selectedId = b.id },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(b.display, fontSize = 24.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp))
                }
            }
        }
        val chosen = blends.firstOrNull { it.id == selectedId }
        BigButton("OK", enabled = chosen != null, height = 80) {
            if (chosen != null) {
                flow.blend = chosen
                onOk()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoastDateScreen(app: QlpApplication, flow: FlowState, onOk: () -> Unit) {
    val initial = flow.roastDate ?: LocalDate.now()
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    val selected = pickerState.selectedDateMillis?.let {
        Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle("When were the beans roasted?")
        DatePicker(state = pickerState, showModeToggle = false, modifier = Modifier.fillMaxWidth())
        Text(
            if (selected != null) "Sell-by date: " + app.renderer.sellByDate(selected).format(LabelRenderer.DATE_FORMAT)
            else "Tap a date",
            fontSize = 22.sp,
        )
        BigButton("OK", enabled = selected != null, height = 80) {
            if (selected != null) {
                flow.roastDate = selected
                onOk()
            }
        }
    }
}

@Composable
fun PreviewScreen(app: QlpApplication, flow: FlowState, printerState: PrinterManager.State, onPrint: () -> Unit) {
    val template by app.templates.template.collectAsState()
    val t = template
    val blend = flow.blend
    val roast = flow.roastDate
    val fits = remember(t, blend) {
        t != null && blend != null && app.renderer.fitName(blend.name, t.layout, t.image.width, blend.sizePt) != null
    }
    val preview by produceState<ImageBitmap?>(null, t, blend, roast) {
        value = withContext(Dispatchers.Default) {
            if (t == null) null
            else app.renderer.render(t.image, t.layout, blend?.name, roast?.let { app.renderer.sellByDate(it) }, blend?.sizePt)
                .toBitmap().asImageBitmap()
        }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val img = preview
            if (img != null) {
                Image(
                    bitmap = img,
                    contentDescription = "Label preview",
                    modifier = Modifier.fillMaxHeight().aspectRatio(img.width.toFloat() / img.height)
                        .border(1.dp, Color.Gray),
                )
            } else CircularProgressIndicator()
        }
        if (!fits) {
            Text("This name doesn't fit the current label background. Edit it in Admin.",
                color = MaterialTheme.colorScheme.error, fontSize = 18.sp)
        }
        QuantityRow(flow.quantity) { flow.quantity = it }
        val connected = printerState.link == PrinterManager.Link.CONNECTED
        if (!connected) {
            Text("Printer not connected. Tap the status box at the top to retry.",
                color = MaterialTheme.colorScheme.error, fontSize = 18.sp)
        }
        BigButton(
            text = "Print ${flow.quantity} label" + if (flow.quantity == 1) "" else "s",
            enabled = connected && fits && preview != null,
            height = 90,
            onClick = onPrint,
        )
    }
}

private enum class Phase { Preparing, Sending, Printing, Stopping, Done, SentNoStatus, Stopped, Failed }

@Composable
fun PrintingScreen(app: QlpApplication, flow: FlowState, onFinished: () -> Unit, onBackToPreview: () -> Unit) {
    val printer = app.printer
    val pstate by printer.state.collectAsState()
    val progress by printer.progress.collectAsState()
    var phase by remember { mutableStateOf(Phase.Preparing) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        printer.setFastPolling(true)
        onDispose {
            view.keepScreenOn = false
            printer.setFastPolling(false)
        }
    }

    LaunchedEffect(Unit) {
        val t = app.templates.template.value
        val blend = flow.blend
        val roast = flow.roastDate
        if (t == null || blend == null || roast == null) {
            phase = Phase.Failed; message = "Missing label information."; return@LaunchedEffect
        }
        val job = withContext(Dispatchers.Default) {
            val img = app.renderer.render(t.image, t.layout, blend.name, app.renderer.sellByDate(roast), blend.sizePt)
            Sbpl.labelJob(img, flow.quantity)
        }
        if (phase != Phase.Preparing) { phase = Phase.Stopped; return@LaunchedEffect }
        phase = Phase.Sending
        when (val r = printer.send(job)) {
            is PrinterManager.SendResult.Cancelled -> phase = Phase.Stopped
            is PrinterManager.SendResult.Failed -> { phase = Phase.Failed; message = r.message }
            is PrinterManager.SendResult.Sent -> {
                if (phase != Phase.Sending) { delay(1200); phase = Phase.Stopped; return@LaunchedEffect }
                phase = Phase.Printing
                val start = SystemClock.elapsedRealtime()
                var sawPrinting = false
                while (phase == Phase.Printing) {
                    val s = printer.state.value
                    val age = SystemClock.elapsedRealtime() - start
                    val code = s.statusCode
                    when {
                        s.link != PrinterManager.Link.CONNECTED -> {
                            phase = Phase.Failed; message = "Lost connection to the printer."
                        }
                        code == null && age > 6000 -> phase = Phase.SentNoStatus
                        code != null && s.statusTime > start -> {
                            val remaining = s.remaining ?: 0
                            if (code in 'G'..'J' || remaining > 0) sawPrinting = true
                            if (code in 'A'..'D' && remaining == 0 && (sawPrinting || age > 8000)) phase = Phase.Done
                        }
                    }
                    if (phase == Phase.Printing) delay(400)
                }
            }
        }
    }

    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val headline = when (phase) {
            Phase.Preparing -> "Preparing label…"
            Phase.Sending -> "Sending to printer…"
            Phase.Printing -> "Printing…"
            Phase.Stopping -> "Stopping…"
            Phase.Done -> "Done"
            Phase.SentNoStatus -> "Sent to printer"
            Phase.Stopped -> "Stopped"
            Phase.Failed -> "Couldn't print"
        }
        Text(headline, fontSize = 40.sp, fontWeight = FontWeight.Bold)

        when (phase) {
            Phase.Sending -> LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(12.dp))
            Phase.Printing -> {
                val remaining = pstate.remaining
                Text(
                    if (remaining != null && remaining > 0) "Labels left: $remaining" else "${flow.quantity} label(s) queued",
                    fontSize = 26.sp,
                )
                if (pstate.mode == PrinterManager.Mode.ERROR || pstate.mode == PrinterManager.Mode.OFFLINE) {
                    Text(pstate.detail, color = MaterialTheme.colorScheme.error, fontSize = 22.sp)
                }
            }
            Phase.Done -> Text("${flow.quantity} label(s) printed.", fontSize = 24.sp)
            Phase.SentNoStatus -> Text("The printer didn't report its progress. Check that the labels came out.", fontSize = 22.sp, textAlign = TextAlign.Center)
            Phase.Stopped -> Text(
                "Printing was cancelled. If the printer seems stuck, turn it off and on again.",
                fontSize = 22.sp, textAlign = TextAlign.Center,
            )
            Phase.Failed -> Text(message, fontSize = 22.sp, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            else -> {}
        }

        val active = phase == Phase.Preparing || phase == Phase.Sending || phase == Phase.Printing
        if (active) {
            Button(
                onClick = {
                    val wasSending = phase == Phase.Sending || phase == Phase.Preparing
                    phase = Phase.Stopping
                    printer.requestStop()
                    if (!wasSending) scope.launch { delay(1200); phase = Phase.Stopped }
                },
                colors = ButtonDefaults.buttonColors(containerColor = StatusRed, contentColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth().height(160.dp),
            ) {
                Text("STOP PRINT", fontSize = 44.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (phase == Phase.Stopping) CircularProgressIndicator()

        if (!active && phase != Phase.Stopping) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (phase == Phase.Failed || phase == Phase.Stopped) {
                    OutlinedButton(onClick = onBackToPreview, modifier = Modifier.height(80.dp)) {
                        Text("Back to preview", fontSize = 24.sp)
                    }
                }
                Button(onClick = onFinished, modifier = Modifier.height(80.dp)) {
                    Text("Back to start", fontSize = 24.sp)
                }
            }
        }
    }
}
