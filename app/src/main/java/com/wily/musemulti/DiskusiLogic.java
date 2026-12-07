package com.wily.musemulti;

/**
 * DiskusiLogic — logika MURNI (tanpa import Android) untuk Ruangan
 * Diskusi v3.7 (model seed949 DiskusiActivity + SantuyBosque/AI-Office:
 * mode Parallel / Review / Relay, @mentions, konteks bersama).
 *
 * Semua konstanta + parsing di sini supaya bisa dites standalone
 * (TestV37). DiskusiActivity hanya memakai hasil fungsi ini.
 *
 * v3.9 (7 Des 2026, verdict HP Wily ~13:38 WIB: kartu cuma
 * "Menjawab" + "—", jawaban TIDAK tampil; Wily mau diskusi
 * BENAR-BENAR — jawaban terlihat + panel saling membaca dan
 * menanggapi): pola dari riset multi-AI group chat (Agentic
 * Atlas "Group Chat" / AutoGen GroupChat / Helix GroupChat /
 * council-hub: SATU transkrip bersama, tiap pesan diberi nama
 * pembicara, semua agen melihat semuanya; manajer memilih
 * pembicara berikutnya; maks ronde; ringkasan di akhir) — HANYA
 * POLANYA yang dipakai (kode mereka Python/TS/server, TIDAK
 * dipakai; TIDAK ADA protokol native, TIDAK ADA server relay:
 * jawaban mengalir lewat transkrip di HP sendiri). Di sini:
 * transkrip bersama di DiskusiState, jawaban diteruskan sebagai
 * konteks ke panel berikut (relay/review), ringkasan oleh satu
 * panel, dan tiap panel punya NAMA SENDIRI (nama acak unik bila
 * profil tidak punya nama — verdict HP ~13:42 WIB).
 */
public final class DiskusiLogic {

    private DiskusiLogic() {}

    /** Jumlah panel Muse di ruangan (tanpa panel Claude di v3.7). */
    public static final int MAX_PANELS = 5;

    /** Konteks bersama maksimal (karakter) — model AI-Office. */
    public static final int MAX_CONTEXT_CHARS = 8000;

    /** Jawaban yang diteruskan dipotong di sini (karakter). */
    public static final int MAX_FORWARD_CHARS = 4000;

    /** Ronde estafet maksimal (model seed949). */
    public static final int MAX_RELAY_ROUNDS = 3;

    /** Urutan estafet: minimal 2 panel, maksimal 4 panel. */
    public static final int MIN_ORDER_SIZE = 2;
    public static final int MAX_ORDER_SIZE = 4;

    /** Batas keras total giliran estafet (4 panel x 3 ronde). */
    public static final int MAX_RELAY_TURNS = 12;

    /** Jeda antar pengecekan jawaban (ms). */
    public static final long POLL_MS = 4000L;

    /** Jawaban dianggap selesai sesudah teks stabil sekian poll. */
    public static final int STABLE_POLLS_TO_DONE = 3;

    /** v3.10: kirim dikonfirmasi masuk ke chat panel — bila tidak
     *  masuk, kirim diulang sebanyak ini percobaan total (1 kirim
     *  + 2 ulang) sebelum gagal jujur.
     *  v3.11: TIAP percobaan memakai STRATEGI KETIK BERBEDA
     *  (sendStrategyForAttempt) — bukan mengulang cara yang sama
     *  yang sudah gagal: 1 = IME commitText, 2 = execCommand /
     *  native setter (menurut jenis komposer), 3 = paste. */
    public static final int MAX_SEND_ATTEMPTS = 3;

    /** v3.11: strategi ketik percobaan ke-[attempt] (1-based).
     *  "ime" = commitText lewat InputConnection WebView (padanan
     *  keyboard.insertText driver — pengetikan tepercaya yang
     *  diterima Lexical); "exec" = execCommand('insertText') untuk
     *  Lexical / native setter untuk textarea; "paste" = event
     *  paste ClipboardEvent. Percobaan > 3 memakai "paste". */
    public static String sendStrategyForAttempt(int attempt) {
        if (attempt <= 1) return "ime";
        if (attempt == 2) return "exec";
        return "paste";
    }

