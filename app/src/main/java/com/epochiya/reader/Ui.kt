@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.epochiya.reader

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.togetherWith
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class Palette(
    val key: String, val label: String, val light: Boolean,
    val bg: Color, val side: Color, val rail: Color, val text: Color, val white: Color,
    val muted: Color, val divider: Color, val selected: Color, val input: Color,
)

val Themes = listOf(
    Palette("dark", "Dark", false, Color(0xFF313338), Color(0xFF2B2D31), Color(0xFF1E1F22), Color(0xFFDBDEE1), Color(0xFFF2F3F5), Color(0xFF949BA4), Color(0xFF3F4147), Color(0xFF404249), Color(0xFF383A40)),
    Palette("ash", "Ash", false, Color(0xFF323339), Color(0xFF26272C), Color(0xFF1A1A1E), Color(0xFFDCDDE0), Color(0xFFF2F3F5), Color(0xFF9597A0), Color(0xFF3C3D44), Color(0xFF41424A), Color(0xFF393A41)),
    Palette("onyx", "Onyx", false, Color(0xFF070709), Color(0xFF0F1012), Color(0xFF000000), Color(0xFFDCDEE1), Color(0xFFFFFFFF), Color(0xFF8C8F98), Color(0xFF1F2024), Color(0xFF26272B), Color(0xFF16171A)),
    Palette("light", "Light", true, Color(0xFFFFFFFF), Color(0xFFF2F3F5), Color(0xFFE3E5E8), Color(0xFF313338), Color(0xFF060607), Color(0xFF5C5E66), Color(0xFFE1E2E4), Color(0xFFD7D9DC), Color(0xFFEBEDEF)),
)

/** Colors follow the chosen theme; reading them inside composables recomposes on change. */
object C {
    private val p get() = Store.palette
    val bg get() = p.bg
    val side get() = p.side
    val rail get() = p.rail
    val text get() = p.text
    val white get() = p.white
    val muted get() = p.muted
    val divider get() = p.divider
    val selected get() = p.selected
    val input get() = p.input
    val blurple = Color(0xFF5865F2)
    val link get() = if (p.light) Color(0xFF006CE7) else Color(0xFF00A8FC)
    val green = Color(0xFF23A55A)
    val red = Color(0xFFDA373C)
    private val avatarColors = listOf(0xFF5865F2, 0xFF757E8A, 0xFF3BA55C, 0xFFFAA61A, 0xFFED4245, 0xFFEB459E).map { Color(it) }
    fun forName(s: String) = avatarColors[(s.hashCode() and 0x7fffffff) % avatarColors.size]
}

@Composable
fun ReaderTheme(content: @Composable () -> Unit) {
    val base = if (Store.palette.light) lightColorScheme() else darkColorScheme()
    MaterialTheme(
        colorScheme = base.copy(
            primary = C.blurple, onPrimary = Color.White, background = C.bg, onBackground = C.text,
            surface = C.side, onSurface = C.text, surfaceVariant = C.rail, onSurfaceVariant = C.muted,
            surfaceContainer = C.side, surfaceContainerLow = C.side, surfaceContainerHigh = C.side,
            surfaceContainerHighest = C.rail, outline = C.divider, error = C.red,
            secondaryContainer = C.selected, onSecondaryContainer = C.white,
        ),
        content = content,
    )
}

// ---------------------------------------------------------------- root

private fun depth(s: String) = when (s) { "chat" -> 1; "search" -> 2; else -> 0 }

@Composable
fun App() {
    // Reopen the chat you were reading when the app was closed.
    var screen by rememberSaveable { mutableStateOf(if (Store.lastChat != null) "chat" else "home") }
    var tab by rememberSaveable { mutableStateOf("home") }   // home | media | settings (bottom bar)
    var chat by rememberSaveable { mutableStateOf(Store.lastChat) }
    var jump by rememberSaveable { mutableStateOf<Long?>(null) }
    var searchFromChat by rememberSaveable { mutableStateOf(false) }
    var chatFrom by rememberSaveable { mutableStateOf<String?>(null) }   // "search" when opened from results
    val search = rememberSaveable(saver = SearchState.Saver) { SearchState() }
    var importMenu by remember { mutableStateOf(false) }
    var addConvo by remember { mutableStateOf(false) }
    val indexPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) Store.importIndex(uri) }
    val pickIndex = { indexPicker.launch(arrayOf("application/json", "text/plain", "*/*")) }

    val files = rememberLauncherForActivityResultCompat()
    val folder = rememberFolderLauncher()
    val pickFiles = { files.launch(arrayOf("*/*")) }
    val pickFolder = { folder.launch(null) }

    fun openChat(id: String, at: Long?) { chat = id; jump = at; screen = "chat"; Store.rememberChat(id) }
    fun closeChat() {
        if (chatFrom == "search") { chatFrom = null; screen = "search" } else screen = tab
        Store.rememberChat(null)
    }
    fun goTab(t: String) { tab = t; screen = t }

    androidx.activity.compose.BackHandler(enabled = screen != "home") {
        when {
            screen == "search" && searchFromChat && chat != null -> screen = "chat"
            screen == "search" -> screen = tab
            screen == "chat" -> closeChat()
            else -> goTab("home")
        }
    }

    Column(Modifier.fillMaxSize().background(C.rail).systemBarsPadding().imePadding()) {
        val needIndex = Store.loaded && Store.indexes.isEmpty() && Store.channels.isEmpty() && !Store.skipIndex
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (needIndex) Onboarding(pickIndex, pickFiles)
            else androidx.compose.animation.AnimatedContent(
                targetState = screen,
                transitionSpec = {
                    val d = depth(targetState) - depth(initialState)
                    val spec = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(280, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                    val fade = androidx.compose.animation.core.tween<Float>(220)
                    when {
                        d > 0 -> (androidx.compose.animation.slideInHorizontally(spec) { it } + androidx.compose.animation.fadeIn(fade)) togetherWith
                            (androidx.compose.animation.slideOutHorizontally(spec) { -it / 4 } + androidx.compose.animation.fadeOut(fade))
                        d < 0 -> (androidx.compose.animation.slideInHorizontally(spec) { -it / 4 } + androidx.compose.animation.fadeIn(fade)) togetherWith
                            (androidx.compose.animation.slideOutHorizontally(spec) { it } + androidx.compose.animation.fadeOut(fade))
                        else -> androidx.compose.animation.fadeIn(fade) togetherWith androidx.compose.animation.fadeOut(fade)
                    }
                },
                label = "screens",
            ) { s ->
                when (s) {
                    "chat" -> chat?.let { id ->
                        ChatScreen(
                            id, jump,
                            onJumpHandled = { jump = null },
                            onBack = { closeChat() },
                            onSearch = { searchFromChat = true; chatFrom = null; search.reset(); screen = "search" },
                        )
                    } ?: Box(Modifier.fillMaxSize().background(C.bg))
                    "search" -> SearchScreen(
                        scopeId = if (searchFromChat) chat else null,
                        onBack = { screen = if (searchFromChat && chat != null) "chat" else tab },
                        onOpen = { ch, id -> openChat(ch, id); chatFrom = "search" },
                        state = search,
                    )
                    "media" -> MediaScreen(onBack = { goTab("home") }, onOpen = { ch, id -> openChat(ch, id) })
                    "settings" -> SettingsScreen(onBack = { goTab("home") }, onImport = { importMenu = true }, pickIndex = pickIndex)
                    else -> Home(
                        onOpen = { openChat(it, null); chatFrom = null },
                        onSearch = { searchFromChat = false; search.reset(); screen = "search" },
                        onSettings = { goTab("settings") },
                        onImport = { importMenu = true },
                        onAddConvo = { addConvo = true }, onMedia = { goTab("media") }, pickFiles = pickFiles, pickFolder = pickFolder,
                    )
                }
            }
            Store.importStatus?.let { ImportOverlay(it) }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = !needIndex && depth(screen) == 0,
            enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut(),
        ) { BottomBar(screen) { goTab(it) } }
    }

    if (importMenu) {
        AlertDialog(
            onDismissRequest = { importMenu = false },
            containerColor = C.bg,
            title = { Text("Import messages", color = C.white) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton("Conversation (channel.json + messages.json)", Icons.Filled.Forum) { importMenu = false; addConvo = true }
                    BigButton("Whole data package ZIP", Icons.Filled.Description, color = C.side) { importMenu = false; pickFiles() }
                    BigButton("Whole Messages folder", Icons.Filled.Folder, color = C.side) { importMenu = false; pickFolder() }
                    BigButton("Another index.json", Icons.Filled.ListAlt, color = C.side) { importMenu = false; pickIndex() }
                    Text("Importing a chat again replaces its old copy.", color = C.muted, fontSize = 13.sp)
                }
            },
            confirmButton = { TextButton({ importMenu = false }) { Text("Cancel") } },
        )
    }
    if (addConvo) AddConversationDialog { addConvo = false }
    Store.importReport?.let { r ->
        AlertDialog(
            onDismissRequest = { Store.importReport = null },
            containerColor = C.bg,
            title = { Text("Import report", color = C.white) },
            text = { Text(r, color = C.text) },
            confirmButton = { TextButton({ Store.importReport = null }) { Text("OK") } },
        )
    }
}

