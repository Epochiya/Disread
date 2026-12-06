package com.epochiya.reader

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** App-wide state. Lives as long as the process, so imports survive screen rotation. */
object Store {
    lateinit var db: Db
    private lateinit var prefs: SharedPreferences
    private lateinit var app: Context
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var channels by mutableStateOf<List<Channel>>(emptyList())
    var importStatus by mutableStateOf<String?>(null)
    var importProgress by mutableStateOf<Float?>(null)
    var viewing by mutableStateOf<Uri?>(null)
    var showSwitcher by mutableStateOf(false)
    var browsePhotos by mutableStateOf(false)
    var showPins by mutableStateOf(false)

    // ---- crash report: saved only on this phone, shown on the next launch ----
    var lastCrash by mutableStateOf<String?>(null); private set
    private val crashFile get() = File(app.filesDir, "last_crash.txt")
    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        val started = System.currentTimeMillis()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            var restarted = false
            try {
                val sw = java.io.StringWriter()
                e.printStackTrace(java.io.PrintWriter(sw))
                val version = try { app.packageManager.getPackageInfo(app.packageName, 0).versionName } catch (x: Exception) { "?" }
                val head = "Disread $version · Android ${android.os.Build.VERSION.RELEASE} · ${android.os.Build.MODEL}\n"
                crashFile.writeText(head + sw.toString().take(12_000))
                // Reopen with the report instead of "Disread keeps stopping" — unless it crashed right at startup (avoid a loop).
                if (System.currentTimeMillis() - started > 4000) {
                    val i = android.content.Intent(app, MainActivity::class.java)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    app.startActivity(i)
                    restarted = true
                }
            } catch (x: Throwable) {}
            if (restarted) {
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            } else previous?.uncaughtException(thread, e)
        }
        lastCrash = try { crashFile.takeIf { it.exists() }?.readText() } catch (x: Throwable) { null }
    }
    fun clearCrash() { crashFile.delete(); lastCrash = null }

    /** Photo folder chosen in the built-in browser (a plain path, no Android picker). */
    fun updatePhotoPath(dir: File) {
        photoTree = "file:" + dir.path
        prefs.edit().putString("photoTree", photoTree).apply()
        scope.launch { indexPhotos() }
    }
    var loaded by mutableStateOf(false)
    var indexes by mutableStateOf<List<IndexFile>>(emptyList())
    var skipIndex by mutableStateOf(false); private set

    var name by mutableStateOf("You"); private set
    var use24h by mutableStateOf(false); private set
    var compact by mutableStateOf(false); private set
    var palette by mutableStateOf(Themes[0]); private set
    /** Where you were: last chat and per-chat scroll positions. */
    var lastChat: String? = null; private set
    var lastGuild: String? = null; private set
    var avatar by mutableStateOf<ImageBitmap?>(null); private set
    var photoTree by mutableStateOf<String?>(null); private set
    var photos by mutableStateOf<Map<String, Uri>>(emptyMap()); private set
    var photosIndexing by mutableStateOf(false); private set

    // ---- profiles: each has its own database, indexes, name, avatar and place ----
    data class Profile(val id: String, val label: String)
    private lateinit var global: SharedPreferences
    var profiles by mutableStateOf<List<Profile>>(emptyList()); private set
    var profileId by mutableStateOf("default"); private set

    private fun suffix(id: String) = if (id == "default") "" else "_$id"
    private val avatarFile get() = File(app.filesDir, "avatar${suffix(profileId)}.png")

    // ---- appearance & accessibility (shared by all profiles) ----
    var followSystem by mutableStateOf(false); private set
    var systemDark by mutableStateOf(true)
    var zoom by mutableStateOf(1f); private set
    var classicText by mutableStateOf(false); private set
    var previews by mutableStateOf(true); private set
    var underlineLinks by mutableStateOf(false); private set
    var onOffIcons by mutableStateOf(false); private set
    var reducedMotion by mutableStateOf(false); private set
    var syncMotion by mutableStateOf(true); private set
    var systemNoAnim by mutableStateOf(false)
    var contrast by mutableStateOf(1f); private set
    var saturation by mutableStateOf(1f); private set

    /** The palette actually in use, after "Same as Device Theme". */
    val active: Palette
        get() = if (!followSystem) palette
        else if (systemDark) (if (palette.light) Themes[0] else palette) else Themes.first { it.light }
    val noMotion get() = reducedMotion || (syncMotion && systemNoAnim)

    fun changeFollowSystem(v: Boolean) { followSystem = v; global.edit().putBoolean("followSystem", v).apply() }
    fun changeZoom(v: Float) { zoom = v; global.edit().putFloat("zoom", v).apply() }
    fun changeClassicText(v: Boolean) { classicText = v; global.edit().putBoolean("classicText", v).apply() }
    fun changePreviews(v: Boolean) { previews = v; global.edit().putBoolean("previews", v).apply() }
    fun changeUnderlineLinks(v: Boolean) { underlineLinks = v; global.edit().putBoolean("underline", v).apply() }
    fun changeOnOffIcons(v: Boolean) { onOffIcons = v; global.edit().putBoolean("onoff", v).apply() }
    fun changeReducedMotion(v: Boolean) { reducedMotion = v; global.edit().putBoolean("reducedMotion", v).apply() }
    fun changeSyncMotion(v: Boolean) { syncMotion = v; global.edit().putBoolean("syncMotion", v).apply() }
    fun changeContrast(v: Float) { contrast = v; global.edit().putFloat("contrast", v).apply() }
    fun changeSaturation(v: Float) { saturation = v; global.edit().putFloat("saturation", v).apply() }

    // ---- layout: "tabs" (recommended) or "classic" panels; null until the user has picked ----
    var layout by mutableStateOf<String?>(null); private set
    fun changeLayout(v: String) { layout = v; global.edit().putString("layout", v).apply() }
    val tabsLayout get() = layout != "classic"

    /** Blocks screenshots/screen recording and blanks the app in recents. */
    var blockShots by mutableStateOf(false); private set
    fun changeBlockShots(v: Boolean) { blockShots = v; global.edit().putBoolean("blockShots", v).apply() }

    /** List sorting: "default", "most" or "least" messages. */
    var dmSort by mutableStateOf("default"); private set
    var serverSort by mutableStateOf("default"); private set
    fun changeDmSort(v: String) { dmSort = v; global.edit().putString("dmSort", v).apply() }
    fun changeServerSort(v: String) { serverSort = v; global.edit().putString("serverSort", v).apply() }

    // ---- app lock ----
    var lockMode by mutableStateOf("off"); private set      // off | pin | bio
    var lockAfter by mutableStateOf(0L); private set         // ms away before locking again
    var locked by mutableStateOf(false)
    var pinLength = 4; private set
    private var leftAt = 0L

    /** PBKDF2 with a random salt: a stolen settings file can't be brute-forced quickly. */
    private fun hash(pin: String, salt: String): String {
        val spec = javax.crypto.spec.PBEKeySpec(pin.toCharArray(), salt.toByteArray(), 120_000, 256)
        return javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
            .joinToString("") { "%02x".format(it) }
    }
    private fun legacyHash(pin: String, salt: String): String =
        java.security.MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray()).joinToString("") { "%02x".format(it) }

    // Wrong-PIN throttling: after 5 misses, wait 30s, doubling each time (max 15 min). Survives restarts.
    var lockoutUntil by mutableStateOf(0L); private set

    fun setPin(pin: String, mode: String) {
        val salt = java.util.UUID.randomUUID().toString()
        global.edit().putString("pinSalt", salt).putString("pinHash", hash(pin, salt)).putInt("pinLen", pin.length)
            .putString("pinAlgo", "pbkdf2").putInt("pinFails", 0).putLong("lockoutUntil", 0).putString("lock", mode).apply()
        lockoutUntil = 0
        pinLength = pin.length; lockMode = mode
    }
    fun changeLockMode(mode: String) { lockMode = mode; global.edit().putString("lock", mode).apply() }
    fun hasPin() = global.contains("pinHash")
    fun checkPin(pin: String): Boolean {
        if (System.currentTimeMillis() < lockoutUntil) return false
        val salt = global.getString("pinSalt", "") ?: ""
        val stored = global.getString("pinHash", null) ?: return false
        val legacy = global.getString("pinAlgo", null) == null
        val ok = java.security.MessageDigest.isEqual(
            (if (legacy) legacyHash(pin, salt) else hash(pin, salt)).toByteArray(), stored.toByteArray()
        )
        if (ok) {
            if (legacy) setPin(pin, lockMode)   // upgrade old PINs to PBKDF2
            global.edit().putInt("pinFails", 0).putLong("lockoutUntil", 0).apply(); lockoutUntil = 0
        } else {
            val fails = global.getInt("pinFails", 0) + 1
            if (fails >= 5) {
                val wait = (30_000L shl (fails - 5).coerceAtMost(5)).coerceAtMost(15 * 60_000L)
                lockoutUntil = System.currentTimeMillis() + wait
            }
            global.edit().putInt("pinFails", fails).putLong("lockoutUntil", lockoutUntil).apply()
        }
        return ok
    }
    fun disableLock() {
        global.edit().remove("pinHash").remove("pinSalt").remove("pinAlgo").remove("pinFails").remove("lockoutUntil").putString("lock", "off").apply()
        lockMode = "off"; locked = false; lockoutUntil = 0
    }
    fun changeLockAfter(ms: Long) { lockAfter = ms; global.edit().putLong("lockAfter", ms).apply() }
    fun onLeave() { leftAt = System.currentTimeMillis() }
    /** The app was closed (backed out of, or removed from recents). */
    fun onClosed() { if (lockMode != "off") locked = true }
    fun onReturn() {
        // lockAfter < 0: only lock when the app is closed, not when switching apps
        if (lockMode != "off" && lockAfter >= 0 && leftAt > 0 && System.currentTimeMillis() - leftAt >= lockAfter) locked = true
        leftAt = 0
    }

    fun init(ctx: Context) {
        if (::db.isInitialized) return
        app = ctx.applicationContext
        installCrashHandler()
        global = app.getSharedPreferences("app", Context.MODE_PRIVATE)
        followSystem = global.getBoolean("followSystem", false)
        zoom = global.getFloat("zoom", 1f)
        classicText = global.getBoolean("classicText", false)
        previews = global.getBoolean("previews", true)
        underlineLinks = global.getBoolean("underline", false)
        onOffIcons = global.getBoolean("onoff", false)
        reducedMotion = global.getBoolean("reducedMotion", false)
        syncMotion = global.getBoolean("syncMotion", true)
        contrast = global.getFloat("contrast", 1f)
        saturation = global.getFloat("saturation", 1f)
        layout = global.getString("layout", null)
        dmSort = global.getString("dmSort", "default") ?: "default"
        serverSort = global.getString("serverSort", "default") ?: "default"
        // existing lock users keep the protection they had
        blockShots = global.getBoolean("blockShots", global.getString("lock", "off") != "off")
        lockMode = global.getString("lock", "off") ?: "off"
        lockoutUntil = global.getLong("lockoutUntil", 0L)
        lockAfter = global.getLong("lockAfter", 0L)
        pinLength = global.getInt("pinLen", 4)
        locked = lockMode != "off"
        systemNoAnim = android.provider.Settings.Global.getFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        val old = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
        // appearance is shared by all profiles
        use24h = global.getBoolean("24h", old.getBoolean("24h", false))
        compact = global.getBoolean("compact", old.getBoolean("compact", false))
        palette = Themes.firstOrNull { it.key == global.getString("theme", old.getString("theme", "dark")) } ?: Themes[0]
        profiles = readProfiles()
        openProfile(global.getString("current", "default") ?: "default")
    }

    private fun readProfiles(): List<Profile> {
        val raw = global.getString("profiles", null) ?: return listOf(Profile("default", "Main"))
        return raw.split('\n').mapNotNull { l -> l.split('\t').takeIf { it.size == 2 }?.let { Profile(it[0], it[1]) } }
            .ifEmpty { listOf(Profile("default", "Main")) }
    }

    private fun saveProfiles() {
        global.edit().putString("profiles", profiles.joinToString("\n") { "${it.id}\t${it.label.replace('\t', ' ').replace('\n', ' ')}" }).apply()
    }

    private fun openProfile(id: String) {
        if (::db.isInitialized) db.close()
        profileId = if (profiles.any { it.id == id }) id else profiles.first().id
        global.edit().putString("current", profileId).apply()
        db = Db(app, "reader${suffix(profileId)}.db")
        prefs = app.getSharedPreferences("settings${suffix(profileId)}", Context.MODE_PRIVATE)
        name = prefs.getString("name", "You") ?: "You"
        photoTree = prefs.getString("photoTree", null)
        skipIndex = prefs.getBoolean("skipIndex", false)
        lastChat = prefs.getString("lastChat", null)
        lastOpened = lastChat
        lastGuild = prefs.getString("lastGuild", null)
        channels = emptyList(); indexes = emptyList(); friends = 0; photos = emptyMap(); avatar = null
        loaded = false
        scope.launch {
            avatar = withContext(Dispatchers.IO) { Images.decodeFile(avatarFile) }
            reload()
            loaded = true
            indexPhotos()
        }
    }

    fun switchProfile(id: String) { if (id != profileId && importStatus == null) openProfile(id) }

    fun addProfile(label: String) {
        val id = System.currentTimeMillis().toString(36)
        profiles = profiles + Profile(id, label.ifBlank { "Profile ${profiles.size + 1}" })
        saveProfiles()
        switchProfile(id)
    }

    fun renameProfile(id: String, label: String) {
        profiles = profiles.map { if (it.id == id) it.copy(label = label) else it }; saveProfiles()
    }

    fun deleteProfile(id: String) {
        if (profiles.size < 2 || importStatus != null) return
        if (id == profileId) openProfile(profiles.first { it.id != id }.id)
        profiles = profiles.filter { it.id != id }; saveProfiles()
        app.deleteDatabase("reader${suffix(id)}.db")
        app.getSharedPreferences("settings${suffix(id)}", Context.MODE_PRIVATE).edit().clear().apply()
        File(app.filesDir, "avatar${suffix(id)}.png").delete()
    }

    /** Display name + avatar for a profile, for the switcher. */
    fun profileName(id: String): String =
        app.getSharedPreferences("settings${suffix(id)}", Context.MODE_PRIVATE).getString("name", "You") ?: "You"
    fun profileAvatar(id: String): ImageBitmap? = Images.decodeFile(File(app.filesDir, "avatar${suffix(id)}.png"))

    var pins by mutableStateOf<Set<Long>>(emptySet()); private set
    fun togglePin(id: Long) = scope.launch {
        val on = id !in pins
        withContext(Dispatchers.IO) { if (on) db.pin(id) else db.unpin(id) }
        pins = withContext(Dispatchers.IO) { db.pinnedIds() }
        toast(if (on) "Message pinned" else "Message unpinned")
    }

    suspend fun reload() {
        pins = withContext(Dispatchers.IO) { db.pinnedIds() }
        channels = withContext(Dispatchers.IO) { db.channels() }
        indexes = withContext(Dispatchers.IO) { db.indexes() }
        friends = withContext(Dispatchers.IO) { db.users().size }
    }

    fun updateName(v: String) { name = v; prefs.edit().putString("name", v).apply() }
    fun update24h(v: Boolean) { use24h = v; global.edit().putBoolean("24h", v).apply() }
    fun updateTheme(p: Palette) { palette = p; global.edit().putString("theme", p.key).apply() }
    var lastOpened by mutableStateOf<String?>(null)
    fun rememberChat(id: String?) {
        if (id != null) lastOpened = id
        lastChat = id; prefs.edit().putString("lastChat", id).apply()
    }
    fun rememberGuild(g: String?) { lastGuild = g; prefs.edit().putString("lastGuild", g).apply() }
    fun savePos(chat: String, msgId: Long, offset: Int) {
        prefs.edit().putLong("pos_$chat", msgId).putInt("off_$chat", offset).apply()
    }
    fun pos(chat: String): Pair<Long, Int>? =
        if (prefs.contains("pos_$chat")) prefs.getLong("pos_$chat", 0) to prefs.getInt("off_$chat", 0) else null
    fun saveTab(chat: String, tab: Int) { prefs.edit().putInt("tab_$chat", tab).apply() }
    fun tab(chat: String) = prefs.getInt("tab_$chat", 0)

    fun updateCompact(v: Boolean) { compact = v; global.edit().putBoolean("compact", v).apply() }

    fun updateAvatar(uri: Uri?) = scope.launch {
        if (uri == null) { avatarFile.delete(); avatar = null; return@launch }
        avatar = withContext(Dispatchers.IO) {
            val bmp = Images.decodeBitmap(app, uri, 256) ?: return@withContext null
            avatarFile.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.asImageBitmap()
        }
    }

    fun updatePhotoTree(uri: Uri?) {
        photoTree = uri?.toString()
        prefs.edit().putString("photoTree", photoTree).apply()
        scope.launch { indexPhotos() }
    }

    private suspend fun indexPhotos() {
        val t = photoTree
        if (t == null) { photos = emptyMap(); return }
        photosIndexing = true
        photos = withContext(Dispatchers.IO) {
            val map = HashMap<String, Uri>()
            try {
                if (t.startsWith("file:")) walkPhotoFiles(File(t.removePrefix("file:")), map, 0)
                else {
                    val tree = Uri.parse(t)
                    walkPhotos(tree, DocumentsContract.getTreeDocumentId(tree), map, 0)
                }
            } catch (t: Throwable) { /* permission lost or unreadable folder */ }
            map
        }
        photosIndexing = false
    }

    private val photoExt = setOf("png", "jpg", "jpeg", "gif", "webp", "heic", "heif", "bmp")
    private fun walkPhotoFiles(dir: File, out: HashMap<String, Uri>, depth: Int) {
        if (depth > 6 || out.size > 100_000) return
        for (f in dir.listFiles() ?: return) {
            if (f.name.startsWith(".")) continue
            if (f.isDirectory) walkPhotoFiles(f, out, depth + 1)
            else if (f.name.substringAfterLast('.', "").lowercase() in photoExt) out[f.name.lowercase()] = Uri.fromFile(f)
        }
    }

    private fun walkPhotos(tree: Uri, docId: String, out: HashMap<String, Uri>, depth: Int) {
        if (depth > 6) return
        val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        app.contentResolver.query(
            kids,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0); val n = c.getString(1) ?: continue; val mime = c.getString(2) ?: ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) walkPhotos(tree, id, out, depth + 1)
                else if (mime.startsWith("image/")) out[n.lowercase()] = DocumentsContract.buildDocumentUriUsingTree(tree, id)
            }
        }
    }

    /** "Replace everything": a whole-package import rebuilds this profile from scratch. */
    var freshImport by mutableStateOf(true)
    var browsing by mutableStateOf(false)

    fun importFiles(uris: List<Uri>) = runImport(fresh = uris.any { isPackage(it) }) { it.importFiles(uris) }
    fun importTree(uri: Uri) = runImport(fresh = true) { it.importTree(uri) }
    fun importPath(f: File) = runImport(fresh = f.isDirectory || f.name.endsWith(".zip", true)) { it.importPath(f) }

    private fun isPackage(u: Uri): Boolean =
        (app.contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: u.toString()).endsWith(".zip", true)
    fun importPair(channel: Uri?, messages: Uri) = runImport(false) { it.importPair(channel, messages) }

    fun importIndex(uri: Uri) = scope.launch {
        try {
            val isUser = withContext(Dispatchers.IO) { Importer(app, db) { _, _ -> }.importIndex(uri) }
            reload()
            toast(if (isUser) "Loaded names for $friends friends" else "Index added: ${"%,d".format(indexes.lastOrNull()?.count ?: 0)} names")
        } catch (e: Exception) { toast("Couldn't read index: ${e.message ?: e.javaClass.simpleName}") }
    }

    fun replaceIndex(id: Long, uri: Uri) = scope.launch {
        try {
            withContext(Dispatchers.IO) { Importer(app, db) { _, _ -> }.replaceIndex(id, uri) }
            reload()
            toast("Index updated: ${"%,d".format(indexes.firstOrNull { it.id == id }?.count ?: 0)} names")
        } catch (e: Exception) { toast("Couldn't read index: ${e.message ?: e.javaClass.simpleName}") }
    }

    fun removeIndex(id: Long) = scope.launch { withContext(Dispatchers.IO) { db.removeIndex(id) }; reload() }

    fun skipIndexStep() { skipIndex = true; prefs.edit().putBoolean("skipIndex", true).apply() }

    var friends by mutableStateOf(0)
    var importReport by mutableStateOf<String?>(null)

    private fun runImport(fresh: Boolean = false, block: (Importer) -> Pair<Int, Int>) = scope.launch {
        if (importStatus != null) return@launch
        importStatus = "Reading…"; importProgress = null
        try {
            var imp: Importer? = null
            val (chats, msgs) = withContext(Dispatchers.IO) {
                if (fresh && freshImport) { importStatus = "Clearing old data…"; db.wipe() }
                val i = Importer(app, db) { s, p -> scope.launch { importStatus = s; importProgress = p } }
                imp = i
                block(i)
            }
            reload()
            val i = imp!!
            val problems = if (i.failures > 0) "\n\n${i.failures} file(s) couldn't be read. First problem:\n${i.firstError}" else ""
            if (chats == 0 && i.updated > 0 && i.failures == 0) toast("Updated ${i.updated} chat(s) from channel.json")
            else if (chats == 0 && i.usersFound > 0 && i.failures == 0) toast("Loaded names for ${i.usersFound} friends")
            else if (chats == 0 || i.failures > 0) importReport =
                (if (chats == 0) "No messages were imported." else "Imported ${"%,d".format(msgs)} messages in $chats chats.") +
                "\n\nLooked through ${i.foldersSeen} folder(s) and ${i.filesSeen} file(s). " +
                "Disread looks for folders that contain messages.json (or messages.csv)." + problems
            else toast(if (chats == 0 && msgs == 0) "No messages imported" else "Imported ${"%,d".format(msgs)} messages in $chats chats")
        } catch (e: Exception) {
            reload()
            toast("Import failed: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            importStatus = null; importProgress = null
        }
    }

    fun rename(id: String, newName: String) = scope.launch {
        withContext(Dispatchers.IO) { db.rename(id, newName) }; reload()
    }

    fun deleteChannel(id: String) = scope.launch {
        withContext(Dispatchers.IO) { db.deleteChannel(id) }; reload()
    }

    fun wipe() = scope.launch {
        withContext(Dispatchers.IO) { db.wipe() }; reload(); toast("Imported data deleted")
    }

    fun toast(s: String) = Toast.makeText(app, s, Toast.LENGTH_LONG).show()
}