    /** v3.11: jeda antar pengecekan pesan pengguna sesudah Enter. */
    public static final long SEND_VERIFY_POLL_MS = 300L;
    /** v3.11: batas total menunggu pesan pengguna muncul sesudah
     *  Enter sebelum percobaan dinyatakan "not-landed". */
    public static final long SEND_VERIFY_TIMEOUT_MS = 3_000L;
    /** v3.11: percobaan commitText IME sebelum menyerah ke
     *  strategi berikut (InputConnection bisa null bila WebView
     *  belum fokus). */
    public static final int IME_COMMIT_RETRIES = 5;
    /** v3.11: jeda antar percobaan commitText IME (ms). */
    public static final long IME_COMMIT_RETRY_MS = 200L;
    /** v3.10: bila baca jawaban berulang mengembalikan jawaban
     *  LAMA yang sama (bukan jawaban baru) dan AI tidak sedang
     *  menjawab, sebanyak ini pengecekan berturut-turut lalu gagal
     *  jujur — jangan biarkan kartu "Menjawab" menggantung sampai
     *  timeout 150 detik. */
    public static final int STALE_POLLS_TO_FAIL = 3;

    /** v3.13: masa tenggang sebelum gagal-basi mulai dihitung —
     *  AI butuh waktu untuk mulai menjawab (cold start / berpikir);
     *  pengecekan basi sebelum masa ini lewat tidak dihitung
     *  (lihat pollAnswer — staleCount hanya naik bila poll sudah
     *  berjalan lebih lama dari masa tenggang). Tanpa ini, jawaban
     *  yang baru mulai terlambat sudah divonis "tidak menjawab". */
    public static final long STALE_GRACE_MS = 8000L;

    /** Satu giliran / satu panel paling lama menunggu jawaban (ms). */
    public static final long ANSWER_TIMEOUT_MS = 150_000L;

    /** Perintah kirim ke panel lain paling lama menunggu balasan. */
    public static final long CMD_TIMEOUT_SEND_MS = 10_000L;

    /** Perintah baca / cek-mengetik paling lama menunggu balasan. */
    public static final long CMD_TIMEOUT_READ_MS = 8_000L;

    // ---------- Nama panel (v3.9) ----------
    //
    // Tiap panel Muse HARUS punya nama sendiri (verdict HP Wily
    // 7 Des 2026 ~13:42 WIB: profil tanpa nama tampil "Akun
    // Mu..." dan membingungkan di chip/kartu/transkrip). Bila
    // profil tidak punya nama (isDefaultProfileName), aplikasi
    // memberi nama RANDOM yang unik dari daftar ini — disimpan per
    // panel di DiskusiState supaya STABIL (nama yang sama selalu
    // menunjuk panel yang sama, tidak berubah tiap buka ruangan)
    // dan bisa diganti manual (ganti nama panel v3.7).

    /** Daftar nama panel acak — sopan, jelas beda satu sama lain,
     *  tidak ada yang sama dengan nama profil default. */
    public static final String[] RANDOM_PANEL_NAMES = {
            "Alya", "Miku", "Sakura", "Luna", "Aria", "Nova", "Kira",
            "Yuki", "Rei", "Sora", "Nia", "Mira", "Emi", "Rin", "Hana",
            "Yuna", "Zara", "Lila", "Suki", "Cici"
    };

    /** Awalan pesan koreksi (alur "Minta dikoreksi"). */
    public static final String CORRECTION_PREFIX =
            "Koreksi jawaban berikut ini, beri masukan dan perbaiki kalau ada yang salah:";

    /** Awalan tiap giliran estafet. */
    public static final String RELAY_PREFIX =
            "Lanjutkan / tanggapi jawaban ini:";