@Composable
private fun BottomBar(current: String, onPick: (String) -> Unit) {
    Column(Modifier.background(C.rail)) {
        HorizontalDivider(color = C.divider.copy(alpha = 0.5f))
        Row(Modifier.fillMaxWidth().height(60.dp)) {
            BottomItem("home", "Home", Icons.Filled.Forum, current, onPick)
            BottomItem("media", "Media", Icons.Filled.PhotoLibrary, current, onPick)
            BottomItem("settings", "You", null, current, onPick)
        }
    }
}

@Composable
private fun RowScope.BottomItem(key: String, label: String, icon: ImageVector?, current: String, onPick: (String) -> Unit) {
    val sel = current == key
    val tint by androidx.compose.animation.animateColorAsState(if (sel) C.white else C.muted, label = "tint")
    val scale by androidx.compose.animation.core.animateFloatAsState(if (sel) 1.08f else 1f, label = "scale")
    Column(
        Modifier.weight(1f).fillMaxHeight()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onPick(key) },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
            if (icon != null) Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
            else Box(
                Modifier.size(26.dp).clip(CircleShape)
                    .border(2.dp, if (sel) C.white else Color.Transparent, CircleShape)
            ) { Avatar(Store.name, 26.dp, Store.avatar) }
        }
        Spacer(Modifier.height(3.dp))
        Text(label, color = tint, fontSize = 11.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun Onboarding(pickIndex: () -> Unit, pickFiles: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(C.bg).verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(88.dp).clip(RoundedCornerShape(28.dp)).background(C.blurple), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Forum, null, tint = Color.White, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text("Welcome to Reader", color = C.white, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "First, choose index.json from the Messages folder of your Discord data package. " +
                "It holds the names of your DMs and channels, so each conversation you add gets its real name.",
            color = C.muted, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        BigButton("Choose index.json", Icons.Filled.ListAlt, onClick = pickIndex)
        Spacer(Modifier.height(10.dp))
        BigButton("I have the whole ZIP instead", Icons.Filled.Description, color = C.side, onClick = pickFiles)
        Spacer(Modifier.height(16.dp))
        TextButton({ Store.skipIndexStep() }) { Text("Skip for now", color = C.muted) }
    }
}

@Composable
private fun AddConversationDialog(onDone: () -> Unit) {
    val ctx = LocalContext.current
    var channel by remember { mutableStateOf<Uri?>(null) }
    var messages by remember { mutableStateOf<Uri?>(null) }
    val pickChannel = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { if (it != null) channel = it }
    val pickMessages = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { if (it != null) messages = it }
    val types = arrayOf("application/json", "text/csv", "text/comma-separated-values", "text/plain", "*/*")
    fun label(u: Uri?) = u?.let { uri ->
        ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    } ?: "picked"

    AlertDialog(
        onDismissRequest = onDone,
        containerColor = C.bg,
        title = { Text("Add conversation", color = C.white) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Open the conversation's folder (like c1234…) and pick its two files.", color = C.muted, fontSize = 13.sp)
                StepButton("1. channel.json", channel?.let { label(it) }) { pickChannel.launch(types) }
                StepButton("2. messages.json", messages?.let { label(it) }) { pickMessages.launch(types) }
                val hint = if (Store.indexes.isEmpty()) "No index.json added yet, so the DM may show as Unknown user. Add one in Settings."
                else "The name comes from your index.json (${Store.indexes.size} loaded)."
                Text(hint, color = C.muted, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton({ messages?.let { Store.importPair(channel, it) }; onDone() }, enabled = messages != null) { Text("Import") }
        },
        dismissButton = { TextButton(onDone) { Text("Cancel") } },
    )
}

@Composable
private fun StepButton(title: String, picked: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(C.side).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (picked != null) Icons.Filled.CheckCircle else Icons.Filled.UploadFile, null,
            tint = if (picked != null) C.green else C.muted,
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = C.white, fontWeight = FontWeight.Medium)
            Text(picked ?: "Tap to choose", color = C.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun rememberLauncherForActivityResultCompat() =
    androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) Store.importFiles(uris) }

@Composable
private fun rememberFolderLauncher() =
    androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
    ) { uri -> if (uri != null) Store.importTree(uri) }

