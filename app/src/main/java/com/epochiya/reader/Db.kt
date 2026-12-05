package com.epochiya.reader

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Channel(
    val id: String, val name: String, val kind: String, val guild: String?,
    val count: Int, val first: Long, val last: Long,
    val userId: String? = null, val username: String? = null, val preview: String? = null,
    val renamed: Boolean = false, val attachments: Int = 0,
)

data class User(val id: String, val username: String?, val global: String?, val nick: String?)

data class AttItem(val msg: Msg, val url: String, val channel: String)

data class IndexFile(val id: Long, val label: String, val count: Int)

data class Msg(val id: Long, val ts: Long, val content: String, val attachments: List<String>)

data class SearchFilters(
    val inIds: List<String>? = null, val has: Set<String> = emptySet(), val after: Long? = null, val before: Long? = null,
) { fun isEmpty() = inIds == null && has.isEmpty() && after == null && before == null }

data class Hit(val id: Long, val channel: String, val ts: Long, val content: String)

/** Everything lives in one private SQLite file, with an FTS index for search. */
class Db(ctx: Context, file: String = "reader.db") : SQLiteOpenHelper(ctx, file, null, 4) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE channels(id TEXT PRIMARY KEY, kind TEXT NOT NULL, guild TEXT, chname TEXT, custom TEXT, recipients TEXT, count INTEGER NOT NULL, first INTEGER NOT NULL, last INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE users(id TEXT PRIMARY KEY, username TEXT, global TEXT, nick TEXT)")
        db.execSQL("CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT)")
        db.execSQL("CREATE TABLE pins(msg_id INTEGER PRIMARY KEY, pinned_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE indexes(id INTEGER PRIMARY KEY AUTOINCREMENT, label TEXT NOT NULL, count INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE names(id TEXT NOT NULL, label TEXT NOT NULL, src INTEGER NOT NULL, PRIMARY KEY(id, src))")
        db.execSQL("CREATE TABLE messages(id INTEGER PRIMARY KEY AUTOINCREMENT, channel TEXT NOT NULL, ts INTEGER NOT NULL, content TEXT NOT NULL, attachments TEXT NOT NULL)")
        db.execSQL("CREATE INDEX msg_ch_ts ON messages(channel, ts, id)")
        try {
            db.execSQL("CREATE VIRTUAL TABLE fts USING fts4(content, tokenize=unicode61)")
        } catch (e: Exception) {
            db.execSQL("CREATE VIRTUAL TABLE fts USING fts4(content)")
        }
    }

    /** Deleted messages are overwritten on disk, not just unlinked. */
    override fun onConfigure(db: SQLiteDatabase) {
        db.rawQuery("PRAGMA secure_delete = ON", null).use { it.moveToFirst() }
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
        if (old < 2) {
            listOf("pins", "users", "meta", "channels", "messages", "fts", "indexes", "names").forEach { db.execSQL("DROP TABLE IF EXISTS $it") }
            onCreate(db); return
        }
        // keep imported chats; add what's new
        if (old == 2) {
            db.execSQL("ALTER TABLE channels ADD COLUMN recipients TEXT")
            db.execSQL("CREATE TABLE users(id TEXT PRIMARY KEY, username TEXT, global TEXT, nick TEXT)")
            db.execSQL("CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT)")
        }
        if (old <= 3) db.execSQL("CREATE TABLE IF NOT EXISTS pins(msg_id INTEGER PRIMARY KEY, pinned_at INTEGER NOT NULL)")
    }

    // ---- pinned messages ----
    fun pinnedIds(): Set<Long> = readableDatabase.rawQuery("SELECT msg_id FROM pins", null).use { c ->
        val s = HashSet<Long>(); while (c.moveToNext()) s += c.getLong(0); s
    }
    fun pin(id: Long) { writableDatabase.insertWithOnConflict("pins", null, ContentValues().apply { put("msg_id", id); put("pinned_at", System.currentTimeMillis()) }, SQLiteDatabase.CONFLICT_IGNORE) }
    fun unpin(id: Long) { writableDatabase.delete("pins", "msg_id=?", arrayOf(id.toString())) }
    /** Pinned messages that still exist, newest pin first. */
    fun pinned(): List<AttItem> {
        val out = ArrayList<AttItem>()
        readableDatabase.rawQuery(
            "SELECT m.id, m.channel, m.ts, m.content, m.attachments FROM pins p JOIN messages m ON m.id = p.msg_id ORDER BY p.pinned_at DESC", null,
        ).use { c ->
            while (c.moveToNext()) {
                val a = c.getString(4)
                out += AttItem(Msg(c.getLong(0), c.getLong(2), c.getString(3), if (a.isEmpty()) emptyList() else a.split('\n')), "", c.getString(1))
            }
        }
        return out
    }

    fun channels(): List<Channel> {
        val out = ArrayList<Channel>()
        readableDatabase.rawQuery(
            // prefer a real name over "Unknown Participant" when several indexes know the same id
            "SELECT c.id, c.kind, c.guild, c.chname, c.custom, c.count, c.first, c.last, n.label, c.recipients, " +
                "(SELECT content FROM messages m WHERE m.channel = c.id ORDER BY m.ts DESC, m.id DESC LIMIT 1), " +
                "(SELECT COUNT(*) FROM messages a WHERE a.channel = c.id AND a.attachments != '') FROM channels c " +
                "LEFT JOIN (SELECT id, NULLIF(MAX(CASE WHEN label LIKE '%Unknown Participant%' OR label = 'None' THEN '' ELSE label END), '') AS label " +
                "FROM names GROUP BY id) n ON n.id = c.id ORDER BY c.last DESC", null,
        ).use { c ->
            fun s(i: Int) = if (c.isNull(i)) null else c.getString(i)
            val users = users()
            val rows = ArrayList<Pair<Channel, String?>>()
            while (c.moveToNext()) {
                val ch = resolve(c.getString(0), c.getString(1), s(2), s(3), s(4), s(8), c.getInt(5), c.getLong(6), c.getLong(7))
                rows += ch.copy(preview = s(10)?.take(200), attachments = c.getInt(11)) to s(9)
            }
            // Your own id is in every DM; without user.json, it's the recipient seen in the most chats.
            val self = meta("self") ?: rows.flatMap { it.second?.split(',').orEmpty() }.filter { it.isNotBlank() }
                .groupingBy { it }.eachCount().filter { it.value > 1 }.maxByOrNull { it.value }?.key
            for ((ch, rec) in rows) out += withUser(ch, rec, null, users, self)
        }
        return out
    }

    /** Works out a chat's name: your rename, then index.json, then channel.json. */
    private fun resolve(id: String, kind0: String, guild0: String?, chname: String?, custom: String?, label: String?, n: Int, a: Long, b: Long): Channel {
        val kind = when {
            kind0 != "unknown" -> kind0
            label == null -> "dm"
            label.startsWith("Direct Message with") -> "dm"
            label.contains(" in ") -> "guild"
            else -> "other"
        }
        val name = custom ?: when (kind) {
            "guild" -> chname ?: label?.substringBefore(" in ")
            "dm" -> label?.removePrefix("Direct Message with ")?.removeSuffix("#0") ?: chname
            else -> label ?: chname
        } ?: (if (kind == "dm") "Unknown user" else "Unknown channel") + " · " + id.takeLast(4)
        val guild = if (kind == "guild") guild0 ?: label?.substringAfter(" in ", "")?.ifBlank { null } ?: "Unknown server" else null
        return Channel(id, name, kind, guild, n, a, b, renamed = custom != null)
    }

    private fun withUser(ch: Channel, recipients: String?, custom: String?, users: Map<String, User>, self: String?): Channel {
        if (ch.kind != "dm" || recipients.isNullOrBlank()) return ch
        val ids = recipients.split(',').map { it.trim() }.filter { it.isNotBlank() && it != self && it != ch.id }
        val other = ids.firstOrNull { it in users } ?: ids.firstOrNull() ?: return ch
        val u = users[other]
        val fromIndex = ch.name.takeUnless { it.startsWith("Unknown user") }
        val display = if (ch.renamed) ch.name else u?.nick ?: u?.global ?: fromIndex ?: u?.username ?: ch.name
        val username = u?.username ?: fromIndex
        return ch.copy(name = display, userId = other, username = username?.takeIf { it != display })
    }

    fun users(): Map<String, User> {
        val out = HashMap<String, User>()
        readableDatabase.rawQuery("SELECT id, username, global, nick FROM users", null).use { c ->
            fun s(i: Int) = if (c.isNull(i)) null else c.getString(i)
            while (c.moveToNext()) out[c.getString(0)] = User(c.getString(0), s(1), s(2), s(3))
        }
        return out
    }

    fun addUsers(list: List<User>, self: String?) {
        val w = writableDatabase
        w.beginTransaction()
        try {
            for (u in list) w.insertWithOnConflict("users", null, ContentValues().apply {
                put("id", u.id); put("username", u.username); put("global", u.global); put("nick", u.nick)
            }, SQLiteDatabase.CONFLICT_REPLACE)
            if (self != null) w.insertWithOnConflict("meta", null, ContentValues().apply { put("k", "self"); put("v", self) }, SQLiteDatabase.CONFLICT_REPLACE)
            w.setTransactionSuccessful()
        } finally { w.endTransaction() }
    }

    fun meta(k: String): String? =
        readableDatabase.rawQuery("SELECT v FROM meta WHERE k=?", arrayOf(k)).use { c -> if (c.moveToFirst()) c.getString(0) else null }

    /** Every attachment in every chat, newest first. */
    fun allAttachments(): List<AttItem> {
        val out = ArrayList<AttItem>()
        readableDatabase.rawQuery(
            "SELECT id, channel, ts, content, attachments FROM messages WHERE attachments != '' ORDER BY ts DESC, id DESC", null,
        ).use { c ->
            while (c.moveToNext()) {
                val urls = c.getString(4).split('\n')
                val m = Msg(c.getLong(0), c.getLong(2), c.getString(3), urls)
                for (u in urls) out += AttItem(m, u, c.getString(1))
            }
        }
        return out
    }

    fun indexes(): List<IndexFile> {
        val out = ArrayList<IndexFile>()
        readableDatabase.rawQuery("SELECT id, label, count FROM indexes ORDER BY id", null).use { c ->
            while (c.moveToNext()) out += IndexFile(c.getLong(0), c.getString(1), c.getInt(2))
        }
        return out
    }

    fun addIndex(label: String, entries: Map<String, String>) {
        val w = writableDatabase
        w.beginTransaction()
        try {
            val src = w.insert("indexes", null, ContentValues().apply { put("label", label); put("count", entries.size) })
            val st = w.compileStatement("INSERT OR REPLACE INTO names(id, label, src) VALUES(?,?,?)")
            for ((k, v) in entries) { st.bindString(1, k); st.bindString(2, v); st.bindLong(3, src); st.executeInsert() }
            w.setTransactionSuccessful()
        } finally { w.endTransaction() }
    }

    /** Swaps an index's names for a newer file's, keeping its place in the list. */
    fun replaceIndex(id: Long, label: String, entries: Map<String, String>) {
        val w = writableDatabase
        w.beginTransaction()
        try {
            w.delete("names", "src=?", arrayOf(id.toString()))
            val st = w.compileStatement("INSERT OR REPLACE INTO names(id, label, src) VALUES(?,?,?)")
            for ((k, v) in entries) { st.bindString(1, k); st.bindString(2, v); st.bindLong(3, id); st.executeInsert() }
            w.update("indexes", ContentValues().apply { put("label", label); put("count", entries.size) }, "id=?", arrayOf(id.toString()))
            w.setTransactionSuccessful()
        } finally { w.endTransaction() }
    }

    fun removeIndex(id: Long) {
        writableDatabase.delete("names", "src=?", arrayOf(id.toString()))
        writableDatabase.delete("indexes", "id=?", arrayOf(id.toString()))
    }

    /** Newest first: the chat list is drawn bottom-up, like Discord. */
    fun messages(channel: String): List<Msg> {
        val out = ArrayList<Msg>()
        readableDatabase.rawQuery(
            "SELECT id, ts, content, attachments FROM messages WHERE channel=? ORDER BY ts DESC, id DESC", arrayOf(channel),
        ).use { c ->
            while (c.moveToNext()) {
                val a = c.getString(3)
                out += Msg(c.getLong(0), c.getLong(1), c.getString(2), if (a.isEmpty()) emptyList() else a.split('\n'))
            }
        }
        return out
    }

    /** Discord-style search: words plus in:, has:, before:, after:, during: filters. */
    fun search(query: String, channel: String?, any: Boolean = false, f: SearchFilters = SearchFilters()): List<Hit> {
        val words = query.split(Regex("\\s+")).map { it.replace("\"", "") }.filter { it.isNotBlank() }
        if (words.isEmpty() && f.isEmpty()) return emptyList()
        val sql = StringBuilder("SELECT m.id, m.channel, m.ts, m.content FROM messages m")
        val where = ArrayList<String>()
        val args = ArrayList<String>()
        if (words.isNotEmpty()) {
            sql.append(" JOIN fts ON fts.docid = m.id")
            where += "fts MATCH ?"; args += words.joinToString(if (any) " OR " else " ") { "\"$it*\"" }
        }
        if (channel != null) { where += "m.channel = ?"; args += channel }
        f.inIds?.let { ids ->
            if (ids.isEmpty()) return emptyList()
            where += "m.channel IN (${ids.joinToString(",") { "?" }})"; args += ids
        }
        for (h in f.has) where += when (h) {
            "link" -> "(m.content LIKE '%http://%' OR m.content LIKE '%https://%')"
            "image" -> "(" + listOf("png", "jpg", "jpeg", "gif", "webp", "heic").joinToString(" OR ") { "lower(m.attachments) LIKE '%.$it%'" } + ")"
            "video" -> "(" + listOf("mp4", "mov", "webm", "mkv").joinToString(" OR ") { "lower(m.attachments) LIKE '%.$it%'" } + ")"
            "sound" -> "(" + listOf("mp3", "ogg", "wav", "m4a").joinToString(" OR ") { "lower(m.attachments) LIKE '%.$it%'" } + ")"
            "spoiler" -> "(m.attachments LIKE '%SPOILER%' OR m.content LIKE '%||%')"
            else -> "m.attachments != ''"   // file / attachment
        }
        f.after?.let { where += "m.ts >= ?"; args += it.toString() }
        f.before?.let { where += "m.ts < ?"; args += it.toString() }
        if (where.isNotEmpty()) sql.append(" WHERE ").append(where.joinToString(" AND "))
        sql.append(" ORDER BY m.ts DESC, m.id DESC LIMIT 500")
        val out = ArrayList<Hit>()
        try {
            readableDatabase.rawQuery(sql.toString(), args.toTypedArray()).use { c ->
                while (c.moveToNext()) out += Hit(c.getLong(0), c.getString(1), c.getLong(2), c.getString(3))
            }
        } catch (e: Exception) { /* malformed query: no results */ }
        return out
    }

    fun clearChannel(id: String) {
        val w = writableDatabase
        w.execSQL("DELETE FROM fts WHERE docid IN (SELECT id FROM messages WHERE channel=?)", arrayOf(id))
        w.execSQL("DELETE FROM messages WHERE channel=?", arrayOf(id))
    }

    fun deleteChannel(id: String) {
        clearChannel(id)
        writableDatabase.execSQL("DELETE FROM channels WHERE id=?", arrayOf(id))
    }

    fun finishChannel(id: String, kind: String, guild: String?, chname: String?, recipients: String?) {
        val w = writableDatabase
        val custom = w.rawQuery("SELECT custom FROM channels WHERE id=?", arrayOf(id)).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
        }
        w.rawQuery("SELECT COUNT(*), MIN(ts), MAX(ts) FROM messages WHERE channel=?", arrayOf(id)).use { c ->
            c.moveToFirst()
            val n = c.getInt(0)
            if (n == 0) { w.delete("channels", "id=?", arrayOf(id)); return }
            val v = ContentValues().apply {
                put("id", id); put("kind", kind); put("guild", guild); put("chname", chname); put("custom", custom); put("recipients", recipients)
                put("count", n); put("first", c.getLong(1)); put("last", c.getLong(2))
            }
            w.insertWithOnConflict("channels", null, v, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    /** Updates a chat's details from a channel.json read on its own (keeps messages). */
    fun updateMeta(id: String, kind: String, guild: String?, chname: String?, recipients: String?): Boolean {
        val v = ContentValues().apply { put("kind", kind); put("guild", guild); put("chname", chname); put("recipients", recipients) }
        return writableDatabase.update("channels", v, "id=?", arrayOf(id)) > 0
    }

    fun rename(id: String, name: String) {
        writableDatabase.execSQL("UPDATE channels SET custom=? WHERE id=?", arrayOf(name.ifBlank { null }, id))
    }

    fun wipe() {
        val w = writableDatabase
        w.execSQL("DELETE FROM fts"); w.execSQL("DELETE FROM messages"); w.execSQL("DELETE FROM channels")
        w.execSQL("DELETE FROM names"); w.execSQL("DELETE FROM indexes")
        w.execSQL("DELETE FROM users"); w.execSQL("DELETE FROM meta"); w.execSQL("DELETE FROM pins")
        w.execSQL("VACUUM")
    }

    inner class Writer {
        private val w = writableDatabase
        private val ins = w.compileStatement("INSERT INTO messages(channel, ts, content, attachments) VALUES(?,?,?,?)")
        private val fts = w.compileStatement("INSERT INTO fts(docid, content) VALUES(?,?)")

        fun <T> tx(block: () -> T): T {
            w.beginTransaction()
            try { val r = block(); w.setTransactionSuccessful(); return r } finally { w.endTransaction() }
        }

        fun add(channel: String, ts: Long, content: String, attachments: String) {
            ins.bindString(1, channel); ins.bindLong(2, ts); ins.bindString(3, content); ins.bindString(4, attachments)
            val id = ins.executeInsert()
            if (content.isNotBlank()) { fts.bindLong(1, id); fts.bindString(2, content); fts.executeInsert() }
        }
    }
}
