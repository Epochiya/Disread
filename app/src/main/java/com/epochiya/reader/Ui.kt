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
import androidx.compose.foundation.gestures.draggable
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
    Palette("sunset", "Sunset", false, Color(0xFF2B1E2A), Color(0xFF24192A), Color(0xFF1A1220), Color(0xFFE6DCE4), Color(0xFFFFFFFF), Color(0xFFA898A8), Color(0xFF3E2E3C), Color(0xFF4A3548), Color(0xFF352634)),
    Palette("midnight", "Midnight Blue", false, Color(0xFF1C2033), Color(0xFF181B2C), Color(0xFF111322), Color(0xFFD9DEF0), Color(0xFFFFFFFF), Color(0xFF8E96B3), Color(0xFF2C3150), Color(0xFF343A5C), Color(0xFF23283F)),
    Palette("forest", "Forest", false, Color(0xFF1F2B25), Color(0xFF1A241F), Color(0xFF121A16), Color(0xFFD8E6DD), Color(0xFFFFFFFF), Color(0xFF8FA699), Color(0xFF2E3D35), Color(0xFF365043), Color(0xFF26352D)),
    Palette("light", "Light", true, Color(0xFFFFFFFF), Color(0xFFF2F3F5), Color(0xFFE3E5E8), Color(0xFF313338), Color(0xFF060607), Color(0xFF5C5E66), Color(0xFFE1E2E4), Color(0xFFD7D9DC), Color(0xFFEBEDEF)),
)

/** Colors follow the chosen theme; reading them inside composables recomposes on change. */
object C {
    private val p get() = Store.active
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
    val base = if (Store.active.light) lightColorScheme() else darkColorScheme()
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

@Composable
fun App() {
    var tab by rememberSaveable { mutableStateOf("home") }   // home | media | settings, in the sidebar layer
    // Reopen the chat you were reading when the app was closed.
    var chat by rememberSaveable { mutableStateOf(Store.lastChat) }
    var jump by rememberSaveable { mutableStateOf<Long?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var searchFromChat by rememberSaveable { mutableStateOf(false) }
    var fromSearch by rememberSaveable { mutableStateOf(false) }   // back from a result returns to search
    var pinsOpen by rememberSaveable { mutableStateOf(false) }
    var fromPins by rememberSaveable { mutableStateOf(false) }      // back from a pinned message returns to Pinned
    val search = rememberSaveable(saver = SearchState.Saver) { SearchState() }
    var importMenu by remember { mutableStateOf(false) }
    var addConvo by remember { mutableStateOf(false) }
    val indexPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) Store.importIndex(uri) }
    val pickIndex = { indexPicker.launch(arrayOf("application/json", "text/plain", "*/*")) }

