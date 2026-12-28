package com.wily.musemulti;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;

/**
 * TokenSyncScheduler — menjadwalkan job sinkronisasi token v3.5.
 *
 * Job periodik minimum Android adalah ~15 menit
 * (JobInfo.getMinPeriodMillis() = 15 * 60 * 1000). Ini BATAS
 * Android — bukan bug aplikasi: token di halaman awal bisa
 * tertinggal sampai 15 menit dari nilai server. Refresh foreground
 * (60 detik saat aplikasi dibuka + habis balasan chat, v3.0/v3.2)
 * tetap jalan dan jauh lebih cepat.
 *
 * Syarat: jaringan apa pun (NETWORK_TYPE_ANY). Tanpa persist
 * across reboot (setPersisted(false) — jadwal ulang tiap aplikasi
 * dibuka; cukup untuk fitur ini dan tidak butuh izin tambahan).
 */
public final class TokenSyncScheduler {

    private TokenSyncScheduler() {
    }

    public static final int JOB_ID = 3501;

    /** Periode minimum Android (15 menit) — dipakai apa adanya. */
    public static final long PERIOD_MS = 15 * 60 * 1000L;

    /** Jadwalkan job periodik (idempotent — memanggil ulang
     *  mengganti jadwal lama dengan yang baru). */
    public static void schedule(Context ctx) {
        try {
            ComponentName comp = new ComponentName(
                    ctx, TokenSyncJobService.class);
            JobInfo.Builder b = new JobInfo.Builder(JOB_ID, comp);
            b.setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY);
            b.setPeriodic(PERIOD_MS);
            b.setPersisted(false);
            JobScheduler js = (JobScheduler) ctx.getSystemService(
                    Context.JOB_SCHEDULER_SERVICE);
            // v3.19: jangan jadwalkan ulang bila job sudah pending —
            // membuka aplikasi lebih sering dari 15 menit dulu terus
            // menggeser jadwal background (kelaparan sync).
            if (js != null && js.getPendingJob(JOB_ID) == null) {
                js.schedule(b.build());
            }
        } catch (Exception ignored) {
            // JobScheduler tidak tersedia / gagal — refresh
            // foreground tetap jalan; bukan kondisi fatal.
        }
    }

    /** Batalkan job (dipakai bila fitur dimatikan di masa depan). */
    public static void cancel(Context ctx) {
        try {
            JobScheduler js = (JobScheduler) ctx.getSystemService(
                    Context.JOB_SCHEDULER_SERVICE);
            if (js != null) js.cancel(JOB_ID);
        } catch (Exception ignored) {
        }
    }
}