    /** Awalan tiap giliran REVIEW berantai (v3.9) — tiap panel
     *  menerima jawaban sebelumnya, mengoreksi + membangun di
     *  atasnya. */
    public static final String REVIEW_PREFIX =
            "Koreksi dan bangun di atas jawaban sebelumnya — beri masukan, perbaiki yang salah, dan lanjutkan idenya:";

    /** v3.9: true bila nama profil adalah nama DEFAULT (bukan nama
     *  pilihan pengguna): kosong, "Akun Muse", "Akun Muse N",
     *  atau awalan "Akun Mu" (tampilan terpotong "Akun Mu..."). */
    public static boolean isDefaultProfileName(String name) {
        if (name == null) return true;
        String n = name.trim().toLowerCase(java.util.Locale.US);
        if (n.isEmpty()) return true;
        if (n.equals("akun muse")) return true;
        if (n.matches("akun muse \\d+")) return true;
        if (n.startsWith("akun mu")) return true;
        // v3.10: "Muse" / "Muse N" juga nama default — itu fallback
        // panelName() di DiskusiState, bukan nama yang dipilih
        // pengguna. Kalau nama seperti ini pernah tersimpan sebagai
        // nama profil (mis. disimpan dari dialog ganti nama yang
        // terisi fallback), panel harus tetap dapat nama acak.
        if ("muse".equals(n)) return true;
        if (n.matches("muse \\d+")) return true;
        return false;
    }

    /** v3.9: true bila [name] sudah dipakai di usedNames (tidak
     *  peka huruf besar/kecil), kecuali index excludeIndex
     *  (pakai -1 bila tidak ada yang dikecualikan). */
    public static boolean isNameTaken(String name, String[] usedNames,
            int excludeIndex) {
        if (name == null || usedNames == null) return false;
        String n = name.trim().toLowerCase(java.util.Locale.US);
        if (n.isEmpty()) return false;
        for (int i = 0; i < usedNames.length; i++) {
            if (i == excludeIndex) continue;
            String u = usedNames[i];
            if (u != null && n.equals(
                    u.trim().toLowerCase(java.util.Locale.US))) {
                return true;
            }
        }
        return false;
    }

    /** v3.9: pilih satu nama acak dari RANDOM_PANEL_NAMES yang
     *  belum dipakai di usedNames (tidak peka huruf). null bila
     *  semua nama sudah dipakai (pemanggil memakai fallback
     *  "Nama N"). Deterministik bila rnd diberi seed yang sama
     *  (untuk tes). */
    public static String chooseAutoName(String[] usedNames,
            java.util.Random rnd) {
        java.util.ArrayList<String> pool =
                new java.util.ArrayList<String>();
        for (int i = 0; i < RANDOM_PANEL_NAMES.length; i++) {
            pool.add(RANDOM_PANEL_NAMES[i]);
        }
        java.util.Random r = rnd == null ? new java.util.Random() : rnd;
        while (!pool.isEmpty()) {
            int pick = r.nextInt(pool.size());
            String cand = pool.remove(pick);
            if (!isNameTaken(cand, usedNames, -1)) return cand;
        }
        return null;
    }

    // ---------- Transkrip bersama (v3.9) ----------
    //
    // Satu transkrip bersama yang dilihat semua panel (pola
    // "Group Chat": tiap pesan diberi nama pembicara, semua agen
    // melihat semuanya). Disimpan di disk (DiskusiState) supaya
    // tiap instance panel di proses berbeda melihat transkrip
    // terbaru, dan nama panel di-resolve saat tampil (ganti nama
    // langsung tercermin di semua tempat).

    /** Transkrip ruangan: entri tersimpan paling banyak. */
    public static final int MAX_TRANSCRIPT_ENTRIES = 50;

    /** Teks transkrip yang diteruskan ke panel (ringkasan /
     *  giliran berikut) paling banyak (karakter). */
    public static final int MAX_TRANSCRIPT_FORWARD_CHARS = 4000;

    /** v3.9: baca jawaban kosong berturut-turut (AI tidak sedang
     *  menjawab) sebelum poll dinyatakan GAGAL dengan alasan
     *  jujur — bukan menunggu diam-diam sampai 150 detik. */
    public static final int READ_EMPTY_FAIL_COUNT = 3;

