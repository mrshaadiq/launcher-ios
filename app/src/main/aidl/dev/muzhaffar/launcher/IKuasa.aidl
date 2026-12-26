package dev.muzhaffar.launcher;

import android.os.Bundle;
import dev.muzhaffar.launcher.IKabar;

/** Dijalankan Shizuku sebagai proses terpisah dengan hak shell. */
interface IKuasa {
    /** Nomor ini ditetapkan Shizuku. */
    void destroy() = 16777114;

    /** Mematikan bagian SystemUI selama owner hidup. 0, 0 = kembalikan. False kalau HP menolak. */
    boolean hold(IBinder owner, int what, int what2) = 1;

    /** Menyalakan atau mematikan satu saklar. Nama dari enum Radio. False kalau ditolak. */
    boolean radio(String name, boolean on) = 2;

    /** Menutup semua task milik satu app, seperti dibuang dari recents. */
    boolean closeApp(String pkg) = 3;

    /** Mulai mengabari app yang tampil di depan. */
    boolean watch(IKabar news) = 4;

    /** Potret layar: "buffer" (HardwareBuffer) dengan "space", atau "bitmap". Null kalau dilarang app-nya. */
    Bundle screenshot() = 5;

    boolean goHome() = 6;
    boolean powerMenu() = 7;

    /**
     * Menaruh gambar Beranda ("surface") di atas semua yang lain, y piksel dari atas. Slot yang sama digantikan;
     * content null = dilepas. False kalau HP menolak.
     */
    boolean place(int slot, in Bundle content, int y, boolean visible) = 8;
    boolean show(int slot, boolean visible) = 9;

    /** Selama terkunci: mendengarkan tombol daya, karena menu daya muncul di bawah gambar Beranda. */
    boolean guard(boolean on) = 10;

    /**
     * Mengabari sentuhan yang mulai di zone piksel terbawah langsung dari layar sentuhnya; 0 = berhenti. False kalau
     * HP-nya tidak menahan sentuhan di sana, jadi sentuhan biasa sudah cukup.
     */
    boolean edge(int zone, int width, int height) = 11;
}
