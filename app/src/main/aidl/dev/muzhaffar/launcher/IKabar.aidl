package dev.muzhaffar.launcher;

/** Kabar dari Kuasa ke Beranda. Tidak pernah menunggu jawaban, supaya proses Kuasa tidak tersendat. */
oneway interface IKabar {
    /** Layar yang baru tampil di depan. Hanya namanya, bukan isinya. */
    void front(String pkg, String screen) = 1;

    /** Sentuhan yang mulai di tepi bawah layar; lihat IKuasa.edge. */
    void edge(int action, float x, float y, long at) = 2;
}