@Composable
private fun ImportOverlay(status: String) {
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.clip(RoundedCornerShape(12.dp)).background(C.bg).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator(color = C.blurple)
            Spacer(Modifier.height(16.dp))
            Text(status, color = C.white)
            Text("Keep the app open", color = C.muted, fontSize = 12.sp)
        }
    }
}

// ---------------------------------------------------------------- shared bits

@Composable
fun Avatar(name: String, size: Dp, image: ImageBitmap? = null) {
    if (image != null) {
        Image(image, null, Modifier.size(size).clip(CircleShape), contentScale = ContentScale.Crop)
    } else {
        Box(Modifier.size(size).clip(CircleShape).background(C.forName(name)), contentAlignment = Alignment.Center) {
            Text(
                name.trim().firstOrNull()?.uppercase() ?: "?",
                color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.42f).sp,
            )
        }
    }
}

@Composable
private fun BigButton(label: String, icon: ImageVector, color: Color = C.blurple, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(color).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White)
        Spacer(Modifier.width(12.dp))
        Text(label, color = Color.White, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun TopBar(title: String, prefix: String? = null, onBack: (() -> Unit)?, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Column(Modifier.background(C.bg)) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.muted) }
            else Spacer(Modifier.width(12.dp))
            if (prefix != null) Text(prefix, color = C.muted, fontSize = 22.sp, modifier = Modifier.padding(end = 6.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = C.white, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, color = C.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            actions()
        }
        HorizontalDivider(color = C.rail, thickness = 1.dp)
    }
}

// ---------------------------------------------------------------- home / sidebar

@Composable
private fun Home(
    onOpen: (String) -> Unit, onSearch: () -> Unit, onSettings: () -> Unit, onImport: () -> Unit,
    onAddConvo: () -> Unit, onMedia: () -> Unit, pickFiles: () -> Unit, pickFolder: () -> Unit,
) {
    val chans = Store.channels
    if (Store.loaded && chans.isEmpty()) { EmptyState(onAddConvo, pickFiles, pickFolder, onSettings); return }

    var guild by rememberSaveable { mutableStateOf(Store.lastGuild) }
    val guilds = remember(chans) { chans.filter { it.kind == "guild" }.groupBy { it.guild ?: "Unknown server" } }
    val names = remember(guilds) { guilds.keys.sortedBy { it.lowercase() } }
    if (guild != null && guild !in guilds) guild = null
    val ctx = LocalContext.current

    Row(Modifier.fillMaxSize()) {
        // server rail
        Column(
            Modifier.width(72.dp).fillMaxHeight().background(C.rail).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RailItem(guild == null, C.blurple, onClick = { guild = null; Store.rememberGuild(null) }) {
                Icon(Icons.Filled.Forum, "Direct Messages", tint = Color.White)
            }
            HorizontalDivider(Modifier.width(32.dp).padding(vertical = 2.dp), color = C.divider, thickness = 2.dp)
            names.forEach { g ->
                RailItem(guild == g, C.forName(g), onClick = { guild = g; Store.rememberGuild(g) }) {
                    Text(initials(g), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
            }
            RailItem(false, C.side, onClick = onImport) { Icon(Icons.Filled.Add, "Import", tint = C.green) }
        }
        // channel panel
        Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(topStart = 12.dp)).background(C.side)) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    guild ?: "Direct Messages", color = C.white, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                IconButton(onAddConvo) { Icon(Icons.Filled.AddComment, "Add conversation", tint = C.muted) }
            }
            Row(
                Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(C.rail)
                    .clickable(onClick = onSearch).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, null, tint = C.muted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Search all messages", color = C.muted, fontSize = 14.sp)
            }
            Spacer(Modifier.height(8.dp))
          androidx.compose.animation.Crossfade(targetState = guild, animationSpec = androidx.compose.animation.core.tween(200), label = "guild") { g ->
            val list = if (g == null) chans.filter { it.kind != "guild" }
            else guilds[g].orEmpty().sortedBy { it.name.lowercase() }
            if (g == null && list.isEmpty()) {
                Text("No direct messages. Pick a server on the left.", color = C.muted, modifier = Modifier.padding(16.dp))
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 16.dp)) {
                if (g != null) item {
                    Text(
                        "TEXT CHANNELS", color = C.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 4.dp),
                    )
                }
                items(list, key = { it.id }) { c ->
                    Box(Modifier.animateItem()) { ChannelRow(c, onClick = { onOpen(c.id) }, onLong = { copyId(ctx, c) }) }
                }
            }
          }
        }
    }
}

private fun copyId(ctx: Context, c: Channel) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    if (c.userId != null) {
        cm.setPrimaryClip(ClipData.newPlainText("Discord user ID", c.userId))
        Toast.makeText(ctx, "Copied ${c.name}'s user ID", Toast.LENGTH_SHORT).show()
    } else {
        cm.setPrimaryClip(ClipData.newPlainText("Discord channel ID", c.id))
        Toast.makeText(ctx, "User ID unknown (import channel.json). Copied channel ID", Toast.LENGTH_LONG).show()
    }
}

private fun initials(s: String): String {
    val words = s.split(Regex("\\s+")).filter { it.isNotEmpty() }
    return words.take(3).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
}

