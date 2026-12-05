package com.epochiya.reader

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.JsonReader
import android.util.JsonToken
import java.io.FilterInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.Reader
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.zip.ZipInputStream

/**
 * Reads a Discord data package (ZIP), its Messages folder, or loose messages.json / messages.csv files
 * into the local database. Everything is streamed so huge exports don't need to fit in memory.
 */
/** Counts bytes read, for the progress bar. */
private class Counting(inner: InputStream) : FilterInputStream(inner) {
    var count = 0L
    override fun read(): Int = super.read().also { if (it >= 0) count++ }
    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) count += it }
    override fun skip(n: Long): Long = super.skip(n).also { count += it }
}

class Importer(private val ctx: Context, private val db: Db, private val progress: (String, Float?) -> Unit) {
    private var frac: Float? = null
    private var counter: Counting? = null
    private var totalBytes = 0L
    private var filesTotal = 0
    private var filesDone = 0
    private fun report(s: String) {
        counter?.let { c -> if (totalBytes > 0) frac = (c.count.toFloat() / totalBytes).coerceIn(0f, 1f) }
        if (filesTotal > 0) frac = (filesDone.toFloat() / filesTotal).coerceIn(0f, 1f)
        progress(s, frac)
    }

    private class Meta(val kind: String, val name: String?, val guild: String?, val recipients: String?)

    private val metas = HashMap<String, Meta>()
    private val touched = LinkedHashSet<String>()
    private val fileNames = HashMap<String, String>()
    private val writer = db.Writer()
    private var total = 0
    var foldersSeen = 0; private set
    var filesSeen = 0; private set
    var failures = 0; private set
    var usersFound = 0; private set
    var updated = 0; private set
    var firstError: String? = null; private set

    /** Returns (chats, messages) imported. */
    fun importFiles(uris: List<Uri>): Pair<Int, Int> {
        for (u in uris) {
            val name = displayName(u) ?: "messages.json"
            val lower = name.lowercase()
            when {
                lower.endsWith(".zip") -> zip(u)
                lower.startsWith("index") && lower.endsWith(".json") -> open(u) { readIndex(it, name) }
                lower == "channel.json" -> open(u) { readChannel(it, null) }
                lower == "user.json" -> open(u) { readUser(it) }
                else -> {
                    val id = "file-" + Integer.toHexString((name + size(u)).hashCode())
                    val base = name.substringBeforeLast('.')
                    fileNames[id] = if (base.equals("messages", true)) "Imported chat ${fileNames.size + 1}" else base
                    open(u) { if (lower.endsWith(".csv")) readCsv(it, id) else readMessages(it, id) }
                }
            }
        }
        return finish()
    }

    /** One conversation: its channel.json (optional, gives the id that index.json knows) and messages file. */
    fun importPair(channel: Uri?, messages: Uri): Pair<Int, Int> {
        var id: String? = null
        if (channel != null) open(channel) { id = readChannel(it, null) }
        val name = displayName(messages) ?: "messages.json"
        val cid = id ?: ("file-" + Integer.toHexString((name + size(messages)).hashCode())).also {
            fileNames[it] = "Imported chat"
        }
        totalBytes = size(messages)
        ctx.contentResolver.openInputStream(messages)?.use { raw ->
            val c = Counting(raw).also { counter = it }
            val b = c.buffered(1 shl 16)
            if (name.lowercase().endsWith(".csv")) readCsv(b, cid) else readMessages(b, cid)
        }
        return finish()
    }

    /** index.json or Account/user.json, told apart by name. Returns true for user.json. */
    fun importIndex(u: Uri): Boolean {
        val n = displayName(u) ?: "index.json"
        if (n.equals("user.json", true)) { open(u) { readUser(it) }; return true }
        open(u) { readIndex(it, n) }; return false
    }

    fun importTree(tree: Uri): Pair<Int, Int> {
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        progress("Looking through the folder…", null)
        filesTotal = countMsgFiles(tree, rootId, 0).coerceAtLeast(1)
        walk(tree, rootId, rootName(tree, rootId), 0)
        return finish()
    }

    private class Doc(val id: String, val name: String, val dir: Boolean)

