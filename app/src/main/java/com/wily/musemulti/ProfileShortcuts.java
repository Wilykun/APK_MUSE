package com.wily.musemulti;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import android.os.Build;

import java.util.ArrayList;

/**
 * ProfileShortcuts — shortcut dinamis per profil v3.7 (model seed949
 * Shortcuts.kt).
 *
 * Tekan lama ikon aplikasi → daftar profil langsung (buka profil itu
 * tanpa lewat halaman awal). Android membatasi jumlah shortcut dinamis
 * per activity — biasanya 5 (getMaxShortcutCountPerActivity). Kalau
 * profil lebih dari itu, yang dibuat hanya 5 pertama (id terkecil);
 * profil sisanya tetap bisa dibuka dari halaman awal. Daftar tidak
 * pernah dipaksakan melebihi batas sistem: setDynamicShortcuts
 * melempar IllegalArgumentException kalau list kepanjangan, dan kalau
 * itu terjadi SEMUA shortcut hilang — jadi dipotong dulu ke batas.
 *
 * Intent eksplisit ke BrowserActivity slot profil itu (isolasi ikut
 * jalan — shortcut ke BrowserActivityN membuka proses :spaceN).
 * Shortcut gagal dibuat (mis. launcher tidak mendukung) = aplikasi
 * tetap jalan normal lewat halaman awal; dipanggil tiap daftar
 * profil berubah (buildProfileCards).
 */
public final class ProfileShortcuts {

    private ProfileShortcuts() {}

    public static void refresh(Context ctx) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return;
        try {
            ShortcutManager sm = ctx.getSystemService(ShortcutManager.class);
            if (sm == null) return;
            int count = MainActivity.getProfileCount(ctx);
            int max = sm.getMaxShortcutCountPerActivity();
            if (max <= 0) max = 5;
            ArrayList<ShortcutInfo> list = new ArrayList<ShortcutInfo>();
            for (int i = 1; i <= count && list.size() < max; i++) {
                String name = MainActivity.getProfileName(ctx, i);
                list.add(new ShortcutInfo.Builder(ctx, "profile_" + i)
                        .setShortLabel(shortLabel(name))
                        .setLongLabel(name)
                        .setIcon(Icon.createWithResource(
                                ctx, R.mipmap.ic_launcher))
                        .setIntent(profileIntent(ctx, i))
                        .setRank(i)
                        .build());
            }
            sm.setDynamicShortcuts(list);
        } catch (Exception ignored) {
            // Launcher tidak mendukung / batas berubah — jalan normal
            // lewat halaman awal.
        }
    }

    /** Label pendek shortcut maks 10 karakter (batas Android). */
    static String shortLabel(String name) {
        if (name == null) return "Akun Muse";
        String t = name.trim();
        if (t.isEmpty()) return "Akun Muse";
        return t.length() > 10 ? t.substring(0, 10) : t;
    }

    /** Intent eksplisit ke activity slot profil ini. */
    public static Intent profileIntent(Context ctx, int profileId) {
        Class<?> cls;
        try {
            cls = Class.forName(
                    Isolation.browserActivityClassName(profileId,
                    MuseMultiApp.isIsolationSupported()));
        } catch (ClassNotFoundException e) {
            cls = BrowserActivity.class;
        }
        Intent it = new Intent(ctx, cls);
        it.setAction("com.wily.musemulti.OPEN_PROFILE");
        it.putExtra("profileId", profileId);
        it.putExtra("profileName",
                MainActivity.getProfileName(ctx, profileId));
        return it;
    }
}
