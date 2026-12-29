package io.github.razinhan.glosscue

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun SettingRow(name: String, value: String, first: Boolean = false, action: () -> Unit) {
    if (!first) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth().clickable(onClick = action).heightIn(min = 52.dp).padding(16.dp, 10.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(name, style = Type.Body)
        Text(value, Modifier.weight(1f), soft, style = Type.Body, textAlign = androidx.compose.ui.text.style.TextAlign.End, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

@Composable
private fun OnOff(name: String, about: String, on: Boolean, change: (Boolean) -> Unit) =
    Row(Modifier.padding(16.dp, 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = Type.Body)
            Text(about, color = soft, style = Type.Small)
        }
        Switch(on, change)
    }

@Composable
fun SettingsScreen(work: Work, onStyle: () -> Unit, onChange: () -> Unit) {
    val context = LocalContext.current
    var hasKey by remember { mutableStateOf(GeminiKey.exists(context)) }
    var askKey by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    var tell by remember { mutableStateOf(News.wanted(context)) }
    fun web(address: String) { if (!context.open(Intent(Intent.ACTION_VIEW, Uri.parse(address)))) work.tell("I can't open a browser.") }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(14.dp)) {
        Text("Settings", style = Type.Title)
        Card {
            SettingRow("Gemini key", if (hasKey) "Saved on this phone" else "Not added", first = true) { askKey = true }
            val count = Requests.today(context)
            SettingRow("Requests today", "${count.used} of ${if (count.sure) "" else "about "}${count.free}") {
                work.tell("This counts only this phone. When the best model is busy or used up, Glosscue asks another one.")
            }
        }
        Heading("On the video", Modifier.padding(top = 4.dp))
        Card {
            SettingRow("Subtitle style", "Colors, fonts, size", first = true, action = onStyle)
            SettingRow("Put the lines back", "Usual places") {
                Overlay.usualPlaces(context)
                work.tell("Both lines are back in their usual places.")
            }
        }
        Heading("App color", Modifier.padding(top = 4.dp))
        Card { ThemeChoice() }
        Heading("Videos", Modifier.padding(top = 4.dp))
        Card {
            OnOff("${Library.target.name} titles", "Off: titles stay as the uploader wrote them", Library.translatedTitles) { Library.showTranslatedTitles(context, it) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            OnOff("Notifications", "When subs are ready, or a channel you follow has a new video", tell) {
                tell = it
                settings(context).edit().putBoolean("tell", it).apply()
                News.plan(context)
            }
            if (tell && !News.allowed(context)) SettingRow("Android blocks them", "Tap to allow") {
                context.open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }
            if (tell && !context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)) SettingRow("Battery", "Limited, news can be late") {
                context.open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, context.packageUri()))
            }
        }
        Heading("Your data", Modifier.padding(top = 4.dp))
        Card {
            Text("Your key, videos, subs, words and style are only on this phone. Glosscue has no server, no account and no tracking.", Modifier.padding(16.dp, 14.dp), soft, style = Type.Small)
            SettingRow("Delete everything", "") { delete = true }
        }
        Card {
            SettingRow("Guide with pictures", "", first = true) { web(GUIDE) }
            SettingRow("Source code", "GitHub") { web(REPOSITORY) }
            SettingRow("Report a security problem", "") { web("$REPOSITORY/blob/main/SECURITY.md") }
            SettingRow("Version", version(context)) { web("$REPOSITORY/releases") }
        }
        Text("Glosscue is not part of YouTube or Google. Subs made by AI can be wrong.", color = soft, style = Type.Small)
    }
    if (askKey) KeyDialog({ askKey = false }) { hasKey = it; onChange() }
    if (delete) AlertDialog({ delete = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Delete everything?", style = Type.Name) },
        text = { Text("Your key, videos, subs, fixes, words and style are deleted from this phone. This can't be undone.", style = Type.Body) },
        dismissButton = { TextButton({ delete = false }) { Text("Cancel") } },
        confirmButton = {
            TextButton({
                delete = false
                if (Library.videos.any { it.status == "working" }) work.tell("Subs are being made right now. Stop that first, in the notification.")
                else work.run({ onChange() }) { Channels.deleteEverything(context); Library.deleteEverything(context); null }
            }) { Text("Delete everything", color = MaterialTheme.colorScheme.error) }
        })
}

