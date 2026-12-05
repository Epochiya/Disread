package com.epochiya.reader

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------------------------------------------------------------- Discord-style building blocks

/** A rounded group of rows, like Discord's settings cards. */
@Composable
fun Group(title: String? = null, footer: String? = null, content: @Composable ColumnScope.() -> Unit) {
    if (title != null) Text(title, color = C.muted, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp))
    else Spacer(Modifier.height(20.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.side)) { content() }
    if (footer != null) Text(footer, color = C.muted, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp, end = 4.dp))
}

@Composable
fun GroupDivider() = HorizontalDivider(color = C.divider.copy(alpha = 0.6f), modifier = Modifier.padding(start = 16.dp))

@Composable
fun NavRow(label: String, value: String? = null, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, tint = C.text, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) {
            Text(label, color = C.white, fontSize = 16.sp)
            if (value != null) Text(value, color = C.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Filled.ChevronRight, null, tint = C.muted)
    }
}

@Composable
fun ToggleRow(label: String, value: Boolean, hint: String? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, color = C.white, fontSize = 16.sp)
            if (hint != null) Text(hint, color = C.muted, fontSize = 13.sp)
        }
        Switch(
            value, onChange,
            thumbContent = if (Store.onOffIcons) ({ Icon(if (value) Icons.Filled.Check else Icons.Filled.Close, null, Modifier.size(14.dp)) }) else null,
            colors = SwitchDefaults.colors(checkedTrackColor = C.blurple, checkedThumbColor = Color.White, uncheckedThumbColor = Color.White, uncheckedTrackColor = C.rail, uncheckedBorderColor = C.divider),
        )
    }
}

@Composable
fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = C.white, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Box(
            Modifier.size(24.dp).clip(CircleShape).then(
                if (selected) Modifier.background(C.blurple) else Modifier.border(2.dp, C.muted, CircleShape)
            ),
            contentAlignment = Alignment.Center,
        ) { if (selected) Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White)) }
    }
}

/** "Zoom level 125%" card: − slider + and Reset to default. */
@Composable
fun SliderCard(label: String, value: Float, range: ClosedFloatingPointRange<Float>, step: Float, default: Float, onChange: (Float) -> Unit) {
    Column(Modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = C.white, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("${(value * 100).toInt()}%", color = C.muted, fontSize = 15.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ onChange((value - step).coerceIn(range)) }) { Icon(Icons.Filled.RemoveCircle, "Less", tint = C.muted) }
            Slider(
                value, { onChange((Math.round(it / step) * step).coerceIn(range)) }, valueRange = range, modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = C.blurple, activeTrackColor = C.blurple, inactiveTrackColor = C.rail),
            )
            IconButton({ onChange((value + step).coerceIn(range)) }) { Icon(Icons.Filled.AddCircle, "More", tint = C.muted) }
        }
        OutlinedButton(
            { onChange(default) }, enabled = value != default, modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp), border = androidx.compose.foundation.BorderStroke(1.dp, C.divider),
        ) { Text("Reset to default", color = if (value != default) C.white else C.muted) }
    }
}

@Composable
private fun SubPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(C.bg)) {
        TopBar(title, onBack = onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp), content = content)
    }
}

// ---------------------------------------------------------------- the You tab

