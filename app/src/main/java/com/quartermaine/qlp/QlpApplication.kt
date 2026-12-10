package com.quartermaine.qlp

import android.app.Application
import com.quartermaine.qlp.data.AppSettings
import com.quartermaine.qlp.data.BlendStore
import com.quartermaine.qlp.data.TemplateStore
import com.quartermaine.qlp.label.LabelRenderer
import com.quartermaine.qlp.printer.PrinterManager

class QlpApplication : Application() {
    val settings by lazy { AppSettings(this) }
    val blends by lazy { BlendStore(this) }
    val templates by lazy { TemplateStore(this) }
    val renderer by lazy { LabelRenderer(assets) }
    val misc by lazy { com.quartermaine.qlp.label.MiscLabels(assets, renderer) }
    val printer by lazy { PrinterManager(this, settings) }
}
