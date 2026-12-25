package dev.muzhaffar.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.DateFormat
import java.util.Date

/** Warna Catatan: gelap dengan aksen kuning. */
val NOTES_ACCENT = Color.rgb(255, 204, 0)

fun cardShape(radius: Int, color: Int = Color.rgb(28, 28, 30)): GradientDrawable = GradientDrawable().apply {
    setColor(color)
    cornerRadius = radius.toFloat()
}

/** Daftar catatan: folder di atas, pencarian, lalu catatan terbaru dulu. */
class NotesActivity : Activity() {

    private val db by lazy { NotesDb(this) }
    private val chips by lazy { LinearLayout(this) }
    private val list by lazy { LinearLayout(this).apply { orientation = LinearLayout.VERTICAL } }
    private var folderId: Long? = null
    private var query = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), 0)
        }
        column.addView(TextView(this).apply {
            text = "Catatan"
            setTextColor(Color.WHITE)
            textSize = 32f
            setPadding(dp(4), dp(8), 0, dp(8))
        })
        column.addView(EditText(this).apply {
            hint = "Cari"
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            maxLines = 1
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            background = cardShape(dp(12))
            setPadding(dp(14), dp(10), dp(14), dp(10))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable) {
                    query = s.toString()
                    renderNotes()
                }
                override fun beforeTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
            })
        })
        column.addView(HorizontalScrollView(this).apply {
            addView(chips)
            setPadding(0, dp(10), 0, dp(10))
        })
        column.addView(
            ScrollView(this).apply { addView(list) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        val add = TextView(this).apply {
            text = "+"
            gravity = Gravity.CENTER
            textSize = 30f
            setTextColor(Color.BLACK)
            background = cardShape(dp(30), NOTES_ACCENT)
            contentDescription = "Catatan baru"
            setOnClickListener { edit(0) }
            pressable()
        }
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(column)
            addView(add, FrameLayout.LayoutParams(dp(60), dp(60), Gravity.BOTTOM or Gravity.END).apply {
                setMargins(0, 0, dp(20), dp(20))
            })
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                v.setPadding(0, bars.top, 0, bars.bottom)
                insets
            }
        }
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        renderFolders()
        renderNotes()
    }

    private fun edit(id: Long) {
        startActivity(
            Intent(this, NoteActivity::class.java)
                .putExtra(NoteActivity.EXTRA_ID, id)
                .putExtra(NoteActivity.EXTRA_FOLDER, folderId ?: 0L)
        )
    }

    private fun renderFolders() {
        chips.removeAllViews()
        fun chip(label: String, selected: Boolean, onClick: () -> Unit) = TextView(this).apply {
            text = label
            setTextColor(if (selected) Color.BLACK else Color.WHITE)
            background = cardShape(dp(18), if (selected) NOTES_ACCENT else Color.rgb(28, 28, 30))
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener { onClick() }
            chips.addView(this, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) })
        }
        fun select(id: Long?) {
            folderId = id
            renderFolders()
            renderNotes()
        }
        chip("Semua", folderId == null) { select(null) }
        for (folder in db.folders()) {
            chip(folder.name, folderId == folder.id) { select(folder.id) }.setOnLongClickListener {
                AlertDialog.Builder(this)
                    .setTitle("Hapus folder \"${folder.name}\"?")
                    .setMessage("Catatan di dalamnya tidak ikut terhapus.")
                    .setPositiveButton("Hapus") { _, _ ->
                        db.deleteFolder(folder.id)
                        select(null)
                    }
                    .setNegativeButton("Batal", null)
                    .show()
                true
            }
        }
        chip("+ Folder", false) { newFolder() }
    }

    private fun newFolder() {
        val name = EditText(this).apply {
            hint = "Nama folder"
            maxLines = 1
            inputType = android.text.InputType.TYPE_CLASS_TEXT
        }
        AlertDialog.Builder(this)
            .setTitle("Folder baru")
            .setView(name)
            .setPositiveButton("Buat") { _, _ ->
                val text = name.text.toString().trim()
                if (text.isNotEmpty()) {
                    folderId = db.addFolder(text)
                    renderFolders()
                    renderNotes()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun renderNotes() {
        list.removeAllViews()
        val notes = db.notes(folderId, query)
        if (notes.isEmpty()) {
            list.addView(TextView(this).apply {
                text = if (query.isBlank()) "Belum ada catatan" else "Tidak ketemu"
                setTextColor(Color.GRAY)
                setPadding(dp(4), dp(16), 0, 0)
            })
            return
        }
        val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        for (note in notes) {
            val preview = note.body.lineSequence().firstOrNull { it.isNotBlank() }
                ?: db.items(note.id).joinToString(", ") { it.text }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = cardShape(dp(14))
                setPadding(dp(16), dp(12), dp(16), dp(12))
                setOnClickListener { edit(note.id) }
            }
            row.addView(TextView(this).apply {
                text = note.title.ifBlank { "Tanpa judul" }
                setTextColor(Color.WHITE)
                textSize = 17f
                maxLines = 1
            })
            row.addView(TextView(this).apply {
                text = "${format.format(Date(note.updated))}  $preview"
                setTextColor(Color.GRAY)
                textSize = 13f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            list.addView(row, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) })
        }
    }
}
