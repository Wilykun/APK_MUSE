package com.wily.musemulti;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/**
 * DialogTheme — dialog yang terbaca di tema gelap DAN terang (v3.8).
 *
 * BUG v3.7 (TERKONFIRMASI di video HP Wily 7 Des 2026 ~13:15 WIB):
 * dialog "Minta dikoreksi — jawaban siapa?" — label pilihan radio
 * GELAP-DI-ATAS-GELAP, hampir tidak terbaca; radio terpilih hijau
 * tapi labelnya abu-abu redup. Penyebab: AlertDialog.Builder(this)
 * memakai tema activity (terang) sehingga item daftar
 * (setSingleChoiceItems) memakai warna teks GELAP dari tema terang,
 * sementara themeDialog() lama memaksa latar jendela GELAP — dan
 * recolor-nya jalan LANGSUNG sesudah show(), padahal item daftar
 * dibuat MALAS (lazy) oleh ListView sesudah layout — jadi item
 * daftar tidak pernah terwarnai ulang.
 *
 * Perbaikan dua lapis (keduanya diterapkan di sini):
 *  1. builder() membungkus context dengan tema dialog Material
 *     yang SESUAI (Theme_Material_Dialog bila gelap,
 *     Theme_Material_Light_Dialog bila terang) — teks + radio
 *     item daftar sudah benar sejak dibuat.
 *  2. theme() tetap memaksa latar + warna tombol sesuai palet
 *     aplikasi, DAN mewarnai ulang teks SEKARANG + sesudah layout
 *     (decor.post) supaya item daftar yang dibuat malas ikut
 *     terwarnai.
 *
 * AUDIT v3.8 (semua AlertDialog.Builder di aplikasi): HANYA
 * DiskusiActivity yang memakai setSingleChoiceItems (2 dialog
 * koreksi) — itu satu-satunya tempat bug ini bisa terjadi.
 * Dialog lain (MainActivity, BrowserActivity, ProxyActivity,
 * OpenLinkActivity) adalah dialog pesan/konfirmasi atau custom view
 * dengan warna eksplisit — judul/pesan/tombolnya sudah ada saat
 * show() sehingga themeDialog lama sudah cukup. DialogTheme dipakai
 * penuh di DiskusiActivity; activity lain bisa mengadopsinya nanti
 * tanpa mengubah perilaku.
 */
public final class DialogTheme {

    private DialogTheme() {
    }

    /**
     * Builder dialog dengan tema gelap/terang yang benar. Pakai ini
     * untuk SEMUA dialog di DiskusiActivity (dan dialog daftar di
     * mana pun) — jangan AlertDialog.Builder(this) mentah.
     */
    public static AlertDialog.Builder builder(Activity activity,
            boolean dark) {
        ContextThemeWrapper themed = new ContextThemeWrapper(activity,
                dark ? android.R.style.Theme_Material_Dialog
                        : android.R.style.Theme_Material_Light_Dialog);
        return new AlertDialog.Builder(themed);
    }

    /**
     * Samakan dialog dengan tema aplikasi: latar jendela + warna
     * tombol + warna teks — sekarang DAN sesudah layout (item daftar
     * dibuat malas, jadi recolor sekali saja tidak cukup).
     * Warna: bg = latar aplikasi, text = warna teks aplikasi,
     * green = warna tombol positif/negatif, amber = tombol netral.
     */
    public static void theme(final AlertDialog d, final int bg,
            final int text, final int green, final int amber) {
        if (d == null) return;
        try {
            if (d.getWindow() != null) {
                d.getWindow().setBackgroundDrawable(
                        new android.graphics.drawable.ColorDrawable(bg));
            }
            final View decor = d.getWindow() != null
                    ? d.getWindow().getDecorView() : null;
            if (decor != null) {
                recolorDialogText(decor, text);
                // Item daftar (setSingleChoiceItems/setItems) dibuat
                // malas sesudah layout — warnai ulang sesudahnya.
                decor.post(new Runnable() {
                    @Override
                    public void run() {
                        recolorDialogText(decor, text);
                    }
                });
            }
            applyButtonColors(d, green, amber);
            if (decor != null) {
                decor.post(new Runnable() {
                    @Override
                    public void run() {
                        applyButtonColors(d, green, amber);
                    }
                });
            }
        } catch (Exception ignored) {
        }
    }

    private static void applyButtonColors(AlertDialog d, int green,
            int amber) {
        try {
            android.widget.Button pb =
                    d.getButton(AlertDialog.BUTTON_POSITIVE);
            if (pb != null) pb.setTextColor(green);
            android.widget.Button nb =
                    d.getButton(AlertDialog.BUTTON_NEGATIVE);
            if (nb != null) nb.setTextColor(green);
            android.widget.Button neutral =
                    d.getButton(AlertDialog.BUTTON_NEUTRAL);
            if (neutral != null) neutral.setTextColor(amber);
        } catch (Exception ignored) {
        }
    }

    /** Warnai ulang SEMUA TextView di dalam dialog (judul, pesan,
     *  item daftar, custom view) dengan warna teks aplikasi. */
    private static void recolorDialogText(View v, int text) {
        if (v instanceof TextView) {
            ((TextView) v).setTextColor(text);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                recolorDialogText(g.getChildAt(i), text);
            }
        }
    }
}
