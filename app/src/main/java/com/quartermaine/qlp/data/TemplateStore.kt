package com.quartermaine.qlp.data

import com.quartermaine.qlp.i18n.tr
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import com.quartermaine.qlp.label.LabelSpec
import com.quartermaine.qlp.label.MonoBitmap
import com.quartermaine.qlp.label.TemplateLayout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** A loaded background with the positions measured from it. */
class LabelTemplate(val image: MonoBitmap, val layout: TemplateLayout, val isCustom: Boolean)

/**
 * The 4x6 coffee label background. A built-in copy ships with the app; the admin can
 * replace it with a new export from Illustrator (BMP or PNG, exactly 812 x 1218 pixels).
 */
class TemplateStore(private val context: Context) {
    private val customFile = File(context.filesDir, "template_coffee_5lb_wholebean.png")
    private val _template = MutableStateFlow(loadCurrent())
    val template: StateFlow<LabelTemplate?> = _template.asStateFlow()

    private fun loadCurrent(): LabelTemplate? {
        if (customFile.exists()) {
            val bmp = BitmapFactory.decodeFile(customFile.path)
            if (bmp != null) {
                val mono = MonoBitmap.from(bmp)
                TemplateLayout.measure(mono)?.let { return LabelTemplate(mono, it, true) }
            }
        }
        return context.assets.open("templates/coffee_5lb_wholebean.png").use { s ->
            val bmp = BitmapFactory.decodeStream(s) ?: return null
            val mono = MonoBitmap.from(bmp)
            TemplateLayout.measure(mono)?.let { LabelTemplate(mono, it, false) }
        }
    }

    /** Returns null on success, or a message explaining why the image was rejected. */
    fun importFrom(uri: Uri): String? {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return tr("Couldn't open that file.", "No se pudo abrir ese archivo.")
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: return tr("That file isn't an image the app can read. Use BMP or PNG.", "Ese archivo no es una imagen que la aplicación pueda leer. Use BMP o PNG.")
        if (bmp.width != LabelSpec.WIDTH_4X6 || bmp.height != LabelSpec.HEIGHT_4X6) {
            return tr(
                "The image is ${bmp.width} × ${bmp.height} pixels. A 4×6 label at 203 ppi must be " +
                    "exactly ${LabelSpec.WIDTH_4X6} × ${LabelSpec.HEIGHT_4X6}. Export the whole artboard.",
                "La imagen mide ${bmp.width} × ${bmp.height} píxeles. Una etiqueta de 4×6 a 203 ppi debe medir " +
                    "exactamente ${LabelSpec.WIDTH_4X6} × ${LabelSpec.HEIGHT_4X6}. Exporte la mesa de trabajo completa.",
            )
        }
        val mono = MonoBitmap.from(bmp)
        val layout = TemplateLayout.measure(mono)
            ?: return tr("Couldn't find the logo and the \"Sell by:\" line in that image.", "No se encontró el logo ni la línea \"Sell by:\" en esa imagen.")
        customFile.outputStream().use { out -> out.write(bytes) }
        _template.value = LabelTemplate(mono, layout, true)
        return null
    }

    fun resetToBuiltIn() {
        customFile.delete()
        _template.value = loadCurrent()
    }
}