@Composable
private fun RailItem(selected: Boolean, color: Color, onClick: () -> Unit, content: @Composable () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val corner by androidx.compose.animation.core.animateDpAsState(if (selected || pressed) 16.dp else 24.dp, label = "corner")
    val pill by androidx.compose.animation.core.animateDpAsState(if (selected) 40.dp else if (pressed) 20.dp else 0.dp, label = "pill")
    val scale by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.94f else 1f, label = "press")
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.align(Alignment.CenterStart).width(4.dp).height(pill)
                .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)).background(C.white)
        )
        Box(
            Modifier.size(48.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(corner))
                .background(color).clickable(interactionSource = src, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}

@Composable
private fun ChannelRow(c: Channel, onClick: () -> Unit, onLong: () -> Unit) {
    val bg by androidx.compose.animation.animateColorAsState(
        if (Store.lastOpened == c.id) C.selected else Color.Transparent, label = "row",
    )
    Row(
        Modifier.fillMaxWidth().padding(vertical = 1.dp).clip(RoundedCornerShape(8.dp)).background(bg)
            .combinedClickable(onClick = onClick, onLongClick = onLong)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (c.kind) {
            "guild" -> Text("#", color = C.muted, fontSize = 22.sp, modifier = Modifier.width(28.dp), textAlign = TextAlign.Center)
            "group" -> Box(Modifier.size(36.dp).clip(CircleShape).background(C.forName(c.name)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Group, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            else -> Avatar(c.name, 36.dp)
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(c.name, color = C.white, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (c.username != null) Text("@${c.username}", color = C.text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${"%,d".format(c.count)} messages · ${Fmt.range(c)}",
                color = C.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EditChannelDialog(c: Channel, onDone: () -> Unit) {
    var name by remember { mutableStateOf(c.name) }
    var confirmDelete by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDone,
        containerColor = C.bg,
        title = { Text(if (confirmDelete) "Delete this chat?" else "Edit chat", color = C.white) },
        text = {
            if (confirmDelete) Text("Removes \"${c.name}\" and its ${"%,d".format(c.count)} messages from this app.", color = C.text)
            else Column {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                Spacer(Modifier.height(12.dp))
                TextButton({ confirmDelete = true }) { Text("Delete chat", color = C.red) }
            }
        },
        confirmButton = {
            if (confirmDelete) TextButton({ Store.deleteChannel(c.id); onDone() }) { Text("Delete", color = C.red) }
            else TextButton({ if (name.isNotBlank()) Store.rename(c.id, name.trim()); onDone() }) { Text("Save") }
        },
        dismissButton = { TextButton(onDone) { Text("Cancel") } },
    )
}

@Composable
private fun EmptyState(onAddConvo: () -> Unit, pickFiles: () -> Unit, pickFolder: () -> Unit, onSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(C.bg).verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(88.dp).clip(RoundedCornerShape(28.dp)).background(C.blurple), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Forum, null, tint = Color.White, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text("Reader", color = C.white, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Open your Discord data package to read your messages offline. Nothing leaves this phone.",
            color = C.muted, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        BigButton("Add conversation", Icons.Filled.Forum, onClick = onAddConvo)
        Spacer(Modifier.height(10.dp))
        BigButton("Whole data package ZIP", Icons.Filled.Description, color = C.side, onClick = pickFiles)
        Spacer(Modifier.height(10.dp))
        BigButton("Whole Messages folder", Icons.Filled.Folder, color = C.side, onClick = pickFolder)
        Spacer(Modifier.height(24.dp))
        Text(
            "${Store.indexes.sumOf { it.count }} names loaded from ${Store.indexes.size} index file(s).\n" +
                "Get your package in Discord: Settings → Data & Privacy → Request all of my data.",
            color = C.muted, fontSize = 13.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        TextButton(onSettings) { Text("Settings") }
    }
}

// ---------------------------------------------------------------- chat

@Composable
private fun ChatScreen(id: String, jumpTo: Long?, onJumpHandled: () -> Unit, onBack: () -> Unit, onSearch: () -> Unit) {
    val ch = Store.channels.firstOrNull { it.id == id }
    var msgs by remember(id) { mutableStateOf<List<Msg>?>(null) }
    LaunchedEffect(id) { msgs = withContext(Dispatchers.IO) { Store.db.messages(id) } }
    val state = rememberLazyListState()
    var highlight by remember { mutableStateOf<Long?>(null) }
    var showDate by remember { mutableStateOf(false) }
    var pendingIndex by remember { mutableStateOf<Int?>(null) }
    var finding by remember { mutableStateOf(false) }
    var fq by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<Long>>(emptyList()) }
    var pos by remember { mutableStateOf(0) }
    var anyWord by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val indexOf = remember(msgs) { msgs.orEmpty().withIndex().associate { it.value.id to it.index } }
    var tab by rememberSaveable(id) { mutableStateOf(Store.tab(id)) }  // 0 messages, 1 attachments, 2 spoilers
    LaunchedEffect(tab) { Store.saveTab(id, tab) }
    val scope = rememberCoroutineScope()
    var sheetFor by remember { mutableStateOf<Msg?>(null) }
    val atts = remember(msgs) { msgs.orEmpty().flatMap { m -> m.attachments.map { AttItem(m, it, id) } } }
    val spoilers = remember(atts) { atts.filter { isSpoiler(it) } }
    fun jumpToMsg(mid: Long) { tab = 0; indexOf[mid]?.let { pendingIndex = it; highlight = mid } }
    fun goTo(p: Int) {
        val id = hits.getOrNull(p) ?: return
        pos = p
        indexOf[id]?.let { pendingIndex = it; highlight = id }
    }
    LaunchedEffect(fq, finding, anyWord) {
        if (!finding || fq.isBlank()) { hits = emptyList(); return@LaunchedEffect }
        delay(250)
        hits = withContext(Dispatchers.IO) { Store.db.search(fq, id, anyWord).map { it.id } }
        pos = 0
        if (hits.isNotEmpty()) indexOf[hits[0]]?.let { pendingIndex = it; highlight = hits[0] }
    }

    LaunchedEffect(msgs, jumpTo) {
        val l = msgs ?: return@LaunchedEffect
        if (jumpTo != null) {
            val i = l.indexOfFirst { it.id == jumpTo }
            if (i >= 0) { tab = 0; state.scrollToItem(i); highlight = jumpTo }
            onJumpHandled()
        } else Store.pos(id)?.let { (mid, off) ->
            // back where you left off
            indexOf[mid]?.let { state.scrollToItem(it, off) }
        }
    }
    LaunchedEffect(msgs) {
        val l = msgs ?: return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            .collect { (i, off) -> l.getOrNull(i)?.let { Store.savePos(id, it.id, off) } }
    }
    LaunchedEffect(pendingIndex) { pendingIndex?.let { state.scrollToItem(it); pendingIndex = null } }
    LaunchedEffect(highlight, finding) { if (highlight != null && !finding) { delay(2500); highlight = null } }

    Column(Modifier.fillMaxSize().background(C.bg)) {
        val isGuild = ch?.kind == "guild"
        if (finding) FindBar(
            fq, { fq = it }, if (fq.isBlank()) "" else if (hits.isEmpty()) "0" else "${pos + 1}/${hits.size}",
            onOlder = { if (pos + 1 < hits.size) goTo(pos + 1) },
            onNewer = { if (pos > 0) goTo(pos - 1) },
            onClose = { finding = false; fq = "" },
            anyWord = anyWord, onAnyWord = { anyWord = it },
        ) else TopBar(ch?.name ?: "", prefix = if (isGuild) "#" else "@", onBack = onBack, subtitle = ch?.username?.let { "@$it" }) {
            IconButton({ finding = true; tab = 0 }) { Icon(Icons.Filled.Search, "Find in this chat", tint = C.muted) }
            IconButton(onSearch) { Icon(Icons.Filled.ManageSearch, "Search results list", tint = C.muted) }
            IconButton({ showDate = true }) { Icon(Icons.Filled.CalendarMonth, "Jump to date", tint = C.muted) }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "More", tint = C.muted) }
                DropdownMenu(menu, { menu = false }, containerColor = C.rail) {
                    if (ch != null && ch.kind != "guild") DropdownMenuItem(
                        text = { Text("Copy user ID") }, onClick = { menu = false; copyId(ctx, ch) },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                    )
                    DropdownMenuItem(
                        text = { Text("Rename or delete") }, onClick = { menu = false; editing = true },
                        leadingIcon = { Icon(Icons.Filled.Edit, null) },
                    )
                }
            }
        }
        val l = msgs
        if (l != null && !finding) TabRow(
            selectedTabIndex = tab, containerColor = C.bg, contentColor = C.white,
            divider = { HorizontalDivider(color = C.rail) },
        ) {
            Tab(tab == 0, { tab = 0 }, text = { Text("Messages") }, unselectedContentColor = C.muted)
            Tab(tab == 1, { tab = 1 }, text = { Text("Attachments ${atts.size}", maxLines = 1) }, unselectedContentColor = C.muted)
            Tab(tab == 2, { tab = 2 }, text = { Text("Spoilers ${spoilers.size}", maxLines = 1) }, unselectedContentColor = C.muted)
        }
        if (l != null && tab != 0 && !finding) AttachmentList(
            if (tab == 1) atts else spoilers,
            empty = if (tab == 1) "No attachments in this chat" else "No spoiler attachments in this chat",
            onJump = { jumpToMsg(it.msg.id) },
        ) else when {
            l == null -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = C.blurple) }
            l.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text("No messages", color = C.muted) }
            else -> Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    Modifier.fillMaxSize(), state = state, reverseLayout = true,
                    contentPadding = PaddingValues(bottom = 12.dp),
                ) {
                    items(l.size, key = { l[it].id }) { i ->
                        val m = l[i]
                        val older = l.getOrNull(i + 1)
                        val newDay = older == null || Fmt.day(older.ts) != Fmt.day(m.ts)
                        val start = newDay || m.ts - older!!.ts > 7 * 60_000
                        Column {
                            if (newDay) DateDivider(m.ts)
                            MessageRow(m, start, highlight == m.id, if (finding) fq else "", onLong = { sheetFor = m })
                        }
                    }
                    item { ChatIntro(ch) }
                }
            }
        }
        if (l != null && tab == 0 && !finding) Composer(ch)
    }

    sheetFor?.let { m -> MessageSheet(m) { sheetFor = null } }
    if (editing && ch != null) EditChannelDialog(ch) { editing = false; if (Store.channels.none { it.id == id }) onBack() }
    if (showDate) {
        val l = msgs.orEmpty()
        val initial = l.firstOrNull()?.ts?.let { Fmt.day(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
        val dp = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton({
                    dp.selectedDateMillis?.let { sel ->
                        val start = Instant.ofEpochMilli(sel).atZone(ZoneOffset.UTC).toLocalDate()
                            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        // list is newest first: the oldest message on/after the chosen day
                        val idx = l.indexOfLast { it.ts >= start }
                        val target = if (idx >= 0) idx else l.lastIndex
                        pendingIndex = target
                        l.getOrNull(target)?.let { highlight = it.id }
                    }
                    showDate = false
                }) { Text("Jump") }
            },
            dismissButton = { TextButton({ showDate = false }) { Text("Cancel") } },
        ) { DatePicker(dp) }
    }
}

