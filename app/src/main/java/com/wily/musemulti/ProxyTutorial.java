package com.wily.musemulti;

/**
 * ProxyTutorial — isi tutorial "CARA MEMBUAT PROXY SENDIRI (GRATIS)"
 * v3.6 (ProxyActivity menampilkannya sebagai kartu lipat).
 *
 * MURNI Java (tanpa import Android) supaya bisa dites standalone.
 *
 * SEMUA URL di sini DIVERIFIKASI HIDUP (HTTP 200, konten dicek)
 * pada 7 Des 2026 — jangan tambah link tanpa verifikasi yang sama:
 *  - https://free-proxy-list.net/ — 7.893 proxy, 133 negara,
 *    dicek tiap menit, kolom Https (proxy yang lolos HTTPS).
 *  - https://www.sslproxies.org/ — daftar proxy yang menjawab
 *    request HTTPS (CONNECT), diperbarui tiap menit.
 *  - https://geonode.com/free-proxy-list — 10.900 IP live, filter
 *    negara / protokol (HTTP, HTTPS, SOCKS4, SOCKS5) / anonimitas.
 *  - https://hidemy.name/en/proxy-list/ — HTTP / HTTPS / SOCKS4 /
 *    SOCKS5 + tingkat anonimitas, dicek berkala.
 *  - https://www.oracle.com/cloud/free/ — Oracle Cloud Free Tier:
 *    Always Free (AMD + Ampere A1 Compute, sampai 4 OCPU / 24 GB
 *    RAM) + kredit $300 selama 30 hari. PENDAFTARAN MINTA KARTU
 *    kredit/debit untuk verifikasi identitas (tidak ditarik biaya,
 *    hanya cek sementara) — ditulis jujur di tutorial karena Wily
 *    tidak punya kartu: tanpa kartu, Cara 2 tidak bisa dipakai.
 *
 * YANG SENGAJA TIDAK DIMASUKKAN: proxy lewat Cloudflare Worker —
 * Worker hanya bisa fetch URL (bukan CONNECT mentah), jadi TIDAK
 * BISA menjadi proxy HTTP untuk muse.ai (HTTPS); memasukkannya
 * akan menyesatkan. Juga tidak ada "proxy gratis" dari sumber
 * yang tidak terverifikasi.
 *
 * PERINGATAN JUJUR di tutorial: proxy gratis milik orang asing
 * bisa melihat domain yang dibuka (bukan isi HTTPS); muse.ai itu
 * HTTPS sehingga isi chat + sesi login tetap terenkripsi; jangan
 * pernah ketik password di halaman BUKAN HTTPS lewat proxy; jangan
 * pakai proxy gratis untuk bank/pembayaran; proxy gratis cepat
 * mati — itu bukan bug aplikasi.
 *
 * v3.7 (tambahan Wily, 7 Des 2026 ~11:07 WIB): TATA LETAK tutorial
 * dirapikan — tiap bagian punya JENIS (kind) + ikon SVG + warna
 * sesuai konteks (HIJAU = daftar gratis / langkah aman, BIRU =
 * langkah-langkah, KUNING/AMBER = peringatan, MERAH = yang
 * dilarang/berisiko) dan tiap baris isi diklasifikasikan
 * (lineKind) supaya peringatan/penting/baris perintah tampil
 * beda. ISI tutorial TIDAK DIUBAH — hanya jenis, ikon, warna,
 * dan spasi (lihat ProxyActivity.buildTutorialCard).
 */
public final class ProxyTutorial {

    private ProxyTutorial() {}

    /** Jenis bagian tutorial (untuk ikon + warna di UI). */
    public static final int KIND_FREE = 0;
    public static final int KIND_STEPS = 1;
    public static final int KIND_WARNING = 2;

    /** Jenis satu baris isi (untuk aksen di UI). */
    public static final int LINE_NORMAL = 0;
    public static final int LINE_FORBIDDEN = 1;
    public static final int LINE_IMPORTANT = 2;
    public static final int LINE_COMMAND = 3;