    val files = rememberLauncherForActivityResultCompat()
    val folder = rememberFolderLauncher()
    val pickFiles = { files.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/json", "text/*", "*/*")) }
    val pickFolder = { folder.launch(null) }
    val scope = rememberCoroutineScope()
    val withApp = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { r ->
        val d = r.data ?: return@rememberLauncherForActivityResult
        val uris = buildList {
            d.clipData?.let { c -> for (i in 0 until c.itemCount) add(c.getItemAt(i).uri) }
            if (isEmpty()) d.data?.let { add(it) }
        }
        if (uris.isNotEmpty()) Store.importFiles(uris)
    }
    val pickWithApp = {
        val get = Intent(Intent.ACTION_GET_CONTENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE)
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        withApp.launch(Intent.createChooser(get, "Open the ZIP with"))
    }
    val browse = { Store.browsing = true }

    // Discord's panel model: -1 = profile panel open, 0 = chat, 1 = sidebar open with chat peeking.
    val panel = remember { androidx.compose.animation.core.Animatable(if (chat != null) 0f else 1f) }
    val springSpec = androidx.compose.animation.core.spring<Float>(dampingRatio = 1f, stiffness = 420f)
    fun settle(to: Float, v: Float = 0f) = scope.launch { if (Store.noMotion) panel.snapTo(to) else panel.animateTo(to, springSpec, v) }

    fun openChat(id: String, at: Long?) {
        fromSearch = false; fromPins = false
        if (chat != id) jump = at else if (at != null) jump = at
        chat = id; Store.rememberChat(id); searching = false; settle(0f)
    }

    androidx.activity.compose.BackHandler(enabled = Store.tabsLayout && (searching || pinsOpen || tab != "home")) {
        if (searching) searching = false else if (pinsOpen) pinsOpen = false else tab = "home"
    }
    androidx.activity.compose.BackHandler(enabled = !Store.tabsLayout && (searching || (chat != null && panel.targetValue != 1f) || tab != "home")) {
        when {
            searching -> searching = false
            fromSearch && chat != null && panel.targetValue == 0f -> { fromSearch = false; searching = true }
            fromPins && chat != null && panel.targetValue == 0f -> { fromPins = false; Store.showPins = true }
            chat != null && panel.targetValue != 1f -> settle(if (panel.targetValue < 0f) 0f else 1f)
            else -> tab = "home"
        }
    }

    Store.lastCrash?.let { report -> CrashDialog(report) { Store.clearCrash() } }
    val needIndex = Store.loaded && Store.indexes.isEmpty() && Store.channels.isEmpty() && !Store.skipIndex
    BoxWithConstraints(Modifier.fillMaxSize().background(C.rail).systemBarsPadding().imePadding()) {
        if (needIndex) {
            Onboarding(pickIndex, pickFiles, pickFolder, browse, pickWithApp)
            if (Store.browsing) FileBrowser { Store.browsing = false; Store.browsePhotos = false }
            Store.importStatus?.let { ImportOverlay(it) }
            if (Store.showSwitcher) ProfileSwitcher { Store.showSwitcher = false }
            return@BoxWithConstraints
        }
        if (Store.tabsLayout) {
            TabsShell(
                tab = tab, onTab = { tab = it; pinsOpen = false }, chat = chat, jump = jump,
                onJumpHandled = { jump = null },
                openChat = { id, at -> openChat(id, at) },
                closeChat = { swiped ->
                    if (fromSearch) { fromSearch = false; searching = true }
                    // Back returns to Pinned; swiping the chat away goes to the DM list.
                    if (fromPins) { fromPins = false; if (swiped) pinsOpen = false }
                    chat = null; Store.rememberChat(null)
                },
                pinsOpen = pinsOpen, onPins = { pinsOpen = it },
                openPinned = { c, id -> openChat(c, id); fromPins = true },
                onSearchAll = { searchFromChat = false; search.reset(); searching = true },
                onSearchChat = { searchFromChat = true; search.reset(); searching = true },
                onImport = { importMenu = true }, onAddConvo = { addConvo = true },
                pickIndex = pickIndex, pickFiles = pickFiles, pickFolder = pickFolder,
            )
            androidx.compose.animation.AnimatedVisibility(
                visible = searching,
                enter = androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(260)) { it } + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(220)) { it } + androidx.compose.animation.fadeOut(),
            ) {
                SearchScreen(
                    scopeId = if (searchFromChat) chat else null,
                    onBack = { searching = false },
                    onOpen = { c, id -> openChat(c, id); fromSearch = true },
                    onOpenChat = { c -> openChat(c, null); fromSearch = true },
                    state = search,
                )
            }
            if (Store.browsing) FileBrowser { Store.browsing = false; Store.browsePhotos = false }
            Store.importStatus?.let { ImportOverlay(it) }
            Store.viewing?.let { ImageViewer(it) { Store.viewing = null } }
            if (Store.showSwitcher) ProfileSwitcher { Store.showSwitcher = false }
            if (Store.layout == null) LayoutChooser { Store.changeLayout(it) }
            return@BoxWithConstraints
        }
        val density = androidx.compose.ui.platform.LocalDensity.current
        val peekDp = 64.dp
        val span = constraints.maxWidth - with(density) { peekDp.toPx() }
        val fullW = maxWidth
        val f = panel.value
        val onHome = tab == "home"
        val dragOn = chat != null && !searching && onHome
        var dragStart = 0f
        fun finish(v: Float) {
            val cur = panel.value
            val vf = v / span
            val stops = listOf(-1f, 0f, 1f)
            val target = when {
                // a light flick is enough
                vf > 0.35f -> stops.firstOrNull { it > dragStart + 0.01f } ?: 1f
                vf < -0.35f -> stops.lastOrNull { it < dragStart - 0.01f } ?: -1f
                // or a quarter of the way
                cur - dragStart > 0.22f -> stops.firstOrNull { it > dragStart + 0.01f } ?: 1f
                dragStart - cur > 0.22f -> stops.lastOrNull { it < dragStart - 0.01f } ?: -1f
                else -> stops.minBy { kotlin.math.abs(it - dragStart) }
            }
            settle(target.coerceIn(-1f, 1f), vf)
        }
        // Discord-style panel swipe: a sideways drag anywhere is taken before the lists see it
        // (like Android's onInterceptTouchEvent); vertical drags are left to scroll.
        Box(
            Modifier.fillMaxSize().pointerInput(dragOn, span) {
                if (!dragOn) return@pointerInput
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var dx = 0f; var dy = 0f; var dragging = false
                    while (true) {
                        val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        val d = c.position - c.previousPosition
                        tracker.addPosition(c.uptimeMillis, c.position)
                        if (!dragging) {
                            dx += d.x; dy += d.y
                            // grab sideways movement early and forgive a bit of vertical drift
                            if (kotlin.math.abs(dx) > slop * 0.6f && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 0.8f) {
                                dragging = true; dragStart = kotlin.math.round(panel.value)
                            } else if (kotlin.math.abs(dy) > slop * 2.5f && kotlin.math.abs(dy) > kotlin.math.abs(dx) * 2f) break
                        }
                        if (dragging) {
                            c.consume()
                            val nv = (panel.value + d.x / span).coerceIn(-1f, 1f)
                            scope.launch { panel.snapTo(nv) }
                        }
                    }
                    if (dragging) finish(tracker.calculateVelocity().x)
                }
            }
        ) {

        // Layer 1: sidebar (servers, DMs, Media, You) with the bottom bar.
        // Like Discord, the menu ends where the peeking chat begins, so nothing is hidden under it.
        if (chat == null || f > 0.001f || !onHome) Column(
            Modifier.fillMaxHeight().then(if (chat != null && onHome) Modifier.width(fullW - peekDp) else Modifier.fillMaxWidth())
        ) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                androidx.compose.animation.Crossfade(targetState = tab, animationSpec = androidx.compose.animation.core.tween(180), label = "tab") { t ->
                    when (t) {
                        "media" -> MediaScreen(onBack = null, onOpen = { ch, id -> openChat(ch, id) })
                        "settings" -> SettingsScreen(onBack = null, onImport = { importMenu = true }, pickIndex = pickIndex)
                        else -> Home(
                            onOpen = { openChat(it, null) },
                            onSearch = { searchFromChat = false; search.reset(); searching = true },
                            onSettings = { tab = "settings" },
                            onImport = { importMenu = true },
                            onAddConvo = { addConvo = true }, onMedia = { tab = "media" },
                            pickFiles = pickFiles, pickFolder = pickFolder,
                        )
                    }
                }
            }
            BottomBar(tab) { tab = it }
        }

        // Layer 2: profile panel, revealed by swiping the chat left.
        val ch = chat
        if (ch != null && onHome && f < -0.001f) Box(Modifier.fillMaxSize().padding(start = peekDp)) {
            ChatInfo(ch, onSearch = { searchFromChat = true; search.reset(); searching = true })
        }

        // Layer 3: the chat panel itself. Like Discord, it only peeks beside Home; Media and You are full screen.
        if (ch != null && onHome) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { translationX = f * span; shadowElevation = if (f != 0f) 24f else 0f }
            ) {
                ChatScreen(
                    ch, jump,
                    onJumpHandled = { jump = null },
                    onBack = {
                        if (fromSearch) { fromSearch = false; searching = true }
                        else if (fromPins) { fromPins = false; Store.showPins = true }
                        else settle(1f)
                    },
                    onSearch = { searchFromChat = true; search.reset(); searching = true },
                    onInfo = { settle(-1f) },
                )
                // While a side panel is open, the peeking chat is a big "go back" target.
                if (kotlin.math.abs(f) > 0.02f) Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.18f * kotlin.math.abs(f)))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { settle(0f) }
                )
            }
        }

        }

        // Search slides over everything, like Discord's search screen.
        androidx.compose.animation.AnimatedVisibility(
            visible = searching,
            enter = androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(260)) { it } + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(220)) { it } + androidx.compose.animation.fadeOut(),
        ) {
            SearchScreen(
                scopeId = if (searchFromChat) chat else null,
                onBack = { searching = false },
                onOpen = { c, id -> openChat(c, id); fromSearch = true },
                onOpenChat = { c -> openChat(c, null); fromSearch = true },
                state = search,
            )
        }
        if (Store.browsing) FileBrowser { Store.browsing = false; Store.browsePhotos = false }
        Store.importStatus?.let { ImportOverlay(it) }
        if (Store.showPins) {
            androidx.activity.compose.BackHandler { Store.showPins = false }
            PinsScreen(onBack = { Store.showPins = false }, onOpen = { c, id -> Store.showPins = false; openChat(c, id); fromPins = true })
        }
        Store.viewing?.let { ImageViewer(it) { Store.viewing = null } }
        if (Store.showSwitcher) ProfileSwitcher { Store.showSwitcher = false }
    }

    if (importMenu) {
        AlertDialog(
            onDismissRequest = { importMenu = false },
            containerColor = C.bg,
            title = { Text("Import messages", color = C.white) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DropEverything(browse, pickWithApp, pickFiles, pickFolder) { importMenu = false }
                    Text("SELECT & DROP", color = C.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    BigButton("One conversation", Icons.Filled.Forum, color = C.side) { importMenu = false; addConvo = true }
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

/** Discord's newer mobile layout: Servers · Messages · Attachments · You, chats open full screen. */
@Composable
private fun TabsShell(
    tab: String, onTab: (String) -> Unit, chat: String?, jump: Long?, onJumpHandled: () -> Unit,
    openChat: (String, Long?) -> Unit, closeChat: (swiped: Boolean) -> Unit,
    onSearchAll: () -> Unit, onSearchChat: () -> Unit, onImport: () -> Unit, onAddConvo: () -> Unit,
    pickIndex: () -> Unit, pickFiles: () -> Unit, pickFolder: () -> Unit,
    pinsOpen: Boolean = false, onPins: (Boolean) -> Unit = {}, openPinned: (String, Long) -> Unit = { _, _ -> },
) {
    val scope = rememberCoroutineScope()
    // chat position while swiping back (0 = open, 1 = gone) and the side panel (0 = open, 1 = hidden)
    val drag = remember { androidx.compose.animation.core.Animatable(0f) }
    val infoPos = remember { androidx.compose.animation.core.Animatable(1f) }
    val springSpec = androidx.compose.animation.core.spring<Float>(dampingRatio = 1f, stiffness = 500f)
    LaunchedEffect(chat) { if (chat != null) { drag.snapTo(0f); infoPos.snapTo(1f) } }
    fun showInfo(open: Boolean) = scope.launch { if (Store.noMotion) infoPos.snapTo(if (open) 0f else 1f) else infoPos.animateTo(if (open) 0f else 1f, springSpec) }
    androidx.activity.compose.BackHandler(enabled = chat != null) { if (infoPos.targetValue < 1f) showInfo(false) else closeChat(false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        Column(Modifier.fillMaxSize()) {
            // Like Discord: from the channel list, swipe right-to-left to get back into the last open chat.
            val resume = Store.lastOpened?.takeIf { id -> chat == null && (tab == "servers" || tab == "home") && Store.channels.any { it.id == id } }
            Box(Modifier.weight(1f).fillMaxWidth().pointerInput(resume) {
                if (resume == null) return@pointerInput
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    var dx = 0f; var dy = 0f
                    while (true) {
                        val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        val d = c.position - c.previousPosition
                        dx += d.x; dy += d.y
                        if (kotlin.math.abs(dy) > slop * 2.5f && kotlin.math.abs(dy) > kotlin.math.abs(dx)) break
                        if (dx < -slop * 2f && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.2f) {
                            c.consume()
                            openChat(resume, null)
                            break
                        }
                    }
                }
            }) {
                androidx.compose.animation.Crossfade(targetState = tab, animationSpec = androidx.compose.animation.core.tween(160), label = "tabs") { t ->
                    when (t) {
                        "servers" -> Home(
                            onOpen = { openChat(it, null) }, onSearch = onSearchAll, onSettings = { onTab("settings") },
                            onImport = onImport, onAddConvo = onAddConvo, onMedia = { onTab("media") },
                            pickFiles = pickFiles, pickFolder = pickFolder, serversOnly = true,
                        )
                        "media" -> MediaScreen(onBack = null, onOpen = { c, id -> openChat(c, id) })
                        "settings" -> SettingsScreen(onBack = null, onImport = onImport, pickIndex = pickIndex)
                        else -> MessagesTab(
                            onOpen = { openChat(it, null) }, onSearch = onSearchAll, onAddConvo = onAddConvo,
                            pickFiles = pickFiles, pickFolder = pickFolder, onPins = { onPins(true) },
                        )
                    }
                }
            }
            BottomBar(tab, onTab)
        }

        // Pinned Messages sits under the chat, so backing out of a pinned chat lands here.
        androidx.compose.animation.AnimatedVisibility(
            visible = pinsOpen,
            enter = androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(240)) { it },
            exit = androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(200)) { it },
        ) {
            PinsScreen(onBack = { onPins(false) }, onOpen = openPinned)
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = chat != null,
            enter = if (Store.noMotion) androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(0))
                else androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { it },
            // a swipe already moved the chat off screen, so don't animate it a second time
            exit = if (Store.noMotion || drag.value > 0.5f) androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(0))
                else androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(220)) { it },
        ) {
            var shown by remember { mutableStateOf(chat) }
            if (chat != null) shown = chat
            val id = shown ?: return@AnimatedVisibility
            val pages = key(id) { androidx.compose.foundation.pager.rememberPagerState(initialPage = Store.tab(id)) { 3 } }
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { translationX = drag.value * w; shadowElevation = if (drag.value > 0f) 24f else 0f }
                    .pointerInput(id) {
                        val slop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                            var dx = 0f; var dy = 0f
                            var mode = 0   // 0 undecided, 1 = swipe back (right), 2 = side panel (left / closing it)
                            val panelOpen = infoPos.value < 0.5f
                            while (true) {
                                val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) break
                                val d = c.position - c.previousPosition
                                tracker.addPosition(c.uptimeMillis, c.position)
                                if (mode == 0) {
                                    dx += d.x; dy += d.y
                                    val sideways = kotlin.math.abs(dx) > slop * 0.6f && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 0.8f
                                    if (sideways) {
                                        // Between pages the pager moves; past the first page we go back, past the last the panel opens.
                                        mode = when {
                                            panelOpen -> 2
                                            dx > 0 && pages.currentPage == 0 && pages.currentPageOffsetFraction == 0f -> 1
                                            dx < 0 && pages.currentPage == 2 && pages.currentPageOffsetFraction == 0f -> 2
                                            else -> -1
                                        }
                                        if (mode == -1) break
                                    } else if (kotlin.math.abs(dy) > slop * 2.5f) break
                                }
                                if (mode != 0) {
                                    c.consume()
                                    if (mode == 1) { val nv = (drag.value + d.x / w).coerceIn(0f, 1f); scope.launch { drag.snapTo(nv) } }
                                    else { val nv = (infoPos.value + d.x / w).coerceIn(0f, 1f); scope.launch { infoPos.snapTo(nv) } }
                                }
                            }
                            val v = tracker.calculateVelocity().x / w
                            if (mode == 1) {
                                if (v > 0.35f || drag.value > 0.3f) scope.launch { drag.animateTo(1f, androidx.compose.animation.core.tween(160)); closeChat(true) }
                                else scope.launch { drag.animateTo(0f, springSpec) }
                            } else if (mode == 2) {
                                val open = when { v < -0.35f -> true; v > 0.35f -> false; else -> infoPos.value < 0.7f }
                                showInfo(open)
                            }
                        }
                    }
            ) {
                ChatScreen(
                    id, jump, onJumpHandled = onJumpHandled, onBack = { closeChat(false) },
                    onSearch = onSearchChat, onInfo = { showInfo(true) }, pagerState = pages,
                )
                if (infoPos.value < 0.999f) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f * (1f - infoPos.value)))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { showInfo(false) })
                    Column(
                        Modifier.fillMaxSize().padding(start = 48.dp)
                            .graphicsLayer { translationX = infoPos.value * w; shadowElevation = 24f }
                            .background(C.side)
                    ) {
                        TopBar("Details", onBack = { showInfo(false) }, navIcon = Icons.Filled.Close)
                        ChatInfo(id, onSearch = { showInfo(false); onSearchChat() })
                    }
                }
            }
        }
    }
}

