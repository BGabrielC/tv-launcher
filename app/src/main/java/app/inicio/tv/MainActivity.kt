package app.inicio.tv

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { Home, AllApps }

class MainActivity : ComponentActivity() {
    private var apps by mutableStateOf<List<TvApp>>(emptyList())
    private var inputs by mutableStateOf<List<TvInput>>(emptyList())
    private var favorites by mutableStateOf<List<String>>(emptyList())
    private var screen by mutableStateOf(Screen.Home)

    /** Changed each time Home is pressed: the home screen goes back to its first favourite */
    private var homeToken by mutableIntStateOf(0)

    private lateinit var store: Favorites

    private val packagesChanged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = reload()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Favorites(this)
        favorites = store.load()
        registerReceiver(packagesChanged, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        })
        setContent {
            InicioTheme {
                // Home is the bottom of everything: Back there does nothing
                BackHandler { if (screen == Screen.AllApps) screen = Screen.Home }
                ScreenTransition(screen) { shown ->
                when (shown) {
                    Screen.Home -> HomeScreen(
                        apps = apps,
                        favorites = favorites,
                        inputs = inputs,
                        homeToken = homeToken,
                        onOpen = { Library.open(this, it) },
                        onOpenInput = { Library.open(this, it) },
                        onAllApps = { screen = Screen.AllApps },
                        onSettings = { startSafely(Intent(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                        onAppInfo = { openAppInfo(it) },
                        onFavoritesChange = ::saveFavorites,
                    )
                    Screen.AllApps -> AllAppsScreen(
                        apps = apps,
                        favorites = favorites,
                        onOpen = { Library.open(this, it) },
                        onToggleFavorite = { app ->
                            saveFavorites(
                                if (app.packageName in favorites) favorites - app.packageName
                                else favorites + app.packageName
                            )
                        },
                    )
                }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Home pressed while already home
        screen = Screen.Home
        homeToken++
    }

    override fun onDestroy() {
        unregisterReceiver(packagesChanged)
        super.onDestroy()
    }

    private fun reload() {
        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) { Library.apps(this@MainActivity) to Library.inputs(this@MainActivity) }
            apps = loaded.first
            inputs = loaded.second
        }
    }

    private fun saveFavorites(packages: List<String>) {
        favorites = packages
        store.save(packages)
    }

    private fun openAppInfo(app: TvApp) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(android.net.Uri.fromParts("package", app.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startSafely(intent)
    }
}
