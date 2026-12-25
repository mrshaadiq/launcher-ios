package dev.muzhaffar.launcher

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Folder(val id: Long, val name: String)
data class Note(val id: Long, val folderId: Long?, val title: String, val body: String, val updated: Long)
data class CheckItem(val text: String, val done: Boolean)

/** Catatan di HP saja (notes.db). */
class NotesDb(context: Context) : SQLiteOpenHelper(context, "notes.db", null, 1) {

    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE folder (id INTEGER PRIMARY KEY, name TEXT NOT NULL)")
        db.execSQL(
            "CREATE TABLE catatan (id INTEGER PRIMARY KEY, folder_id INTEGER REFERENCES folder(id) ON DELETE SET NULL, " +
                "title TEXT NOT NULL, body TEXT NOT NULL, updated INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE item_checklist (id INTEGER PRIMARY KEY, note_id INTEGER NOT NULL " +
                "REFERENCES catatan(id) ON DELETE CASCADE, text TEXT NOT NULL, done INTEGER NOT NULL, pos INTEGER NOT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun folders(): List<Folder> =
        readableDatabase.rawQuery("SELECT id, name FROM folder ORDER BY name", null).use { c ->
            buildList { while (c.moveToNext()) add(Folder(c.getLong(0), c.getString(1))) }
        }

    fun addFolder(name: String): Long =
        writableDatabase.insert("folder", null, ContentValues().apply { put("name", name) })

    fun deleteFolder(id: Long) {
        writableDatabase.delete("folder", "id = ?", arrayOf(id.toString()))
    }

    /** Catatan terbaru dulu. folderId null = semua; query mencari di judul, isi, dan checklist. */
    fun notes(folderId: Long?, query: String): List<Note> {
        val where = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (folderId != null) {
            where.add("folder_id = ?")
            args.add(folderId.toString())
        }
        if (query.isNotBlank()) {
            val like = "%" + query.trim() + "%"
            where.add("(title LIKE ? OR body LIKE ? OR id IN (SELECT note_id FROM item_checklist WHERE text LIKE ?))")
            args.addAll(listOf(like, like, like))
        }
        val filter = if (where.isEmpty()) "" else "WHERE " + where.joinToString(" AND ")
        return readableDatabase.rawQuery(
            "SELECT id, folder_id, title, body, updated FROM catatan $filter ORDER BY updated DESC",
            args.toTypedArray()
        ).use { c -> buildList { while (c.moveToNext()) add(read(c)) } }
    }

    fun note(id: Long): Note? =
        readableDatabase.rawQuery(
            "SELECT id, folder_id, title, body, updated FROM catatan WHERE id = ?", arrayOf(id.toString())
        ).use { c -> if (c.moveToNext()) read(c) else null }

    private fun read(c: android.database.Cursor) = Note(
        c.getLong(0), if (c.isNull(1)) null else c.getLong(1), c.getString(2), c.getString(3), c.getLong(4)
    )

    fun items(noteId: Long): List<CheckItem> =
        readableDatabase.rawQuery(
            "SELECT text, done FROM item_checklist WHERE note_id = ? ORDER BY pos", arrayOf(noteId.toString())
        ).use { c -> buildList { while (c.moveToNext()) add(CheckItem(c.getString(0), c.getInt(1) == 1)) } }

    /** Menyimpan catatan beserta checklist. id 0 = baru. Mengembalikan id. */
    fun save(id: Long, folderId: Long?, title: String, body: String, items: List<CheckItem>): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put("folder_id", folderId)
                put("title", title)
                put("body", body)
                put("updated", System.currentTimeMillis())
            }
            val noteId = if (id == 0L) db.insertOrThrow("catatan", null, values) else {
                db.update("catatan", values, "id = ?", arrayOf(id.toString()))
                id
            }
            db.delete("item_checklist", "note_id = ?", arrayOf(noteId.toString()))
            items.forEachIndexed { i, item ->
                db.insertOrThrow("item_checklist", null, ContentValues().apply {
                    put("note_id", noteId)
                    put("text", item.text)
                    put("done", if (item.done) 1 else 0)
                    put("pos", i)
                })
            }
            db.setTransactionSuccessful()
            return noteId
        } finally {
            db.endTransaction()
        }
    }

    fun delete(id: Long) {
        writableDatabase.delete("catatan", "id = ?", arrayOf(id.toString()))
    }
}
