package io.github.halilozel1903.lichess.sample

import android.graphics.Color
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.halilozel1903.lichess.LichessClient
import io.ktor.client.engine.okhttp.OkHttp

class MainActivity : ComponentActivity() {
    private val lichess = LichessClient {
        userAgent = "Board Room, the sample app of lichess-kotlin"
        engine = OkHttp.create()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        // scripts/screenshots.sh opens a tab directly and waits for the log line.
        val start = Tab.entries.find { it.name.equals(intent.getStringExtra("scene"), ignoreCase = true) } ?: Tab.Puzzle
        setContent {
            BoardRoomApp(lichess, start, onShown = { Log.i("SampleScene", "SCENE_READY ${it.name.lowercase()}") })
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        lichess.close()
    }
}