private fun markMatches(text: androidx.compose.ui.text.AnnotatedString, find: String): androidx.compose.ui.text.AnnotatedString {
    val words = find.split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return text
    val b = androidx.compose.ui.text.AnnotatedString.Builder(text)
    val lower = text.text.lowercase()
    val mark = SpanStyle(background = Color(0x99FAA61A), color = Color.White)
    for (w in words) {
        var i = lower.indexOf(w.lowercase())
        while (i >= 0) { b.addStyle(mark, i, i + w.length); i = lower.indexOf(w.lowercase(), i + w.length) }
    }
    return b.toAnnotatedString()
}

fun isSpoiler(a: AttItem) = Fmt.fileName(a.url).contains("spoiler", true) || a.msg.content.contains("spoiler", true)

@Composable
private fun AttachmentList(items: List<AttItem>, empty: String, showChat: Boolean = false, onJump: (AttItem) -> Unit) {
    if (items.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(empty, color = C.muted) }
        return
    }
    val names = remember(Store.channels) { Store.channels.associateBy { it.id } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
        items(items.size, key = { i -> "${items[i].msg.id}:$i" }) { i ->
            val it = items[i]
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row {
                    if (showChat) {
                        val c = names[it.channel]
                        Text(
                            (if (c?.kind == "guild") "#" else "@") + (c?.name ?: "?"), color = C.white, fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp),
                        )
                    }
                    Text(Fmt.stamp(it.msg.ts, Store.use24h), color = C.muted, fontSize = 12.sp)
                }
                AttachmentView(it.url)
                if (it.msg.content.isNotBlank()) Text(
                    Markdown.render(it.msg.content, true, Store.use24h), color = C.text, fontSize = 14.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                TextButton({ onJump(it) }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                    Icon(Icons.Filled.ChatBubbleOutline, null, tint = C.link, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (showChat) "Go to message in chat" else "Jump to message", color = C.link)
                }
            }
            HorizontalDivider(color = C.divider.copy(alpha = 0.4f))
        }
    }
}

