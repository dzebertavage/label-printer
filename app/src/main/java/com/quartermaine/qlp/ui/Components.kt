package com.quartermaine.qlp.ui

import com.quartermaine.qlp.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quartermaine.qlp.printer.PrinterManager
import com.quartermaine.qlp.i18n.I18n
import com.quartermaine.qlp.i18n.Lang
import androidx.compose.material3.Switch

val CoffeeBrown = Color(0xFF5D3A1A)
val StatusGreen = Color(0xFF2E7D32)
val StatusAmber = Color(0xFFB26A00)
val StatusRed = Color(0xFFC62828)

@Composable
fun QlpTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = CoffeeBrown,
            onPrimary = Color.White,
            secondary = Color(0xFF8A6A4F),
            error = StatusRed,
        ),
        typography = Typography(),
        content = content,
    )
}

/** Large touch-friendly button used for the main choices. */
@Composable
fun BigButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Int = 100,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth().height(height.dp),
    ) {
        Text(text, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

@Composable
fun ScreenTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = 16.dp),
    )
}

@Composable
fun TopBar(
    title: String,
    canGoBack: Boolean,
    onBack: () -> Unit,
    state: PrinterManager.State,
    onStatusTap: () -> Unit,
    onLanguageChange: (Lang) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (canGoBack) {
            OutlinedButton(onClick = onBack, modifier = Modifier.height(56.dp)) {
                Text(tr("‹  Back", "‹  Atrás"), fontSize = 20.sp)
            }
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
        )
        LanguageSwitch(onLanguageChange)
        PrinterStatusChip(state, onStatusTap)
    }
}

/** English / Español switch. Changes only on-screen text, never what is printed. */
@Composable
fun LanguageSwitch(onChange: (Lang) -> Unit) {
    val spanish = I18n.lang == Lang.ES
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(end = 12.dp),
    ) {
        Text("English", fontSize = 15.sp, fontWeight = if (spanish) FontWeight.Normal else FontWeight.Bold)
        Switch(checked = spanish, onCheckedChange = { onChange(if (it) Lang.ES else Lang.EN) })
        Text("Español", fontSize = 15.sp, fontWeight = if (spanish) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
fun PrinterStatusChip(state: PrinterManager.State, onClick: () -> Unit) {
    val (line1, line2, color) = describeStatus(state)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = color,
        contentColor = Color.White,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            Text(line1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(line2, fontSize = 13.sp)
        }
    }
}

fun describeStatus(s: PrinterManager.State): Triple<String, String, Color> {
    val name = s.deviceName ?: tr("Printer", "Impresora")
    return when (s.link) {
        PrinterManager.Link.NO_PERMISSION -> Triple(tr("Bluetooth not allowed", "Bluetooth no permitido"), tr("Tap to allow", "Toque para permitir"), StatusRed)
        PrinterManager.Link.BLUETOOTH_OFF -> Triple(tr("Bluetooth is off", "Bluetooth apagado"), tr("Turn on Bluetooth", "Encienda el Bluetooth"), StatusRed)
        PrinterManager.Link.NO_PRINTER -> Triple(tr("No printer chosen", "Sin impresora elegida"), tr("Pair it, then pick in Admin", "Vincúlela y elíjala en Administración"), StatusRed)
        PrinterManager.Link.CONNECTING -> Triple(tr("Connecting…", "Conectando…"), name, StatusAmber)
        PrinterManager.Link.DISCONNECTED -> Triple(tr("Not connected", "Sin conexión"), s.detail.ifEmpty { tr("Tap to retry", "Toque para reintentar") }, StatusRed)
        PrinterManager.Link.CONNECTED -> when (s.mode) {
            PrinterManager.Mode.ONLINE -> Triple(tr("Connected", "Conectada"), s.detail, StatusGreen)
            PrinterManager.Mode.OFFLINE -> Triple(tr("Connected", "Conectada"), tr("Offline", "Fuera de línea"), StatusAmber)
            PrinterManager.Mode.ERROR -> Triple(tr("Connected", "Conectada"), tr("Printer error", "Error de impresora"), StatusRed)
            PrinterManager.Mode.UNKNOWN -> Triple(tr("Connected", "Conectada"), s.detail.ifEmpty { tr("Checking status…", "Revisando estado…") }, StatusAmber)
        }
    }
}

/** Quantity entry with large − / + buttons. */
@Composable
fun QuantityRow(quantity: Int, onChange: (Int) -> Unit) {
    var text by remember { mutableStateOf(quantity.toString()) }
    LaunchedEffect(quantity) {
        if (text.toIntOrNull() != quantity) text = quantity.toString()
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(tr("How many labels?", "¿Cuántas etiquetas?"), fontSize = 24.sp)
        OutlinedButton(
            onClick = { onChange((quantity - 1).coerceAtLeast(1)) },
            modifier = Modifier.height(64.dp).width(80.dp),
        ) { Text("−", fontSize = 32.sp) }
        OutlinedTextField(
            value = text,
            onValueChange = { v ->
                val digits = v.filter { it.isDigit() }.take(4)
                text = digits
                digits.toIntOrNull()?.let { if (it >= 1) onChange(it) }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = MaterialTheme.typography.headlineMedium.copy(textAlign = TextAlign.Center),
            modifier = Modifier.width(130.dp),
        )
        OutlinedButton(
            onClick = { onChange((quantity + 1).coerceAtMost(9999)) },
            modifier = Modifier.height(64.dp).width(80.dp),
        ) { Text("+", fontSize = 32.sp) }
    }
}

@Composable
fun PinField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() }.take(12)) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        textStyle = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.width(320.dp),
    )
}
