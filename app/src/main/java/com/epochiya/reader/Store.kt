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
    var viewing by mutableStateOf<Uri?>(null)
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

    private val avatarFile get() = File(app.filesDir, "avatar.png")

    fun init(ctx: Context) {
        if (::db.isInitialized) return
        app = ctx.applicationContext
        db = Db(app)
        prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
        name = prefs.getString("name", "You") ?: "You"
        use24h = prefs.getBoolean("24h", false)
        compact = prefs.getBoolean("compact", false)
        photoTree = prefs.getString("photoTree", null)
        skipIndex = prefs.getBoolean("skipIndex", false)
        palette = Themes.firstOrNull { it.key == prefs.getString("theme", "dark") } ?: Themes[0]
        lastChat = prefs.getString("lastChat", null)
        lastOpened = lastChat
        lastGuild = prefs.getString("lastGuild", null)
        scope.launch {
            avatar = withContext(Dispatchers.IO) { Images.decodeFile(avatarFile) }
            reload()
            loaded = true
            indexPhotos()
        }
    }

    suspend fun reload() {
        channels = withContext(Dispatchers.IO) { db.channels() }
        indexes = withContext(Dispatchers.IO) { db.indexes() }
        friends = withContext(Dispatchers.IO) { db.users().size }
    }

    fun updateName(v: String) { name = v; prefs.edit().putString("name", v).apply() }
    fun update24h(v: Boolean) { use24h = v; prefs.edit().putBoolean("24h", v).apply() }
    fun updateTheme(p: Palette) { palette = p; prefs.edit().putString("theme", p.key).apply() }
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

    fun updateCompact(v: Boolean) { compact = v; prefs.edit().putBoolean("compact", v).apply() }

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
                val tree = Uri.parse(t)
                walkPhotos(tree, DocumentsContract.getTreeDocumentId(tree), map, 0)
            } catch (e: Exception) { /* permission lost */ }
            map
        }
        photosIndexing = false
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

    fun importFiles(uris: List<Uri>) = runImport { it.importFiles(uris) }
    fun importTree(uri: Uri) = runImport { it.importTree(uri) }
    fun importPair(channel: Uri?, messages: Uri) = runImport { it.importPair(channel, messages) }

    fun importIndex(uri: Uri) = scope.launch {
        try {
            val isUser = withContext(Dispatchers.IO) { Importer(app, db) {}.importIndex(uri) }
            reload()
            toast(if (isUser) "Loaded names for $friends friends" else "Index added: ${"%,d".format(indexes.lastOrNull()?.count ?: 0)} names")
        } catch (e: Exception) { toast("Couldn't read index: ${e.message ?: e.javaClass.simpleName}") }
    }

    fun removeIndex(id: Long) = scope.launch { withContext(Dispatchers.IO) { db.removeIndex(id) }; reload() }

    fun skipIndexStep() { skipIndex = true; prefs.edit().putBoolean("skipIndex", true).apply() }

    var friends by mutableStateOf(0)
    var importReport by mutableStateOf<String?>(null)

    private fun runImport(block: (Importer) -> Pair<Int, Int>) = scope.launch {
        if (importStatus != null) return@launch
        importStatus = "Reading…"
        try {
            var imp: Importer? = null
            val (chats, msgs) = withContext(Dispatchers.IO) {
                val i = Importer(app, db) { s -> scope.launch { importStatus = s } }
                imp = i
                block(i)
            }
            reload()
            val i = imp!!
            val problems = if (i.failures > 0) "\n\n${i.failures} file(s) couldn't be read. First problem:\n${i.firstError}" else ""
            if (chats == 0 && i.usersFound > 0 && i.failures == 0) toast("Loaded names for ${i.usersFound} friends")
            else if (chats == 0 || i.failures > 0) importReport =
                (if (chats == 0) "No messages were imported." else "Imported ${"%,d".format(msgs)} messages in $chats chats.") +
                "\n\nLooked through ${i.foldersSeen} folder(s) and ${i.filesSeen} file(s). " +
                "Reader looks for folders that contain messages.json (or messages.csv)." + problems
            else toast(if (chats == 0 && msgs == 0) "No messages imported" else "Imported ${"%,d".format(msgs)} messages in $chats chats")
        } catch (e: Exception) {
            reload()
            toast("Import failed: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            importStatus = null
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