@Composable
private fun MediaScreen(onBack: () -> Unit, onOpen: (String, Long) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(0) }
    var all by remember { mutableStateOf<List<AttItem>?>(null) }
    LaunchedEffect(Store.channels) { all = withContext(Dispatchers.IO) { Store.db.allAttachments() } }
    val spoilers = remember(all) { all.orEmpty().filter { isSpoiler(it) } }
    Column(Modifier.fillMaxSize().background(C.bg)) {
        TopBar("All attachments", onBack = onBack, subtitle = "Every chat")
        val l = all
        if (l == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = C.blurple) }
            return@Column
        }
        TabRow(selectedTabIndex = tab, containerColor = C.bg, contentColor = C.white, divider = { HorizontalDivider(color = C.rail) }) {
            Tab(tab == 0, { tab = 0 }, text = { Text("Attachments ${l.size}", maxLines = 1) }, unselectedContentColor = C.muted)
            Tab(tab == 1, { tab = 1 }, text = { Text("Spoilers ${spoilers.size}", maxLines = 1) }, unselectedContentColor = C.muted)
        }
        AttachmentList(
            if (tab == 0) l else spoilers,
            empty = if (tab == 0) "No attachments yet" else "No spoiler attachments",
            showChat = true,
            onJump = { onOpen(it.channel, it.msg.id) },
        )
    }
}

@Composable
private fun MatchModeChips(anyWord: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!anyWord, { onChange(false) }, label = { Text("All words") })
        FilterChip(anyWord, { onChange(true) }, label = { Text("Any word") })
    }
}

@Composable
private fun FindBar(q: String, onQ: (String) -> Unit, count: String, onOlder: () -> Unit, onNewer: () -> Unit, onClose: () -> Unit, anyWord: Boolean, onAnyWord: (Boolean) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.background(C.bg)) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.Filled.Close, "Close search", tint = C.muted) }
            TextField(
                q, onQ, modifier = Modifier.weight(1f).focusRequester(focus),
                placeholder = { Text("Find in this DM") }, singleLine = true, shape = RoundedCornerShape(8.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = C.rail, unfocusedContainerColor = C.rail,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
            )
            Text(count, color = C.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 8.dp))
            IconButton(onOlder) { Icon(Icons.Filled.KeyboardArrowUp, "Older match", tint = C.text) }
            IconButton(onNewer) { Icon(Icons.Filled.KeyboardArrowDown, "Newer match", tint = C.text) }
        }
        MatchModeChips(anyWord, onAnyWord, Modifier.padding(start = 12.dp, bottom = 6.dp))
        HorizontalDivider(color = C.rail, thickness = 1.dp)
    }
}

@Composable
private fun Composer(ch: Channel?) {
    val who = when {
        ch == null -> ""
        ch.kind == "guild" -> "#${ch.name}"
        else -> "@${ch.name}"
    }
    Row(
        Modifier.fillMaxWidth().background(C.bg).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(C.input), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Add, null, tint = C.muted)
        }
        Spacer(Modifier.width(8.dp))
        Row(
            Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(20.dp)).background(C.input).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Message $who", color = C.muted, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.Lock, "Read-only archive", tint = C.muted, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun MessageSheet(m: Msg, onDone: () -> Unit) {
    val ctx = LocalContext.current
    fun clip(label: String, v: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, v))
        Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
        onDone()
    }
    ModalBottomSheet(onDismissRequest = onDone, containerColor = C.side, dragHandle = { BottomSheetDefaults.DragHandle(color = C.muted) }) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text(Fmt.stamp(m.ts, Store.use24h), color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
            Column(Modifier.clip(RoundedCornerShape(12.dp)).background(C.bg)) {
                if (m.content.isNotBlank()) SheetItem("Copy Text", Icons.Filled.ContentCopy) { clip("Message", m.content) }
                if (m.attachments.isNotEmpty()) SheetItem("Copy Attachment Link", Icons.Filled.Link) { clip("Attachment", m.attachments.joinToString("\n")) }
                SheetItem("Copy Timestamp", Icons.Filled.Schedule) { clip("Time", Fmt.stamp(m.ts, Store.use24h)) }
            }
        }
    }
}

