package com.wily.musemulti;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * ProfileAvatar - penyimpanan + tampilan foto avatar akun Muse.
 *
 * v1.8 (permintaan Wily, 4 Des 2026 ~04:42 WIB): "pas tambah akun,
 * sebelum login ada logo APK Muse biar bagus; nah pas udah login itu
 * apakah logo Muse berubah kek avatar akun Muse realtime?"
 * Aturannya:
 *  - SEBELUM LOGIN: avatar profil tetap logo "M" aplikasi (kotak hijau
 *    M1..Mn) — tidak diubah.
 *  - SESUDAH LOGIN: avatar BERUBAH jadi foto avatar akun Muse pengguna
 *    yang sebenarnya, diambil dari halaman muse.ai oleh BrowserActivity
 *    (lihat AVATAR_JS di sana) dan disimpan lokal per profil.
 *  - Kalau avatar tidak ketemu / unduhan gagal / file rusak: JANGAN
 *    tampilkan gambar rusak — tetap pakai logo "M" (fallback aman).
 *  - Saat logout / reset cookie / hapus akun: file avatar dihapus dan
 *    tampilan kembali ke logo "M".
 *
 * File avatar disimpan di penyimpanan internal aplikasi (bukan SD card,
 * bukan galeri): files/avatar_<id>.png, sudah di-downscale ke maks
 * 128px — hemat memori, scroll tetap halus, dan tidak pernah di-load
 * dari internet saat kartu di-render (hanya dari file lokal).
 * File TIDAK ikut ke repo GitHub (data runtime pengguna, seperti cookie).
 */
public final class ProfileAvatar {

    private ProfileAvatar() {}

    /** Ukuran maksimal avatar yang disimpan (px, sisi terpanjang). */
    public static final int MAX_PX = AvatarPick.MAX_AVATAR_PX;

    private static final String FILE_PREFIX = "avatar_";

    /** File avatar profil ini (files/avatar_<id>.png). */
    public static File avatarFile(Context ctx, int profileId) {
        return new File(ctx.getFilesDir(), FILE_PREFIX + profileId + ".png");
    }

    /** True bila file avatar profil ini ada dan tidak kosong. */
    public static boolean hasAvatar(Context ctx, int profileId) {
        File f = avatarFile(ctx, profileId);
        return f.exists() && f.length() > 0;
    }