/** The Messages tab: Discord's full-width DM list. */
@Composable
private fun MessagesTab(onOpen: (String) -> Unit, onSearch: () -> Unit, onAddConvo: () -> Unit, pickFiles: () -> Unit, pickFolder: () -> Unit, onPins: () -> Unit = {}) {
    val chans = Store.channels
    if (Store.loaded && chans.isEmpty()) { EmptyState(onAddConvo, pickFiles, pickFolder) {}; return }
    val dms = remember(chans, Store.dmSort) { sortDms(chans.filter { it.kind != "guild" }) }
    val ctx = LocalContext.current
    Box(Modifier.fillMaxSize().background(C.bg)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Messages", color = C.white, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                SortMenu(Store.dmSort, "Most recent") { Store.changeDmSort(it) }
                Row(
                    Modifier.clip(RoundedCornerShape(20.dp)).background(C.side).clickable(onClick = onAddConvo).padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Add, null, tint = C.text, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Chat", color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Row(
                Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp)).background(C.side)
                    .clickable(onClick = onSearch).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, null, tint = C.muted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Search", color = C.muted, fontSize = 15.sp)
            }
            Spacer(Modifier.height(6.dp))
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 88.dp)) {
                item(key = "pins") { PinnedRow(onPins) }
                items(dms, key = { it.id }) { c ->
                    Box(Modifier.animateItem()) { ChannelRow(c, onClick = { onOpen(c.id) }, onLong = { copyId(ctx, c) }) }
                }
            }
        }
        // Discord's floating button, here for search
        Box(
            Modifier.align(Alignment.BottomEnd).padding(16.dp).size(56.dp).clip(CircleShape).background(C.blurple).clickable(onClick = onSearch),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.ManageSearch, "Search messages", tint = Color.White) }
    }
}

/** "Pinned Messages" entry at the top of the DM list. */
@Composable
private fun PinnedRow(onClick: () -> Unit) {
    val n = Store.pins.size
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(C.blurple), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.PushPin, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text("Pinned Messages", color = C.white, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(if (n == 0) "Long-press a message to pin it" else "$n pinned", color = C.muted, fontSize = 13.sp)
        }
        Icon(Icons.Filled.ChevronRight, null, tint = C.muted)
    }
}

@Composable
private fun PinsScreen(onBack: () -> Unit, onOpen: (String, Long) -> Unit) {
    var list by remember { mutableStateOf<List<AttItem>?>(null) }
    LaunchedEffect(Store.pins) { list = withContext(Dispatchers.IO) { Store.db.pinned() } }
    val names = remember(Store.channels) { Store.channels.associateBy { it.id } }
    Column(Modifier.fillMaxSize().background(C.bg)) {
        TopBar("Pinned Messages", onBack = onBack, subtitle = list?.let { "${it.size} pinned" })
        val l = list
        when {
            l == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = C.blurple) }
            l.isEmpty() -> Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Filled.PushPin, null, tint = C.muted, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(12.dp))
                Text("No pinned messages yet", color = C.white, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Long-press any message and tap Pin Message.", color = C.muted, textAlign = TextAlign.Center)
            }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(l, key = { it.msg.id }) { p ->
                    val c = names[p.channel]
                    Column(
                        Modifier.fillMaxWidth().animateItem().combinedClickable(
                            onClick = { onOpen(p.channel, p.msg.id) }, onLongClick = { Store.togglePin(p.msg.id) },
                        ).padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.PushPin, null, tint = C.blurple, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                (if (c?.kind == "guild") "#" else "@") + (c?.name ?: "?") + (c?.guild?.let { " · $it" } ?: ""),
                                color = C.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(Modifier.padding(top = 6.dp)) {
                            Avatar(Store.name, 36.dp, Store.avatar)
                            Column(Modifier.padding(start = 12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(Store.name, color = C.white, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                    Spacer(Modifier.width(8.dp))
                                    Text(Fmt.stamp(p.msg.ts, Store.use24h), color = C.muted, fontSize = 12.sp)
                                }
                                if (p.msg.content.isNotBlank()) Text(
                                    Markdown.render(p.msg.content, true, Store.use24h), color = C.text, fontSize = 15.sp,
                                    maxLines = 6, overflow = TextOverflow.Ellipsis,
                                )
                                if (p.msg.attachments.isNotEmpty()) Text(
                                    "📎 " + p.msg.attachments.joinToString(", ") { Fmt.fileName(it) },
                                    color = C.link, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = C.divider.copy(alpha = 0.4f))
                }
                item { Text("Long-press a pin to unpin it.", color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(16.dp)) }
            }
        }
    }
}

