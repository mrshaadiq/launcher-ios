package dev.muzhaffar.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.service.notification.StatusBarNotification
import android.view.WindowManager

/** Rincian notifikasi sebagai layar biasa. Gambar yang ditaruh Kuasa tidak bisa memanggil papan ketik. */
class DetailActivity : Activity() {

    class Content(val sbn: StatusBarNotification, val back: Drawable, val glass: GlassSource?, val onOpen: () -> Unit)

    private var detail: NotificationDetail? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = next ?: return finish()
        next = null
        shown = this
        window.setDecorFitsSystemWindows(false)
        window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
        detail = NotificationDetail(this, content.sbn, content.back, content.glass, content.onOpen) { finish() }
        setContentView(detail)
    }

    override fun onResume() {
        super.onResume()
        onShown?.invoke()
        onShown = null
    }

    @Deprecated("Memudar dulu sebelum pergi")
    override fun onBackPressed() = detail?.close() ?: finish()

    /** Pulang atau pindah app: kartunya tidak menunggu di belakang. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) finish()
    }

    override fun onDestroy() {
        if (shown === this) shown = null
        super.onDestroy()
    }

    companion object {
        private var next: Content? = null
        private var onShown: (() -> Unit)? = null
        private var shown: DetailActivity? = null

        fun show(context: Context, content: Content, onShown: () -> Unit) {
            next = content
            this.onShown = onShown
            context.startActivity(Intent(context, DetailActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
        }

        /** Menutup kalau notifikasinya hilang; null = apa pun isinya. */
        fun close(key: String?) {
            shown?.detail?.let { if (key == null || it.sbn.key == key) it.close() }
        }
    }
}