    /** KEJUJURAN (ditampilkan juga di UI ruangan):
     *  - "Kirim" berarti mengetik pesan pengguna sendiri ke kotak
     *    input panel itu lewat JS lalu menekan tombol kirim — hanya
     *    atas ketukan pengguna, hanya pesan pengguna sendiri.
     *  - "Selesai menjawab" adalah HEURISTIK (teks jawaban stabil +
     *    tidak ada tombol Stop), bukan sinyal resmi situs.
     *  - Relay/Review meneruskan TEKS jawaban panel sebagai input
     *    panel berikut — jawaban dibaca dari halaman yang sudah login
     *    milik pengguna sendiri.
     */

    // ---------- Pemanasan panel (v3.8) ----------
    //
    // BUG v3.7 (bukti HP Wily 7 Des 2026 ~13:12 WIB + video ~13:15
    // WIB): kirim ke panel yang prosesnya sudah dimatikan Android
    // gagal "tidak merespons" — pengguna disuruh buka tab panel itu
    // dulu secara manual. v3.8: sebelum kirim, panel DIPANASKAN
    // dulu otomatis (ping -> cek siap -> bangunkan activity bila
    // mati -> tunggu sampai kotak input chat terlihat), dan Gagal
    // baru dilaporkan sesudah batas total lewat dengan alasan yang
    // benar.

    /** Ping panel lain paling lama menunggu "pong". */
    public static final long WARMUP_PING_TIMEOUT_MS = 1_500L;

    /** Cek "siap" (kotak input terlihat) paling lama menunggu. */
    public static final long CMD_TIMEOUT_READY_MS = 3_000L;

    /** Jeda antar percobaan ping saat membangunkan panel (ms). */
    public static final long WARMUP_POLL_MS = 700L;

    /** Batas TOTAL pemanasan satu panel — sesudah ini Gagal.
     *  v3.12: 20 detik TERBUKTI kurang (bukti HP 7 Des ~16:53
     *  WIB: Hintolgede "Menyiapkan…" ~16-20 detik lalu gagal) —
     *  WebView dingin + muat muse.ai di proses latar yang
     *  dibatasi CPU bisa butuh lebih lama. 60 detik. */
    public static final long WARMUP_TOTAL_MS = 60_000L;

    /** v3.12: bila sesudah ini belum ada "pong" sama sekali,
     *  startActivity dikeluarkan LAGI (peluncuran pertama bisa
     *  hilang saat sistem sibuk). */
    public static final long WARMUP_REWAKE_AFTER_MS = 4_000L;

    /** v3.12: maksimal startActivity per satu pemanasan. */
    public static final int MAX_WAKE_ATTEMPTS = 2;

    /** v3.12: jeda keep-alive — ruangan (instance 0) menge-ping
     *  semua panel lain tiap ini selama ruangan dibuka, supaya
     *  panel yang mati ketahuan SEBELUM pengguna menekan KIRIM. */
    public static final long KEEPALIVE_MS = 30_000L;

    // ---------- Status koneksi panel (strip "PANEL TERHUBUNG",
    // v3.12 — Ruangan Virtual) ----------

    public static final int CONN_UNKNOWN = 0;
    public static final int CONN_LIVE = 1;
    public static final int CONN_WARMING = 2;
    public static final int CONN_DEAD = 3;
    public static final int CONN_NOT_LOGGED_IN = 4;

    /** Label status koneksi untuk strip panel ("Terhubung", dst). */
    public static String connLabel(int conn) {
        switch (conn) {
            case CONN_LIVE: return "Terhubung";
            case CONN_WARMING: return "Menyiapkan…";
            case CONN_DEAD: return "Mati";
            case CONN_NOT_LOGGED_IN: return "Belum login";
            default: return "—";
        }
    }

    // ---------- Status per panel (kartu hasil) ----------

