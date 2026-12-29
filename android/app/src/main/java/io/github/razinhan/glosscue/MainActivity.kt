package io.github.razinhan.glosscue

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var returned by mutableIntStateOf(0) // counts up when you come back, for example from Android's settings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Look { App(returned) } }
    }

    override fun onResume() {
        super.onResume()
        returned++
    }

    override fun onStart() {
        super.onStart()
        Library.appOpen = true
    }

    override fun onStop() {
        super.onStop()
        Library.appOpen = false
    }
}

/** What Android and the person have allowed so far. */
class Allowed(context: Context) {
    val key = GeminiKey.exists(context)
    val position = context.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(listener(context))
    val overlay = Settings.canDrawOverlays(context)
    val all get() = key && position && overlay
}

fun listener(context: Context) = ComponentName(context, SubsService::class.java)

/** Opens another app or a settings page. Returns false if the phone doesn't have it. */
fun Context.open(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
}

fun Context.packageUri(): Uri = Uri.parse("package:$packageName")

/** Runs slow work. Problems appear at the bottom of the screen. */
class Work(private val context: Context, private val scope: CoroutineScope, private val say: SnackbarHostState) {
    fun run(done: () -> Unit = {}, always: () -> Unit = {}, work: () -> String?) {
        scope.launch {
            try {
                withContext(Dispatchers.IO) { work() }?.let(::tell)
                done()
            } catch (problem: Exception) {
                tell(problem.words())
            }
            always()
        }
    }

    fun tell(words: String) {
        scope.launch {
            say.currentSnackbarData?.dismiss()
            say.showSnackbar(words)
        }
    }

    /** Looks for new uploads now. This spends no Gemini requests. */
    fun look(always: () -> Unit) = run(always = always) {
        val new = Channels.look(context)
        News.tell(context, show = false)
        if (new == 0) "No new videos." else if (new == 1) "1 new video." else "$new new videos."
    }

    fun change(how: (Pack) -> Pack, done: () -> Unit = {}) = run(done) { Library.changePack(context, how); null }

    fun tryAgain(video: Video) = try { MakerService.start(context, video) } catch (problem: Problem) { tell(problem.words()) }

    fun watch(video: Video) {
        Library.tapped = video.id
        Library.hidden = false
        NotificationListenerService.requestRebind(listener(context))
        if (!context.open(youTubeLink(video.id))) tell("I can't open the YouTube app.")
    }
}

/** What to say about a problem. Only our own words are shown, never those of Android or Google. */
fun Throwable.words() = if (this is Problem) message.orEmpty() else "Something went wrong. Please try again."

private enum class Tab(val label: String, val icon: Int) {
    Videos("Videos", R.drawable.tab_videos),
    Live("Live", R.drawable.tab_live),
    Context("Context", R.drawable.tab_context),
    Settings("Settings", R.drawable.tab_settings),
}

@Composable
private fun App(returned: Int) {
    val context = LocalContext.current
    val say = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val work = remember { Work(context, scope, say) }
    var changed by remember { mutableIntStateOf(0) }
    val allowed = remember(returned, changed) { Allowed(context) }
    var tab by rememberSaveable { mutableStateOf(Tab.Videos) }
    var styling by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(returned) {
        withContext(Dispatchers.IO) { Library.open(context); Channels.open(context) }
        if (returned > 0) News.tell(context, show = false) // you can see the list now
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(allowed.all) {
        if (!allowed.all) return@LaunchedEffect
        News.plan(context)
        NotificationListenerService.requestRebind(listener(context)) // some phones forget the service after an update
        if (Build.VERSION.SDK_INT >= 33 && News.wanted(context)) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    BackHandler(allowed.all && tab != Tab.Videos) { if (styling) styling = false else tab = Tab.Videos }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(say) },
        bottomBar = {
            if (allowed.all) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                Tab.entries.forEach {
                    NavigationBarItem(
                        selected = tab == it, onClick = { tab = it; styling = false },
                        icon = { Icon(painterResource(it.icon), null) }, label = { Text(it.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary, selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = Color.Transparent, unselectedIconColor = soft, unselectedTextColor = soft))
                }
            }
        },
    ) { edges ->
        Box(Modifier.padding(edges).fillMaxSize()) {
            when {
                !allowed.all -> SetupScreen(allowed) { changed++ }
                tab == Tab.Videos -> VideosScreen(work)
                tab == Tab.Live -> LiveScreen(work)
                tab == Tab.Context -> ContextScreen(work)
                styling -> StyleScreen { styling = false }
                else -> SettingsScreen(work, { styling = true }) { changed++ }
            }
        }
    }
}
