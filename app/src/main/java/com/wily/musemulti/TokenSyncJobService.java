package com.wily.musemulti;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.Context;
import android.os.Build;

import java.util.ArrayList;

/**
 * TokenSyncJobService — sinkronisasi token latar belakang v3.5.
 *
 * Job periodik (JobScheduler, minimum Android ~15 menit — JUJUR
 * di UI, ini batas Android bukan bug). Dijadwalkan
 * TokenSyncScheduler saat MainActivity dibuat.
 *
 * Tugas: untuk tiap profil yang login, ambil token lewat
 * TokenRestClient (HTTP biasa + cookie sesi tersimpan, TANPA
 * WebView), lalu tulis ke prefs profil. Syarat job:
 *  - hanya bila ada jaringan (setRequiredNetworkType(NETWORK_TYPE_ANY))
 *  - gagal / 403 / respons tidak valid -> nilai LAMA
 *    dipertahankan, JANGAN tampilkan angka palsu
 *  - TIDAK membaca isi chat / pesan — hanya endpoint subscription
 *  - TIDAK mengirim cookie ke host selain muse.ai
 *
 * Job ini jalan di thread latar; onStartJob mengembalikan true
 * (kerja async) dan memanggil jobFinished() sesudah selesai.
 * Android memanggil onStopJob bila job dibatalkan (mis. jaringan
 * hilang) — jawab false (jangan dijadwalkan ulang otomatis di
 * luar periode normal).
 */
public class TokenSyncJobService extends JobService {

    @Override
    public boolean onStartJob(final JobParameters params) {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    syncAll(TokenSyncJobService.this);
                } finally {
                    try {
                        jobFinished(params, false);
                    } catch (Exception ignored) {
                    }
                }
            }
        }, "MuseTokenSync").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }

    /** Sinkronisasi semua profil login. Mengembalikan jumlah profil
     *  yang nilainya berhasil diperbarui. */
    static int syncAll(Context ctx) {
        int updated = 0;
        ArrayList<Integer> ids = TokenRestClient.loggedInProfileIds(ctx);
        for (int id : ids) {
            try {
                TokenRestClient.Result r =
                        TokenRestClient.fetchForProfile(ctx, id);
                if (r != null
                        && TokenRestClient.applyResult(ctx, id, r)) {
                    updated++;
                }
            } catch (Exception ignored) {
                // Satu profil gagal -> profil lain tetap dicoba.
            }
        }
        return updated;
    }
}
