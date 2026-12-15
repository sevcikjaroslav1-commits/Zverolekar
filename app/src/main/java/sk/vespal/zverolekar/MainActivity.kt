package sk.vespal.zverolekar

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import sk.vespal.zverolekar.ui.AppRoot
import sk.vespal.zverolekar.ui.ZvTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        MapLibre.getInstance(applicationContext)
        Lang.init(this)
        App.init(this)
        lifecycleScope.launch {
            App.load(applicationContext)
            if (App.started && App.center == null && Device.hasLocation(this@MainActivity)) Device.locate(applicationContext)
        }
        setContent { ZvTheme { AppRoot() } }
    }
}
