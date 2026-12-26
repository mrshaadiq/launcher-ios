package dev.muzhaffar.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

/**
 * Ikon buatan sendiri bergaya iOS untuk aplikasi bawaan HP (telepon, pesan, kamera, dan sejenisnya).
 * Aplikasi bermerek (Chrome, Gmail, YouTube, ...) tetap memakai ikonnya sendiri.
 */
object SystemIcons {

    enum class Role { PHONE, MESSAGES, CAMERA, SETTINGS, CLOCK, CALENDAR, CALCULATOR, CONTACTS, FILES, GALLERY, MUSIC }

    private var roles: Map<String, Role>? = null

    /** Paket aplikasi bawaan untuk tiap peran; dicari sekali lewat intent standar, jadi tidak bergantung merek HP. */
    private fun roles(context: Context): Map<String, Role> = roles ?: run {
        val pm = context.packageManager
        fun category(name: String) = Intent(Intent.ACTION_MAIN).addCategory(name)
        val wanted = listOf(
            Role.PHONE to Intent(Intent.ACTION_DIAL),
            Role.CAMERA to Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            Role.SETTINGS to Intent(Settings.ACTION_SETTINGS),
            Role.CLOCK to Intent(AlarmClock.ACTION_SHOW_ALARMS),
            Role.CALENDAR to category(Intent.CATEGORY_APP_CALENDAR),
            Role.CALCULATOR to category(Intent.CATEGORY_APP_CALCULATOR),
            Role.CONTACTS to category(Intent.CATEGORY_APP_CONTACTS),
            Role.FILES to category(Intent.CATEGORY_APP_FILES),
            Role.GALLERY to category(Intent.CATEGORY_APP_GALLERY),
            Role.MUSIC to category(Intent.CATEGORY_APP_MUSIC)
        )
        val found = mutableMapOf<String, Role>()
        Telephony.Sms.getDefaultSmsPackage(context)?.let { found[it] = Role.MESSAGES }
        for ((role, intent) in wanted) {
            pm.queryIntentActivities(intent, 0)
                .firstOrNull { it.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0 }
                ?.let { found.putIfAbsent(it.activityInfo.packageName, role) }
        }
        // Google Foto punya merek sendiri, sama seperti di iPhone.
        found.remove("com.google.android.apps.photos")
        found.also { roles = it }
    }

    fun roleOf(context: Context, id: String): Role? {
        val component = componentOf(id) ?: return null
        // Aplikasi milik launcher sendiri punya ikonnya sendiri.
        if (component.packageName == context.packageName) return null
        return roles(context)[component.packageName]
    }