/** Asked once: which layout to use. Tabs is recommended. */
@Composable
fun LayoutChooser(onPick: (String) -> Unit) {
    var pick by remember { mutableStateOf("tabs") }
    androidx.compose.ui.window.Dialog(onDismissRequest = {}, properties = androidx.compose.ui.window.DialogProperties(dismissOnClickOutside = false)) {
        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(C.bg).padding(20.dp)) {
            Text("Choose a layout", color = C.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("You can change this later in You → Appearance.", color = C.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
            LayoutOption("tabs", "Tabs", "Recommended", "Servers · Messages · Attachments · You at the bottom. Chats open full screen; swipe from the left to go back.", pick == "tabs") { pick = "tabs" }
            Spacer(Modifier.height(10.dp))
            LayoutOption("classic", "Classic panels", null, "Server rail and DMs side by side. Swipe the chat left and right to show the sidebar and profile.", pick == "classic") { pick = "classic" }
            Spacer(Modifier.height(16.dp))
            BigButton("Continue", Icons.Filled.Check) { onPick(pick) }
        }
    }
}

@Composable
fun LayoutOption(key: String, title: String, badge: String?, body: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.side)
            .border(2.dp, if (selected) C.blurple else Color.Transparent, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // little phone sketch of the layout
        Box(Modifier.size(44.dp, 72.dp).clip(RoundedCornerShape(8.dp)).background(C.rail).padding(4.dp)) {
            if (key == "tabs") {
                Column(Modifier.fillMaxSize()) {
                    repeat(4) { Box(Modifier.padding(vertical = 2.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(C.selected)) }
                    Spacer(Modifier.weight(1f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { repeat(4) { Box(Modifier.size(5.dp).clip(CircleShape).background(C.muted)) } }
                }
            } else Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(9.dp)) { repeat(4) { Box(Modifier.padding(vertical = 2.dp).size(8.dp).clip(CircleShape).background(C.blurple)) } }
                Spacer(Modifier.width(3.dp))
                Column(Modifier.weight(1f)) { repeat(5) { Box(Modifier.padding(vertical = 2.dp).fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(C.selected)) } }
            }
        }
        Column(Modifier.padding(start = 14.dp).weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = C.white, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                if (badge != null) Text(
                    badge.uppercase(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(6.dp)).background(C.blurple).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Text(body, color = C.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun BottomBar(current: String, onPick: (String) -> Unit) {
    Column(Modifier.background(C.rail)) {
        HorizontalDivider(color = C.divider.copy(alpha = 0.5f))
        Row(Modifier.fillMaxWidth().height(60.dp)) {
            if (Store.tabsLayout) {
                BottomItem("servers", "Servers", Icons.Filled.Dns, current, onPick)
                BottomItem("home", "Messages", Icons.Filled.ChatBubble, current, onPick)
                BottomItem("media", "Attachments", Icons.Filled.Attachment, current, onPick)
            } else {
                BottomItem("home", "Home", Icons.Filled.Forum, current, onPick)
                BottomItem("media", "Media", Icons.Filled.PhotoLibrary, current, onPick)
            }
            BottomItem("settings", "You", null, current, onPick, onLong = { Store.showSwitcher = true })
        }
    }
}

@Composable
private fun RowScope.BottomItem(key: String, label: String, icon: ImageVector?, current: String, onPick: (String) -> Unit, onLong: (() -> Unit)? = null) {
    val sel = current == key
    val tint by androidx.compose.animation.animateColorAsState(if (sel) C.white else C.muted, label = "tint")
    val scale by androidx.compose.animation.core.animateFloatAsState(if (sel) 1.08f else 1f, label = "scale")
    Column(
        Modifier.weight(1f).fillMaxHeight()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null,
                onClick = { onPick(key) }, onLongClick = onLong,
            ),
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
private fun Onboarding(pickIndex: () -> Unit, pickFiles: () -> Unit, pickFolder: () -> Unit, browse: () -> Unit, pickWithApp: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(C.bg).verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(88.dp).clip(RoundedCornerShape(28.dp)).background(C.blurple), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Forum, null, tint = Color.White, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text("Welcome to Disread", color = C.white, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("How do you want to add your Discord data?", color = C.muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        ChoiceCard("Drop everything", "Give Disread the whole data package (ZIP or unzipped folder). Names, friends and every chat are set up for you.") {
            DropEverything(browse, pickWithApp, pickFiles, pickFolder) {}
        }
        Spacer(Modifier.height(14.dp))
        ChoiceCard("Select & drop", "Start with index.json for names, then add only the conversations you want.") {
            BigButton("Choose index.json", Icons.Filled.ListAlt, color = C.bg, onClick = pickIndex)
        }
        Spacer(Modifier.height(16.dp))
        TextButton({ Store.skipIndexStep() }) { Text("Skip for now", color = C.muted) }
        if (Store.profiles.size > 1) TextButton({ Store.showSwitcher = true }) { Text("Switch profile", color = C.muted) }
    }
}

/** The ways to hand over a whole package. */
@Composable
private fun DropEverything(browse: () -> Unit, pickWithApp: () -> Unit, pickFiles: () -> Unit, pickFolder: () -> Unit, done: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BigButton("Browse phone storage (recommended)", Icons.Filled.FolderOpen) { done(); browse() }
        BigButton("Open with a file app", Icons.Filled.Apps, color = C.selected) { done(); pickWithApp() }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { BigButton("Android: ZIP", Icons.Filled.Description, color = C.selected) { done(); pickFiles() } }
            Box(Modifier.weight(1f)) { BigButton("Android: folder", Icons.Filled.Folder, color = C.selected) { done(); pickFolder() } }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { Store.freshImport = !Store.freshImport }.padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(Store.freshImport, { Store.freshImport = it }, colors = CheckboxDefaults.colors(checkedColor = C.blurple))
            Column {
                Text("Replace everything in this profile", color = C.text, fontSize = 14.sp)
                Text("Rebuilds the profile from the package", color = C.muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ChoiceCard(title: String, body: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.side).padding(16.dp)) {
        Text(title, color = C.white, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(body, color = C.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
        content()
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
    val p = Store.importProgress
    val shown by androidx.compose.animation.core.animateFloatAsState(p ?: 0f, label = "progress")
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(32.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.bg).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Importing", color = C.white, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            if (p != null) LinearProgressIndicator(
                progress = { shown }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = C.blurple, trackColor = C.rail,
            ) else LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), color = C.blurple, trackColor = C.rail,
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                Text(status, color = C.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (p != null) Text("${(p * 100).toInt()}%", color = C.white, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Text("Keep the app open", color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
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
internal fun BigButton(label: String, icon: ImageVector, color: Color = C.blurple, onClick: () -> Unit) {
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
internal fun TopBar(title: String, prefix: String? = null, onBack: (() -> Unit)?, subtitle: String? = null, navIcon: ImageVector = Icons.AutoMirrored.Filled.ArrowBack, onTitle: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Column(Modifier.background(C.bg)) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onBack) { Icon(navIcon, "Back", tint = C.muted) }
            else Spacer(Modifier.width(12.dp))
            if (prefix != null) Text(prefix, color = C.muted, fontSize = 22.sp, modifier = Modifier.padding(end = 6.dp))
            Column(Modifier.weight(1f).then(if (onTitle != null) Modifier.clickable(onClick = onTitle) else Modifier)) {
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
    serversOnly: Boolean = false,
) {
    val chans = Store.channels
    if (Store.loaded && chans.isEmpty()) { EmptyState(onAddConvo, pickFiles, pickFolder, onSettings); return }
    if (serversOnly && Store.loaded && chans.none { it.kind == "guild" }) {
        Box(Modifier.fillMaxSize().background(C.bg).padding(32.dp), contentAlignment = Alignment.Center) {
            Text("No server messages in this export.\nYour DMs are in the Messages tab.", color = C.muted, textAlign = TextAlign.Center)
        }
        return
    }

    var guild by rememberSaveable { mutableStateOf(Store.lastGuild) }
    var find by rememberSaveable { mutableStateOf("") }
    val guilds = remember(chans) { chans.filter { it.kind == "guild" }.groupBy { it.guild ?: "Unknown server" } }
    val names = remember(guilds, Store.serverSort) {
        val total = guilds.mapValues { (_, l) -> l.sumOf { it.count } }
        val atts = guilds.mapValues { (_, l) -> l.sumOf { it.attachments } }
        when (Store.serverSort) {
            "most" -> guilds.keys.sortedByDescending { total[it] ?: 0 }
            "least" -> guilds.keys.sortedBy { total[it] ?: 0 }
            "attMost" -> guilds.keys.sortedByDescending { atts[it] ?: 0 }
            "attLeast" -> guilds.keys.sortedBy { atts[it] ?: 0 }
            else -> guilds.keys.sortedBy { it.lowercase() }
        }
    }
    if (guild != null && guild !in guilds) guild = null
    if (serversOnly && guild == null) guild = names.firstOrNull()
    val ctx = LocalContext.current

    val sheetPos = remember { androidx.compose.animation.core.Animatable(1f) }   // 1 = hidden, 0 = fully open
    val sheetScope = rememberCoroutineScope()
    val sheetSpring = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.86f, stiffness = 380f)
    fun sheet(open: Boolean, v: Float = 0f) = sheetScope.launch {
        if (Store.noMotion) sheetPos.snapTo(if (open) 0f else 1f) else sheetPos.animateTo(if (open) 0f else 1f, sheetSpring, v)
    }
    androidx.activity.compose.BackHandler(enabled = sheetPos.targetValue < 1f) { sheet(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val sheetH = constraints.maxHeight * 0.86f
    // drag that follows the finger: dy in px, release with velocity
    val sheetDrag = Modifier.pointerInput(sheetH) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            var moved = 0f; var dragging = false
            while (true) {
                val ev = awaitPointerEvent()
                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed) break
                val dy = c.position.y - c.previousPosition.y
                tracker.addPosition(c.uptimeMillis, c.position)
                moved += dy
                if (!dragging && kotlin.math.abs(moved) > slop * 0.5f) dragging = true
                if (dragging) {
                    c.consume()
                    val nv = (sheetPos.value + dy / sheetH).coerceIn(0f, 1f)
                    sheetScope.launch { sheetPos.snapTo(nv) }
                }
            }
            if (!dragging) { sheet(sheetPos.value > 0.5f); return@awaitEachGesture }   // tap toggles
            val v = tracker.calculateVelocity().y / sheetH
            sheet(when { v < -0.4f -> true; v > 0.4f -> false; else -> sheetPos.value < 0.55f }, v)
        }
    }

    Row(Modifier.fillMaxSize()) {
        // server rail
        Column(
            Modifier.width(72.dp).fillMaxHeight().background(C.rail).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!serversOnly) {
                RailItem(guild == null, C.blurple, onClick = { guild = null; Store.rememberGuild(null) }) {
                    Icon(Icons.Filled.Forum, "Direct Messages", tint = Color.White)
                }
                HorizontalDivider(Modifier.width(32.dp).padding(vertical = 2.dp), color = C.divider, thickness = 2.dp)
            }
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
                if (guild == null) SortMenu(Store.dmSort, "Most recent") { Store.changeDmSort(it) }
                IconButton(onAddConvo) { Icon(Icons.Filled.AddComment, "Add conversation", tint = C.muted) }
            }
            Row(
                Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp)).background(C.rail)
                    .clickable(onClick = onSearch).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, null, tint = C.muted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Search", color = C.muted, fontSize = 15.sp)
            }
            Spacer(Modifier.height(8.dp))
          if (find.isNotBlank()) {
            val q = find.trim().removePrefix("@").lowercase()
            val hits = chans.filter {
                it.name.lowercase().contains(q) || it.username?.lowercase()?.contains(q) == true ||
                    it.userId == q || it.id == q || it.guild?.lowercase()?.contains(q) == true
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 16.dp)) {
                item {
                    Text(
                        if (hits.isEmpty()) "NO MATCHES" else "CONVERSATIONS — ${hits.size}", color = C.muted, fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 4.dp),
                    )
                }
                items(hits, key = { "f" + it.id }) { c ->
                    Box(Modifier.animateItem()) { ChannelRow(c, onClick = { onOpen(c.id) }, onLong = { copyId(ctx, c) }) }
                }
            }
          } else
          androidx.compose.animation.Crossfade(targetState = guild, animationSpec = androidx.compose.animation.core.tween(200), label = "guild") { g ->
            val list = if (g == null) sortDms(chans.filter { it.kind != "guild" })
            else guilds[g].orEmpty().sortedBy { it.name.lowercase() }
            if (g == null && list.isEmpty()) {
                Text("No direct messages. Pick a server on the left.", color = C.muted, modifier = Modifier.padding(16.dp))
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 16.dp)) {
                if (g == null) item(key = "pins") { PinnedRow { Store.showPins = true } }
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

    // the small box at the bottom: swipe it up or tap it
    if (names.isNotEmpty()) Box(
        Modifier.align(Alignment.BottomCenter).padding(start = 80.dp, end = 12.dp, bottom = 10.dp)
            .graphicsLayer { alpha = sheetPos.value.coerceIn(0f, 1f); translationY = (1f - sheetPos.value) * -40f }
            .clip(RoundedCornerShape(18.dp)).background(C.rail).then(sheetDrag)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(C.muted))
            Spacer(Modifier.height(5.dp))
            Text("All servers · ${names.size}", color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    // scrim + sheet
    if (sheetPos.value < 0.999f) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f * (1f - sheetPos.value)))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { sheet(false) }
        )
        var sq by remember { mutableStateOf("") }
        val shown = remember(names, sq) { names.filter { it.lowercase().contains(sq.trim().lowercase()) } }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(with(androidx.compose.ui.platform.LocalDensity.current) { sheetH.toDp() })
                .graphicsLayer { translationY = sheetPos.value * sheetH }
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(C.side)
        ) {
            Column(Modifier.fillMaxWidth().then(sheetDrag).padding(top = 10.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.width(40.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(C.muted))
                Text("Servers", color = C.white, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                SortMenu(Store.serverSort, "A–Z") { Store.changeServerSort(it) }
            }
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp))
                    .background(C.rail).padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, null, tint = C.muted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (sq.isEmpty()) Text("Search servers", color = C.muted, fontSize = 15.sp)
                    androidx.compose.foundation.text.BasicTextField(
                        sq, { sq = it }, singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = C.white, fontSize = 15.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(C.blurple), modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (sq.isNotEmpty()) IconButton({ sq = "" }, Modifier.size(32.dp)) { Icon(Icons.Filled.Close, "Clear", tint = C.muted, modifier = Modifier.size(18.dp)) }
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 24.dp)) {
                if (shown.isEmpty()) item { Text("No servers match", color = C.muted, modifier = Modifier.padding(16.dp)) }
                items(shown, key = { "s$it" }) { g ->
                    val chs = guilds[g].orEmpty()
                    val sel = g == guild
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (sel) C.selected else Color.Transparent)
                            .clickable { guild = g; Store.rememberGuild(g); sheet(false) }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(if (sel) 14.dp else 22.dp)).background(C.forName(g)), contentAlignment = Alignment.Center) {
                            Text(initials(g), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        }
                        Column(Modifier.padding(start = 14.dp).weight(1f)) {
                            Text(g, color = C.white, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${chs.size} channel${if (chs.size == 1) "" else "s"} · ${"%,d".format(chs.sumOf { it.count })} messages · ${"%,d".format(chs.sumOf { it.attachments })} attachments",
                                color = C.muted, fontSize = 12.sp,
                            )
                        }
                        if (sel) Icon(Icons.Filled.Check, null, tint = C.blurple)
                    }
                }
            }
        }
    }
    }
}

private fun copyId(ctx: Context, c: Channel) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    if (c.userId != null) {
        cm.setPrimaryClip(sensitiveClip("Discord user ID", c.userId))
        Toast.makeText(ctx, "Copied ${c.name}'s user ID", Toast.LENGTH_SHORT).show()
    } else {
        Toast.makeText(ctx, "No user ID for this chat yet. Import its channel.json (Add conversation, or the Messages folder)", Toast.LENGTH_LONG).show()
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
internal fun ChannelRow(c: Channel, onClick: () -> Unit, onLong: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val bg by androidx.compose.animation.animateColorAsState(
        when { pressed -> C.selected; Store.lastOpened == c.id -> C.selected.copy(alpha = 0.6f); else -> Color.Transparent },
        androidx.compose.animation.core.tween(120), label = "row",
    )
    Row(
        Modifier.fillMaxWidth().padding(vertical = 1.dp).clip(RoundedCornerShape(8.dp)).background(bg)
            .combinedClickable(interactionSource = src, indication = null, onClick = onClick, onLongClick = onLong)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (c.kind) {
            "guild" -> Text("#", color = C.muted, fontSize = 22.sp, modifier = Modifier.width(36.dp), textAlign = TextAlign.Center)
            "group" -> Box(Modifier.size(40.dp).clip(CircleShape).background(C.forName(c.name)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Group, null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            else -> Avatar(c.name, 40.dp)
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    c.name, color = C.white, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.weight(1f))
                Text(Fmt.ago(c.last), color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
            }
            val preview = c.preview?.takeIf { it.isNotBlank() }?.let { "${Store.name}: ${it.replace('\n', ' ')}" } ?: "${Store.name} sent an attachment"
            if (Store.previews) Text(preview, color = C.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
internal fun EmptyState(onAddConvo: () -> Unit, pickFiles: () -> Unit, pickFolder: () -> Unit, onSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(C.bg).verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(88.dp).clip(RoundedCornerShape(28.dp)).background(C.blurple), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Forum, null, tint = Color.White, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text("Disread", color = C.white, fontSize = 26.sp, fontWeight = FontWeight.Bold)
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
private fun ChatScreen(
    id: String, jumpTo: Long?, onJumpHandled: () -> Unit, onBack: () -> Unit, onSearch: () -> Unit, onInfo: () -> Unit,
    pagerState: androidx.compose.foundation.pager.PagerState? = null,
) {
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
    // Messages / Attachments / Spoilers are swipeable pages, like Discord's tabs.
    val tabScope = rememberCoroutineScope()
    val pager = pagerState ?: androidx.compose.foundation.pager.rememberPagerState(initialPage = Store.tab(id)) { 3 }
    val tab = pager.currentPage
    LaunchedEffect(tab) { Store.saveTab(id, tab) }
    fun setTab(n: Int) { tabScope.launch { if (Store.noMotion) pager.scrollToPage(n) else pager.animateScrollToPage(n) } }
    val scope = rememberCoroutineScope()
    var sheetFor by remember { mutableStateOf<Msg?>(null) }
    val atts = remember(msgs) { msgs.orEmpty().flatMap { m -> m.attachments.map { AttItem(m, it, id) } } }
    val spoilers = remember(atts) { atts.filter { isSpoiler(it) } }
    fun jumpToMsg(mid: Long) { setTab(0); indexOf[mid]?.let { pendingIndex = it; highlight = mid } }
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
            if (i >= 0) { pager.scrollToPage(0); state.scrollToItem(i); highlight = jumpTo }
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
            onOlder = { if (hits.isNotEmpty()) goTo((pos + 1) % hits.size) },
            onNewer = { if (hits.isNotEmpty()) goTo(if (pos > 0) pos - 1 else hits.lastIndex) },
            onClose = { finding = false; fq = "" },
            anyWord = anyWord, onAnyWord = { anyWord = it },
        ) else TopBar(
            ch?.name ?: "", prefix = if (isGuild) "#" else "@", onBack = onBack, subtitle = ch?.username?.let { "@$it" },
            navIcon = if (Store.tabsLayout) Icons.AutoMirrored.Filled.ArrowBack else Icons.Filled.Menu, onTitle = onInfo,
        ) {
            IconButton({ finding = true; setTab(0) }) { Icon(Icons.Filled.Search, "Find in this chat", tint = C.muted) }
            IconButton(onInfo) { Icon(if (isGuild) Icons.Filled.Group else Icons.Filled.AccountCircle, "Profile", tint = C.muted) }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "More", tint = C.muted) }
                DropdownMenu(menu, { menu = false }, containerColor = C.rail) {
                    DropdownMenuItem(
                        text = { Text("Jump to date") }, onClick = { menu = false; showDate = true },
                        leadingIcon = { Icon(Icons.Filled.CalendarMonth, null) },
                    )
                    DropdownMenuItem(
                        text = { Text("Search with results list") }, onClick = { menu = false; onSearch() },
                        leadingIcon = { Icon(Icons.Filled.ManageSearch, null) },
                    )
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
            Tab(tab == 0, { setTab(0) }, text = { Text("Messages") }, unselectedContentColor = C.muted)
            Tab(tab == 1, { setTab(1) }, text = { Text("Attachments ${atts.size}", maxLines = 1) }, unselectedContentColor = C.muted)
            Tab(tab == 2, { setTab(2) }, text = { Text("Spoilers ${spoilers.size}", maxLines = 1) }, unselectedContentColor = C.muted)
        }
        if (l == null) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = C.blurple) }
        else androidx.compose.foundation.pager.HorizontalPager(
            pager, Modifier.weight(1f).fillMaxWidth(), userScrollEnabled = !finding, beyondViewportPageCount = 1,
        ) { page ->
            when (page) {
                1, 2 -> AttachmentList(
                    if (page == 1) atts else spoilers,
                    empty = if (page == 1) "No attachments in this chat" else "No spoiler attachments in this chat",
                    onJump = { jumpToMsg(it.msg.id) },
                )
                else -> Column(Modifier.fillMaxSize()) {
                    if (l.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text("No messages", color = C.muted) }
                    else Box(Modifier.weight(1f).fillMaxWidth()) {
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
                        // Jump to the first message (top) or the newest one (bottom).
                        Column(
                            Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            JumpButton(Icons.Filled.KeyboardDoubleArrowUp, "Jump to first message") {
                                tabScope.launch { state.scrollToItem(l.size) }
                            }
                            JumpButton(Icons.Filled.KeyboardDoubleArrowDown, "Jump to newest message") {
                                tabScope.launch { state.scrollToItem(0) }
                            }
                        }
                    }
                    if (!finding) Composer(ch)
                }
            }
        }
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
private fun AttachmentList(all: List<AttItem>, empty: String, showChat: Boolean = false, onJump: (AttItem) -> Unit) {
    if (all.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(empty, color = C.muted) }
        return
    }
    val names = remember(Store.channels) { Store.channels.associateBy { it.id } }
    var q by rememberSaveable { mutableStateOf("") }
    val items = remember(all, q, names) {
        val n = q.trim().lowercase()
        if (n.isEmpty()) all else all.filter {
            Fmt.fileName(it.url).lowercase().contains(n) || it.msg.content.lowercase().contains(n) ||
                names[it.channel]?.name?.lowercase()?.contains(n) == true
        }
    }
    Column(Modifier.fillMaxSize()) {
    Row(
        Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp).fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp))
            .background(C.side).padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, null, tint = C.muted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (q.isEmpty()) Text("Search attachments", color = C.muted, fontSize = 15.sp)
            androidx.compose.foundation.text.BasicTextField(
                q, { q = it }, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = C.white, fontSize = 15.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(C.blurple), modifier = Modifier.fillMaxWidth(),
            )
        }
        if (q.isNotEmpty()) IconButton({ q = "" }, Modifier.size(32.dp)) { Icon(Icons.Filled.Close, "Clear", tint = C.muted, modifier = Modifier.size(18.dp)) }
    }
    if (q.isNotBlank()) Text("${items.size} of ${all.size}", color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 16.dp, top = 6.dp))
    if (items.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No matching attachments", color = C.muted) }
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
}

@Composable
private fun MediaScreen(onBack: (() -> Unit)?, onOpen: (String, Long) -> Unit) {
    val pager = androidx.compose.foundation.pager.rememberPagerState { 2 }
    val tab = pager.currentPage
    val pageScope = rememberCoroutineScope()
    fun setTab(n: Int) { pageScope.launch { if (Store.noMotion) pager.scrollToPage(n) else pager.animateScrollToPage(n) } }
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
            Tab(tab == 0, { setTab(0) }, text = { Text("Attachments ${l.size}", maxLines = 1) }, unselectedContentColor = C.muted)
            Tab(tab == 1, { setTab(1) }, text = { Text("Spoilers ${spoilers.size}", maxLines = 1) }, unselectedContentColor = C.muted)
        }
        androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
            AttachmentList(
                if (page == 0) l else spoilers,
                empty = if (page == 0) "No attachments yet" else "No spoiler attachments",
                showChat = true,
                onJump = { onOpen(it.channel, it.msg.id) },
            )
        }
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