@Composable
fun SettingsScreen(onBack: (() -> Unit)?, onImport: () -> Unit, pickIndex: () -> Unit) {
    var page by rememberSaveable { mutableStateOf("main") }
    AnimatedContent(
        page,
        transitionSpec = {
            if (Store.noMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            else if (targetState != "main") (slideInHorizontally(tween(250)) { it } + fadeIn()) togetherWith (slideOutHorizontally(tween(250)) { -it / 4 } + fadeOut())
            else (slideInHorizontally(tween(250)) { -it / 4 } + fadeIn()) togetherWith (slideOutHorizontally(tween(250)) { it } + fadeOut())
        },
        label = "settings",
    ) { p ->
        val back = { page = "main" }
        when (p) {
            "account" -> AccountPage(back)
            "appearance" -> AppearancePage(back)
            "theme" -> ThemePage { page = "appearance" }
            "accessibility" -> AccessibilityPage(back)
            "privacy" -> PrivacyPage(back)
            "data" -> DataPage(back, onImport, pickIndex)
            else -> MainSettings { page = it }
        }
    }
}

@Composable
private fun MainSettings(open: (String) -> Unit) {
    Column(Modifier.fillMaxSize().background(C.bg).verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(140.dp)) {
            Box(Modifier.fillMaxWidth().height(96.dp).background(C.forName(Store.name)))
            Box(Modifier.align(Alignment.BottomStart).padding(start = 16.dp).size(84.dp).clip(CircleShape).background(C.bg).padding(6.dp)) {
                Avatar(Store.name, 72.dp, Store.avatar)
            }
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(Store.name, color = C.white, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("${"%,d".format(Store.channels.sumOf { it.count })} messages archived", color = C.muted, fontSize = 13.sp)
            Group("Profile") {
                NavRow("Switch Profiles", Store.profiles.firstOrNull { it.id == Store.profileId }?.label, Icons.Filled.SwitchAccount) { Store.showSwitcher = true }
                GroupDivider()
                NavRow("Account", "Display name and avatar", Icons.Filled.Person) { open("account") }
            }
            Group("App Settings") {
                NavRow("Appearance", Store.active.label, Icons.Filled.Palette) { open("appearance") }
                GroupDivider()
                NavRow("Accessibility", null, Icons.Filled.Accessibility) { open("accessibility") }
                GroupDivider()
                NavRow("Privacy & App Lock", if (Store.lockMode == "off") "Off" else if (Store.lockMode == "bio") "PIN + fingerprint" else "PIN", Icons.Filled.Lock) { open("privacy") }
            }
            Group("Data") {
                NavRow("Imports, Indexes & Photos", "${Store.channels.size} chats · ${Store.indexes.size} indexes", Icons.Filled.Storage) { open("data") }
            }
            Text(
                "Disread has no internet permission. Everything stays on this phone.",
                color = C.muted, fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
            )
        }
    }
}

@Composable
private fun AccountPage(onBack: () -> Unit) {
    val pickAvatar = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) Store.updateAvatar(uri) }
    var name by remember { mutableStateOf(Store.name) }
    SubPage("Account", onBack) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clickable { pickAvatar.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Avatar(Store.name, 72.dp, Store.avatar)
            }
            Spacer(Modifier.width(16.dp))
            OutlinedTextField(name, { name = it; if (it.isNotBlank()) Store.updateName(it.trim()) }, label = { Text("Display name") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Group(footer = "The export doesn't include your own name or picture, so set them here.") {
            NavRow("Choose avatar", null, Icons.Filled.Image) { pickAvatar.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            if (Store.avatar != null) { GroupDivider(); NavRow("Remove avatar", null, Icons.Filled.Delete) { Store.updateAvatar(null) } }
        }
    }
}

@Composable
private fun AppearancePage(onBack: () -> Unit) {
    var themePage by remember { mutableStateOf(false) }
    if (themePage) { ThemePage { themePage = false }; return }
    SubPage("Appearance", onBack) {
        Group("Layout") {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LayoutOption("tabs", "Tabs", "Recommended", "Servers · Messages · Attachments · You. Chats open full screen.", Store.tabsLayout) { Store.changeLayout("tabs") }
                LayoutOption("classic", "Classic panels", null, "Server rail and DMs side by side, swipe the chat to show panels.", !Store.tabsLayout) { Store.changeLayout("classic") }
            }
        }
        Group("Theme") {
            ToggleRow("Same as Device Theme", Store.followSystem, "Match your device's light or dark mode.") { Store.changeFollowSystem(it) }
            GroupDivider()
            NavRow("Theme", Store.palette.label) { themePage = true }
        }
        Group("Zoom level", "Makes everything bigger or smaller.") {
            SliderCard("Zoom level", Store.zoom, 0.75f..1.5f, 0.05f, 1f) { Store.changeZoom(it) }
            GroupDivider()
            ToggleRow("Classic chat text size", Store.classicText, "Uses a slightly smaller font size for chat text.") { Store.changeClassicText(it) }
        }
        Group("Messages") {
            ToggleRow("24-hour time", Store.use24h) { Store.update24h(it) }
            GroupDivider()
            ToggleRow("Compact message layout", Store.compact) { Store.updateCompact(it) }
        }
        Group("DM List Message Previews") {
            RadioRow("All Messages", Store.previews) { Store.changePreviews(true) }
            GroupDivider()
            RadioRow("None", !Store.previews) { Store.changePreviews(false) }
        }
    }
}