@Composable
private fun SheetItem(label: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = C.text)
        Spacer(Modifier.width(16.dp))
        Text(label, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ChatIntro(ch: Channel?) {
    if (ch == null) return
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp)) {
        if (ch.kind == "guild") {
            Box(Modifier.size(68.dp).clip(CircleShape).background(C.selected), contentAlignment = Alignment.Center) {
                Text("#", color = C.white, fontSize = 40.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text("Welcome to #${ch.name}!", color = C.white, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("${ch.guild ?: ""} · your messages from ${Fmt.range(ch)}", color = C.muted)
        } else {
            Avatar(ch.name, 80.dp)
            Spacer(Modifier.height(8.dp))
            Text(ch.name, color = C.white, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("This is the beginning of your exported messages with ${ch.name}.", color = C.muted)
            Text("Discord exports only include the messages you sent.", color = C.muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun DateDivider(ts: Long) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f), color = C.divider)
        Text(Fmt.divider(ts), color = C.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp))
        HorizontalDivider(Modifier.weight(1f), color = C.divider)
    }
}

@Composable
private fun MessageRow(m: Msg, start: Boolean, highlighted: Boolean, find: String = "", onLong: () -> Unit = {}) {
    var reveal by remember { mutableStateOf(false) }
    val h24 = Store.use24h
    val body = remember(m.content, reveal, h24, find, Store.palette) { markMatches(Markdown.render(m.content, reveal, h24), find) }
    val hasSpoiler = remember(m.content) { m.content.contains("||") }
    val hl by androidx.compose.animation.animateColorAsState(
        if (highlighted) Color(0x405865F2) else Color.Transparent, androidx.compose.animation.core.tween(500), label = "hl",
    )
    val base = Modifier.fillMaxWidth().background(hl).combinedClickable(
        interactionSource = remember { MutableInteractionSource() }, indication = null,
        onClick = { if (hasSpoiler) reveal = !reveal }, onLongClick = onLong,
    )

    if (Store.compact) {
        Column(base.padding(horizontal = 12.dp, vertical = 2.dp)) {
            val line = buildAnnotatedString {
                withStyle(SpanStyle(color = C.muted, fontSize = 11.sp)) { append(Fmt.time(m.ts, h24) + "  ") }
                withStyle(SpanStyle(color = C.white, fontWeight = FontWeight.SemiBold)) { append(Store.name) }
                append("  ")
                append(body)
            }
            Text(line, color = C.text, fontSize = 15.sp, lineHeight = 20.sp)
            m.attachments.forEach { AttachmentView(it) }
        }
        return
    }

    Row(base.padding(start = 16.dp, end = 16.dp, top = if (start) 14.dp else 2.dp, bottom = 2.dp)) {
        if (start) Avatar(Store.name, 40.dp, Store.avatar) else Spacer(Modifier.width(40.dp))
        Column(Modifier.padding(start = 14.dp).weight(1f)) {
            if (start) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Store.name, color = C.white, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(Modifier.width(8.dp))
                Text(Fmt.stamp(m.ts, h24), color = C.muted, fontSize = 12.sp)
            }
            if (m.content.isNotBlank()) Text(body, color = C.text, fontSize = 16.sp, lineHeight = 22.sp)
            m.attachments.forEach { AttachmentView(it) }
        }
    }
}

@Composable
private fun AttachmentView(url: String) {
    val ctx = LocalContext.current
    val name = remember(url) { Fmt.fileName(url) }
    val photo = Store.photos[name.lowercase()]
    Column(Modifier.padding(top = 4.dp, bottom = 2.dp)) {
        if (photo != null) LocalImage(photo)
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).background(C.side).border(1.dp, C.rail, RoundedCornerShape(8.dp))
                .combinedClickable(onClick = { copy(ctx, url) }, onLongClick = { share(ctx, url) })
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("📎", fontSize = 16.sp)
            Spacer(Modifier.width(8.dp))
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = C.text, fontWeight = FontWeight.SemiBold)) { append("Attachment: ") }
                    withStyle(SpanStyle(color = C.link)) { append(name) }
                },
                fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LocalImage(uri: Uri) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, uri) { value = withContext(Dispatchers.IO) { Images.load(ctx, uri) } }
    bmp?.let {
        Image(
            it, null,
            Modifier.padding(bottom = 4.dp).widthIn(max = 300.dp).heightIn(max = 340.dp).clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Fit,
        )
    }
}

private fun copy(ctx: Context, url: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Attachment link", url))
    Toast.makeText(ctx, "Link copied", Toast.LENGTH_SHORT).show()
}

private fun share(ctx: Context, url: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
    try {
        ctx.startActivity(Intent(send).setPackage("com.discord"))
    } catch (e: ActivityNotFoundException) {
        ctx.startActivity(Intent.createChooser(send, "Share link"))
    }
}

// ---------------------------------------------------------------- search

@Composable
class SearchState {
    var q by mutableStateOf("")
    var thisChat by mutableStateOf<Boolean?>(null)
    var anyWord by mutableStateOf(false)
    var index = 0
    var offset = 0
    fun reset() { q = ""; thisChat = null; anyWord = false; index = 0; offset = 0 }

    companion object {
        val Saver = androidx.compose.runtime.saveable.listSaver<SearchState, Any?>(
            save = { listOf(it.q, it.thisChat, it.anyWord, it.index, it.offset) },
            restore = { SearchState().apply { q = it[0] as String; thisChat = it[1] as Boolean?; anyWord = it[2] as Boolean; index = it[3] as Int; offset = it[4] as Int } },
        )
    }
}

@Composable
private fun SearchScreen(scopeId: String?, onBack: () -> Unit, onOpen: (String, Long) -> Unit, state: SearchState) {
    var q by remember { mutableStateOf(state.q) }
    var thisChat by remember { mutableStateOf(state.thisChat ?: (scopeId != null)) }
    var anyWord by remember { mutableStateOf(state.anyWord) }
    LaunchedEffect(q, thisChat, anyWord) { state.q = q; state.thisChat = thisChat; state.anyWord = anyWord }
    val list = rememberLazyListState()
    val restoreAt = remember { state.index to state.offset }
    var restored by remember { mutableStateOf(false) }
    LaunchedEffect(list, restored) {
        if (!restored) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }
            .collect { (i, o) -> state.index = i; state.offset = o }
    }
    var results by remember { mutableStateOf<List<Hit>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    val names = remember(Store.channels) { Store.channels.associateBy { it.id } }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (q.isEmpty()) focus.requestFocus() }
    LaunchedEffect(q, thisChat, anyWord) {
        if (q.isBlank()) { results = emptyList(); restored = true; return@LaunchedEffect }
        if (restored) delay(250)
        searching = true
        results = withContext(Dispatchers.IO) { Store.db.search(q, if (thisChat) scopeId else null, anyWord) }
        if (!restored) { list.scrollToItem(restoreAt.first, restoreAt.second); restored = true }
        searching = false
    }

    Column(Modifier.fillMaxSize().background(C.bg)) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.muted) }
            TextField(
                q, { q = it },
                modifier = Modifier.weight(1f).focusRequester(focus),
                placeholder = { Text("Search") },
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = C.rail, unfocusedContainerColor = C.rail,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
                trailingIcon = { if (q.isNotEmpty()) IconButton({ q = "" }) { Icon(Icons.Filled.Close, "Clear", tint = C.muted) } },
            )
            Spacer(Modifier.width(8.dp))
        }
        if (scopeId != null) Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(thisChat, { thisChat = true }, label = { Text("This chat") })
            FilterChip(!thisChat, { thisChat = false }, label = { Text("All chats") })
        }
        MatchModeChips(anyWord, { anyWord = it }, Modifier.padding(horizontal = 12.dp))
        if (q.isNotBlank() && !searching) Text(
            if (results.size >= 500) "500+ results" else "${results.size} results",
            color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 16.dp)) {
            items(results, key = { it.id }) { h ->
                val c = names[h.channel]
                Column(
                    Modifier.fillMaxWidth().clickable { onOpen(h.channel, h.id) }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row {
                        Text(
                            (if (c?.kind == "guild") "#" else "@") + (c?.name ?: "?") + (c?.guild?.let { " · $it" } ?: ""),
                            color = C.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        Text(Fmt.stamp(h.ts, Store.use24h), color = C.muted, fontSize = 12.sp)
                    }
                    Text(
                        markMatches(Markdown.render(h.content, true, Store.use24h), q), color = C.text, fontSize = 15.sp,
                        maxLines = 4, overflow = TextOverflow.Ellipsis,
                    )
                }
                HorizontalDivider(color = C.divider.copy(alpha = 0.4f))
            }
        }
    }
}