/** Right-hand panel, like Discord's member list / user profile. */
@Composable
private fun ChatInfo(id: String, onSearch: () -> Unit) {
    val ch = Store.channels.firstOrNull { it.id == id } ?: return
    val ctx = LocalContext.current
    var counts by remember(id) { mutableStateOf<Pair<Int, Int>?>(null) }
    LaunchedEffect(id) {
        counts = withContext(Dispatchers.IO) {
            val a = Store.db.messages(id).flatMap { m -> m.attachments.map { AttItem(m, it, id) } }
            a.size to a.count { isSpoiler(it) }
        }
    }
    Column(Modifier.fillMaxSize().background(C.side).verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(130.dp)) {
            Box(Modifier.fillMaxWidth().height(90.dp).background(C.forName(ch.name)))
            Box(Modifier.align(Alignment.BottomStart).padding(start = 16.dp).size(84.dp).clip(CircleShape).background(C.side).padding(6.dp)) {
                if (ch.kind == "guild") Box(Modifier.fillMaxSize().clip(CircleShape).background(C.selected), contentAlignment = Alignment.Center) {
                    Text("#", color = C.white, fontSize = 34.sp)
                } else Avatar(ch.name, 72.dp)
            }
        }
        Column(Modifier.padding(16.dp)) {
            Text(ch.name, color = C.white, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            ch.username?.let { Text(it, color = C.text, fontSize = 15.sp) }
            ch.guild?.let { Text(it, color = C.muted, fontSize = 14.sp) }
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.bg).padding(16.dp)) {
                InfoLine("MESSAGES", "%,d".format(ch.count))
                InfoLine("FIRST MESSAGE", Fmt.divider(ch.first))
                InfoLine("LAST MESSAGE", Fmt.divider(ch.last))
                counts?.let { (a, s) -> InfoLine("ATTACHMENTS", "%,d  ·  %,d spoilers".format(a, s)) }
                if (ch.userId != null) InfoLine("USER ID", ch.userId)
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.bg)) {
                SheetItem("Search messages", Icons.Filled.Search, onSearch)
                if (ch.kind != "guild") SheetItem(if (ch.userId != null) "Copy User ID" else "Copy Channel ID", Icons.Filled.ContentCopy) { copyId(ctx, ch) }
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Text(label, color = C.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
    Text(value, color = C.text, fontSize = 15.sp, modifier = Modifier.padding(bottom = 10.dp))
}

/** Full-screen photo: pinch to zoom, double-tap to zoom, drag down to dismiss. */
@Composable
private fun ImageViewer(uri: Uri, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, uri) { value = withContext(Dispatchers.IO) { Images.loadFull(ctx, uri) } }
    var scale by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var dismissY by remember { mutableStateOf(0f) }
    val shown = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, androidx.compose.animation.core.tween(180)) }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val fade = (1f - kotlin.math.abs(dismissY) / 900f).coerceIn(0f, 1f) * shown.value
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.95f * fade))
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { if (scale > 1f) { scale = 1f; pan = androidx.compose.ui.geometry.Offset.Zero } else scale = 2.5f })
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, p, z, _ ->
                        scale = (scale * z).coerceIn(1f, 6f)
                        if (scale > 1f) pan += p else dismissY += p.y
                    }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do { val e = awaitPointerEvent() } while (e.changes.any { it.pressed })
                        if (scale <= 1f && kotlin.math.abs(dismissY) > 220f) onDismiss() else dismissY = 0f
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            bmp?.let {
                Image(
                    it, null, Modifier.fillMaxWidth().graphicsLayer {
                        scaleX = scale; scaleY = scale
                        translationX = pan.x; translationY = pan.y + dismissY
                    },
                    contentScale = ContentScale.Fit,
                )
            }
            IconButton(onDismiss, Modifier.align(Alignment.TopStart).padding(8.dp)) {
                Icon(Icons.Filled.Close, "Close", tint = Color.White.copy(alpha = fade))
            }
        }
    }
}

