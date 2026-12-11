package com.quartermaine.qlp.ui

import com.quartermaine.qlp.i18n.tr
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
    data object TeaSize : Screen
    data object TeaMisc : Screen
    data object Kits : Screen
    data class KitWeight(val oz: String) : Screen
}

/** Which kind of label is being made. */
enum class Product { COFFEE, TEA_MISC }

/** Choices made while working through the steps. */
class FlowState {
    var blend by mutableStateOf<Blend?>(null)
    var roastDate by mutableStateOf<LocalDate?>(null)
    var quantity by mutableIntStateOf(1)
    var product by mutableStateOf(Product.COFFEE)
    var misc by mutableStateOf<com.quartermaine.qlp.label.MiscLabel?>(null)
    /** Set just before printing: true if the roll is fed sideways and the design must be turned. */
    var sideways by mutableStateOf(false)

    fun reset() { blend = null; roastDate = null; quantity = 1; product = Product.COFFEE; misc = null; sideways = false }
}

private fun titleFor(s: Screen): String = when (s) {
    Screen.Home -> tr("Quartermaine Label Printer", "Impresora de etiquetas Quartermaine")
    Screen.Size -> tr("Coffee", "Café")
    Screen.Grind -> tr("Coffee · 5 lb", "Café · 5 lb")
    Screen.Blends -> tr("Coffee · 5 lb · Whole Bean", "Café · 5 lb · Grano entero")
    Screen.RoastDate -> tr("Roast date", "Fecha de tueste")
    Screen.Preview -> tr("Preview", "Vista previa")
    Screen.Printing -> tr("Printing", "Imprimiendo")
    Screen.AdminLogin -> tr("Admin", "Administración")
    Screen.Admin -> tr("Admin", "Administración")
    is Screen.EditBlend -> tr("Admin · Coffee name", "Administración · Nombre del café")
    Screen.Printers -> tr("Admin · Choose printer", "Administración · Elegir impresora")
    Screen.TeaSize -> tr("Tea", "Té")
    Screen.TeaMisc -> tr("Tea · Miscellaneous", "Té · Varios")
    Screen.Kits -> tr("Coffee · Kits", "Café · Kits")
    is Screen.KitWeight -> tr("Coffee · Kits · ${s.oz} oz", "Café · Kits · ${s.oz} oz")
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
            onLanguageChange = { l ->
                com.quartermaine.qlp.i18n.I18n.lang = l
                app.settings.language = l
            },
        )
        HorizontalDivider()
        Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp)) {
            when (val s = current) {
                Screen.Home -> ChoiceScreen(
                    prompt = tr("What are you labeling?", "¿Qué va a etiquetar?"),
                    choices = listOf(
                        Choice(tr("Coffee", "Café")) { flow.product = Product.COFFEE; push(Screen.Size) },
                        Choice(tr("Tea", "Té")) { push(Screen.TeaSize) },
                        Choice(tr("Misc", "Varios"), enabled = false),
                    ),
                    onAdmin = { push(Screen.AdminLogin) },
                )
                Screen.Size -> ChoiceScreen(
                    prompt = tr("Which coffee label?", "¿Qué etiqueta de café?"),
                    choices = listOf(
                        Choice("5 lb") { push(Screen.Grind) },
                        Choice("1 lb", enabled = false),
                        Choice("12 oz", enabled = false),
                        Choice(tr("Kits", "Kits")) { push(Screen.Kits) },
                    ),
                )
                Screen.Grind -> ChoiceScreen(
                    prompt = tr("Whole bean or ground?", "¿Grano entero o molido?"),
                    choices = listOf(
                        Choice(tr("Whole Bean", "Grano entero")) { push(Screen.Blends) },
                        Choice(tr("Ground", "Molido"), enabled = false),
                    ),
                )
                Screen.TeaSize -> ChoiceScreen(
                    prompt = tr("Which tea label?", "¿Qué etiqueta de té?"),
                    choices = listOf(
                        Choice("5 lb", enabled = false),
                        Choice("1 lb", enabled = false),
                        Choice(tr("Miscellaneous", "Varios")) { push(Screen.TeaMisc) },
                    ),
                )
                Screen.TeaMisc -> MiscPickScreen(app.misc.tea, flow, tr("Which label?", "¿Qué etiqueta?")) { push(Screen.Preview) }
                Screen.Kits -> KitsScreen(
                    app, flow,
                    on25 = { push(Screen.KitWeight("2.5")) },
                    on30 = { push(Screen.KitWeight("3.0")) },
                    onPick = { push(Screen.Preview) },
                )
                is Screen.KitWeight -> MiscPickScreen(
                    if (s.oz == "2.5") app.misc.kits25 else app.misc.kits30,
                    flow,
                    tr("Which coffee?", "¿Qué café?"),
                ) { push(Screen.Preview) }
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