// ---------------------------------------------------------------- settings

@Composable
private fun SettingsScreen(onBack: () -> Unit, onImport: () -> Unit, pickIndex: () -> Unit) {
    val ctx = LocalContext.current
    val pickAvatar = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) Store.updateAvatar(uri) }
    val pickPhotos = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: Exception) {}
            Store.updatePhotoTree(uri)
        }
    }
    var name by remember { mutableStateOf(Store.name) }
    var confirmWipe by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(C.bg)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
          // Discord-style profile card
          Box(Modifier.fillMaxWidth().height(150.dp)) {
            Box(Modifier.fillMaxWidth().height(100.dp).background(C.forName(Store.name)))
            Box(
                Modifier.align(Alignment.BottomStart).padding(start = 16.dp).size(88.dp).clip(CircleShape).background(C.bg).padding(6.dp)
            ) { Avatar(Store.name, 76.dp, Store.avatar) }
          }
          Column(Modifier.padding(horizontal = 16.dp)) {
            Text(Store.name, color = C.white, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("${"%,d".format(Store.channels.sumOf { it.count })} messages archived", color = C.muted, fontSize = 13.sp)
          }
          Column(Modifier.padding(16.dp)) {
            Section("PROFILE")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clickable {
                    pickAvatar.launch(
                        androidx.activity.result.PickVisualMediaRequest(
                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                        )
                    )
                }) { Avatar(Store.name, 64.dp, Store.avatar) }
                Spacer(Modifier.width(16.dp))
                OutlinedTextField(
                    name, { name = it; if (it.isNotBlank()) Store.updateName(it.trim()) },
                    label = { Text("Display name") }, singleLine = true, modifier = Modifier.weight(1f),
                )
            }
            Row {
                TextButton({
                    pickAvatar.launch(
                        androidx.activity.result.PickVisualMediaRequest(
                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                        )
                    )
                }) { Text("Choose avatar") }
                if (Store.avatar != null) TextButton({ Store.updateAvatar(null) }) { Text("Remove", color = C.muted) }
            }
            Text("The export doesn't include your name or picture, so set them here.", color = C.muted, fontSize = 12.sp)

            Section("NAME INDEXES")
            Text(
                "Each index.json maps conversation ids to names. Add more than one (for example from older exports) " +
                    "and all of them are used for matching.",
                color = C.muted, fontSize = 13.sp,
            )
            Spacer(Modifier.height(8.dp))
            if (Store.indexes.isEmpty()) Text("No index added", color = C.text)
            Store.indexes.forEach { ix ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(8.dp)).background(C.side)
                        .padding(start = 14.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.ListAlt, null, tint = C.muted)
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(ix.label, color = C.white, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${"%,d".format(ix.count)} names", color = C.muted, fontSize = 12.sp)
                    }
                    IconButton({ Store.removeIndex(ix.id) }) { Icon(Icons.Filled.Close, "Remove", tint = C.muted) }
                }
            }
            TextButton(pickIndex) { Text("Add index.json") }
            Text(
                "For display names and @usernames, also add Account/user.json from the package. " +
                    "Names for ${Store.friends} friends loaded. Re-add a conversation (with its channel.json) to link it to a user ID.",
                color = C.muted, fontSize = 13.sp,
            )
            TextButton(pickIndex) { Text("Add user.json") }

            Section("APPEARANCE")
            Text("Theme", color = C.text, modifier = Modifier.padding(bottom = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Themes.forEach { p ->
                    val sel = Store.palette.key == p.key
                    val ring by androidx.compose.animation.animateColorAsState(if (sel) C.blurple else C.divider, label = "ring")
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(52.dp).clip(CircleShape).border(3.dp, ring, CircleShape).padding(5.dp)
                                .clip(CircleShape).background(p.bg).clickable { Store.updateTheme(p) },
                            contentAlignment = Alignment.Center,
                        ) { if (sel) Icon(Icons.Filled.Check, null, tint = if (p.light) Color.Black else Color.White) }
                        Text(p.label, color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            SwitchRow("24-hour time", Store.use24h) { Store.update24h(it) }
            SwitchRow("Compact message layout", Store.compact) { Store.updateCompact(it) }

            Section("PHOTOS")
            Text(
                "Pick the folder where you keep photos you sent. Attachments with a matching filename show inline.",
                color = C.muted, fontSize = 13.sp,
            )
            Spacer(Modifier.height(8.dp))
            val tree = Store.photoTree
            Text(
                when {
                    tree == null -> "No folder chosen"
                    Store.photosIndexing -> "Scanning folder…"
                    else -> "${"%,d".format(Store.photos.size)} photos found"
                },
                color = C.text,
            )
            Row {
                TextButton({ pickPhotos.launch(null) }) { Text(if (tree == null) "Choose folder" else "Change folder") }
                if (tree != null) TextButton({ Store.updatePhotoTree(null) }) { Text("Clear", color = C.muted) }
            }

            Section("DATA")
            val total = Store.channels.sumOf { it.count }
            Text("${"%,d".format(total)} messages in ${Store.channels.size} chats", color = C.text)
            Spacer(Modifier.height(8.dp))
            BigButton("Import more", Icons.Filled.Add, onClick = onImport)
            Spacer(Modifier.height(10.dp))
            BigButton("Delete imported data", Icons.Filled.Delete, color = C.red) { confirmWipe = true }
            Spacer(Modifier.height(16.dp))
            Text(
                "Reader has no internet permission. Your messages are stored only in this app's private storage.",
                color = C.muted, fontSize = 12.sp,
            )
          }
        }
    }

    if (confirmWipe) AlertDialog(
        onDismissRequest = { confirmWipe = false },
        containerColor = C.bg,
        title = { Text("Delete everything?", color = C.white) },
        text = { Text("All imported chats are removed from this app. Your original export files aren't touched.", color = C.text) },
        confirmButton = { TextButton({ Store.wipe(); confirmWipe = false }) { Text("Delete", color = C.red) } },
        dismissButton = { TextButton({ confirmWipe = false }) { Text("Cancel") } },
    )
}

@Composable
private fun Section(title: String) {
    Text(
        title, color = C.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun SwitchRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = C.text, modifier = Modifier.weight(1f))
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = C.blurple))
    }
}
