package dev.muzhaffar.launcher;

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
}
