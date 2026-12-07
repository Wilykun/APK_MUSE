package com.wily.musemulti;

/**
 * DiskusiLogic — logika MURNI (tanpa import Android) untuk Ruangan
 * Diskusi v3.7 (model seed949 DiskusiActivity + SantuyBosque/AI-Office:
 * mode Parallel / Review / Relay, @mentions, konteks bersama).
 *
 * Semua konstanta + parsing di sini supaya bisa dites standalone
 * (TestV37). DiskusiActivity hanya memakai hasil fungsi ini.
 *
 * KEJUJURAN (ditampilkan juga di UI ruangan):
 *  - "Kirim" berarti mengetik pesan pengguna sendiri ke kotak
 *    input panel itu lewat JS lalu menekan tombol kirim — hanya
 *    atas ketukan pengguna, hanya pesan pengguna sendiri.
 *  - "Selesai menjawab" adalah HEURISTIK (teks jawaban stabil +
 *    tidak ada tombol Stop), bukan sinyal resmi situs.
 *  - Relay/Review meneruskan TEKS jawaban panel sebagai input
 *    panel berikut — jawaban dibaca dari halaman yang sudah login
 *    milik pengguna sendiri.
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

    /** Satu giliran / satu panel paling lama menunggu jawaban (ms). */
    public static final long ANSWER_TIMEOUT_MS = 150_000L;

    /** Perintah kirim ke panel lain paling lama menunggu balasan. */
    public static final long CMD_TIMEOUT_SEND_MS = 10_000L;

    /** Perintah baca / cek-mengetik paling lama menunggu balasan. */
    public static final long CMD_TIMEOUT_READ_MS = 8_000L;

    // ---------- Status per panel (kartu hasil) ----------

    public static final int STATUS_QUEUE = 0;
    public static final int STATUS_SENDING = 1;
    public static final int STATUS_ANSWERING = 2;
    public static final int STATUS_DONE = 3;
    public static final int STATUS_FAILED = 4;

    /** Label status untuk kartu hasil ("Antri", dst). */
    public static String statusLabel(int status) {
        switch (status) {
            case STATUS_QUEUE: return "Antri";
            case STATUS_SENDING: return "Mengirim";
            case STATUS_ANSWERING: return "Menjawab";
            case STATUS_DONE: return "Selesai";
            case STATUS_FAILED: return "Gagal";
            default: return "—";
        }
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
}
