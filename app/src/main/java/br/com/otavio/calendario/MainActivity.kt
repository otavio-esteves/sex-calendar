package br.com.otavio.calendario

import android.content.*
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewmodel.initializer
import br.com.otavio.calendario.data.LocalRepository
import br.com.otavio.calendario.ui.*

class MainActivity : ComponentActivity() {
    private val model by viewModels<CalendarModel> {
        viewModelFactory { initializer { CalendarModel(LocalRepository(applicationContext)) } }
    }
    private var picking = false
    private val clock = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = model.refresh()
    }
    private val read = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        picking = false
        if (uri != null) model.read {
            requireNotNull(contentResolver.openInputStream(uri)).use { it.readBytes() }
        }
    }
    private val write = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        picking = false
        if (uri != null) model.write { bytes ->
            requireNotNull(contentResolver.openOutputStream(uri)).use { it.write(bytes) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        picking = savedInstanceState?.getBoolean("picking") == true
        setContent {
            CalendarApp(model, onImport = {
                picking = true
                read.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
            }, onExport = {
                picking = true
                val prefix = if (model.preferences.discreet) "calendario" else "calendario-sexual"
                val original = if (model.recovering) "-original" else ""
                write.launch("$prefix$original-${model.today}.json")
            })
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("picking", picking)
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(clock, IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        })
        model.refresh()
    }

    override fun onStop() {
        unregisterReceiver(clock)
        if (!isChangingConfigurations && !picking) model.lock()
        super.onStop()
    }
}
