package com.quartermaine.qlp.ui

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
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (canGoBack) {
            OutlinedButton(onClick = onBack, modifier = Modifier.height(56.dp)) {
                Text("‹  Back", fontSize = 20.sp)
            }
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
        )
        PrinterStatusChip(state, onStatusTap)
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
    val name = s.deviceName ?: "Printer"
    return when (s.link) {
        PrinterManager.Link.NO_PERMISSION -> Triple("Bluetooth not allowed", "Tap to allow", StatusRed)
        PrinterManager.Link.BLUETOOTH_OFF -> Triple("Bluetooth is off", "Turn on Bluetooth", StatusRed)
        PrinterManager.Link.NO_PRINTER -> Triple("No printer chosen", "Pair it, then pick in Admin", StatusRed)
        PrinterManager.Link.CONNECTING -> Triple("Connecting…", name, StatusAmber)
        PrinterManager.Link.DISCONNECTED -> Triple("Not connected", s.detail.ifEmpty { "Tap to retry" }, StatusRed)
        PrinterManager.Link.CONNECTED -> when (s.mode) {
            PrinterManager.Mode.ONLINE -> Triple("Connected", s.detail, StatusGreen)
            PrinterManager.Mode.OFFLINE -> Triple("Connected", "Offline", StatusAmber)
            PrinterManager.Mode.ERROR -> Triple("Connected", "Printer error", StatusRed)
            PrinterManager.Mode.UNKNOWN -> Triple("Connected", s.detail.ifEmpty { "Checking status…" }, StatusAmber)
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
        Text("How many labels?", fontSize = 24.sp)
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