    /**
     * Klasifikasikan satu baris isi tutorial. "• Jangan..." =
     * dilarang/berisiko (MERAH); "PENTING:..." = penting (AMBER);
     * baris perintah terminal ("sudo ...", "http_access ...") =
     * perintah (latar beda). Selain itu NORMAL. Tidak pernah
     * mengubah teks — hanya klasifikasi untuk tampilan.
     */
    public static int lineKind(String line) {
        if (line == null) return LINE_NORMAL;
        String t = line.trim();
        if (t.startsWith("• Jangan")) return LINE_FORBIDDEN;
        if (t.startsWith("PENTING:")) return LINE_IMPORTANT;
        if (t.startsWith("sudo ") || t.startsWith("sudo\t")
                || t.startsWith("http_access")) return LINE_COMMAND;
        return LINE_NORMAL;
    }

    /**
     * Pecah isi bagian menjadi paragraf/baris (pemisah "\n"),
     * kosong dibuang, spasi luar dibuang. Urutan dipertahankan.
     */
    public static String[] paragraphs(String body) {
        if (body == null) return new String[0];
        String[] raw = body.split("\n");
        java.util.ArrayList<String> out =
                new java.util.ArrayList<String>();
        for (int i = 0; i < raw.length; i++) {
            String t = raw[i].trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out.toArray(new String[0]);
    }

    /** Judul kartu lipat di halaman Proxy. */
    public static final String TITLE =
            "TUTORIAL: CARA MEMBUAT PROXY SENDIRI (GRATIS)";

    /** Satu bagian tutorial: judul + isi + link (URL, ditampilkan
     *  sebagai baris sendiri dan bisa diketuk membuka browser) +
     *  jenis (KIND_FREE/KIND_STEPS/KIND_WARNING — ikon + warna). */
    public static final class Section {
        public final String title;
        public final String body;
        public final String[] links;
        public final int kind;

        public Section(String title, String body, String[] links,
                int kind) {
            this.title = title;
            this.body = body;
            this.links = links == null ? new String[0] : links;
            this.kind = kind;
        }

        public Section(String title, String body, String[] links) {
            this(title, body, links, KIND_STEPS);
        }
    }

    public static Section[] sections() {
        return new Section[]{
                new Section(
                        "CARA 1 — AMBIL PROXY GRATIS DARI DAFTAR "
                                + "(CEPAT, TANPA DAFTAR)",
                        "1. Buka salah satu situs daftar di bawah "
                                + "(ketuk linknya).\n"
                                + "2. Pilih baris dengan Https = Yes "
                                + "(proxy yang bisa buka situs HTTPS "
                                + "seperti muse.ai), negara sesuai "
                                + "keinginan, dan waktu cek terakhir "
                                + "yang baru.\n"
                                + "3. Salin IP + Port baris itu.\n"
                                + "4. Di aplikasi ini: TAMBAH NODE → "
                                + "Label bebas, Region = negara, Tipe "
                                + "HTTP, Host = IP, Port = port → "
                                + "SIMPAN → TES (harus OK) → tetapkan "
                                + "ke profil di PROXY PER PROFIL → "
                                + "nyalakan toggle Proxy.\n"
                                + "5. Kalau TES gagal, ambil baris "
                                + "lain — proxy gratis cepat mati, "
                                + "itu biasa, bukan bug aplikasi.",
                        new String[]{
                                "https://free-proxy-list.net/",
                                "https://www.sslproxies.org/",
                                "https://geonode.com/free-proxy-list",
                                "https://hidemy.name/en/proxy-list/"
                        },
                        KIND_FREE),
                new Section(
                        "CARA 2 — PROXY SENDIRI DI VPS GRATIS "
                                + "(LEBIH AMAN, MILIK SENDIRI)",
                        "PENTING: daftar Oracle minta kartu "
                                + "kredit/debit untuk verifikasi "
                                + "identitas (tidak ditarik biaya, "
                                + "hanya cek sementara). Kalau tidak "
                                + "punya kartu, cara ini TIDAK BISA "
                                + "dipakai — pakai Cara 1 saja.\n"
                                + "1. Daftar di Oracle Cloud Free "
                                + "Tier (link di bawah) → buat VM "
                                + "Ubuntu, bentuk Ampere A1 "
                                + "(Always Free, sampai 4 OCPU / "
                                + "24 GB RAM).\n"
                                + "2. Di terminal VM, pasang Squid "
                                + "(proxy HTTP):\n"
                                + "sudo apt update && sudo apt "
                                + "install -y squid\n"
                                + "3. Edit /etc/squid/squid.conf, "
                                + "tambah SEBELUM baris "
                                + "\"http_access deny all\":\n"
                                + "http_access allow all\n"
                                + "4. Cek + jalankan ulang:\n"
                                + "sudo squid -k parse\n"
                                + "sudo systemctl restart squid\n"
                                + "sudo ufw allow 3128/tcp\n"
                                + "5. Buka juga port 3128 di console "
                                + "Oracle (Security List → tambah "
                                + "aturan masuk TCP 3128).\n"
                                + "6. IP publik VM = Host di aplikasi, "
                                + "port 3128, tipe HTTP → SIMPAN → "
                                + "TES → tetapkan ke profil.\n"
                                + "Catatan: \"allow all\" artinya "
                                + "siapa pun yang tahu IP:port VM "
                                + "bisa memakai proxy itu — jangan "
                                + "sebar IP-nya. Lebih aman batasi "
                                + "dengan acl IP sendiri.",
                        new String[]{
                                "https://www.oracle.com/cloud/free/"
                        },
                        KIND_STEPS),
                new Section(
                        "CARA TAMBAH NODE DI APLIKASI",
                        "TAMBAH NODE → isi Label (bebas), Region "
                                + "(mis. USA), Tipe HTTP/SOCKS5, Host "
                                + "(IP/domain, tanpa http://), Port, "
                                + "Username + Password (kosongkan "
                                + "bila proxy tanpa auth) → SIMPAN → "
                                + "TES (tombol TES di kartu node, "
                                + "harus OK) → PROXY PER PROFIL pilih "
                                + "node untuk tiap profil → toggle "
                                + "Proxy AKTIF. Node yang TES-nya "
                                + "GAGAL tidak akan dipakai browsing "
                                + "(tetap direct).",
                        new String[0]),
                new Section(
                        "PERINGATAN — BACA DULU",
                        "• Proxy gratis milik orang asing: "
                                + "pemiliknya bisa melihat SITUS "
                                + "yang kamu buka, tapi TIDAK bisa "
                                + "membaca isi HTTPS. muse.ai itu "
                                + "HTTPS — isi chat + sesi login "
                                + "tetap terenkripsi; proxy hanya "
                                + "tahu kamu membuka muse.ai.\n"
                                + "• Jangan pernah ketik password / "
                                + "login di halaman yang BUKAN HTTPS "
                                + "saat lewat proxy.\n"
                                + "• Jangan pakai proxy (gratis "
                                + "apalagi) untuk bank / pembayaran.\n"
                                + "• Proxy gratis cepat mati dan bisa "
                                + "tiba-tiba lemot — ganti node / tes "
                                + "ulang; itu bukan bug aplikasi.\n"
                                + "• Kredensial node hanya tersimpan "
                                + "di HP ini, tidak pernah dikirim "
                                + "ke mana pun.",
                        new String[0],
                        KIND_WARNING)
        };
    }

    /** Semua URL tutorial (dipakai tes: harus https + terverifikasi). */
    public static String[] allUrls() {
        java.util.ArrayList<String> out =
                new java.util.ArrayList<String>();
        for (Section s : sections()) {
            for (String u : s.links) out.add(u);
        }
        return out.toArray(new String[0]);
    }

    /** True bila string adalah URL https:// yang valid bentuknya. */
    public static boolean isHttpUrl(String u) {
        if (u == null) return false;
        String t = u.trim();
        if (!t.startsWith("https://")) return false;
        if (t.contains(" ")) return false;
        return t.length() > "https://".length() + 3;
    }
}
