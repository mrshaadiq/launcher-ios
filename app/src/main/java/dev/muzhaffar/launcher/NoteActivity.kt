package dev.muzhaffar.launcher

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Menulis satu catatan: judul, isi, checklist. Tersimpan otomatis saat keluar. */
class NoteActivity : Activity() {

    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_FOLDER = "folder"
        private const val STATE_ID = "note_id"
    }

    private val db by lazy { NotesDb(this) }
    private var noteId = 0L
    private var folderId: Long? = null
    private var deleted = false
    private lateinit var title: EditText
    private lateinit var body: EditText
    private lateinit var checks: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        noteId = savedInstanceState?.getLong(STATE_ID) ?: intent.getLongExtra(EXTRA_ID, 0L)
        val note = if (noteId != 0L) db.note(noteId) else null
        folderId = if (note != null) note.folderId else intent.getLongExtra(EXTRA_FOLDER, 0L).takeIf { it != 0L }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(20))
        }

        val bar = LinearLayout(this)
        bar.addView(action("‹ Catatan") { finish() })
        bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(action("Folder") { pickFolder() })
        bar.addView(action("Hapus") { confirmDelete() })
        column.addView(bar)

        title = field("Judul", 26f).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setText(note?.title.orEmpty())
        }
        column.addView(title)
        body = field("Tulis di sini", 16f).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setText(note?.body.orEmpty())
        }
        column.addView(body)

        checks = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(checks)
        for (item in if (noteId != 0L) db.items(noteId) else emptyList()) addCheck(item)
        column.addView(action("+ Item checklist") { addCheck(CheckItem("", false)).requestFocus() })

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(column)
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                v.setPadding(0, bars.top, 0, bars.bottom)
                insets
            }
        }
        setContentView(scroll)
    }

    override fun onPause() {
        save()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(STATE_ID, noteId)
    }

    private fun items(): List<CheckItem> = (0 until checks.childCount).mapNotNull {
        val row = checks.getChildAt(it) as LinearLayout
        val text = (row.getChildAt(1) as EditText).text.toString()
        if (text.isBlank()) null else CheckItem(text, (row.getChildAt(0) as CheckBox).isChecked)
    }

    /** Catatan baru yang masih kosong tidak disimpan. */
    private fun save() {
        if (deleted) return
        val t = title.text.toString()
        val b = body.text.toString()
        val list = items()
        if (noteId == 0L && t.isBlank() && b.isBlank() && list.isEmpty()) return
        val old = if (noteId != 0L) db.note(noteId) else null
        // Jangan ubah tanggal kalau tidak ada yang berubah.
        if (old != null && old.title == t && old.body == b && old.folderId == folderId && db.items(noteId) == list) return
        noteId = db.save(noteId, folderId, t, b, list)
    }

    private fun addCheck(item: CheckItem): EditText {
        val box = CheckBox(this).apply { isChecked = item.done }
        val text = field("Item", 16f).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setText(item.text)
        }
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(box)
        row.addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(action("×") { checks.removeView(row) })
        checks.addView(row)
        return text
    }

    private fun pickFolder() {
        val folders = db.folders()
        val names = (listOf("Tanpa folder") + folders.map { it.name }).toTypedArray()
        val selected = folders.indexOfFirst { it.id == folderId } + 1
        AlertDialog.Builder(this).setTitle("Simpan di folder").setSingleChoiceItems(names, selected) { dialog, which ->
            folderId = if (which == 0) null else folders[which - 1].id
            dialog.dismiss()
        }.show()
    }

    private fun confirmDelete() {
        AlertDialog.Builder(this)
            .setTitle("Hapus catatan ini?")
            .setMessage("Tidak bisa dikembalikan.")
            .setPositiveButton("Hapus") { _, _ ->
                deleted = true
                if (noteId != 0L) db.delete(noteId)
                finish()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun field(placeholder: String, size: Float) = EditText(this).apply {
        hint = placeholder
        setHintTextColor(Color.GRAY)
        setTextColor(Color.WHITE)
        textSize = size
        background = null
        setPadding(0, dp(8), 0, dp(8))
    }

    private fun action(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        setTextColor(NOTES_ACCENT)
        textSize = 16f
        setPadding(dp(8), dp(10), dp(8), dp(10))
        setOnClickListener { onClick() }
    }
}
