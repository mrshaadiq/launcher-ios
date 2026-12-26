package dev.muzhaffar.launcher;

/** Dijalankan Shizuku sebagai proses terpisah dengan hak shell. */
interface IKuasa {
    /** Nomor ini ditetapkan Shizuku. */
    void destroy() = 16777114;

    /** Mematikan bagian SystemUI selama owner hidup. 0, 0 = kembalikan. */
    void hold(IBinder owner, int what, int what2) = 1;
}