/** Built-in browser over phone storage, so a ZIP is picked (not opened) and folders of any depth work. */
@Composable
private fun FileBrowser(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val root = remember { android.os.Environment.getExternalStorageDirectory() }
    var dir by remember { mutableStateOf(java.io.File(root, "Download").takeIf { it.isDirectory } ?: root) }
    var granted by remember { mutableStateOf(hasStorage(ctx)) }
    val askOld = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted = it }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) granted = hasStorage(ctx) }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs) }
    }
    var confirm by remember { mutableStateOf<java.io.File?>(null) }
    androidx.activity.compose.BackHandler { if (dir != root && dir.parentFile != null) dir = dir.parentFile!! else onClose() }

    Column(Modifier.fillMaxSize().background(C.bg)) {
        TopBar(if (Store.browsePhotos) "Choose your photo folder" else "Choose your package", onBack = onClose, subtitle = dir.path.removePrefix(root.path).ifEmpty { "/" }.let { "Storage$it" }, navIcon = Icons.Filled.Close)
        if (!granted) {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.FolderOpen, null, tint = C.muted, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(12.dp))
                Text("Allow file access", color = C.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Disread needs permission to read your storage to open the data package. It has no internet access, so nothing leaves your phone.",
                    color = C.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 12.dp),
                )
                BigButton("Allow", Icons.Filled.Check) {
                    if (android.os.Build.VERSION.SDK_INT >= 30) {
                        val i = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                        try { ctx.startActivity(i) } catch (e: Exception) { ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                    } else askOld.launch(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                }
            }
            return@Column
        }
        val listed = remember(dir) {
            (dir.listFiles()?.toList().orEmpty()).filter { !it.name.startsWith(".") }
                .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
        }
        // Search this folder and everything inside it.
        var fq by remember { mutableStateOf("") }
        var found by remember { mutableStateOf<List<java.io.File>?>(null) }
        LaunchedEffect(fq, dir) {
            val q = fq.trim().lowercase()
            if (q.isEmpty()) { found = null; return@LaunchedEffect }
            delay(250)
            found = withContext(Dispatchers.IO) {
                val out = ArrayList<java.io.File>()
                fun go(d: java.io.File, depth: Int) {
                    if (depth > 6 || out.size >= 300) return
                    val kids = d.listFiles() ?: return
                    for (k in kids) {
                        if (k.name.startsWith(".")) continue
                        if (k.name.lowercase().contains(q)) out += k
                        if (k.isDirectory && k.name != "Android") go(k, depth + 1)
                    }
                }
                go(dir, 0)
                out.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            }
        }
        val entries = found ?: listed
        Row(
            Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp).fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp))
                .background(C.rail).padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Search, null, tint = C.muted, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (fq.isEmpty()) Text("Search files and folders", color = C.muted, fontSize = 15.sp)
                androidx.compose.foundation.text.BasicTextField(
                    fq, { fq = it }, singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = C.white, fontSize = 15.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(C.blurple), modifier = Modifier.fillMaxWidth(),
                )
            }
            if (fq.isNotEmpty()) IconButton({ fq = "" }, Modifier.size(32.dp)) { Icon(Icons.Filled.Close, "Clear", tint = C.muted, modifier = Modifier.size(18.dp)) }
        }
        if (found != null) Text(
            "${found!!.size}${if (found!!.size >= 300) "+" else ""} matches in this folder and below",
            color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 16.dp, top = 6.dp),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (dir != root) Box(Modifier.weight(1f)) {
                BigButton("Up", Icons.Filled.ArrowUpward, color = C.side) { dir.parentFile?.let { dir = it } }
            }
            Box(Modifier.weight(2f)) {
                BigButton(if (Store.browsePhotos) "Use for photos" else "Use this folder", Icons.Filled.Check) {
                    if (Store.browsePhotos) { Store.updatePhotoPath(dir); onClose() } else confirm = dir
                }
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(entries, key = { it.path }) { f ->
                val isZip = f.isFile && f.name.endsWith(".zip", true)
                val isData = f.isFile && (f.name.endsWith(".json", true) || f.name.endsWith(".csv", true))
                Row(
                    Modifier.fillMaxWidth().clickable {
                        when { f.isDirectory -> { dir = f; fq = "" }; Store.browsePhotos -> {}; isZip || isData -> confirm = f }
                    }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        when { f.isDirectory -> Icons.Filled.Folder; isZip -> Icons.Filled.FolderZip; isData -> Icons.Filled.Description; else -> Icons.Filled.InsertDriveFile },
                        null, tint = if (f.isDirectory || isZip || isData) C.blurple else C.muted,
                    )
                    Column(Modifier.padding(start = 16.dp).weight(1f)) {
                        Text(f.name, color = if (f.isDirectory || isZip || isData) C.white else C.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val where = if (found != null) f.parentFile?.path?.removePrefix(root.path)?.ifEmpty { "/" } else null
                        val size = if (f.isFile) android.text.format.Formatter.formatShortFileSize(ctx, f.length()) else null
                        listOfNotNull(size, where).joinToString(" · ").takeIf { it.isNotEmpty() }?.let {
                            Text(it, color = C.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (isZip) Text("IMPORT", color = C.blurple, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    confirm?.let { f ->
        AlertDialog(
            onDismissRequest = { confirm = null }, containerColor = C.bg,
            title = { Text("Import ${f.name}?", color = C.white) },
            text = {
                Column {
                    Text(
                        if (f.isDirectory) "Disread looks through this folder and every folder inside it." else "Disread reads everything in this file.",
                        color = C.text,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Checkbox(Store.freshImport, { Store.freshImport = it }, colors = CheckboxDefaults.colors(checkedColor = C.blurple))
                        Text("Replace everything in this profile", color = C.text, fontSize = 14.sp)
                    }
                }
            },
            confirmButton = { TextButton({ confirm = null; onClose(); Store.importPath(f) }) { Text("Import") } },
            dismissButton = { TextButton({ confirm = null }) { Text("Cancel") } },
        )
    }
}

private fun hasStorage(ctx: Context): Boolean =
    if (android.os.Build.VERSION.SDK_INT >= 30) android.os.Environment.isExternalStorageManager()
    else androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.READ_EXTERNAL_STORAGE) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED

@Composable
private fun CrashDialog(report: String, onDone: () -> Unit) {
    val ctx = LocalContext.current
    androidx.compose.ui.window.Dialog(onDismissRequest = onDone) {
        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(C.bg).padding(20.dp)) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(C.red.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.BugReport, null, tint = C.red)
            }
            Spacer(Modifier.height(12.dp))
            Text("Something went wrong", color = C.white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                "Disread ran into a problem and reopened. Please send this report to the developer so it can be fixed. " +
                    "It only contains technical details, no messages, and was saved only on this phone.",
                color = C.text, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
            )
            Box(Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(10.dp)).background(C.rail).verticalScroll(rememberScrollState()).padding(10.dp)) {
                Text(report, color = C.muted, fontSize = 11.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
            }
            Spacer(Modifier.height(14.dp))
            BigButton("Send report to developer", Icons.Filled.Share) {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "Disread crash report")
                    .putExtra(Intent.EXTRA_TEXT, report)
                try { ctx.startActivity(Intent.createChooser(send, "Send report")) } catch (e: Exception) {}
                onDone()
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton({
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Disread crash report", report))
                    Toast.makeText(ctx, "Report copied", Toast.LENGTH_SHORT).show()
                    onDone()
                }) { Text("Copy") }
                TextButton(onDone) { Text("Dismiss", color = C.muted) }
            }
        }
    }
}

/** Discord-style account switcher, one entry per profile (separate data and settings). */
@Composable
private fun ProfileSwitcher(onDone: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var removing by remember { mutableStateOf<Store.Profile?>(null) }
    ModalBottomSheet(onDismissRequest = onDone, containerColor = C.side, dragHandle = { BottomSheetDefaults.DragHandle(color = C.muted) }) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            Text("Switch Profiles", color = C.white, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally))
            Text(
                "Each profile keeps its own index, conversations and name.", color = C.muted, fontSize = 13.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp, bottom = 16.dp),
            )
            Column(Modifier.clip(RoundedCornerShape(12.dp)).background(C.bg)) {
                Store.profiles.forEachIndexed { i, p ->
                    if (i > 0) HorizontalDivider(color = C.divider.copy(alpha = 0.5f), modifier = Modifier.padding(start = 68.dp))
                    val current = p.id == Store.profileId
                    val img = remember(p.id, Store.avatar) { if (current) Store.avatar else Store.profileAvatar(p.id) }
                    val display = remember(p.id, Store.name) { if (current) Store.name else Store.profileName(p.id) }
                    Row(
                        Modifier.fillMaxWidth().combinedClickable(
                            onClick = { Store.switchProfile(p.id); onDone() },
                            onLongClick = { if (Store.profiles.size > 1) removing = p },
                        ).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(display, 40.dp, img)
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text(p.label, color = C.white, fontWeight = FontWeight.SemiBold)
                            Text(display, color = C.muted, fontSize = 13.sp)
                        }
                        if (Store.profiles.size > 1) IconButton({ removing = p }, Modifier.size(36.dp)) {
                            Icon(Icons.Filled.Delete, "Delete profile", tint = C.muted, modifier = Modifier.size(20.dp))
                        }
                        if (current) Box(Modifier.size(24.dp).clip(CircleShape).background(C.blurple), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        } else Box(Modifier.size(24.dp).clip(CircleShape).border(2.dp, C.muted, CircleShape))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (adding) {
                OutlinedTextField(newName, { newName = it }, label = { Text("Profile name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton({ adding = false }) { Text("Cancel") }
                    TextButton({ Store.addProfile(newName.trim()); onDone() }) { Text("Create") }
                }
            } else Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.bg).clickable { adding = true }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.PersonAdd, null, tint = C.text)
                Spacer(Modifier.width(16.dp))
                Text("Add a Profile", color = C.text, fontWeight = FontWeight.Medium)
            }

        }
    }
    removing?.let { p ->
        AlertDialog(
            onDismissRequest = { removing = null }, containerColor = C.bg,
            title = { Text("Delete ${p.label}?", color = C.white) },
            text = { Text("Its imported chats, indexes and settings are deleted from this phone. Your export files aren't touched.", color = C.text) },
            confirmButton = { TextButton({ Store.deleteProfile(p.id); removing = null }) { Text("Delete", color = C.red) } },
            dismissButton = { TextButton({ removing = null }) { Text("Cancel") } },
        )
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
        cm.setPrimaryClip(sensitiveClip(label, v))
        Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
        onDone()
    }
    ModalBottomSheet(onDismissRequest = onDone, containerColor = C.side, dragHandle = { BottomSheetDefaults.DragHandle(color = C.muted) }) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text(Fmt.stamp(m.ts, Store.use24h), color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
            Column(Modifier.clip(RoundedCornerShape(12.dp)).background(C.bg)) {
                val pinned = m.id in Store.pins
                SheetItem(if (pinned) "Unpin Message" else "Pin Message", Icons.Filled.PushPin) { Store.togglePin(m.id); onDone() }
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
private fun JumpButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(C.side.copy(alpha = 0.92f)).border(1.dp, C.divider, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = C.text, modifier = Modifier.size(22.dp)) }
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
    val body = remember(m.content, reveal, h24, find, Store.active, Store.underlineLinks) { markMatches(Markdown.render(m.content, reveal, h24), find) }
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
                if (m.id in Store.pins) Icon(Icons.Filled.PushPin, "Pinned", tint = C.blurple, modifier = Modifier.padding(start = 6.dp).size(14.dp))
            }
            if (m.content.isNotBlank()) Text(
                body, color = C.text,
                fontSize = if (Store.classicText) 14.sp else 16.sp, lineHeight = if (Store.classicText) 19.sp else 22.sp,
            )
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
    var failed by remember(uri) { mutableStateOf(false) }
    val bmp by produceState<ImageBitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) { Images.load(ctx, uri) }
        if (value == null) failed = true
    }
    if (bmp == null) Box(
        Modifier.padding(bottom = 4.dp).widthIn(max = 300.dp).fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(8.dp)).background(C.rail),
        contentAlignment = Alignment.Center,
    ) {
        if (failed) Text("Couldn't open this photo", color = C.muted, fontSize = 12.sp)
        else CircularProgressIndicator(color = C.blurple, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
    }
    bmp?.let {
        Image(
            it, null,
            Modifier.padding(bottom = 4.dp).widthIn(max = 300.dp).heightIn(max = 340.dp).clip(RoundedCornerShape(8.dp))
                .clickable { Store.viewing = uri },
            contentScale = ContentScale.Fit,
        )
    }
}