    public static final int STATUS_QUEUE = 0;
    public static final int STATUS_SENDING = 1;
    public static final int STATUS_ANSWERING = 2;
    public static final int STATUS_DONE = 3;
    public static final int STATUS_FAILED = 4;

    /** v3.8: panel sedang dipanaskan (ping / dibangunkan) sebelum
     *  kirim — ditampilkan selama warm-up, bukan "Mengirim". */
    public static final int STATUS_PREPARING = 5;

    /** Label status untuk kartu hasil ("Antri", dst). */
    public static String statusLabel(int status) {
        switch (status) {
            case STATUS_QUEUE: return "Antri";
            case STATUS_SENDING: return "Mengirim";
            case STATUS_ANSWERING: return "Menjawab";
            case STATUS_DONE: return "Selesai";
            case STATUS_FAILED: return "Gagal";
            case STATUS_PREPARING: return "Menyiapkan…";
            default: return "—";
        }
    }

    /**
     * v3.8: saring target kirim ke panel yang LOGIN saja.
     * requested = index panel yang diminta (@mention / semua),
     * loggedIn[i] = true bila panel i login. Kembalikan index yang
     * login saja, urutan tetap. Panel yang belum login TIDAK PERNAH
     * dikirimi diam-diam — pemanggil menampilkan daftar yang
     * dilewati. Tidak pernah null.
     */
    public static int[] loggedInTargets(int[] requested,
            boolean[] loggedIn) {
        java.util.ArrayList<Integer> out =
                new java.util.ArrayList<Integer>();
        if (requested == null || loggedIn == null) return new int[0];
        for (int i = 0; i < requested.length; i++) {
            int idx = requested[i];
            if (idx >= 0 && idx < loggedIn.length && loggedIn[idx]) {
                out.add(idx);
            }
        }
        int[] r = new int[out.size()];
        for (int i = 0; i < r.length; i++) r[i] = out.get(i);
        return r;
    }

    /**
     * v3.8: pesan jujur per hasil kirim — dipindah dari
     * DiskusiActivity supaya bisa dites (TestV38). "timeout" di
     * sini berarti panel SUDAH dipanaskan tapi tidak menjawab
     * perintah kirim (bukan lagi "proses dimatikan" — itu
     * "not-ready", dilaporkan hanya sesudah warm-up gagal
     * menghidupkan panel). Jangan diam kalau gagal.
     * v3.12: TIDAK ADA lagi perintah "buka tab X" di pesan
     * mana pun — ruangan yang harus menghubungkan panelnya
     * sendiri; COBA LAGI memanaskan ulang + mengirim ulang.
     */
    public static String describeSendResult(String panelName,
            String result) {
        if ("ok".equals(result) || "ok-enter".equals(result)) {
            return panelName + ": terkirim.";
        }
        if ("no-input".equals(result)) {
            return panelName + ": kotak chat tidak ketemu — mungkin belum "
                    + "login. Login dulu, lalu tekan COBA LAGI.";
        }
        if ("no-send".equals(result)) {
            return panelName + ": teks terisi tapi tombol kirim tidak "
                    + "ketemu — tekan COBA LAGI.";
        }
        if ("not-ready".equals(result)) {
            return panelName + ": panel tidak bisa dihidupkan sesudah "
                    + "pemanasan — tekan COBA LAGI, ruangan akan "
                    + "memanaskan ulang panel ini.";
        }
        if ("not-landed".equals(result)) {
            // v3.10: tombol kirim terklik / Enter terkirim, TAPI
            // teks tidak muncul di chat panel.
            // v3.11: bukti "masuk" kini SATU-SATUNYA pesan pengguna
            // BARU dengan teks yang sama muncul di chat (jumlah
            // sebelum vs sesudah Enter). Sudah dicoba ulang
            // MAX_SEND_ATTEMPTS kali dengan strategi ketik berbeda
            // (IME -> execCommand/setter -> paste) — jangan tandai
            // "Menjawab", gagal jujur dengan sebab benar.
            return panelName + ": pesan tidak masuk ke chat panel "
                    + "sesudah Enter (" + MAX_SEND_ATTEMPTS + "x coba, "
                    + "strategi ketik berbeda) — tekan COBA LAGI.";
        }
        if ("type-failed".equals(result)) {
            // v3.11: teks TIDAK MASUK ke editor Lexical — semua
            // strategi ketik (IME commitText, execCommand, paste)
            // gagal memperbarui model editor (baca-balik isi
            // komposer tidak sama dengan teks). Bukan salah
            // tombol kirim — teksnya sendiri tidak pernah ada
            // di komposer.
            return panelName + ": teks tidak masuk ke editor "
                    + "Lexical sesudah " + MAX_SEND_ATTEMPTS + "x coba "
                    + "— tekan COBA LAGI.";
        }
        if ("not-focused".equals(result)) {
            // v3.11: WebView panel tidak bisa difokuskan saat
            // mengirim — IME commitText butuh fokus dokumen.
            return panelName + ": panel tidak fokus saat mengirim "
                    + "— tekan COBA LAGI.";
        }
        if ("timeout".equals(result)) {
            return panelName + ": tidak merespons saat mengirim — coba "
                    + "lagi.";
        }
        if (result != null && result.startsWith("error:")) {
            return panelName + ": gagal ("
                    + result.substring("error:".length()) + ").";
        }
        return panelName + ": hasil tidak dikenal (" + result + ").";
    }