@Composable
private fun ThemePage(onBack: () -> Unit) {
    SubPage("App Theme", onBack) {
        Spacer(Modifier.height(12.dp))
        // live preview of the DM list in the selected theme
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(C.side).padding(16.dp)) {
            Text("Messages", color = C.white, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Store.channels.filter { it.kind != "guild" }.take(4).forEach { c ->
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(c.name, 40.dp)
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Row { Text(c.name, color = C.white, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1); Text(Fmt.ago(c.last), color = C.muted, fontSize = 12.sp) }
                        Text(c.preview ?: "", color = C.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Themes.forEach { p ->
                val sel = Store.palette.key == p.key
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(64.dp, 88.dp).clip(RoundedCornerShape(14.dp))
                            .border(3.dp, if (sel) C.blurple else Color.Transparent, RoundedCornerShape(14.dp)).padding(5.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(p.rail, p.bg, p.selected)))
                            .clickable { Store.updateTheme(p) },
                    )
                    Text(p.label, color = if (sel) C.white else C.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        if (Store.followSystem) Text(
            "Same as Device Theme is on: in light mode Disread uses Light.", color = C.muted, fontSize = 13.sp,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}

@Composable
private fun AccessibilityPage(onBack: () -> Unit) {
    SubPage("Accessibility", onBack) {
        Group(footer = "Adjust the contrast between foreground and background colors.") {
            SliderCard("Contrast", Store.contrast, 0.5f..1.5f, 0.05f, 1f) { Store.changeContrast(it) }
        }
        Group(footer = "Reduce the saturation of colors within the app, for those with color sensitivities.") {
            SliderCard("Saturation", Store.saturation, 0f..1f, 0.05f, 1f) { Store.changeSaturation(it) }
        }
        if (android.os.Build.VERSION.SDK_INT < 31) Text("Contrast and saturation need Android 12 or newer.", color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        Group(footer = "Make links stand out more by underlining them.") {
            ToggleRow("Always underline links", Store.underlineLinks) { Store.changeUnderlineLinks(it) }
        }
        Group(footer = "On/off toggles will have icons.") {
            ToggleRow("Show on/off indicators", Store.onOffIcons) { Store.changeOnOffIcons(it) }
        }
        Group("Reduced Motion", "Reduce the amount and intensity of animations, like panel slides.") {
            ToggleRow("Reduced Motion", Store.reducedMotion) { Store.changeReducedMotion(it) }
            GroupDivider()
            ToggleRow("Sync with Device Settings", Store.syncMotion) { Store.changeSyncMotion(it) }
        }
    }
}

@Composable
private fun PrivacyPage(onBack: () -> Unit) {
    var settingPin by remember { mutableStateOf<String?>(null) }   // mode to set after the PIN is chosen
    val ctx = LocalContext.current
    val canBio = remember { biometricAvailable(ctx) }
    SubPage("Privacy & App Lock", onBack) {
        Group("Screenshots", "When blocked, screenshots and screen recordings of Disread come out black, and the app is blank in the recent apps screen.") {
            ToggleRow("Block screenshots", Store.blockShots, "Also hides Disread in recent apps") { Store.changeBlockShots(it) }
        }
        Group("App Lock", "Locks Disread when it opens and when you come back to it.") {
            RadioRow("Off", Store.lockMode == "off") { Store.disableLock() }
            GroupDivider()
            RadioRow("PIN", Store.lockMode == "pin") { if (Store.hasPin()) Store.changeLockMode("pin") else settingPin = "pin" }
            if (canBio) {
                GroupDivider()
                RadioRow("PIN + fingerprint", Store.lockMode == "bio") { if (Store.hasPin()) Store.changeLockMode("bio") else settingPin = "bio" }
            }
        }
        if (!canBio) Text("Fingerprint isn't set up on this phone.", color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        if (Store.lockMode != "off") {
            Group("Lock again after leaving for") {
                listOf(0L to "Immediately", 60_000L to "1 minute", 300_000L to "5 minutes", 1_800_000L to "30 minutes", -1L to "Only after closing the app").forEachIndexed { i, (ms, label) ->
                    if (i > 0) GroupDivider()
                    RadioRow(label, Store.lockAfter == ms) { Store.changeLockAfter(ms) }
                }
            }
            Group {
                NavRow("Change PIN", null, Icons.Filled.Password) { settingPin = Store.lockMode }
            }
        }
    }
    settingPin?.let { mode -> SetPinDialog(onDone = { pin -> if (pin != null) Store.setPin(pin, mode); settingPin = null }) }
}

@Composable
private fun DataPage(onBack: () -> Unit, onImport: () -> Unit, pickIndex: () -> Unit) {
    val ctx = LocalContext.current
    var updatingIndex by remember { mutableStateOf<Long?>(null) }
    val updateIndex = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val id = updatingIndex; if (uri != null && id != null) Store.replaceIndex(id, uri); updatingIndex = null
    }
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: Exception) {}
            Store.updatePhotoTree(uri)
        }
    }
    var confirmWipe by remember { mutableStateOf(false) }
    SubPage("Data", onBack) {
        Group("Import") {
            NavRow("Import messages", "${"%,d".format(Store.channels.sumOf { it.count })} messages in ${Store.channels.size} chats", Icons.Filled.Add, onImport)
        }
        Group("Name Indexes", "Each index.json maps conversations to names. All of them are used for matching. Tap ↻ to update one with a newer file.") {
            if (Store.indexes.isEmpty()) Text("No index added", color = C.muted, modifier = Modifier.padding(16.dp))
            Store.indexes.forEachIndexed { i, ix ->
                if (i > 0) GroupDivider()
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(ix.label, color = C.white, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${"%,d".format(ix.count)} names", color = C.muted, fontSize = 12.sp)
                    }
                    IconButton({ updatingIndex = ix.id; updateIndex.launch(arrayOf("application/json", "text/plain", "*/*")) }) { Icon(Icons.Filled.Refresh, "Update", tint = C.muted) }
                    IconButton({ Store.removeIndex(ix.id) }) { Icon(Icons.Filled.Close, "Remove", tint = C.muted) }
                }
            }
            GroupDivider()
            NavRow("Add index.json or user.json", "user.json (Account folder) adds display names · ${Store.friends} friends", Icons.Filled.ListAlt, pickIndex)
        }
        Group("Photos", "Pick the folder with photos you sent. Attachments with a matching filename show inline.") {
            val tree = Store.photoTree
            NavRow(
                if (tree == null) "Choose photo folder" else "Change photo folder",
                when { tree == null -> "No folder chosen"; Store.photosIndexing -> "Scanning…"; else -> "${"%,d".format(Store.photos.size)} photos found" },
                Icons.Filled.PhotoLibrary,
            ) { Store.browsePhotos = true; Store.browsing = true }
            if (tree != null) { GroupDivider(); NavRow("Stop using this folder", tree.removePrefix("file:"), Icons.Filled.FolderOff) { Store.updatePhotoTree(null) } }
        }
        Group {
            Row(Modifier.fillMaxWidth().clickable { confirmWipe = true }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Delete, null, tint = C.red); Spacer(Modifier.width(14.dp))
                Text("Delete imported data", color = C.red, fontSize = 16.sp)
            }
        }
    }
    if (confirmWipe) AlertDialog(
        onDismissRequest = { confirmWipe = false }, containerColor = C.bg,
        title = { Text("Delete everything?", color = C.white) },
        text = { Text("All imported chats in this profile are removed from this app. Your export files aren't touched.", color = C.text) },
        confirmButton = { TextButton({ Store.wipe(); confirmWipe = false }) { Text("Delete", color = C.red) } },
        dismissButton = { TextButton({ confirmWipe = false }) { Text("Cancel") } },
    )
}

// ---------------------------------------------------------------- PIN pad, lock screen

@Composable
fun PinPad(entered: Int, length: Int, error: Boolean, onDigit: (Char) -> Unit, onDelete: () -> Unit, extra: (@Composable () -> Unit)? = null) {
    val shake = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(error) {
        if (error) for (x in listOf(18f, -16f, 12f, -8f, 4f, 0f)) shake.animateTo(x, tween(45))
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.graphicsLayerTranslate(shake.value), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(length) { i ->
                Box(Modifier.size(14.dp).clip(CircleShape).then(
                    if (i < entered) Modifier.background(if (error) C.red else C.blurple) else Modifier.border(2.dp, C.muted, CircleShape)
                ))
            }
        }
        Spacer(Modifier.height(36.dp))
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "x", "0", "<")
        keys.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                row.forEach { k ->
                    Box(
                        Modifier.size(72.dp).clip(CircleShape).background(if (k == "x" || k == "<") Color.Transparent else C.side)
                            .clickable(enabled = k != "x" || extra != null) { when (k) { "<" -> onDelete(); "x" -> {}; else -> onDigit(k[0]) } },
                        contentAlignment = Alignment.Center,
                    ) {
                        when (k) {
                            "<" -> Icon(Icons.Filled.Backspace, "Delete", tint = C.text)
                            "x" -> extra?.invoke()
                            else -> Text(k, color = C.white, fontSize = 26.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.graphicsLayerTranslate(x: Float) = this.graphicsLayer { translationX = x }

@Composable
private fun SetPinDialog(onDone: (String?) -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var len by remember { mutableStateOf(4) }
    androidx.compose.ui.window.Dialog(onDismissRequest = { onDone(null) }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(C.bg).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(if (first == null) "Choose a PIN" else "Enter it again", color = C.white, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(if (error) "PINs didn't match. Try again." else "You'll need it to open Disread.", color = if (error) C.red else C.muted, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp))
            if (first == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 20.dp)) {
                listOf(4, 6).forEach { n -> FilterChip(len == n, { len = n; pin = "" }, label = { Text("$n digits") }) }
            } else Spacer(Modifier.height(52.dp))
            PinPad(pin.length, len, error, onDigit = { d ->
                error = false
                if (pin.length < len) pin += d
                if (pin.length == len) {
                    val f = first
                    if (f == null) { first = pin; pin = "" }
                    else if (f == pin) onDone(pin)
                    else { error = true; first = null; pin = "" }
                }
            }, onDelete = { pin = pin.dropLast(1) })
            TextButton({ onDone(null) }, Modifier.padding(top = 16.dp)) { Text("Cancel", color = C.muted) }
        }
    }
}

@Composable
fun LockScreen(onBio: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val bio = Store.lockMode == "bio"
    LaunchedEffect(Unit) { if (bio) onBio() }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Store.lockoutUntil) { while (System.currentTimeMillis() < Store.lockoutUntil) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(500) }; now = System.currentTimeMillis() }
    val waitSec = ((Store.lockoutUntil - now) / 1000).coerceAtLeast(0)
    Column(Modifier.fillMaxSize().background(C.bg).systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Avatar(Store.name, 72.dp, Store.avatar)
        Spacer(Modifier.height(16.dp))
        Text("Disread is locked", color = C.white, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(
            when { waitSec > 0 -> "Too many tries. Wait ${waitSec}s"; error -> "Wrong PIN"; else -> "Enter your PIN" },
            color = if (error || waitSec > 0) C.red else C.muted, modifier = Modifier.padding(top = 6.dp, bottom = 32.dp),
        )
        PinPad(pin.length, Store.pinLength, error, onDigit = { d ->
            if (waitSec > 0) return@PinPad
            if (error) { error = false; pin = "" }
            if (pin.length < Store.pinLength) pin += d
            if (pin.length == Store.pinLength) { if (Store.checkPin(pin)) Store.locked = false else error = true }
        }, onDelete = { error = false; pin = pin.dropLast(1) }, extra = if (bio) ({
            IconButton(onBio) { Icon(Icons.Filled.Fingerprint, "Use fingerprint", tint = C.blurple, modifier = Modifier.size(34.dp)) }
        }) else null)
    }
}

fun biometricAvailable(ctx: android.content.Context): Boolean =
    androidx.biometric.BiometricManager.from(ctx).canAuthenticate(
        androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
    ) == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