private const val REPOSITORY = "https://github.com/razinHan/glosscue"
private const val GUIDE = "$REPOSITORY/blob/main/docs/guide.md#on-an-android-phone"

private fun version(context: Context) = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

/** The first time you open the app: three steps, each with one button. */
@Composable
fun SetupScreen(allowed: Allowed, onChange: () -> Unit) {
    val context = LocalContext.current
    var key by remember { mutableStateOf(false) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp, 28.dp), Arrangement.spacedBy(26.dp)) {
        Image(painterResource(R.drawable.logo_badge), null, Modifier.size(64.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${Library.target.name} subs on top of YouTube", style = Type.Title)
            Text("For what people say and for the text printed on the video.", color = soft, style = Type.Body)
        }
        Step(1, "Add your free Gemini key", "Google's AI makes the subs. With your own key it costs you nothing, and nobody is in between.", allowed.key) {
            QuietButton("Add the key") { key = true }
        }
        Step(2, "Follow the video's position", "Android calls this notification access. Glosscue never receives your notifications.", allowed.position) {
            QuietButton("Allow") {
                val name = listener(context).flattenToString()
                val one = Intent("android.settings.NOTIFICATION_LISTENER_DETAIL_SETTINGS")
                    .putExtra("android.provider.extra.NOTIFICATION_LISTENER_COMPONENT_NAME", name)
                if (!context.open(one)) context.open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
            Text("Is the switch grey? Open App info, tap the three dots, then Allow restricted settings.", color = soft, style = Type.Small)
            TextButton({ context.open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, context.packageUri())) }) { Text("App info") }
        }
        Step(3, "Show subs over YouTube", "Android calls this display over other apps.", allowed.overlay) {
            QuietButton("Allow") { context.open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, context.packageUri())) }
        }
        TextButton({ context.open(Intent(Intent.ACTION_VIEW, Uri.parse(GUIDE))) }) { Text("Guide with pictures") }
    }
    if (key) KeyDialog({ key = false }) { onChange() }
}

/** Add, change or remove a key. onChange gets true when there is a working key. */
@Composable
fun KeyDialog(onClose: () -> Unit, onChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf("") }
    var adult by remember { mutableStateOf(GeminiKey.exists(context)) }
    var checking by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onClose, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Your Gemini key", style = Type.Name) },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
        confirmButton = {
            TextButton({
                checking = true
                problem = ""
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            Gemini.checkKey(text.trim())
                            GeminiKey.save(context, text.trim())
                        }
                        onClose()
                        onChange(true)
                    } catch (error: Exception) {
                        problem = if (error is Problem) error.message.orEmpty() else "Android could not save the key. Please try again."
                    }
                    checking = false
                }
            }, enabled = text.isNotBlank() && adult && !checking) { Text(if (checking) "Checking" else "Save") }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
                Text("It stays on this phone, locked by Android, and goes only to Google.", style = Type.Small)
                Text("With a free key, Google may use what is sent to improve its products, and people may read it. For lives, that includes the sound of the video.", color = soft, style = Type.Small)
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Key") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                if (problem.isNotEmpty()) Text(problem, color = MaterialTheme.colorScheme.error, style = Type.Small)
                Row(Modifier.fillMaxWidth().clickable { adult = !adult }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(adult, { adult = it })
                    Text("I am 18 or older, and not in the EU, the UK or Switzerland. Google asks for a paid key there.", style = Type.Small)
                }
                TextButton({ context.open(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))) }) { Text("Get a free key from Google") }
                if (GeminiKey.exists(context)) TextButton({ GeminiKey.forget(context); onClose(); onChange(false) }) {
                    Text("Remove the saved key", color = MaterialTheme.colorScheme.error)
                }
            }
        })
}

@Composable
private fun Step(number: Int, title: String, about: String, done: Boolean, action: @Composable () -> Unit) =
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        val colors = MaterialTheme.colorScheme
        Surface(Modifier.size(36.dp), CircleShape, if (done) colors.primary else colors.surfaceContainerHighest) {
            Box(contentAlignment = Alignment.Center) {
                Text(if (done) "✓" else "$number", style = Type.Name, color = if (done) colors.onPrimary else colors.onSurface)
            }
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            Text(title, Modifier.padding(top = 5.dp), style = Type.Name)
            Text(if (done) "Done" else about, color = if (done) colors.primary else soft, style = Type.Small)
            if (!done) action()
        }
    }