    // ---------- @mentions ----------

    /**
     * Panel yang dituju @mention di teks ("@Nama Panel", "@semua" /
     * "@all"). Nama panel dicocokkan case-insensitive sebagai
     * "@" + nama (nama boleh mengandung spasi). "@semua"/"@all"
     * berarti semua panel. Kembalikan array index panel (0..n-1)
     * yang dituju, atau array KOSONG bila tidak ada mention (pemanggil
     * mengartikan kosong = semua panel). Tidak pernah null.
     */
    public static int[] parseMentions(String text, String[] panelNames) {
        java.util.ArrayList<Integer> out = new java.util.ArrayList<Integer>();
        if (text == null || panelNames == null) {
            return new int[0];
        }
        String lower = text.toLowerCase(java.util.Locale.US);
        if (lower.contains("@semua") || lower.contains("@all")) {
            int[] all = new int[panelNames.length];
            for (int i = 0; i < all.length; i++) all[i] = i;
            return all;
        }
        for (int i = 0; i < panelNames.length; i++) {
            String name = panelNames[i];
            if (name == null) continue;
            String n = name.trim().toLowerCase(java.util.Locale.US);
            if (n.isEmpty()) continue;
            if (lower.contains("@" + n)) out.add(i);
        }
        int[] r = new int[out.size()];
        for (int i = 0; i < r.length; i++) r[i] = out.get(i);
        return r;
    }

    /**
     * Buang token @mention dari teks sebelum dikirim (nama panel
     * tidak boleh ikut terkirim sebagai isi pesan). "@semua"/"@all"
     * juga dibuang. Spasi ganda dirapikan. Tidak pernah null.
     */
    public static String stripMentions(String text, String[] panelNames) {
        if (text == null) return "";
        String s = text;
        if (panelNames != null) {
            for (int i = 0; i < panelNames.length; i++) {
                String name = panelNames[i];
                if (name == null) continue;
                String n = name.trim();
                if (n.isEmpty()) continue;
                s = s.replaceAll("(?i)" + java.util.regex.Pattern.quote("@" + n), " ");
            }
        }
        s = s.replaceAll("(?i)@semua", " ");
        s = s.replaceAll("(?i)@all", " ");
        s = s.replaceAll(" {2,}", " ").trim();
        return s;
    }

    // ---------- Komposisi pesan kirim ----------