    /** Aplikasi bawaan untuk susunan pertama: Telepon, peramban, Pesan, Musik (isi dock iOS), lalu sisanya. */
    fun starters(context: Context, installed: Collection<String>): List<String> {
        val byRole = installed.groupBy { roleOf(context, it) }
        val web = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
        val browser = context.packageManager.resolveActivity(web, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName?.let { pkg -> installed.firstOrNull { it.startsWith("$pkg/") } }
        fun of(role: Role) = byRole[role]?.firstOrNull()
        val rest = listOf(Role.CAMERA, Role.GALLERY, Role.CALENDAR, Role.CLOCK, Role.CONTACTS, Role.CALCULATOR, Role.FILES, Role.SETTINGS)
        return (listOf(of(Role.PHONE), browser, of(Role.MESSAGES), of(Role.MUSIC)) + rest.map { of(it) }).filterNotNull()
    }

    /** Ikon yang isinya berubah (jam, tanggal) butuh kunci cache yang ikut berubah. */
    fun cacheKey(role: Role?, id: String): String = when (role) {
        Role.CLOCK -> "$id#${LocalTime.now().hour}:${LocalTime.now().minute}"
        Role.CALENDAR -> "$id#${LocalDate.now()}"
        else -> id
    }

    fun drawable(context: Context, role: Role): Drawable = object : Drawable() {
        override fun draw(canvas: Canvas) {
            canvas.save()
            canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
            canvas.scale(bounds.width() / 100f, bounds.height() / 100f)
            paintIcon(context, canvas, role)
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}

        @Deprecated("Wajib ada di Drawable")
        override fun getOpacity(): Int = PixelFormat.OPAQUE
    }

    /** Digambar di kotak 100x100. */
    private fun paintIcon(context: Context, c: Canvas, role: Role) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun hex(v: String) = Color.parseColor(v)
        fun back(top: String, bottom: String) {
            p.shader = LinearGradient(0f, 0f, 0f, 100f, hex(top), hex(bottom), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, 100f, 100f, p)
            p.shader = null
        }
        fun fill(color: Int) {
            p.style = Paint.Style.FILL
            p.color = color
        }
        fun stroke(color: Int, width: Float) {
            p.style = Paint.Style.STROKE
            p.color = color
            p.strokeWidth = width
            p.strokeCap = Paint.Cap.ROUND
            p.strokeJoin = Paint.Join.ROUND
        }
        fun rect(l: Float, t: Float, r: Float, b: Float, radius: Float) = c.drawRoundRect(RectF(l, t, r, b), radius, radius, p)

        when (role) {
            Role.PHONE -> {
                back("#6CE675", "#1DB93A")
                fill(Color.WHITE)
                c.drawPath(Path().apply {
                    moveTo(30f, 22f)
                    quadTo(36f, 18f, 39f, 23f)
                    lineTo(46f, 36f)
                    quadTo(48f, 40f, 44f, 43f)
                    lineTo(39f, 47f)
                    quadTo(43f, 56f, 53f, 61f)
                    lineTo(57f, 56f)
                    quadTo(60f, 52f, 64f, 54f)
                    lineTo(77f, 61f)
                    quadTo(82f, 64f, 78f, 70f)
                    quadTo(72f, 81f, 62f, 80f)
                    cubicTo(42f, 77f, 23f, 58f, 20f, 38f)
                    quadTo(19f, 28f, 30f, 22f)
                    close()
                }, p)
            }
            Role.MESSAGES -> {
                back("#6CE675", "#1DB93A")
                fill(Color.WHITE)
                c.drawOval(RectF(17f, 22f, 83f, 74f), p)
                c.drawPath(Path().apply {
                    moveTo(30f, 62f)
                    quadTo(30f, 76f, 22f, 82f)
                    quadTo(38f, 80f, 45f, 70f)
                    close()
                }, p)
            }
            Role.CAMERA -> {
                back("#E5E5EA", "#AEAEB2")
                fill(hex("#2C2C2E"))
                rect(15f, 32f, 85f, 76f, 9f)
                rect(34f, 23f, 66f, 40f, 6f)
                fill(Color.WHITE)
                c.drawCircle(50f, 54f, 17f, p)
                fill(hex("#2C2C2E"))
                c.drawCircle(50f, 54f, 12f, p)
                fill(Tokens.YELLOW)
                c.drawCircle(75f, 41f, 3.5f, p)
            }
            Role.SETTINGS -> {
                back("#B4B4BA", "#5E5E63")
                fill(hex("#2C2C2E"))
                for (i in 0 until 12) {
                    c.save()
                    c.rotate(i * 30f, 50f, 50f)
                    rect(45f, 13f, 55f, 30f, 3f)
                    c.restore()
                }
                stroke(hex("#2C2C2E"), 9f)
                c.drawCircle(50f, 50f, 27f, p)
                stroke(hex("#2C2C2E"), 5f)
                for (i in 0 until 3) {
                    c.save()
                    c.rotate(i * 120f + 90f, 50f, 50f)
                    c.drawLine(50f, 50f, 50f, 25f, p)
                    c.restore()
                }
                fill(hex("#2C2C2E"))
                c.drawCircle(50f, 50f, 8f, p)
            }
            Role.CLOCK -> {
                back("#1C1C1E", "#000000")
                fill(Color.WHITE)
                c.drawCircle(50f, 50f, 42f, p)
                p.typeface = Tokens.semibold(context)
                p.textAlign = Paint.Align.CENTER
                drawClock(c, p, 50f, 50f, 40f, LocalTime.now(), hex("#1C1C1E"), seconds = false)
            }
            Role.CALENDAR -> {
                back("#FFFFFF", "#FFFFFF")
                val today = LocalDate.now()
                p.typeface = Tokens.semibold(context)
                p.textAlign = Paint.Align.CENTER
                fill(Tokens.RED)
                p.textSize = 17f
                c.drawText(today.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale("id", "ID")), 50f, 29f, p)
                p.typeface = context.resources.getFont(R.font.inter_regular)
                fill(Color.BLACK)
                p.textSize = 52f
                c.drawText("${today.dayOfMonth}", 50f, 80f, p)
            }
            Role.CALCULATOR -> {
                back("#3A3A3C", "#1C1C1E")
                val columns = listOf(21f, 40f, 60f, 79f)
                listOf(24f, 42f, 60f, 78f).forEachIndexed { row, y ->
                    columns.forEachIndexed { col, x ->
                        fill(if (col == 3) Tokens.ORANGE else if (row == 0) hex("#AEAEB2") else hex("#636366"))
                        c.drawCircle(x, y, 7.5f, p)
                    }
                }
            }
            Role.CONTACTS -> {
                back("#D8D8DD", "#A5A5AC")
                fill(Color.WHITE)
                c.drawCircle(50f, 37f, 17f, p)
                c.drawPath(Path().apply {
                    moveTo(17f, 85f)
                    cubicTo(21f, 52f, 79f, 52f, 83f, 85f)
                    close()
                }, p)
            }
            Role.FILES -> {
                back("#FFFFFF", "#F2F2F7")
                fill(hex("#2E9BF0"))
                rect(17f, 24f, 49f, 45f, 6f)
                rect(17f, 31f, 83f, 76f, 8f)
                fill(hex("#5AC8FA"))
                rect(17f, 40f, 83f, 76f, 8f)
            }
            Role.GALLERY -> {
                back("#FFFFFF", "#FFFFFF")
                val petals = listOf("#FF9500", "#FFCC00", "#34C759", "#5AC8FA", "#007AFF", "#AF52DE", "#FF2D55", "#FF3B30")
                petals.forEachIndexed { i, color ->
                    c.save()
                    c.rotate(i * 45f, 50f, 50f)
                    fill(hex(color))
                    p.alpha = 210
                    rect(40f, 14f, 60f, 48f, 10f)
                    c.restore()
                }
            }
            Role.MUSIC -> {
                back("#FF5E73", "#FA233B")
                fill(Color.WHITE)
                c.drawOval(RectF(24f, 65f, 44f, 79f), p)
                c.drawOval(RectF(60f, 58f, 80f, 72f), p)
                rect(39f, 30f, 44f, 72f, 2f)
                rect(75f, 23f, 80f, 65f, 2f)
                c.drawPath(Path().apply {
                    moveTo(39f, 30f)
                    lineTo(80f, 21f)
                    lineTo(80f, 33f)
                    lineTo(39f, 42f)
                    close()
                }, p)
            }
        }
    }
}