    private fun children(tree: Uri, docId: String): List<Doc> {
        val out = ArrayList<Doc>()
        ctx.contentResolver.query(
            DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId),
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) out += Doc(c.getString(0), c.getString(1) ?: "", c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR)
        }
        return out
    }

    private fun countMsgFiles(tree: Uri, docId: String, depth: Int): Int {
        if (depth > 6) return 0
        val kids = children(tree, docId)
        var n = if (kids.any { !it.dir && (it.name.equals("messages.json", true) || it.name.equals("messages.csv", true)) }) 1 else 0
        for (d in kids) if (d.dir) n += countMsgFiles(tree, d.id, depth + 1)
        return n
    }

    private fun rootName(tree: Uri, id: String): String =
        ctx.contentResolver.query(
            DocumentsContract.buildDocumentUriUsingTree(tree, id), arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null,
        )?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: id.substringAfterLast('/').substringAfterLast(':')

    private fun walk(tree: Uri, docId: String, dirName: String, depth: Int) {
        if (depth > 6) return
        val kids = children(tree, docId)
        foldersSeen++
        filesSeen += kids.count { !it.dir }
        fun uri(d: Doc) = DocumentsContract.buildDocumentUriUsingTree(tree, d.id)
        kids.firstOrNull { !it.dir && it.name.equals("index.json", true) }?.let { d ->
            safe(d.name) { open(uri(d)) { readIndex(it, "index.json ($dirName)") } }
        }
        kids.firstOrNull { !it.dir && it.name.equals("user.json", true) }?.let { d ->
            safe(d.name) { open(uri(d)) { readUser(it) } }
        }
        val msgFile = kids.firstOrNull { !it.dir && (it.name.equals("messages.json", true) || it.name.equals("messages.csv", true)) }
        kids.firstOrNull { !it.dir && it.name.equals("channel.json", true) }?.let { d ->
            safe("$dirName/channel.json") { open(uri(d)) { readChannel(it, if (msgFile != null) dirName.removePrefix("c") else null) } }
        }
        if (msgFile != null) {
            val id = dirName.removePrefix("c")
            safe("$dirName/${msgFile.name}") {
                open(uri(msgFile)) { if (msgFile.name.endsWith(".csv", true)) readCsv(it, id) else readMessages(it, id) }
            }
            filesDone++
            report("Imported ${"%,d".format(total)} messages…")
        }
        for (d in kids) if (d.dir) walk(tree, d.id, d.name, depth + 1)
    }

    /** Keeps going when one file is broken; remembers what went wrong. */
    private fun safe(what: String, block: () -> Unit) {
        try { block() } catch (e: Exception) {
            failures++
            if (firstError == null) firstError = "$what: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun zip(u: Uri) {
        ctx.contentResolver.openInputStream(u)?.use { zipStream(it, size(u)) }
    }

    /** A whole package from storage: a .zip, or a folder (any depth) that holds it. */
    fun importPath(f: java.io.File): Pair<Int, Int> {
        if (f.isDirectory) {
            progress("Looking through the folder…", null)
            filesTotal = countFiles(f, 0).coerceAtLeast(1)
            walkFile(f, 0)
        } else when {
            f.name.endsWith(".zip", true) -> java.io.FileInputStream(f).use { zipStream(it, f.length()) }
            f.name.equals("index.json", true) -> f.inputStream().buffered().use { readIndex(it, "index.json") }
            f.name.equals("user.json", true) -> f.inputStream().buffered().use { readUser(it) }
            else -> {
                val id = f.parentFile?.name?.takeIf { it.matches(Regex("c?\\d{6,}")) }?.removePrefix("c")
                    ?: ("file-" + Integer.toHexString((f.name + f.length()).hashCode())).also { fileNames[it] = "Imported chat" }
                f.parentFile?.let { java.io.File(it, "channel.json") }?.takeIf { it.isFile }?.let { c ->
                    safe(c.path) { c.inputStream().buffered().use { readChannel(it, id) } }
                }
                f.inputStream().buffered().use { if (f.name.endsWith(".csv", true)) readCsv(it, id) else readMessages(it, id) }
            }
        }
        return finish()
    }

    private fun isMsg(n: String) = n.equals("messages.json", true) || n.equals("messages.csv", true)

    private fun countFiles(dir: java.io.File, depth: Int): Int {
        if (depth > 6) return 0
        val kids = dir.listFiles() ?: return 0
        return (if (kids.any { it.isFile && isMsg(it.name) }) 1 else 0) + kids.filter { it.isDirectory }.sumOf { countFiles(it, depth + 1) }
    }

    private fun walkFile(dir: java.io.File, depth: Int) {
        if (depth > 6) return
        val kids = dir.listFiles() ?: return
        foldersSeen++
        filesSeen += kids.count { it.isFile }
        kids.firstOrNull { it.isFile && it.name.equals("index.json", true) }?.let { f ->
            safe(f.path) { f.inputStream().buffered().use { readIndex(it, "index.json (${dir.name})") } }
        }
        kids.firstOrNull { it.isFile && it.name.equals("user.json", true) }?.let { f ->
            safe(f.path) { f.inputStream().buffered().use { readUser(it) } }
        }
        val msg = kids.firstOrNull { it.isFile && isMsg(it.name) }
        kids.firstOrNull { it.isFile && it.name.equals("channel.json", true) }?.let { f ->
            safe(f.path) { f.inputStream().buffered().use { readChannel(it, if (msg != null) dir.name.removePrefix("c") else null) } }
        }
        if (msg != null) {
            val id = dir.name.removePrefix("c")
            safe(msg.path) { msg.inputStream().buffered(1 shl 16).use { if (msg.name.endsWith(".csv", true)) readCsv(it, id) else readMessages(it, id) } }
            filesDone++
            report("Imported ${"%,d".format(total)} messages…")
        }
        for (d in kids) if (d.isDirectory) walkFile(d, depth + 1)
    }

    private fun zipStream(raw0: InputStream, size: Long) {
        totalBytes = size
        raw0.let { raw0 ->
            val raw = Counting(raw0).also { counter = it }
            val z = ZipInputStream(raw.buffered(1 shl 16))
            val keep = object : FilterInputStream(z) { override fun close() {} }
            while (true) {
                val e = z.nextEntry ?: break
                if (e.isDirectory) continue
                report("Reading ${e.name.substringAfterLast('/').ifEmpty { e.name }}…")
                val segs = e.name.replace('\\', '/').split('/').filter { it.isNotEmpty() }
                if (segs.size >= 2 && segs.last().equals("user.json", true) && segs[segs.size - 2].equals("account", true)) {
                    safe(e.name) { readUser(keep) }; continue
                }
                val i = segs.indexOfLast { it.equals("messages", true) }
                if (i < 0) continue
                val rest = segs.drop(i + 1)
                when {
                    rest.size == 1 && rest[0].equals("index.json", true) -> safe(e.name) { readIndex(keep, "index.json (package)") }
                    rest.size == 2 -> {
                        val id = rest[0].removePrefix("c")
                        filesSeen++
                        when (rest[1].lowercase()) {
                            "channel.json" -> safe(e.name) { readChannel(keep, id) }
                            "messages.json" -> safe(e.name) { readMessages(keep, id) }
                            "messages.csv" -> safe(e.name) { readCsv(keep, id) }
                        }
                    }
                }
            }
        }
    }

    // ---- parsers ----

    /** Reads a newer index.json into an existing index slot. */
    fun replaceIndex(target: Long, u: Uri) { open(u) { readIndex(it, displayName(u) ?: "index.json", target) } }

    private fun readIndex(input: InputStream, label: String, replace: Long? = null) {
        val r = json(input)
        val map = HashMap<String, String>()
        r.beginObject()
        while (r.hasNext()) {
            val k = r.nextName()
            val v = r.str()
            if (v.isNotEmpty() && v != "None") map[k] = v
        }
        r.endObject()
        if (replace != null) db.replaceIndex(replace, label, map) else db.addIndex(label, map)
    }

    /** Account/user.json: your id plus your friends' usernames and display names. */
    private fun readUser(input: InputStream) {
        val r = json(input)
        var self: String? = null
        val users = ArrayList<User>()
        fun readUserObj(): User? {
            var id: String? = null; var un: String? = null; var gn: String? = null
            r.beginObject()
            while (r.hasNext()) when (r.nextName()) {
                "id" -> id = r.str()
                "username" -> un = r.str().ifEmpty { null }
                "global_name" -> gn = r.str().ifEmpty { null }
                else -> r.skipValue()
            }
            r.endObject()
            return id?.let { User(it, un, gn, null) }
        }
        r.beginObject()
        while (r.hasNext()) when (r.nextName()) {
            "id" -> self = r.str()
            "relationships" -> if (r.peek() == JsonToken.BEGIN_ARRAY) {
                r.beginArray()
                while (r.hasNext()) {
                    var nick: String? = null; var u: User? = null
                    r.beginObject()
                    while (r.hasNext()) when (r.nextName()) {
                        "nickname" -> nick = r.str().ifEmpty { null }
                        "user" -> if (r.peek() == JsonToken.BEGIN_OBJECT) u = readUserObj() else r.skipValue()
                        else -> r.skipValue()
                    }
                    r.endObject()
                    u?.let { users += it.copy(nick = nick) }
                }
                r.endArray()
            } else r.skipValue()
            else -> r.skipValue()
        }
        r.endObject()
        db.addUsers(users, self)
        usersFound += users.size
    }

    /** Returns the channel id from the file (or [dirId]). */
    private fun readChannel(input: InputStream, dirId: String?): String? {
        val r = json(input)
        var fileId: String? = null
        var type = ""; var name: String? = null; var guild: String? = null
        val recips = ArrayList<String>()
        r.beginObject()
        while (r.hasNext()) {
            when (r.nextName()) {
                "id" -> fileId = r.str().ifEmpty { null }
                "type" -> type = r.str()
                "recipients" -> if (r.peek() == JsonToken.BEGIN_ARRAY) {
                    r.beginArray()
                    while (r.hasNext()) {
                        if (r.peek() == JsonToken.BEGIN_OBJECT) {
                            r.beginObject()
                            while (r.hasNext()) if (r.nextName() == "id") recips += r.str() else r.skipValue()
                            r.endObject()
                        } else recips += r.str()
                    }
                    r.endArray()
                } else r.skipValue()
                "name" -> name = r.str().ifEmpty { null }
                "guild" -> if (r.peek() == JsonToken.BEGIN_OBJECT) {
                    r.beginObject()
                    while (r.hasNext()) if (r.nextName() == "name") guild = r.str() else r.skipValue()
                    r.endObject()
                } else r.skipValue()
                else -> r.skipValue()
            }
        }
        r.endObject()
        val kind = when {
            type == "1" || type.equals("DM", true) -> "dm"
            type == "3" || type.equals("GROUP_DM", true) -> "group"
            guild != null || type.startsWith("GUILD", true) || type in setOf("0", "2", "5", "10", "11", "12", "15") -> "guild"
            else -> "unknown"
        }
        val id = dirId ?: fileId ?: return null
        metas[id] = Meta(kind, name, guild, recips.filter { it.isNotBlank() }.joinToString(",").ifEmpty { null })
        return id
    }

    private fun begin(id: String) {
        if (touched.add(id)) db.clearChannel(id)
    }

    private fun add(id: String, ts: String, content: String, attachments: String) {
        val att = attachments.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (content.isBlank() && att.isEmpty()) return  // nothing to show
        writer.add(id, parseTs(ts), content, att.joinToString("\n"))
        if (++total % 1000 == 0) report("Imported ${"%,d".format(total)} messages…")
    }

    private fun readMessages(input: InputStream, id: String) {
        begin(id)
        val r = json(input)
        writer.tx {
            if (r.peek() == JsonToken.BEGIN_OBJECT) {
                // some exports wrap the list: {"messages": [...]}
                r.beginObject()
                while (r.hasNext()) { r.nextName(); if (r.peek() == JsonToken.BEGIN_ARRAY) break else r.skipValue() }
            }
            r.beginArray()
            while (r.hasNext()) {
                if (r.peek() != JsonToken.BEGIN_OBJECT) { r.skipValue(); continue }
                var ts = ""; var content = ""; var att = ""
                r.beginObject()
                while (r.hasNext()) {
                    when (r.nextName().lowercase()) {
                        "timestamp", "date" -> ts = r.str()
                        "contents", "content", "message" -> content = r.str()
                        "attachments" -> att = r.str()
                        else -> r.skipValue()
                    }
                }
                r.endObject()
                add(id, ts, content, att)
            }
            r.endArray()
        }
    }

    private fun readCsv(input: InputStream, id: String) {
        begin(id)
        var cols: Map<String, Int>? = null
        writer.tx {
            csvRows(InputStreamReader(input, Charsets.UTF_8)) { row ->
                val c = cols
                if (c == null) {
                    cols = row.withIndex().associate { it.value.trim().lowercase() to it.index }
                } else {
                    fun col(n: String) = c[n]?.let { row.getOrNull(it) } ?: ""
                    add(id, col("timestamp"), col("contents"), col("attachments"))
                }
            }
        }
    }

    private fun finish(): Pair<Int, Int> {
        frac = 1f; filesTotal = 0; counter = null; progress("Organizing chats…", 1f)
        for ((id, m) in metas) if (id !in touched && db.updateMeta(id, m.kind, m.guild, m.name, m.recipients)) updated++
        for (id in touched) {
            val m = metas[id]
            db.finishChannel(id, m?.kind ?: "unknown", m?.guild, m?.name ?: fileNames[id], m?.recipients)
        }
        return touched.size to total
    }

    // ---- helpers ----

    private fun open(u: Uri, block: (InputStream) -> Unit) {
        ctx.contentResolver.openInputStream(u)?.use { block(it.buffered(1 shl 16)) }
    }

    private fun displayName(u: Uri): String? =
        ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: u.lastPathSegment?.substringAfterLast('/')

    private fun size(u: Uri): Long =
        ctx.contentResolver.query(u, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
        } ?: 0L

    private fun json(input: InputStream): JsonReader {
        val b = if (input.markSupported()) input else input.buffered()
        b.mark(3)
        val bom = ByteArray(3); val n = b.read(bom)
        if (!(n == 3 && bom[0] == 0xEF.toByte() && bom[1] == 0xBB.toByte() && bom[2] == 0xBF.toByte())) b.reset()
        return JsonReader(InputStreamReader(b, Charsets.UTF_8)).apply { isLenient = true }
    }

    private fun JsonReader.str(): String = when (peek()) {
        JsonToken.NULL -> { nextNull(); "" }
        JsonToken.STRING, JsonToken.NUMBER -> nextString()
        JsonToken.BOOLEAN -> nextBoolean().toString()
        else -> { skipValue(); "" }
    }

    companion object {
        fun parseTs(s: String): Long {
            val t = s.trim().replace(' ', 'T')
            return try {
                OffsetDateTime.parse(t).toInstant().toEpochMilli()
            } catch (e: Exception) {
                try { LocalDateTime.parse(t.take(19)).toInstant(ZoneOffset.UTC).toEpochMilli() } catch (e2: Exception) { 0L }
            }
        }

        /** Minimal RFC 4180 reader: quoted fields may contain commas, quotes and newlines. */
        fun csvRows(reader: Reader, row: (List<String>) -> Unit) {
            val br = reader.buffered()
            val cur = StringBuilder()
            var fields = ArrayList<String>()
            var quoted = false
            while (true) {
                val c = br.read()
                if (c == -1) break
                val ch = c.toChar()
                if (quoted) {
                    if (ch == '"') {
                        br.mark(1)
                        val n = br.read()
                        if (n == '"'.code) cur.append('"') else { quoted = false; if (n != -1) br.reset() }
                    } else cur.append(ch)
                } else when (ch) {
                    '"' -> quoted = true
                    ',' -> { fields.add(cur.toString()); cur.setLength(0) }
                    '\n' -> { fields.add(cur.toString()); cur.setLength(0); row(fields); fields = ArrayList() }
                    '\r' -> {}
                    else -> cur.append(ch)
                }
            }
            if (cur.isNotEmpty() || fields.isNotEmpty()) { fields.add(cur.toString()); row(fields) }
        }
    }
}