    /**
     * Susun teks yang dikirim ke satu panel: konteks bersama +
     * kesimpulan yang disematkan + peran panel itu + pesan pengguna.
     * Konteks dipotong ke MAX_CONTEXT_CHARS. Bagian yang kosong
     * dilewati (tidak ada header kosong). Tidak pernah null.
     */
    public static String buildSendText(String context, String pinned,
            String role, String userText) {
        StringBuilder sb = new StringBuilder();
        if (context != null && !context.trim().isEmpty()) {
            String c = context.trim();
            if (c.length() > MAX_CONTEXT_CHARS) {
                c = c.substring(0, MAX_CONTEXT_CHARS);
            }
            sb.append("Konteks bersama:\n").append(c).append("\n\n");
        }
        if (pinned != null && !pinned.trim().isEmpty()) {
            sb.append("Kesimpulan yang disematkan:\n")
                    .append(pinned.trim()).append("\n\n");
        }
        if (role != null && !role.trim().isEmpty()) {
            sb.append("Peranmu: ").append(role.trim()).append("\n\n");
        }
        sb.append(userText == null ? "" : userText);
        return sb.toString();
    }

    /**
     * Potong jawaban yang diteruskan (relay/review) ke
     * MAX_FORWARD_CHARS + penanda pemotongan yang jujur.
     */
    public static String truncateForward(String text) {
        if (text == null) return "";
        if (text.length() <= MAX_FORWARD_CHARS) return text;
        return text.substring(0, MAX_FORWARD_CHARS)
                + "\n\n[…dipotong, jawaban asli lebih panjang…]";
    }

    /** Jumlah giliran estafet = ukuran urutan x ronde. */
    public static int relayTurns(int orderSize, int rounds) {
        return orderSize * rounds;
    }

    /**
     * Validasi urutan estafet: ukuran MIN..MAX, tiap index panel
     * valid (0..panelCount-1). Duplikat BOLEH (contoh seed949:
     * "Claude → Muse 1 → Claude" — panel yang sama boleh muncul
     * dua kali dalam satu urutan).
     */
    public static boolean validRelayOrder(int[] order, int panelCount) {
        if (order == null) return false;
        if (order.length < MIN_ORDER_SIZE
                || order.length > MAX_ORDER_SIZE) return false;
        for (int i = 0; i < order.length; i++) {
            if (order[i] < 0 || order[i] >= panelCount) return false;
        }
        return true;
    }

    /** Validasi ronde estafet (1..MAX_RELAY_ROUNDS). */
    public static boolean validRelayRounds(int rounds) {
        return rounds >= 1 && rounds <= MAX_RELAY_ROUNDS;
    }

    /**
     * Cuplikan jawaban untuk kartu hasil: 120 karakter pertama,
     * baris baru diganti spasi. "" bila kosong.
     */
    public static String preview(String answer) {
        if (answer == null) return "";
        String s = answer.replace('\n', ' ').replace('\r', ' ')
                .replaceAll(" {2,}", " ").trim();
        if (s.length() > 120) s = s.substring(0, 120) + "…";
        return s;
    }

    // ---------- Alir jawaban antar panel (v3.9) ----------

    /** v3.9: teks giliran estafet — jawaban sebelumnya diteruskan
     *  APA ADANYA (dipotong jujur), bukan cuma pertanyaan awal. */
    public static String buildRelayTurnText(String prevAnswer) {
        return RELAY_PREFIX + "\n\n" + truncateForward(prevAnswer);
    }

    /** v3.9: teks giliran REVIEW berantai — jawaban sebelumnya
     *  diteruskan untuk dikoreksi + dibangun di atasnya. */
    public static String buildReviewTurnText(String prevAnswer) {
        return REVIEW_PREFIX + "\n\n" + truncateForward(prevAnswer);
    }

    /** v3.9: urutan review — semua panel login KECUALI sumber,
     *  urutan tetap. Array kosong bila hanya sumber yang login. */
    public static int[] reviewOrder(int source, int[] loggedIn) {
        java.util.ArrayList<Integer> out =
                new java.util.ArrayList<Integer>();
        if (loggedIn == null) return new int[0];
        for (int i = 0; i < loggedIn.length; i++) {
            if (loggedIn[i] != source) out.add(loggedIn[i]);
        }
        int[] r = new int[out.size()];
        for (int i = 0; i < r.length; i++) r[i] = out.get(i);
        return r;
    }