    /**
     * Muat bitmap avatar dari file lokal (sudah <= 128px saat disimpan).
     * Kembalikan null bila tidak ada / rusak — dan hapus file rusak itu
     * supaya percobaan berikutnya tidak membaca file yang sama lagi.
     * Tidak pernah throw: semua error ditelan dan menghasilkan null
     * (fallback logo "M" di pemanggil).
     */
    public static Bitmap loadAvatar(Context ctx, int profileId) {
        File f = avatarFile(ctx, profileId);
        if (!f.exists() || f.length() <= 0) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            if (b == null) {
                f.delete(); // file rusak — hapus supaya tidak dibaca lagi.
            }
            return b;
        } catch (OutOfMemoryError e) {
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Simpan bitmap sebagai PNG avatar profil ini (di-downscale dulu ke
     * maks 128px bila masih lebih besar). Ditulis ke file sementara lalu
     * di-rename supaya file lama tidak pernah setengah tertulis bila
     * aplikasi mati di tengah jalan. Kembalikan true bila berhasil.
     */
    public static boolean saveAvatar(Context ctx, int profileId, Bitmap src) {
        if (src == null || src.isRecycled()) return false;
        Bitmap bmp = src;
        Bitmap scaled = null;
        try {
            if (bmp.getWidth() > MAX_PX || bmp.getHeight() > MAX_PX) {
                float scale = Math.min((float) MAX_PX / bmp.getWidth(),
                        (float) MAX_PX / bmp.getHeight());
                int w = Math.max(1, Math.round(bmp.getWidth() * scale));
                int h = Math.max(1, Math.round(bmp.getHeight() * scale));
                scaled = Bitmap.createScaledBitmap(bmp, w, h, true);
                if (scaled != null) bmp = scaled;
            }
            File tmp = new File(ctx.getFilesDir(), FILE_PREFIX + profileId + ".tmp");
            File dst = avatarFile(ctx, profileId);
            FileOutputStream out = new FileOutputStream(tmp);
            try {
                if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, out)) return false;
            } finally {
                try { out.close(); } catch (Exception ignored) {}
            }
            if (!tmp.renameTo(dst)) {
                // rename gagal (mis. beda filesystem) — salin manual.
                copyFile(tmp, dst);
                tmp.delete();
            }
            return dst.exists() && dst.length() > 0;
        } catch (Exception e) {
            return false;
        } finally {
            if (scaled != null && scaled != src && !scaled.isRecycled()) {
                scaled.recycle();
            }
        }
    }

    /** Hapus file avatar profil ini (logout / reset / hapus akun). */
    public static void deleteAvatar(Context ctx, int profileId) {
        try {
            avatarFile(ctx, profileId).delete();
            new File(ctx.getFilesDir(), FILE_PREFIX + profileId + ".tmp").delete();
        } catch (Exception ignored) {}
    }

    // ---------- Ikon situs Muse (v2.0) ----------

    /**
     * v2.0 (permintaan Wily, 4 Des 2026 ~05:41 WIB): logo di header
     * halaman awal seharusnya IKON MUSE ASLI, bukan huruf "M" polos.
     * Ikon diambil dari halaman muse.ai (link rel=icon /
     * apple-touch-icon) oleh BrowserActivity, diunduh sekali, lalu
     * disimpan lokal sebagai files/muse_icon.png (bukan hotlink tiap
     * render). Kalau ikon tidak ketemu / unduhan gagal / file rusak,
     * header tetap menampilkan huruf "M" (fallback aman).
     * File TIDAK ikut ke repo GitHub (data runtime, seperti avatar).
     */
    private static final String MUSE_ICON_FILE = "muse_icon.png";

    /** File ikon situs Muse (files/muse_icon.png). */
    public static File museIconFile(Context ctx) {
        return new File(ctx.getFilesDir(), MUSE_ICON_FILE);
    }

    /** True bila file ikon situs ada dan tidak kosong. */
    public static boolean hasMuseIcon(Context ctx) {
        File f = museIconFile(ctx);
        return f.exists() && f.length() > 0;
    }

    /**
     * Muat bitmap ikon situs dari file lokal. Kembalikan null bila
     * tidak ada / rusak — dan hapus file rusak itu supaya percobaan
     * berikutnya tidak membaca file yang sama lagi. Tidak pernah throw.
     */
    public static Bitmap loadMuseIcon(Context ctx) {
        File f = museIconFile(ctx);
        if (!f.exists() || f.length() <= 0) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            if (b == null) {
                f.delete(); // file rusak — hapus supaya tidak dibaca lagi.
            }
            return b;
        } catch (OutOfMemoryError e) {
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Simpan bitmap sebagai ikon situs (di-downscale dulu ke maks
     * 128px bila masih lebih besar). Ditulis ke file sementara lalu
     * di-rename supaya file lama tidak pernah setengah tertulis.
     * Kembalikan true bila berhasil. Bitmap .ico/.svg tidak bisa
     * di-decode Android — pemanggil sudah memastikan decode berhasil
     * sebelum memanggil ini (decode gagal = tetap huruf "M").
     */
    public static boolean saveMuseIcon(Context ctx, Bitmap src) {
        if (src == null || src.isRecycled()) return false;
        Bitmap bmp = src;
        Bitmap scaled = null;
        try {
            if (bmp.getWidth() > MAX_PX || bmp.getHeight() > MAX_PX) {
                float scale = Math.min((float) MAX_PX / bmp.getWidth(),
                        (float) MAX_PX / bmp.getHeight());
                int w = Math.max(1, Math.round(bmp.getWidth() * scale));
                int h = Math.max(1, Math.round(bmp.getHeight() * scale));
                scaled = Bitmap.createScaledBitmap(bmp, w, h, true);
                if (scaled != null) bmp = scaled;
            }
            File tmp = new File(ctx.getFilesDir(), "muse_icon.tmp");
            File dst = museIconFile(ctx);
            FileOutputStream out = new FileOutputStream(tmp);
            try {
                if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, out)) return false;
            } finally {
                try { out.close(); } catch (Exception ignored) {}
            }
            if (!tmp.renameTo(dst)) {
                copyFile(tmp, dst);
                tmp.delete();
            }
            return dst.exists() && dst.length() > 0;
        } catch (Exception e) {
            return false;
        } finally {
            if (scaled != null && scaled != src && !scaled.isRecycled()) {
                scaled.recycle();
            }
        }
    }

    /**
     * v2.1: ubah piksel hampir-putih (latar ikon situs, mis. favicon
     * berlatar putih) menjadi transparan — supaya tanda "M" biru duduk
     * langsung di atas kotak bertema (bukan kotak putih di tengah mode
     * gelap). Ambang: R,G,B semua >= 240 (tepi anti-alias yang agak
     * kebiruan tetap dipertahankan). Mengembalikan bitmap BARU ARGB_8888
     * (input tidak diubah); bila gagal, kembalikan input apa adanya
     * (kotak putih seperti sebelumnya — aman, bukan crash). Dipakai saat
     * MENAMPILKAN ikon (file asli tetap tersimpan utuh).
     */
    public static Bitmap whiteToTransparent(Bitmap src) {
        if (src == null || src.isRecycled()) return src;
        try {
            Bitmap out = src.copy(Bitmap.Config.ARGB_8888, true);
            if (out == null) return src;
            int w = out.getWidth(), h = out.getHeight();
            int[] px = new int[w * h];
            out.getPixels(px, 0, w, 0, 0, w, h);
            for (int i = 0; i < px.length; i++) {
                int p = px[i];
                int r = (p >> 16) & 0xFF;
                int g = (p >> 8) & 0xFF;
                int b = p & 0xFF;
                if (r >= 240 && g >= 240 && b >= 240) px[i] = 0x00000000;
            }
            out.setPixels(px, 0, w, 0, 0, w, h);
            return out;
        } catch (OutOfMemoryError e) {
            return src;
        } catch (Exception e) {
            return src;
        }
    }

    /**
     * Geser file avatar saat profil dihapus (dipanggil shiftProfilesDown):
     * file avatar_<i+1>.png pindah ke avatar_<i>.png untuk i dari
     * deletedId s.d. total-1, lalu file slot terakhir dihapus. Bila sumber
     * tidak ada, target dihapus (profil itu memang tidak punya avatar).
     * Sinkron dengan copyProfilePrefs yang menggeser KEY_AVATAR_URL.
     */
    public static void shiftAvatarFiles(Context ctx, int deletedId, int total) {
        for (int i = deletedId; i < total; i++) {
            File from = avatarFile(ctx, i + 1);
            File to = avatarFile(ctx, i);
            if (from.exists() && from.length() > 0) {
                try {
                    copyFile(from, to);
                } catch (Exception ignored) {
                    to.delete();
                }
            } else {
                to.delete();
            }
        }
        avatarFile(ctx, total).delete();
    }

    private static void copyFile(File from, File to) throws java.io.IOException {
        InputStream in = new FileInputStream(from);
        try {
            OutputStream out = new FileOutputStream(to);
            try {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            } finally {
                try { out.close(); } catch (Exception ignored) {}
            }
        } finally {
            try { in.close(); } catch (Exception ignored) {}
        }
    }

    /** Dipakai pemanggil untuk membuang stream unduhan yang dibatasi. */
    static byte[] readCapped(java.io.InputStream in, int maxBytes) throws java.io.IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        int total = 0;
        while ((n = in.read(buf)) != -1) {
            total += n;
            if (total > maxBytes) throw new java.io.IOException("terlalu besar");
            baos.write(buf, 0, n);
        }
        return baos.toByteArray();
    }

    // ---------- Tampilan ----------

    /**
     * Satu wadah avatar kotak (FrameLayout ukuran sizeDp x sizeDp, latar
     * borderBg): berisi ImageView foto (CENTER_CROP, margin 2dp supaya
     * border hijau tetap terlihat) + TextView logo "M<n>" sebagai
     * fallback. refreshAvatarContainer() memilih mana yang tampil.
     * Dipakai kartu profil (56dp), toolbar browser (40dp), bar bawah
     * browser (28dp), dan baris dialog Pindah Profil (40dp).
     */
    public static FrameLayout avatarContainer(Context ctx, int profileId,
            int sizeDp, Drawable borderBg, int textSizeSp, int textColor) {
        float density = ctx.getResources().getDisplayMetrics().density;
        int size = (int) (sizeDp * density + 0.5f);
        int margin = (int) (2 * density + 0.5f);
        FrameLayout box = new FrameLayout(ctx);
        box.setBackground(borderBg);
        box.setLayoutParams(new ViewGroup.LayoutParams(size, size));

        ImageView img = new ImageView(ctx);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setVisibility(View.GONE);
        FrameLayout.LayoutParams imgLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        imgLp.setMargins(margin, margin, margin, margin);
        img.setLayoutParams(imgLp);
        box.addView(img);

        TextView fallback = new TextView(ctx);
        fallback.setText("M" + profileId);
        fallback.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        fallback.setTextSize(textSizeSp);
        fallback.setTextColor(textColor);
        fallback.setGravity(Gravity.CENTER);
        fallback.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        box.addView(fallback);

        box.setTag(new AvatarViews(img, fallback));
        return box;
    }

    /** Pasangan ImageView + TextView fallback di dalam avatarContainer. */
    public static final class AvatarViews {
        public final ImageView img;
        public final TextView fallback;
        AvatarViews(ImageView img, TextView fallback) {
            this.img = img;
            this.fallback = fallback;
        }
    }

    /**
     * Pilih tampilan avatar: foto bila profil SUDAH LOGIN dan file avatar
     * ada + bisa di-decode; selain itu logo "M". Tidak pernah crash dan
     * tidak pernah menampilkan gambar rusak — bitmap null = fallback.
     * Dipanggil saat kartu/baris dibangun (bukan tiap detik): file sudah
     * <= 128px jadi decode-nya murah.
     */
    public static void refreshAvatarContainer(Context ctx, int profileId,
            boolean loggedIn, FrameLayout box) {
        if (box == null) return;
        Object tag = box.getTag();
        if (!(tag instanceof AvatarViews)) return;
        AvatarViews v = (AvatarViews) tag;
        Bitmap bmp = null;
        if (loggedIn) bmp = loadAvatar(ctx, profileId);
        if (bmp != null) {
            v.img.setImageBitmap(bmp);
            v.img.setVisibility(View.VISIBLE);
            v.fallback.setVisibility(View.GONE);
        } else {
            v.img.setImageBitmap(null);
            v.img.setVisibility(View.GONE);
            v.fallback.setVisibility(View.VISIBLE);
        }
    }

    /** Versi refresh untuk ImageView + TextView yang sudah ada terpisah
     *  (dipakai bila pemanggil tidak memakai avatarContainer). */
    public static void refreshAvatarPair(Context ctx, int profileId,
            boolean loggedIn, ImageView img, TextView fallback) {
        if (img == null || fallback == null) return;
        Bitmap bmp = null;
        if (loggedIn) bmp = loadAvatar(ctx, profileId);
        if (bmp != null) {
            img.setImageBitmap(bmp);
            img.setVisibility(View.VISIBLE);
            fallback.setVisibility(View.GONE);
        } else {
            img.setImageBitmap(null);
            img.setVisibility(View.GONE);
            fallback.setVisibility(View.VISIBLE);
        }
    }
}
