package com.quartermaine.qlp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.quartermaine.qlp.QlpApplication
import com.quartermaine.qlp.data.Blend
import com.quartermaine.qlp.printer.PrinterManager
import java.time.LocalDate

sealed interface Screen {
    data object Home : Screen
    data object Size : Screen
    data object Grind : Screen
    data object Blends : Screen
    data object RoastDate : Screen
    data object Preview : Screen
    data object Printing : Screen
    data object AdminLogin : Screen
    data object Admin : Screen
    data class EditBlend(val id: String?) : Screen
    data object Printers : Screen
}

/** Choices made while working through the steps. */
class FlowState {
    var blend by mutableStateOf<Blend?>(null)
    var roastDate by mutableStateOf<LocalDate?>(null)
    var quantity by mutableIntStateOf(1)

    fun reset() { blend = null; roastDate = null; quantity = 1 }
}

private fun titleFor(s: Screen): String = when (s) {
    Screen.Home -> "Quartermaine Label Printer"
    Screen.Size -> "Coffee"
    Screen.Grind -> "Coffee · 5 lb"
    Screen.Blends -> "Coffee · 5 lb · Whole Bean"
    Screen.RoastDate -> "Roast date"
    Screen.Preview -> "Preview"
    Screen.Printing -> "Printing"
    Screen.AdminLogin -> "Admin"
    Screen.Admin -> "Admin"
    is Screen.EditBlend -> "Admin · Coffee name"
    Screen.Printers -> "Admin · Choose printer"
}

@Composable
fun QlpRoot(app: QlpApplication, onRequestPermission: () -> Unit) {
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    val flow = remember { FlowState() }
    val current = stack.last()
    val printerState by app.printer.state.collectAsState()

    fun push(s: Screen) { stack.add(s) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun replaceTop(s: Screen) { stack.removeAt(stack.lastIndex); stack.add(s) }
    fun goHome() { stack.clear(); stack.add(Screen.Home); flow.reset() }

    BackHandler(enabled = stack.size > 1) {
        if (current != Screen.Printing) pop()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .imePadding()
    ) {
        TopBar(
            title = titleFor(current),
            canGoBack = stack.size > 1 && current != Screen.Printing,
            onBack = { pop() },
            state = printerState,
            onStatusTap = {
                if (printerState.link == PrinterManager.Link.NO_PERMISSION) onRequestPermission()
                else app.printer.reconnect()
            },
        )
        HorizontalDivider()
        Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp)) {
            when (val s = current) {
                Screen.Home -> ChoiceScreen(
                    prompt = "What are you labeling?",
                    choices = listOf(
                        Choice("Coffee") { push(Screen.Size) },
                        Choice("Tea", enabled = false),
                        Choice("Misc", enabled = false),
                    ),
                    onAdmin = { push(Screen.AdminLogin) },
                )
                Screen.Size -> ChoiceScreen(
                    prompt = "Which bag size?",
                    choices = listOf(
                        Choice("5 lb") { push(Screen.Grind) },
                        Choice("1 lb", enabled = false),
                        Choice("12 oz", enabled = false),
                    ),
                )
                Screen.Grind -> ChoiceScreen(
                    prompt = "Whole bean or ground?",
                    choices = listOf(
                        Choice("Whole Bean") { push(Screen.Blends) },
                        Choice("Ground", enabled = false),
                    ),
                )
                Screen.Blends -> BlendPickScreen(app, flow) { push(Screen.RoastDate) }
                Screen.RoastDate -> RoastDateScreen(app, flow) { push(Screen.Preview) }
                Screen.Preview -> PreviewScreen(app, flow, printerState) { push(Screen.Printing) }
                Screen.Printing -> PrintingScreen(app, flow, onFinished = { goHome() }, onBackToPreview = { pop() })
                Screen.AdminLogin -> AdminLoginScreen(app) { replaceTop(Screen.Admin) }
                Screen.Admin -> AdminScreen(
                    app,
                    onEdit = { id -> push(Screen.EditBlend(id)) },
                    onChoosePrinter = { push(Screen.Printers) },
                )
                is Screen.EditBlend -> EditBlendScreen(app, s.id) { pop() }
                Screen.Printers -> PrinterPickScreen(app) { pop() }
            }
        }
    }
}