    /** v3.9: susun teks transkrip "Nama:\njawaban" dari entri —
     *  tiap jawaban dipotong 1000 karakter, total dipotong
     *  MAX_TRANSCRIPT_FORWARD_CHARS. Entri kosong dilewati.
     *  Tidak pernah null. */
    public static String buildTranscriptText(String[] names,
            String[] texts) {
        if (names == null || texts == null) return "";
        StringBuilder sb = new StringBuilder();
        int n = Math.min(names.length, texts.length);
        for (int i = 0; i < n; i++) {
            String name = names[i] == null ? "?" : names[i];
            String text = texts[i] == null ? "" : texts[i].trim();
            if (text.isEmpty()) continue;
            if (text.length() > 1000) {
                text = text.substring(0, 1000) + "\n[…dipotong…]";
            }
            if (sb.length() > 0) sb.append("\n\n");
            sb.append(name).append(":\n").append(text);
            if (sb.length() > MAX_TRANSCRIPT_FORWARD_CHARS) {
                sb.setLength(MAX_TRANSCRIPT_FORWARD_CHARS);
                sb.append("\n\n[…dipotong, transkrip lebih panjang…]");
                break;
            }
        }
        return sb.toString();
    }

    /** v3.9: teks permintaan ringkasan — transkrip (nama:
     *  jawaban) dipotong ke MAX_TRANSCRIPT_FORWARD_CHARS. */
    public static String buildSummaryRequest(String transcriptText) {
        String t = transcriptText == null ? "" : transcriptText.trim();
        if (t.length() > MAX_TRANSCRIPT_FORWARD_CHARS) {
            t = t.substring(0, MAX_TRANSCRIPT_FORWARD_CHARS)
                    + "\n\n[…dipotong, transkrip asli lebih panjang…]";
        }
        return "Ringkas diskusi berikut secara singkat dan jelas — "
                + "poin-poin utama, kesepakatan, dan langkah "
                + "berikutnya:\n\n" + t;
    }

    /** v3.9: alasan jujur bila jawaban panel tidak terbaca sesudah
     *  baca ulang berulang — JANGAN diam ("—") dan jangan salahkan
     *  proses yang sudah dipanaskan. */
    public static String describeReadFailure(String panelName) {
        return panelName + ": jawaban tidak terbaca sesudah "
                + READ_EMPTY_FAIL_COUNT + "x baca ulang — mungkin DOM "
                + "halaman berubah atau jawaban belum muncul.";
    }

    /** v3.10: alasan jujur bila baca jawaban berulang hanya
     *  mengembalikan jawaban LAMA yang sama dan AI tidak sedang
     *  menjawab — pesan hampir pasti tidak masuk ke chat panel
     *  (klik kirim sintetis diabaikan), atau AI tidak membalas.
     *  Ini yang membuat kartu "Menjawab —" menggantung sampai
     *  timeout 150 detik di v3.9: sekarang gagal cepat sesudah
     *  STALE_POLLS_TO_FAIL pengecekan.
     *  v3.13: kalimat "Pesan kemungkinan tidak masuk" DIHAPUS —
     *  kirim di v3.11 SUDAH terverifikasi (pesan pengguna baru
     *  muncul di chat), jadi tuduhan itu salah dan menyesatkan
     *  (itu yang terjadi di video v3.12: pesan SUDAH masuk, tapi
     *  baseline poll yang keracunan membuat kartu menuduh kirim
     *  gagal). Yang benar: pesan sudah masuk, tapi belum ada
     *  jawaban BARU yang terbaca. */
    public static String describeStaleAnswer(String panelName) {
        return panelName + ": AI belum menjawab — belum ada jawaban "
                + "baru yang terbaca sesudah "
                + STALE_POLLS_TO_FAIL + "x cek. Pesan sudah masuk ke "
                + "chat panel. Tekan COBA LAGI.";
    }
}