private fun copy(ctx: Context, url: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(sensitiveClip("Attachment link", url))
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

/** Splits "pizza has:image in:alex before:2024-05" into words and filters. */
private data class ParsedQuery(val words: String, val filters: SearchFilters, val tokens: List<String>)

private val FILTER_TOKEN = Regex("(has|in|before|after|during):(\"[^\"]*\"?|\\S*)", RegexOption.IGNORE_CASE)

private fun parseDate(s: String, end: Boolean): Long? {
    val z = ZoneId.systemDefault()
    return try {
        val parts = s.split('-')
        val d = when (parts.size) {
            1 -> java.time.LocalDate.of(parts[0].toInt(), 1, 1).let { if (end) it.plusYears(1) else it }
            2 -> java.time.LocalDate.of(parts[0].toInt(), parts[1].toInt(), 1).let { if (end) it.plusMonths(1) else it }
            else -> java.time.LocalDate.parse(s).let { if (end) it.plusDays(1) else it }
        }
        d.atStartOfDay(z).toInstant().toEpochMilli()
    } catch (e: Exception) { null }
}

private fun parseQuery(q: String, chans: List<Channel>): ParsedQuery {
    var inIds: List<String>? = null
    val has = HashSet<String>()
    var after: Long? = null; var before: Long? = null
    val tokens = ArrayList<String>()
    for (m in FILTER_TOKEN.findAll(q)) {
        val key = m.groupValues[1].lowercase(); val v = m.groupValues[2].trim('"')
        if (v.isEmpty()) continue
        tokens += m.value
        when (key) {
            "has" -> has += v.lowercase()
            "in" -> {
                val n = v.lowercase().removePrefix("#").removePrefix("@")
                val ids = chans.filter { it.name.lowercase().contains(n) || it.username?.lowercase()?.contains(n) == true }.map { it.id }
                inIds = (inIds.orEmpty() + ids).distinct()
            }
            "before" -> before = parseDate(v, false)
            "after" -> after = parseDate(v, true)
            "during" -> { after = parseDate(v, false); before = parseDate(v, true) }
        }
    }
    val words = FILTER_TOKEN.replace(q, " ").trim()
    return ParsedQuery(words, SearchFilters(inIds, has, after, before), tokens)
}

private val SEARCH_OPTIONS = listOf(
    "in:" to "in a chat or channel",
    "has:" to "link, image, video, file, sound or spoiler",
    "before:" to "a date, like 2024-05-01",
    "during:" to "a day, month or year",
    "after:" to "a date",
)
private val HAS_VALUES = listOf("link", "image", "video", "file", "sound", "spoiler")

@Composable
private fun SearchScreen(
    scopeId: String?, onBack: () -> Unit, onOpen: (String, Long) -> Unit, state: SearchState,
    onOpenChat: (String) -> Unit = {},
) {
    var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(state.q, androidx.compose.ui.text.TextRange(state.q.length))) }
    val q = field.text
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
    var busy by remember { mutableStateOf(false) }
    val chans = Store.channels
    val names = remember(chans) { chans.associateBy { it.id } }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (q.isEmpty()) focus.requestFocus() }
    val parsed = remember(q, chans) { parseQuery(q, chans) }

    LaunchedEffect(parsed, thisChat, anyWord) {
        if (parsed.words.isBlank() && parsed.filters.isEmpty()) { results = emptyList(); restored = true; return@LaunchedEffect }
        if (restored) delay(250)
        busy = true
        results = withContext(Dispatchers.IO) { Store.db.search(parsed.words, if (thisChat) scopeId else null, anyWord, parsed.filters) }
        if (!restored) { list.scrollToItem(restoreAt.first, restoreAt.second); restored = true }
        busy = false
    }

    // What the last (unfinished) word is, for suggestions.
    val last = q.substringAfterLast(' ')
    fun replaceLast(with: String) {
        val head = q.dropLast(last.length)
        val t = head + with
        field = androidx.compose.ui.text.input.TextFieldValue(t, androidx.compose.ui.text.TextRange(t.length))
    }
    val people = remember(parsed.words, chans) {
        val w = parsed.words.trim().lowercase().removePrefix("@")
        if (w.length < 1) emptyList() else chans.filter {
            it.name.lowercase().contains(w) || it.username?.lowercase()?.contains(w) == true || it.userId == w
        }.take(4)
    }

    Column(Modifier.fillMaxSize().background(C.bg)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.muted) }
            Row(
                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(20.dp)).background(C.rail).padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (q.isEmpty()) Text(if (thisChat && scopeId != null) "Search this chat" else "Search", color = C.muted, fontSize = 15.sp)
                    androidx.compose.foundation.text.BasicTextField(
                        field, { field = it }, singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = C.white, fontSize = 15.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(C.blurple),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
                if (q.isNotEmpty()) IconButton({ field = androidx.compose.ui.text.input.TextFieldValue("") }, Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Close, "Clear", tint = C.muted, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.width(8.dp))
        }
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (scopeId != null) {
                FilterChip(thisChat, { thisChat = true }, label = { Text("This chat") })
                FilterChip(!thisChat, { thisChat = false }, label = { Text("All chats") })
            }
            FilterChip(anyWord, { anyWord = !anyWord }, label = { Text("Any word") })
        }
        parsed.tokens.takeIf { it.isNotEmpty() }?.let { toks ->
            Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                toks.forEach { t ->
                    Text(
                        t, color = C.white, fontSize = 12.sp,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(C.blurple.copy(alpha = 0.35f)).padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }

        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 16.dp)) {
            // Suggestions, like Discord's search popout.
            val lastLower = last.lowercase()
            when {
                lastLower.startsWith("has:") -> {
                    item { SearchHeader("HAS") }
                    items(HAS_VALUES.filter { it.startsWith(lastLower.removePrefix("has:")) }, key = { "has$it" }) { v ->
                        SuggestRow("has:", v) { replaceLast("has:$v ") }
                    }
                }
                lastLower.startsWith("in:") -> {
                    val n = lastLower.removePrefix("in:").removePrefix("#").removePrefix("@")
                    item { SearchHeader("IN") }
                    items(chans.filter { it.name.lowercase().contains(n) }.take(8), key = { "in" + it.id }) { c ->
                        val v = if (c.name.contains(' ')) "\"${c.name}\"" else c.name
                        SuggestRow("in:", (if (c.kind == "guild") "#" else "@") + c.name) { replaceLast("in:$v ") }
                    }
                }
                q.isBlank() || last.isEmpty() && parsed.words.isBlank() -> {
                    item { SearchHeader("SEARCH OPTIONS") }
                    items(SEARCH_OPTIONS, key = { it.first }) { (k, hint) -> SuggestRow(k, hint) { replaceLast(k) } }
                }
            }
            if (people.isNotEmpty() && !lastLower.contains(':')) {
                item { SearchHeader("CONVERSATIONS") }
                items(people, key = { "p" + it.id }) { c ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpenChat(c.id) }.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (c.kind == "guild") Text("#", color = C.muted, fontSize = 20.sp, modifier = Modifier.width(32.dp), textAlign = TextAlign.Center)
                        else Avatar(c.name, 32.dp)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(c.name, color = C.white, fontWeight = FontWeight.SemiBold)
                            (c.username ?: c.guild)?.let { Text(it, color = C.muted, fontSize = 12.sp) }
                        }
                    }
                }
            }
            if (q.isNotBlank() && (parsed.words.isNotBlank() || !parsed.filters.isEmpty())) {
                item {
                    SearchHeader(
                        if (busy) "SEARCHING…" else if (results.size >= 500) "500+ RESULTS" else "${results.size} RESULTS"
                    )
                }
                items(results, key = { it.id }) { h ->
                    val c = names[h.channel]
                    Column(
                        Modifier.fillMaxWidth().clickable { onOpen(h.channel, h.id) }.padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                (if (c?.kind == "guild") "#" else "@") + (c?.name ?: "?"),
                                color = C.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                            )
                        }
                        Row(Modifier.padding(top = 6.dp)) {
                            Avatar(Store.name, 36.dp, Store.avatar)
                            Column(Modifier.padding(start = 12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(Store.name, color = C.white, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                    Spacer(Modifier.width(8.dp))
                                    Text(Fmt.stamp(h.ts, Store.use24h), color = C.muted, fontSize = 12.sp)
                                }
                                Text(
                                    markMatches(Markdown.render(h.content.ifBlank { "Attachment" }, true, Store.use24h), parsed.words),
                                    color = C.text, fontSize = 15.sp, maxLines = 4, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = C.divider.copy(alpha = 0.4f))
                }
            }
        }
    }
}

