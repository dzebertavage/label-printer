package com.quartermaine.qlp

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.quartermaine.qlp.ui.QlpRoot
import com.quartermaine.qlp.ui.QlpTheme

class MainActivity : ComponentActivity() {

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            (application as QlpApplication).printer.wakeUp()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as QlpApplication

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
        }
        com.quartermaine.qlp.i18n.I18n.lang = app.settings.language
        app.printer.start()

        setContent {
            QlpTheme {
                QlpRoot(app, onRequestPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        permissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
                    }
                })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        (application as QlpApplication).printer.wakeUp()
    }
}
