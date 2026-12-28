package com.wily.musemulti;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * MuseFileProvider — ContentProvider KUSTOM murni framework (v2.9),
 * tanpa androidx (toolchain manual, tidak ada library androidx).
 *
 * Kenapa perlu: WebView <input type=file> + kamera butuh Uri yang bisa
 * ditulis aplikasi kamera (file:// DILARANG sejak API 24 — kamera akan
 * crash / menolak). Provider ini melayani file di direktori privat
 * aplikasi (cacheDir/muse-uploads) lewat content://
 * com.wily.musemulti.fileprovider/uploads/<nama>.
 *
 * Keamanan: hanya SATU segmen nama file yang diterima (nama dibersihkan
 * FileChooserHelper.sanitizeFileName + dicek canonical path di bawah
 * baseDir — path traversal "../" TIDAK PERNAH lolos). Provider TIDAK
 * diekspor (exported=false); Uri hanya dibagikan ke aplikasi kamera /
 * picker lewat FLAG_GRANT_*_URI_PERMISSION per-intent.
 *
 * v2.9 (bukti HP Wily, screenshot 4 Des 2026 ~13:46 WIB): menu "+"
 * (Kamera/Foto/Video/File) tidak jalan karena WebView butuh
 * onShowFileChooser + Uri kamera yang valid — provider ini bagian
 * dari perbaikan itu.
 */
public class MuseFileProvider extends ContentProvider {

    public static final String AUTHORITY = "com.wily.musemulti.fileprovider";
    public static final String UPLOADS_DIR = "muse-uploads";
    public static final String PATH_PREFIX = "uploads/";

    @Override
    public boolean onCreate() {
        return true;
    }

    /** Direktori privat tempat file kamera/unggah disimpan. */
    public static File baseDir(Context ctx) {
        File d = new File(ctx.getCacheDir(), UPLOADS_DIR);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /**
     * Buat file baru (unik, tidak menimpa) untuk hasil kamera.
     * Nama: <prefix>-<waktu>-<acak><suffix>, mis. foto-1733300000000-1234.jpg
     */
    public static File newUploadFile(Context ctx, String prefix, String suffix) {
        File dir = baseDir(ctx);
        String safeSuffix = suffix == null ? "" : suffix;
        for (int i = 0; i < 10; i++) {
            String name = prefix + "-" + System.currentTimeMillis()
                    + "-" + java.util.UUID.randomUUID().toString()
                            .substring(0, 8) + safeSuffix;
            name = FileChooserHelper.sanitizeFileName(name);
            File f = new File(dir, name);
            if (!f.exists()) return f;
            try {
                Thread.sleep(1);
            } catch (InterruptedException ignored) {
            }
        }
        return new File(dir, FileChooserHelper.sanitizeFileName(
                prefix + "-" + System.currentTimeMillis() + safeSuffix));
    }

    /** Uri content:// untuk satu file di direktori uploads. */
    public static Uri uriForFile(Context ctx, File file) {
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .path(FileChooserHelper.uriPathForFile(file.getName()))
                .build();
    }

    /**
     * Petakan Uri -> File. Hanya path "uploads/<satu-nama>" yang sah;
     * nama harus lolos isSafeFileName DAN canonical path harus tetap di
     * bawah baseDir (pertahanan lapis dua lawan traversal).
     */
    private File fileForUri(Uri uri) throws FileNotFoundException {
        if (uri == null) throw new FileNotFoundException("Uri kosong");
        if (!AUTHORITY.equals(uri.getAuthority())) {
            throw new FileNotFoundException("Authority bukan provider ini");
        }
        String path = uri.getPath();
        if (path == null || !path.startsWith("/" + PATH_PREFIX)) {
            throw new FileNotFoundException("Path bukan uploads");
        }
        String name = path.substring(("/" + PATH_PREFIX).length());
        if (!FileChooserHelper.isSafeFileName(name)) {
            throw new FileNotFoundException("Nama file tidak aman: " + name);
        }
        File base = baseDir(getContext());
        File f = new File(base, name);
        try {
            String canonBase = base.getCanonicalPath();
            String canonFile = f.getCanonicalPath();
            if (!canonFile.startsWith(canonBase + File.separator)) {
                throw new FileNotFoundException("File di luar uploads");
            }
        } catch (java.io.IOException e) {
            throw new FileNotFoundException("Tidak bisa memeriksa path");
        }
        return f;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        File f;
        try {
            f = fileForUri(uri);
        } catch (FileNotFoundException e) {
            return null;
        }
        if (!f.exists()) return null;
        // Hanya dua kolom yang dibutuhkan picker/kamera — jangan bocorkan
        // path absolut file ke pemanggil.
        MatrixCursor c = new MatrixCursor(new String[]{
                OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        c.addRow(new Object[]{f.getName(), Long.valueOf(f.length())});
        return c;
    }

    @Override
    public String getType(Uri uri) {
        if (uri == null || !AUTHORITY.equals(uri.getAuthority())) {
            return null;
        }
        return FileChooserHelper.mimeForName(uri.getLastPathSegment());
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode)
            throws FileNotFoundException {
        File f = fileForUri(uri);
        int m;
        if (mode != null && mode.indexOf('w') >= 0) {
            // v3.19: hormati truncate ("wt"/"rwt") — tanpa itu file
            // lama yang lebih panjang meninggalkan byte sisa yang
            // merusak media. "wa" = append.
            if (mode.indexOf('t') >= 0) {
                m = ParcelFileDescriptor.MODE_READ_WRITE
                        | ParcelFileDescriptor.MODE_TRUNCATE;
            } else if (mode.indexOf('a') >= 0) {
                m = ParcelFileDescriptor.MODE_READ_WRITE
                        | ParcelFileDescriptor.MODE_APPEND;
            } else {
                m = ParcelFileDescriptor.MODE_READ_WRITE;
            }
            // File harus ada dulu supaya kamera bisa menulis (sebagian
            // aplikasi kamera gagal bila target belum ada).
            try {
                if (!f.exists()) f.createNewFile();
            } catch (java.io.IOException e) {
                throw new FileNotFoundException("Tidak bisa membuat file");
            }
        } else {
            if (!f.exists()) throw new FileNotFoundException("File tidak ada");
            m = ParcelFileDescriptor.MODE_READ_ONLY;
        }
        return ParcelFileDescriptor.open(f, m);
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("insert tidak didukung");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("delete tidak didukung");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection,
                      String[] selectionArgs) {
        throw new UnsupportedOperationException("update tidak didukung");
    }
}