@Composable
private fun SearchHeader(t: String) {
    Text(t, color = C.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp))
}

@Composable
private fun SuggestRow(key: String, hint: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(key, color = C.white, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        Spacer(Modifier.width(8.dp))
        Text(hint, color = C.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------------------------------------------------------------- settings


/** Clipboard entries marked sensitive, so Android doesn't show them in its clipboard preview. */
internal fun sensitiveClip(label: String, text: String): ClipData =
    ClipData.newPlainText(label, text).apply {
        description.extras = android.os.PersistableBundle().apply {
            putBoolean(if (android.os.Build.VERSION.SDK_INT >= 33) android.content.ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE", true)
        }
    }

internal fun sortDms(l: List<Channel>): List<Channel> = when (Store.dmSort) {
    "most" -> l.sortedByDescending { it.count }
    "least" -> l.sortedBy { it.count }
    "attMost" -> l.sortedByDescending { it.attachments }
    "attLeast" -> l.sortedBy { it.attachments }
    else -> l.sortedByDescending { it.last }
}

/** Small "Sort" pill with Default / Most messages / Fewest messages. */
@Composable
internal fun SortMenu(current: String, defaultLabel: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label = when (current) {
        "most" -> "Most messages"; "least" -> "Fewest messages"
        "attMost" -> "Most attachments"; "attLeast" -> "Fewest attachments"; else -> defaultLabel
    }
    Box {
        Row(
            Modifier.clip(RoundedCornerShape(16.dp)).background(C.rail).clickable { open = true }.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Sort, "Sort", tint = C.muted, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, color = C.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        DropdownMenu(open, { open = false }, containerColor = C.rail) {
            listOf(
                "default" to "$defaultLabel (default)", "most" to "Most messages", "least" to "Fewest messages",
                "attMost" to "Most attachments", "attLeast" to "Fewest attachments",
            ).forEach { (k, l) ->
                DropdownMenuItem(
                    text = { Text(l) }, onClick = { open = false; onPick(k) },
                    trailingIcon = { if (k == current) Icon(Icons.Filled.Check, null, tint = C.blurple) },
                )
            }
        }
    }
}
