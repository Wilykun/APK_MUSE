package com.wily.musemulti;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Parcelable;
import android.provider.MediaStore;
import android.webkit.PermissionRequest;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * BrowserActivity - satu WebView per profil, cookie di-swap saat ganti profil.
 * Gaya: PIXEL / 8-bit - sudut kotak tajam, border blocky, tombol chunky,
 * aksen hijau di atas latar gelap, judul monospace tebal.
 *
 * Urutan ganti profil (WAJIB, tidak berubah):
 *  1. simpan cookie profil aktif,
 *  2. hapus semua cookie + storage WebView, tunggu callback selesai,
 *  3. pulihkan cookie profil tujuan, flush,
 *  4. baru load URL terakhir profil tujuan.
 *
 * Isolasi yang dijamin di sini: cookie per profil. localStorage / IndexedDB /
 * cache WebView TIDAK bisa dipisah per profil oleh API Android, jadi semuanya
 * dibersihkan saat pindah profil (lihat README). Sesi login Muse sendiri
 * berbasis cookie, jadi swap cookie sudah cukup untuk tetap login per profil.
 *
 * v1.5: status login DEFINITIF memakai sinyal halaman
 * (checkPageLoginStatus): setelah halaman selesai load, JavaScript memeriksa
 * tombol login yang terlihat (button/a/[role=button] berisi "Log in" /
 * "Sign in" / "Masuk"). Hanya boolean sudah-login/belum yang dibaca —
 * TIDAK ada isi chat/pesan yang diambil (bukan scraping, bukan otomasi).
 * Flag true hanya bila halaman TIDAK menampilkan tombol login DAN ada cookie
 * penanda login bernilai token. Transisi false->true mencatat waktu login +
 * riwayat (MainActivity.recordLoginEvent); true->false menghapus timestamp.
 * Pemilih profil menampilkan SEMUA profil (jumlah dinamis, tanpa batas).
 * v1.7: TAMPILAN ERROR KONEKSI (bug dilaporkan Wily dari screenshot HP,
 * 3 Des 2026 20:47 WIB): WebView menampilkan halaman error mentah Android
 * ("net::ERR_NAME_NOT_RESOLVED", teks gelap di latar gelap, hampir tidak
 * terbaca) DAN bar bawah tetap menampilkan avatar + "SESI TERSIMPAN (2)"
 * + "LOGIN 00:00:44" yang berdetik — padahal halaman tidak termuat sama
 * sekali. KOREKSI Wily 20:49 WIB: koneksi HP-nya NORMAL (YouTube dibuka
 * lancar) — jadi tebakan mode pesawat SALAH dan jangan dijadikan penyebab.
 * Pengecekan kode: BrowserActivity TIDAK memakai proxy, DNS custom, atau
 * pemblokiran domain apa pun (hanya WebSettings standar + User-Agent
 * bawaan + shouldOverrideUrlLoading=false) — jadi kegagalan DNS ini
 * diperlakukan sebagai kegagalan sesaat: RETRY OTOMATIS sampai 3x dengan
 * jeda 1,5 detik saat ERR_NAME_NOT_RESOLVED / koneksi putus, baru tampilkan
 * tampilan error. Sekarang: onReceivedError/onReceivedHttpError menampilkan
 * tampilan error DALAM APLIKASI (pixel, terbaca di kedua tema, tombol MUAT
 * ULANG + KEMBALI KE DAFTAR) dengan pesan "muse.ai tidak dapat dimuat,
 * coba lagi" — TANPA menyalahkan mode pesawat/WiFi pengguna; saat gagal
 * muat, status jadi "TIDAK ADA KONEKSI" dan uptime TIDAK berjalan (avatar
 * + timer disembunyikan, flag login sesi lama tidak membuat aplikasi
 * mengklaim sedang login); sebelum load, koneksi diperiksa dulu (isOnline)
 * — kalau offline, langsung tampilkan error rapi tanpa membiarkan WebView
 * menampilkan error mentah.
 * v1.8: AVATAR AKUN ASLI (permintaan Wily, 4 Des 2026 ~04:42 WIB).
 * Sebelum login avatar tetap logo "M"; sesudah login avatar BERUBAH jadi
 * foto avatar akun Muse pengguna, diambil realtime dari halaman muse.ai
 * (AVATAR_JS memindai <img> ber-skor avatar/profile + elemen ber-class
 * avatar dengan background-image; hanya URL gambar yang diambil, BUKAN
 * isi chat/pesan). Gambar diunduh di thread background (dengan cookie
 * sesi bila perlu), di-downscale ke maks 128px, disimpan lokal per profil
 * (files/avatar_<id>.png via ProfileAvatar) dan ditampilkan di toolbar,
 * bar bawah, dan dialog Pindah Profil. Kalau avatar tidak ketemu / gagal
 * diunduh / file rusak, tampilan tetap logo "M". Logout/reset/hapus akun
 * menghapus file avatar. DOM avatar muse.ai BELUM terverifikasi di
 * perangkat nyata (curl ditolak 403) — selector adalah asumsi terbaik.
 * v1.9 (BUKTI HP Wily, screenshot 4 Des 2026 05:16-05:17 WIB): avatar
 * v1.8 GAGAL — tetap kotak "M1" walau sudah login. AVATAR_JS diperluas
 * (dua tahap: area profil dulu baru semua img; host avatar umum;
 * background-image semua elemen kandidat; ulang 1/3/5 detik) + avatar
 * MANUAL (dipilih pengguna lewat ketuk avatar di kartu profil,
 * diprioritaskan: fetch otomatis dilewati bila flag manual menyala).
 * UPTIME DIHAPUS dari bar bawah (permintaan Wily — uptime hanya di kartu
 * halaman awal). Tombol TEMA ditambahkan di toolbar (kiri hamburger).
 * Halaman web ikut GELAP saat MALAM (best-effort: setForceDark bila
 * tersedia + injeksi CSS invert, dipasang ulang tiap halaman selesai
 * dimuat; tidak crash bila tidak berpengaruh).
 * v2.0 (BUKTI HP Wily, screenshot 4 Des 2026 05:34-05:36 WIB, v1.9):
 * avatar manual BEKERJA, tombol tema tampil, uptime hilang dari bar
 * bawah, STATISTIK tampil — tapi MODE GELAP WEB GAGAL (ikon bulan hijau
 * tapi halaman muse.ai TETAP PUTIH). Perbaikan: setAlgorithmicDarkeningAllowed
 * (API 33+, setForceDark diabaikan di Android 13+); DARK_MODE_JS v2.0
 * (colorScheme + meta + filter inline + <style> + MutationObserver);
 * VERIFIKASI baca-balik + reload sekali per URL bila gagal; cycleTheme
 * TANPA recreate (palet di tempat + tema web ke halaman yang sedang
 * dimuat). Baru: IKON SITUS MUSE (ICON_JS -> files/muse_icon.png,
 * header MainActivity) + TOKEN GRATIS per profil (TOKEN_JS: progress
 * bar / teks token + % di halaman yang sedang dimuat, "—" bila tidak
 * ketemu, TIDAK PERNAH angka palsu, TIDAK baca isi chat).
 * v2.1 (BUKTI HP Wily, video 4 Des 2026 ~06:09 WIB, v2.0): mode gelap
 * web MASIH GAGAL — halaman gelap hanya 1 frame (sisa filter MALAM yang
 * telat), selebihnya putih di MALAM maupun SYSTEM-gelap; Token Gratis
 * TIDAK terdeteksi. Perbaikan: (1) Activity MELAPORKAN night mode
 * sungguhan ke WebView (attachBaseContext membungkus config uiMode
 * night YES/NO; ganti tema yang mengubah nilai gelap -> recreate(),
 * URL + posisi halaman dipulihkan via onSaveInstanceState); (2) injeksi
 * CSS jadi pengaman BERLAPIS yang MENETAP — state-check (DARK_STATE_JS)
 * + guard periodik 1 detik (darkGuardRunnable) + guard terang, SEMUA
 * diserialisasi lewat webThemeSeq, TANPA reload otomatis; (3) TOKEN_JS
 * diperluas (credit/kuota/quota/free/gratis/premium/plan/paket + teks di
 * sekitar menu avatar/akun + pengaman harga Rp/IDR/$) + pindai periodik
 * 5 detik selama browser terbuka dan login; (4) BUG SESI BOCOR — onCreate
 * sekarang clear dulu (tunggu callback) baru restore cookie
 * profil target lalu load (sebelumnya langsung restore -> WebView baru
 * mewarisi cookie profil lain lewat CookieManager singleton, sehingga
 * "Akun Muse 2" kosong malah login sebagai Muse 1 dan Total Cookie
 * jadi dobel 30); v2.9: clear-nya HANYA cookie (clearCookiesOnly —
 * dulu clearWebViewData penuh yang menghapus cache/storage, penyebab
 * muat dingin tiap buka); (5) dialog "Pindah profil" ikut tema aplikasi.
 * v2.2 (permintaan Wily, 4 Des 2026 ~07:53 WIB): akun Muse punya DUA
 * jenis token — TOKEN_JS kini mengembalikan "FC|FP|FR|XC|XP|XR" (Token Gratis
 * jumlah+%+teks reset; Token Tambahan jumlah+%+teks reset), dibedakan kata
 * gratis/free vs tambahan/additional/extra/bonus/topup, disimpan per
 * profil per jenis; kartu profil menampilkan dua baris + bar limit;
 * STATISTIK menampilkan TOTAL kedua jenis token semua akun (bukan satu akun).
 * v2.9 (BUKTI HP Wily, screenshot 4 Des 2026 ~13:46-13:47 WIB, akun
 * "Akun Muse 3" / M3): (1) menu "+" (Kamera/Foto/Video/File) TIDAK
 * JALAN dan ikon telepon tidak jalan — WebView polos tidak mendukung
 * <input type=file> maupun getUserMedia tanpa bantuan aplikasi.
 * Perbaikan: WebChromeClient kustom — onShowFileChooser (chooser
 * galeri + kamera via ACTION_GET_CONTENT + MediaStore capture,
 * file kamera lewat MuseFileProvider content://, callback tepat
 * satu kali) + onPermissionRequest (grant mic/kamera bila izin
 * Android ada, minta dulu bila belum) + izin runtime CAMERA /
 * RECORD_AUDIO (manifest + diminta saat browser dibuka; READ_
 * EXTERNAL_STORAGE TIDAK perlu — picker memberi Uri sendiri, file
 * kamera di direktori privat); setMediaPlaybackRequiresUserGesture
 * (false) supaya audio panggilan jalan. (2) Masuk web / ganti akun
 * BERAT + layar hitam lama padahal WiFi/data bagus — penyebab: tiap
 * buka dari halaman awal, clearWebViewData menghapus cache +
 * WebStorage (muat dingin) DAN overlay turun langsung di
 * onPageFinished padahal SPA belum me-render. Perbaikan: buka profil
 * kini HANYA clearCookiesOnly (cache/storage dipertahankan, isolasi
 * tetap lewat cookie; method penuh DIHAPUS), setCacheMode LOAD_DEFAULT
 * + setRenderPriority(HIGH) eksplisit, overlay loading tampil sejak
 * MULAI muat dan HANYA turun bila RENDER_CHECK_JS '1' (konten
 * benar-benar ter-render) dengan fallback 10 detik polling + watchdog
 * 15 detik. JANGAN preload profil lain (risiko bocor sesi).
 * v3.3 (BUG, laporan Wily 6 Des 2026 ~21:34 WIB): tombol telepon /
 * panggilan suara TIDAK MUNCUL di chat dalam APK, padahal akun yang
 * sama menampilkannya di web resmi muse.ai. HASIL INVESTIGASI dari
 * kode (bukan tebakan): (1) PENYEBAB UTAMA — User-Agent: aplikasi
 * memakai UA bawaan WebView yang mengandung "; wv" + "Version/4.0"
 * (UA tab Chrome biasa tidak mengandung "wv") — muse.ai bisa
 * mendeteksi WebView in-app dan menyembunyikan UI panggilan suara;
 * akun sama + halaman sama, hanya UA yang berbeda. Perbaikan:
 * chromeUa (ProfileStats.chromeUserAgent) — UA Chrome mobile biasa
 * tanpa penanda WebView, dipakai WebView terlihat + tersembunyi
 * (BrowserActivity + MainActivity); applyMode tidak pernah
 * mengembalikan UA bawaan. Hanya string UA — bukan bypass.
 * (2) PENYEBAB KEDUA — timing izin mic: bila RECORD_AUDIO sudah
 * ditolak permanen, halaman meminta mic dan langsung ditolak
 * (resolvePendingMediaDenied) — muse.ai bisa menyembunyikan tombol
 * telepon berdasarkan itu, dan dialog "Buka Pengaturan" baru muncul
 * SESUDAH halaman ditolak + tidak ada reload sesudah izin diberikan.
 * Perbaikan: tawarkan "Buka Pengaturan" proaktif di onCreate SEBELUM
 * halaman dimuat bila mic ditolak permanen, dan muat ulang SEKALI di
 * onResume bila mic baru diberikan di Pengaturan saat dijeda.
 * DIBUKTIKAN BUKAN penyebab: CSS injeksi gelap (hanya filter +
 * background, tanpa satu pun aturan layout/display/visibility —
 * dijaga tes statis v3.0/v3.3); shouldInterceptRequest TIDAK ADA
 * (tidak ada resource yang diblokir); shouldOverrideUrlLoading
 * selalu false; bottom bar native TIDAK menutupi WebView (webFrame
 * weight 1 di atasnya); onPermissionRequest tetap grant audio/video
 * bila izin Android ada. Tombol yang muncul adalah tombol ASLI
 * muse.ai — aplikasi TIDAK PERNAH menggambar tombol telepon palsu.
 */
public class BrowserActivity extends Activity {

    // Palet tema v1.5 — field instance supaya bisa ganti MALAM/SIANG/SYSTEM
    // (MALAM = palet pixel lama; SIANG = terang). Diisi resolveTheme().
    private int BG;
    private int TOOLBAR_BG;
    private int BORDER;
    private int GREEN;
    private int GREEN_DARK;
    private int TEXT;
    private int MUTED;
    private int PRIMARY_BTN_TEXT;
    private boolean appliedDark;

    private WebView webView;
    private String defaultUa;
    // v3.3: UA Chrome mobile tanpa penanda WebView ("; wv" /
    // "Version/4.0") — dihitung sekali dari defaultUa di setupWebView.
    private String chromeUa;
    private int profileId;
    private String profileName;
    // v3.7: generasi daftar profil saat activity ini dibuat — bila
    // berubah di onResume (profil dihapus dari halaman awal, id
    // bergeser), browser ini menutup sendiri supaya tidak menulis
    // cookie ke profil yang salah.
    private int createdGeneration = -1;
    // v3.7: true bila activity ini jalan terisolasi di proses :spaceN
    // (slot == profileId). Dipakai alur cookie onCreate.
    private boolean isolatedSession = false;
    // v3.7: receiver broadcast hapus sesi (reset cookie / hapus akun
    // dari MainActivity) — didaftar di onCreate, dilepas di onDestroy.
    private android.content.BroadcastReceiver wipeReceiver;
    private FrameLayout root;
    // Menu hamburger v1.5: panel turun + overlay penutup + item tema.
    private LinearLayout menuPanel;
    private View menuOverlay;
    private ImageView menuThemeIcon;
    private TextView menuThemeText;
    private boolean menuVisible = false;
    private AlertDialog pickerDialog;
    // Timer durasi login di dialog pindah profil (update tiap 1 detik).
    private android.os.Handler pickerTimerHandler = new android.os.Handler();
    private final java.util.Map<Integer, TextView> pickerTimerViews =
            new java.util.LinkedHashMap<Integer, TextView>();
    private final Runnable pickerTimerRunnable = new Runnable() {
        @Override public void run() {
            updatePickerTimers();
            pickerTimerHandler.postDelayed(this, 1000);
        }
    };
    private TextView toolbarTitle;
    private TextView toolbarSub;
    private TextView toolbarLogo;
    // v1.8: foto avatar akun di toolbar (40x40) — tampil gantikan logo
    // "M" bila sudah login dan file avatar ada; logo "M" bila belum login.
    private ImageView toolbarLogoImg;
    // v1.9: tombol tema di toolbar browser (kiri hamburger) — ikon vector
    // sama seperti di home, siklus SYSTEM -> MALAM -> SIANG -> SYSTEM.
    private ImageButton toolbarThemeBtn;
    private TextView bottomStatus;
    // v1.6: avatar profil di bar status bawah (hanya tampil saat profil
    // SUDAH LOGIN; GONE saat belum login). v1.9: UPTIME DIHAPUS dari bar
    // ini (permintaan Wily — uptime hanya di kartu halaman awal), jadi
    // tidak ada lagi bottomUptime / uptimeHandler / startUptimeTimer.
    private TextView bottomAvatar;
    // v1.8: foto avatar akun di bar bawah (28x28), gantikan kotak "M<n>".
    private ImageView bottomAvatarImg;
    // v1.7: tampilan error koneksi di dalam WebView + flag gagal muat.
    // pageLoadFailed=true berarti halaman terakhir GAGAL dimuat — status
    // login dan timer uptime TIDAK BOLEH tampil selama flag ini true.
    private LinearLayout errorView;
    private TextView errorTitle;
    private TextView errorReason;
    private boolean pageLoadFailed = false;
    // v1.7: retry otomatis saat DNS/koneksi gagal sesaat (bukan salah
    // pengguna — koneksi Wily normal tapi muse.ai sempat tidak ter-resolve).
    // Maksimal 3x percobaan ulang, jeda 1,5 detik; baru setelah itu tampil
    // error. Direset tiap load baru yang berhasil / dimulai pengguna.
    private android.os.Handler retryHandler = new android.os.Handler();
    private int loadRetryCount = 0;
    private static final int MAX_LOAD_RETRIES = 3;
    private static final long RETRY_DELAY_MS = 1500;
    private final Runnable retryRunnable = new Runnable() {
        @Override public void run() {
            loadCurrentProfileUrl();
        }
    };
    // v1.9: AVATAR_JS DIPERLUAS — bukti HP Wily (screenshot 4 Des 2026
    // 05:16 WIB, v1.8): avatar tetap kotak "M1" walau sudah login; selector
    // v1.8 tidak kena DOM muse.ai yang sebenarnya. Perbaikan:
    //  - DUA TAHAP: tahap 1 hanya <img> di AREA PROFIL (header/nav/aside/
    //    menu profil) — avatar karakter AI di dalam chat (yang juga bisa
    //    ber-class "avatar") TIDAK BOLEH menang atas avatar akun; tahap 2
    //    baru memindai semua <img> bila tahap 1 kosong.
    //  - Host avatar umum ikut dinilai (lh3.googleusercontent.com,
    //    graph.facebook.com, platform-lookaside, fbcdn, avatars.github,
    //    pravatar) + path mengandung avatar/profile/profile-pic.
    //  - Background-image dipindai di SEMUA elemen kandidat (bukan cuma
    //    class avatar): inline style background-image, class avatar/
    //    profile, atau elemen di area profil — dua tahap juga.
    //  - Gambar <24px tetap diabaikan; img yang belum selesai load
    //    (naturalWidth 0) tetap dipertimbangkan (lazy-load).
    //  - Dijalankan ULANG 1/3/5 detik sesudah load (scheduleAvatarRetries)
    //    karena avatar bisa lazy-load sesudah halaman selesai.
    //  Tetap: HANYA URL gambar yang diambil — isi chat/pesan TIDAK dibaca.
    //  Ditulis ES5 tanpa regex/closest() supaya jalan di WebView lama.
    // (Penanda awal/akhir untuk tes Node: AVATAR_JS_BEGIN / AVATAR_JS_END)
    private static final String AVATAR_JS =
            // AVATAR_JS_BEGIN
            "(function(){"
            + "function clsOf(el){var c=el.className;if(!c)return '';if(typeof c==='string')return c;if(c.baseVal)return c.baseVal;return '';}"
            + "function attrOf(el,n){try{return el.getAttribute?((el.getAttribute(n))||''):'';}catch(e){return '';}}"
            + "function bgUrl(el){var bg='';try{bg=window.getComputedStyle(el).backgroundImage||'';}catch(e){return '';}var i=bg.indexOf('url(');if(i<0)return '';var j=bg.indexOf(')',i+4);if(j<0)return '';var u=bg.substring(i+4,j).trim();var q=String.fromCharCode(34);var sq=String.fromCharCode(39);if(u.charAt(0)===q||u.charAt(0)===sq){u=u.substring(1,u.length-1);}return u;}"
            + "function hostOf(u){var m=/^https?:\\/\\/([^\\/:?#]+)/i.exec(u||'');return m?m[1].toLowerCase():'';}"
            + "function isAvatarHost(h){if(!h)return false;if(h==='lh3.googleusercontent.com'||h==='graph.facebook.com'||h==='platform-lookaside.fbsbx.com'||h==='avatars.githubusercontent.com'||h==='i.pravatar.cc')return true;if(h.indexOf('.fbcdn.net')>=0)return true;if(h.indexOf('cdninstagram.com')>=0)return true;return false;}"
            + "function inProfileArea(el){var p=el;while(p){var tag=(p.tagName||'').toLowerCase();if(tag==='header'||tag==='nav'||tag==='aside')return true;var al=((attrOf(p,'aria-label')||'')+' '+(p.title||'')).toLowerCase();if(al.indexOf('profile')>=0||al.indexOf('profil')>=0||al.indexOf('account')>=0||al.indexOf('akun')>=0||al.indexOf('avatar')>=0)return true;p=p.parentElement;}return false;}"
            + "function scoreImg(im){var s=0;var alt=(im.alt||'').toLowerCase();var cls=clsOf(im).toLowerCase();var src=(im.currentSrc||im.src||'').toLowerCase();if(alt.indexOf('avatar')>=0||alt.indexOf('profile')>=0||alt.indexOf('profil')>=0)s+=3;if(cls.indexOf('avatar')>=0)s+=3;if(cls.indexOf('profile')>=0||cls.indexOf('profil')>=0)s+=1;if(src.indexOf('avatar')>=0)s+=2;if(src.indexOf('profile-pic')>=0||src.indexOf('profile_pic')>=0||src.indexOf('profilepic')>=0)s+=2;if(isAvatarHost(hostOf(im.currentSrc||im.src||'')))s+=3;if(inProfileArea(im))s+=2;var p=im.parentElement;while(p){var tag=(p.tagName||'').toLowerCase();var al=((attrOf(p,'aria-label')||'')+' '+(p.title||'')).toLowerCase();if(tag==='button'||tag==='a'){if(al.indexOf('avatar')>=0||al.indexOf('profile')>=0||al.indexOf('profil')>=0||al.indexOf('account')>=0||al.indexOf('akun')>=0)s+=2;break;}p=p.parentElement;}return s;}"
            + "function scoreBg(el,u){var s=0;var cls=clsOf(el).toLowerCase();var l=(u||'').toLowerCase();if(cls.indexOf('avatar')>=0)s+=3;if(cls.indexOf('profile')>=0||cls.indexOf('profil')>=0)s+=1;if(l.indexOf('avatar')>=0)s+=2;if(l.indexOf('profile-pic')>=0||l.indexOf('profile_pic')>=0||l.indexOf('profilepic')>=0)s+=2;if(isAvatarHost(hostOf(u)))s+=3;if(inProfileArea(el))s+=2;return s;}"
            + "var best='',bestScore=0;"
            + "function consider(u,s){if(s>bestScore){bestScore=s;best=u;}}"
            + "var imgs=document.querySelectorAll('img');"
            + "var i,im,src,w,s;"
            + "for(i=0;i<imgs.length;i++){im=imgs[i];if(!inProfileArea(im))continue;src=im.currentSrc||im.src||'';if(!src)continue;w=im.naturalWidth||0;if(w>0&&w<24)continue;consider(src,scoreImg(im));}"
            + "if(bestScore<=0){for(i=0;i<imgs.length;i++){im=imgs[i];src=im.currentSrc||im.src||'';if(!src)continue;w=im.naturalWidth||0;if(w>0&&w<24)continue;consider(src,scoreImg(im));}}"
            + "var els=document.querySelectorAll('*');"
            + "for(var j=0;j<els.length;j++){var el=els[j];if(el.tagName&&el.tagName.toLowerCase()==='img')continue;var c=clsOf(el).toLowerCase();var st='';try{st=el.getAttribute?((el.getAttribute('style'))||''):'';}catch(e){}var inlineBg=st.toLowerCase().indexOf('background-image')>=0;var cand=c.indexOf('avatar')>=0||c.indexOf('profile')>=0||c.indexOf('profil')>=0||inlineBg;if(!cand&&!inProfileArea(el))continue;var u=bgUrl(el);if(!u)continue;s=scoreBg(el,u);if(bestScore<=0||inProfileArea(el))consider(u,s);}"
            + "return bestScore>0?best:'';"
            + "})()";
            // AVATAR_JS_END
    // v2.0: DARK MODE HALAMAN WEB — DIPERBAIKI TOTAL (BUKTI HP Wily,
    // screenshot 4 Des 2026 05:34 WIB, v1.9): ikon bulan hijau (MALAM
    // aktif) tapi halaman muse.ai TETAP PUTIH. Penyebab yang paling
    // mungkin: (a) setForceDark DIABAIKAN di Android 13+ (API 33+,
    // deprecated) — perlu setAlgorithmicDarkeningAllowed; (b) <style>
    // inline yang diinjeksikan bisa diblokir CSP situs — perlu fallback
    // filter inline + colorScheme; (c) ganti tema dulu hanya recreate()
    // tanpa menerapkan ulang ke halaman yang sudah dimuat. Perbaikan:
    //  - DARK_MODE_JS: colorScheme='dark' + <meta color-scheme> (situs
    //    yang punya tema gelap native ikut beralih) + filter invert
    //    INLINE pada documentElement (fallback bila <style> diblokir
    //    CSP — inline style tidak ditumpuk ganda dengan <style> karena
    //    properti yang sama di elemen yang sama: inline yang menang)
    //    + <style id="muse-multi-dark"> + MutationObserver yang
    //    memasang ulang style/filter bila SPA menghapusnya.
    //  - LIGHT_MODE_JS: hapus style + filter + colorScheme light +
    //    putuskan observer.
    //  - DARK_STATE_JS (v2.1, menggantikan DARK_VERIFY_JS): '2' bila
    //    filter invert kita terpasang, '1' bila prefers-color-scheme:
    //    dark (native darkening / tema gelap situs), '0' bila tidak ada
    //    gelap yang terlihat.
    //  - applyWebTheme() (v2.1): state-check dulu — injeksi CSS HANYA
    //    bila state '0' (jangan menumpuk invert di atas native
    //    darkening); guard periodik 1 detik menjaga gelap tetap
    //    menempel; SEMUA diserialisasi lewat webThemeSeq; TIDAK ADA
    //    lagi reload otomatis.
    //  - cycleTheme() (v2.1): recreate() HANYA bila nilai gelap berubah
    //    (config night baru harus berlaku di WebView); bila tidak
    //    berubah, palet diterapkan di tempat + tema web ke halaman
    //    yang SEDANG dimuat.
    //  - v3.0 (PENYELIDIKAN tombol "..." menu aksi pesan, bukti HP
    //    Wily 5 Des 2026 ~06:15 WIB): "..." di bawah tiap gelembung
    //    chat tampil melayang terpisah dengan jarak tidak wajar.
    //    HASIL SELIDIK: BUKAN dari aplikasi. CSS yang diinjeksikan
    //    di sini HANYA berisi properti `filter` + `background` pada
    //    `html` / `img,video,canvas,[style*="background-image"]` —
    //    TIDAK ADA satu pun aturan position/margin/padding/display/
    //    float/transform/width/height/top/left (yang bisa menggeser
    //    layout). `filter` hanya memengaruhi lukisan (paint) +
    //    stacking context, BUKAN geometri layout; `background` juga
    //    tidak menggeser apa pun. Pengaturan viewport WebView juga
    //    standar (wide viewport + overview mati, text zoom default
    //    100, tanpa initial scale) dan semua evaluateJavascript
    //    lain di aplikasi hanya MEMBACA DOM (TOKEN_JS, ICON_JS,
    //    AVATAR_JS, RENDER_CHECK_JS, ERROR_CHECK_JS, DARK_STATE_JS)
    //    — tidak ada yang menulis gaya layout ke elemen halaman.
    //    Jadi posisi "..." itu DESAIN HALAMAN muse.ai sendiri (baris
    //    aksi pesan di bawah gelembung di layar HP) — JANGAN di-hack
    //    dengan CSS/tebakan selektor. Tes penjaga statis v3.0
    //    (test-v30.py) memastikan CSS injeksi tetap bebas aturan
    //    layout supaya ini tidak pernah berubah diam-diam.
    //  Bila semua cara gagal di HP Wily, halaman tetap seperti bawaan
    //  situs — tidak crash, tidak ada error. (Penanda untuk tes Node:
    //  DARK_MODE_JS_BEGIN/END, LIGHT_MODE_JS_BEGIN/END,
    //  DARK_STATE_JS_BEGIN/END)
    // v3.8: package-visible (bukan private) — dipakai WebDarkMode
    // (DiskusiActivity) supaya string JS yang SAMA PERSIS dipakai di
    // semua WebView; JANGAN diduplikasi.
    static final String DARK_MODE_JS =
            // DARK_MODE_JS_BEGIN
            "(function(){"
            + "function ensureStyle(){var s=document.getElementById('muse-multi-dark');"
            + "if(s)return s;"
            + "s=document.createElement('style');s.id='muse-multi-dark';"
            + "s.textContent='html{filter:invert(1) hue-rotate(180deg) !important;"
            + "background:#0B1210 !important}"
            + "img,video,canvas,[style*=\"background-image\"]"
            + "{filter:invert(1) hue-rotate(180deg) !important}';"
            + "(document.head||document.documentElement).appendChild(s);return s;}"
            + "try{document.documentElement.style.colorScheme='dark';}catch(e){}"
            + "try{var m=document.querySelector('meta[name=\"color-scheme\"]');"
            + "if(!m){m=document.createElement('meta');m.setAttribute('name','color-scheme');"
            + "(document.head||document.documentElement).appendChild(m);}"
            + "m.setAttribute('content','dark');}catch(e){}"
            + "try{document.documentElement.style.filter='invert(1) hue-rotate(180deg)';"
            + "document.documentElement.style.background='#0B1210';}catch(e){}"
            + "ensureStyle();"
            + "if(!window.__mmDarkObs){try{window.__mmDarkObs=new MutationObserver(function(){"
            + "var st=document.getElementById('muse-multi-dark');if(!st)ensureStyle();"
            + "var de=document.documentElement;"
            + "if(de&&de.style&&(de.style.filter||'').indexOf('invert')<0)"
            + "{de.style.filter='invert(1) hue-rotate(180deg)';}"
            + "});window.__mmDarkObs.observe(document.documentElement,{childList:true,subtree:true});}catch(e){}}"
            + "return 'ok';})()";
            // DARK_MODE_JS_END
    static final String LIGHT_MODE_JS =
            // LIGHT_MODE_JS_BEGIN
            "(function(){"
            + "try{var o=window.__mmDarkObs;if(o){o.disconnect();window.__mmDarkObs=null;}}catch(e){}"
            + "try{var s=document.getElementById('muse-multi-dark');if(s&&s.parentNode)s.parentNode.removeChild(s);}catch(e){}"
            + "try{document.documentElement.style.filter='';document.documentElement.style.background='';document.documentElement.style.colorScheme='light';}catch(e){}"
            + "try{var m=document.querySelector('meta[name=\"color-scheme\"]');if(m)m.setAttribute('content','light');}catch(e){}"
            + "return 'ok';})()";
            // LIGHT_MODE_JS_END
    // v2.1: STATE GELAP — '2' bila filter invert CSS kita terpasang,
    // '1' bila prefers-color-scheme: dark (native darkening aktif /
    // tema gelap bawaan situs), '0' bila tidak ada gelap yang terlihat.
    // Dipakai guard periodik + applyWebTheme supaya CSS invert HANYA
    // diinjeksikan bila gelap belum terlihat (jangan menumpuk invert di
    // atas native darkening). (Penanda tes Node: DARK_STATE_JS_BEGIN/END)
    static final String DARK_STATE_JS =
            // DARK_STATE_JS_BEGIN
            "(function(){try{"
            + "var f='';try{f=window.getComputedStyle(document.documentElement).filter||'';}catch(e){}"
            + "if(f.indexOf('invert')>=0)return '2';"
            + "try{if(window.matchMedia&&window.matchMedia('(prefers-color-scheme: dark)').matches)return '1';}catch(e){}"
            + "return '0';}catch(e){return '0';}})()";
            // DARK_STATE_JS_END
    // v2.2: TOKEN GRATIS vs TOKEN TAMBAHAN — deteksi DUA indikator dari
    // konteks kata di sekitarnya ("gratis"/"free" -> Token Gratis;
    // "tambahan"/"additional"/"extra"/"bonus"/"topup" -> Token Tambahan).
    // v2.4: + INFO RESET per jenis — di sekitar indikator yang sama
    // (teks elemen / teks induk 2 tingkat) ikut ditangkap bila ADA
    // kata reset ("reset", "diperbarui", "berlaku sampai", "diatur
    // ulang", "until", "refresh") + potongan tanggal/jarak ("5 Des",
    // "dalam 3 hari", "11 Des", "until Dec 5"). Mengembalikan "FC|FP|FR|XC|XP|XR" (jumlah+%
    // gratis, TEKS RESET gratis, jumlah+% tambahan, TEKS RESET
    // tambahan; masing-masing boleh kosong):
    //  - v2.5: % adalah % DIGUNAKAN (koreksi Wily — 100% = kena limit,
    //    0% = belum dipakai). Nilai % dari halaman dipakai APA ADANYA,
    //    tanpa dibalik 100 - %; begitu pula nilai progress bar.
    //  - v2.7 (bukti halaman Penggunaan Wily 4 Des 2026 ~12:34 WIB):
    //    kata halaman adalah "digunakan" ("0% digunakan", "sisa 31 M
    //    token", "Batas mingguan diatur ulang pada 11 Des") — % HANYA
    //    sah bila teks elemen mengandung "digunakan"/"used"; bar
    //    progress HANYA sah bila label/teksnya sendiri mengandung
    //    kata itu (bar "remaining" diabaikan — nilainya bisa berarti
    //    sisa, bukan pemakaian; itulah sumber 100% palsu di v2.6);
    //    reset + "diatur ulang (pada)"; reset di elemen gabungan
    //    diatribusikan ke kata jenis SEBELUMNYA yang terdekat
    //    (kindNearBefore), bukan yang sesudahnya; sufiks nama bulan
    //    di regex tanggal DIENUMERASI + (?![a-z]) — "[a-z]*" lama
    //    menelan kata berikutnya bila teks menempel ("11 Des"+"Token"
    //    -> "11 DesToken", bug ground truth v2.6); nama bulan penuh
    //    ("Desember", "January") tetap cocok via sufiksnya.
    //  - v3.0 (BUG B, bukti HP Wily 5 Des 2026 ~06:10 WIB): Token
    //    Gratis tampil "20B" — angka LIAR dari elemen lain. ATURAN
    //    TETAP: Token Gratis TIDAK PERNAH punya jumlah — detektor TIDAK
    //    LAGI mengembalikan jumlah gratis (kolom FC selalu kosong;
    //    kartu + STATISTIK hanya menampilkan % digunakan). Jumlah
    //    TAMBAHAN tetap ada ("sisa 31 M token") TAPI kini ada gate
    //    "sisa": jumlah HANYA sah bila teks elemennya sendiri ATAU
    //    induknya (2 tingkat) mengandung "sisa"/"remaining"/"left" —
    //    angka telanjang seperti "20B" (mis. "Batas mingguan 20B
    //    token") tanpa kata sisa TIDAK PERNAH jadi jumlah token.
    //  - TOKEN_JS sengaja package-visible (bukan private) supaya
    //    MainActivity bisa memakai detektor yang SAMA untuk auto-refresh
    //    token 60 detik di halaman awal (v3.0) — jangan diduplikasi.
    //  - Progress bar: [role=progressbar]/<progress> dengan
    //    aria-valuenow/max — nilainya langsung % digunakan; jenis
    //    dibaca dari label/teksnya sendiri (FREEW vs XW); v2.7: bar
    //    HANYA dipercaya bila label/teksnya sendiri mengandung kata
    //    "digunakan"/"used" (bar "remaining" dilewati — nilainya
    //    bisa berarti sisa); tanpa kata jenis sama sekali -> GRATIS.
    //  - Kata kunci hitungan = token/credit/credits/kuota/quota + angka
    //    (suffix K/M/B/ribu/juta/miliar); % = angka + "%" HANYA bila
    //    teks elemen itu sendiri mengandung kata "digunakan"/"used"
    //    (v2.7, kata halaman sendiri — % telanjang tanpa kata itu
    //    DIABAIKAN, itulah sumber 100% palsu di v2.6). Bila jenis
    //    tidak terbaca dari elemen sendiri, dicari di teks induk
    //    (2 tingkat ke atas) — TAPI
    //    induk yang memuat KEDUA jenis dilewati (v2.5: itulah sumber
    //    % bocor ke jenis lain); bila tetap tidak ada kata jenis
    //    tapi ada kata hitungan -> dianggap GRATIS (paket gratis
    //    adalah paket bawaan akun).
    //    Elemen harga (Rp/IDR/$ + angka) DILEWATI (bukan token).
    //  - Teks: elemen pendek (<160 karakter) — mis. "Token gratis: 31M
    //    (100% digunakan)", "Token tambahan: 5M • 60% digunakan",
    //    "850K credit left". Elemen di dalam wadah chat/pesan (class
    //    message/chat/bubble/conversation) DILEWATI supaya teks chat
    //    yang kebetulan menyebut "token" tidak ikut terhitung. Bila
    //    beberapa elemen cocok per jenis, yang teksnya PALING PENDEK
    //    yang dipakai (per jenis, per count/%).
    //  - Elemen yang memuat KEDUA jenis: % dan jumlah diatribusikan
    //    ke jenis yang kata-nya PALING DEKAT dengan angkanya
    //    (kindNear, jarak ke tepi kata); bila jaraknya sama / tidak
    //    ada kata jenis yang dekat -> nilai itu tidak dipakai ("—").
    //  - Bila tidak ada yang ketemu -> "|||||": kartu tampil "—" (TIDAK
    //    PERNAH angka palsu). Teks reset TIDAK PERNAH dikarang — bila
    //    halaman tidak menyebut reset, kolomnya kosong dan kartu tampil
    //    "Reset: —". (Penanda tes Node: TOKEN_JS_BEGIN/END)
    //  TOKEN_JS package-visible (bukan private): dipakai MainActivity
    //  untuk auto-refresh token 60 detik (v3.0) — detektor yang sama,
    //  jangan diduplikasi.
    static final String TOKEN_JS =
            // TOKEN_JS_BEGIN
            "(function(){"
            + "function low(s){return (s||'').toLowerCase();}"
            + "function hasAny(t,ws){for(var i=0;i<ws.length;i++){if(t.indexOf(ws[i])>=0)return true;}return false;}"
            + "var CTX=['remaining','left','remains','available','tersedia','balance','free','gratis'];"
            + "var USED=['digunakan','used','usage','consumed','dipakai','pemakaian'];"
            + "var KEYNUM=['token','credit','credits','kuota','quota'];"
            + "var KEYANY=['token','credit','credits','kuota','quota','free','gratis','premium','plan','paket','sisa','remaining','used','digunakan','usage','pemakaian'];"
            + "var SISAW=['sisa','remaining','left'];"
            + "var FREEW=['gratis','free','paket gratis'];"
            + "var XW=['tambahan','additional','extra','bonus','topup','top up','top-up','add-on','addon'];"
            + "function kindOf(t){var fx=hasAny(t,XW),fr=hasAny(t,FREEW);if(fx&&fr)return '';if(fx)return 'x';if(fr)return 'f';return '';}"
            + "function kindNear(t,idx){var df=1e9,dx=1e9,i,j,p,w,d;for(i=0;i<FREEW.length;i++){w=FREEW[i];p=t.indexOf(w);while(p>=0){d=idx<p?p-idx:(idx>p+w.length?idx-(p+w.length):0);if(d<df)df=d;p=t.indexOf(w,p+1);}}for(j=0;j<XW.length;j++){w=XW[j];p=t.indexOf(w);while(p>=0){d=idx<p?p-idx:(idx>p+w.length?idx-(p+w.length):0);if(d<dx)dx=d;p=t.indexOf(w,p+1);}}if(df<dx)return 'f';if(dx<df)return 'x';return '';}"
            + "function kindNearBefore(t,idx){var df=1e9,dx=1e9,i,j,p,w,d;for(i=0;i<FREEW.length;i++){w=FREEW[i];p=t.indexOf(w);while(p>=0){if(p+w.length<=idx){d=idx-(p+w.length);if(d<df)df=d;}p=t.indexOf(w,p+1);}}for(j=0;j<XW.length;j++){w=XW[j];p=t.indexOf(w);while(p>=0){if(p+w.length<=idx){d=idx-(p+w.length);if(d<dx)dx=d;}p=t.indexOf(w,p+1);}}if(df<1e9||dx<1e9){if(df<dx)return 'f';if(dx<df)return 'x';return '';}for(i=0;i<FREEW.length;i++){w=FREEW[i];p=t.indexOf(w);while(p>=0){if(p>=idx){d=p-idx;if(d<df)df=d;}p=t.indexOf(w,p+1);}}for(j=0;j<XW.length;j++){w=XW[j];p=t.indexOf(w);while(p>=0){if(p>=idx){d=p-idx;if(d<dx)dx=d;}p=t.indexOf(w,p+1);}}if(df<dx)return 'f';if(dx<df)return 'x';return '';}"
            + "var RESETW=['reset','resets','diperbarui','berlaku sampai','diatur ulang','ulang pada','until','refresh'];"
            + "function findReset(t){var s=(t||'').replace(/\\s+/g,' ').trim();if(!s)return '';"
            + "if(!hasAny(low(s),RESETW))return '';"
            + "var m=/(dalam\\s+\\d+\\s*(hari|jam|menit|day|days|hour|hours))|(reset\\w*\\s*(pada|tanggal|dalam|on|in)?\\s*[^.,;\\n]{0,32})|(berlaku sampai\\s*[^.,;\\n]{0,32})|(sampai\\s+\\d{1,2}\\s+\\w{3,12}(\\s+\\d{2,4})?)|(until\\s*[^.,;\\n]{0,32})|(\\d{1,2}\\s+(jan|feb|mar|apr|mei|jun|jul|agu|sep|okt|nov|des|januari|februari|maret|april|juni|juli|agustus|september|oktober|november|desember|dec|jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov)(uary|uari|ruary|ruari|tember|ember|ober|stus|ch|et|il|e|i|y)?(?![a-z])(\\s+\\d{2,4})?)|(\\d{1,2}\\/\\d{1,2}(\\/\\d{2,4})?)/i.exec(s);"
            + "if(!m)return '';var o=m[0].replace(/\\s+/g,' ').trim();"
            + "var cut=['token','credit','kuota','digunakan','remaining','used','•','|'];var cix=-1;for(var ci=0;ci<cut.length;ci++){var ix=low(o).indexOf(cut[ci],12);if(ix>=0&&(cix<0||ix<cix))cix=ix;}if(cix>=0)o=o.substring(0,cix).trim();"
            + "if(o.length>48)o=o.substring(0,48).trim();return o.replace(/\\|/g,' ');}"
            + "function parseNum(raw){"
            + "var s=(raw||'').toLowerCase().replace(/\\s+/g,'');if(!s)return -1;"
            + "var mult=1;"
            + "if(s.indexOf('miliar')>=0||s.indexOf('milyar')>=0){mult=1000000000;s=s.replace(/miliar|milyar/g,'');}"
            + "else if(s.indexOf('juta')>=0){mult=1000000;s=s.replace(/juta/g,'');}"
            + "else if(s.indexOf('ribu')>=0){mult=1000;s=s.replace(/ribu/g,'');}"
            + "else if(s.charAt(s.length-1)==='b'){mult=1000000000;s=s.substring(0,s.length-1);}"
            + "else if(s.charAt(s.length-1)==='m'){mult=1000000;s=s.substring(0,s.length-1);}"
            + "else if(s.charAt(s.length-1)==='k'){mult=1000;s=s.substring(0,s.length-1);}"
            + "if(/^\\d{1,3}(\\.\\d{3})+$/.test(s))s=s.replace(/\\./g,'');"
            + "else s=s.replace(/,/g,'');"
            + "var v=parseFloat(s);if(isNaN(v)||v<=0)return -1;"
            + "var n=Math.round(v*mult);if(n>1000000000000)return -1;return n;}"
            + "var fp=-1,xc=-1,xp=-1;"
            + "var bars=document.querySelectorAll('[role=\"progressbar\"],progress');"
            + "for(var bi=0;bi<bars.length;bi++){var b=bars[bi];"
            + "var now=parseFloat(b.getAttribute('aria-valuenow')||b.getAttribute('value')||'');"
            + "var max=parseFloat(b.getAttribute('aria-valuemax')||b.getAttribute('max')||'');"
            + "if(isNaN(now)||isNaN(max)||max<=0)continue;"
            + "var p=now/max*100;if(p<0||p>100)continue;"
            + "var ownCtx=low((b.getAttribute('aria-label')||'')+' '+(b.getAttribute('aria-valuetext')||'')+' '+(b.getAttribute('title')||''));"
            + "var ownTxt=low(b.textContent||'');"
            + "if(!hasAny(ownCtx,USED)&&!hasAny(ownTxt,USED))continue;"
            + "var ctx=ownCtx+' '+ownTxt;var par=b.parentElement;if(par)ctx+=' '+low(par.textContent||'').substring(0,200);"
            + "var bk=kindOf(ownCtx);if(!bk)bk=kindOf(ownTxt);if(!bk&&par){var pk2=kindOf(low(par.textContent||'').substring(0,200));if(pk2)bk=pk2;}if(!bk&&!hasAny(ctx,XW)&&!hasAny(ctx,FREEW))bk='f';if(!bk)continue;"
            + "var pv=Math.round(p);"
            + "if(bk==='f'){if(fp<0)fp=pv;}else{if(xp<0)xp=pv;}}"
            + "var bestPF='',bestCX='',bestPX='';"
            + "var bestRF='',bestRX='';"
            + "var els=document.querySelectorAll('body *');"
            + "for(var ei=0;ei<els.length;ei++){var el=els[ei];var tag=(el.tagName||'').toLowerCase();"
            + "if(tag==='script'||tag==='style'||tag==='noscript')continue;"
            + "var t=el.textContent||'';if(t.length<3||t.length>160)continue;"
            + "var lt=low(t);"
            + "if(/\\b(rp|idr|\\$)\\s*[\\d.,]+/i.test(t))continue;"
            + "var skip=false;var p2=el;for(var up=0;up<3&&p2;up++){var cl=low(typeof p2.className==='string'?p2.className:'');"
            + "if(cl.indexOf('message')>=0||cl.indexOf('chat')>=0||cl.indexOf('bubble')>=0||cl.indexOf('conversation')>=0){skip=true;break;}p2=p2.parentElement;}"
            + "if(skip)continue;"
            + "var nearAcct=false;var p3=el;for(var up2=0;up2<3&&p3;up2++){"
            + "var cl2=low((typeof p3.className==='string'?p3.className:'')+' '+(p3.id||'')+' '+(p3.getAttribute?p3.getAttribute('aria-label')||'':'')+' '+(p3.getAttribute?p3.getAttribute('title')||'':''));"
            + "if(cl2.indexOf('avatar')>=0||cl2.indexOf('profile')>=0||cl2.indexOf('profil')>=0||cl2.indexOf('account')>=0||cl2.indexOf('akun')>=0||cl2.indexOf('settings')>=0||cl2.indexOf('pengaturan')>=0||cl2.indexOf('usage')>=0||cl2.indexOf('pemakaian')>=0){nearAcct=true;break;}p3=p3.parentElement;}"
            + "if(!hasAny(lt,KEYNUM)&&!(nearAcct&&hasAny(lt,KEYANY))&&!(hasAny(lt,KEYANY)&&(hasAny(lt,CTX)||hasAny(lt,USED))))continue;"
            + "var k=kindOf(lt);var kSelf=k;"
            + "var both=hasAny(lt,XW)&&hasAny(lt,FREEW);"
            + "if(!k&&!both){var pp=el.parentElement;for(var up3=0;up3<2&&pp;up3++){var pt=low(pp.textContent||'').substring(0,200);var kk=kindOf(pt);if(kk){k=kk;break;}pp=pp.parentElement;}}"
            + "if(!k&&!both&&hasAny(lt,KEYNUM))k='f';"
            + "if(!k&&!both)continue;"
            + "var rk=findReset(t);"
            + "if(!rk&&!both){var pp3=el.parentElement;var up4=0;while(up4<2&&pp3){var pt3=(pp3.textContent||'').substring(0,200);var lt3=low(pt3);if((k==='f'&&hasAny(lt3,XW))||(k==='x'&&hasAny(lt3,FREEW))){pp3=pp3.parentElement;up4++;continue;}rk=findReset(pt3);if(rk)break;pp3=pp3.parentElement;up4++;}}"
            + "if(rk){var rkk=both?kindNearBefore(lt,t.indexOf(rk)):k;if(rkk==='f'){if(!bestRF)bestRF=rk;}else if(rkk==='x'){if(!bestRX)bestRX=rk;}}"
            + "var pm=/([\\d.,]+)\\s*(k|m|b|ribu|juta|miliar|milyar)?\\s*(token|credit|credits|kuota|quota)/i.exec(t);"
            + "var pm2=/(token|credit|credits|kuota|quota)\\w*\\b.{0,20}?([\\d.,]+)(?![\\d.,])\\s*(k|m|b|ribu|juta|miliar|milyar)?(?!\\s*(jan|feb|mar|apr|mei|jun|jul|agu|sep|okt|nov|des|januari|februari|maret|april|juni|juli|agustus|september|oktober|november|desember|dec|jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov)\\b)(?!\\s*%)/i.exec(t);"
            + "var cand=pm?pm[1]+(pm[2]||''):'';var candIdx=pm?pm.index:-1;if(!cand&&pm2){cand=pm2[2]+(pm2[3]||'');candIdx=pm2.index+pm2[0].indexOf(pm2[2]);}"
            + "if(cand){var n2=parseNum(cand);if(n2>0){var ck=both?kindNear(lt,candIdx):k;"
            + "if(ck==='x'){var hs=hasAny(lt,SISAW);if(!hs){var ppS=el.parentElement;for(var upS=0;upS<2&&ppS;upS++){if(hasAny(low(ppS.textContent||'').substring(0,200),SISAW)){hs=true;break;}ppS=ppS.parentElement;}}"
            + "if(hs&&(!bestCX||t.length<bestCX.length)){bestCX=t;xc=n2;}}}}"
            + "var pc=/(\\d+(?:[.,]\\d+)?)\\s*%/.exec(t);"
            + "if(pc){var pv2=parseFloat(pc[1].replace(',','.'));"
            + "if(!isNaN(pv2)&&pv2>=0&&pv2<=100&&hasAny(lt,USED)){"
            + "var pp2=Math.round(pv2);"
            + "var pk=both?kindNear(lt,pc.index):k;"
            + "if(pk==='f'){if(!bestPF||t.length<bestPF.length){bestPF=t;fp=pp2;}}"
            + "else if(pk==='x'){if(!bestPX||t.length<bestPX.length){bestPX=t;xp=pp2;}}}}}"
            + "return ''+'|'+(fp>=0?String(fp):'')+'|'+bestRF+'|'+(xc>=0?String(xc):'')+'|'+(xp>=0?String(xp):'')+'|'+bestRX;"
            + "})()";
            // TOKEN_JS_END
    // v3.2: BUKA TAB "UMUM" di halaman settings (WebView TERSEMBUNYI
    // saja — tidak pernah di WebView terlihat). Seksi Penggunaan ada di
    // tab Umum; bila halaman settings terbuka di tab lain, klik ini
    // yang memindahkannya. Hanya mengeklik elemen yang teksnya PERSIS
    // "Umum"/"General" dan berperan sebagai tab/tombol — tidak pernah
    // mengeklik apa pun di halaman chat, tidak pernah mengetik atau
    // mengirim pesan. Mengembalikan '1' bila ada yang diklik, '0'
    // bila tidak ada. (Penanda tes Node: USAGE_TAB_JS_BEGIN/END)
    static final String USAGE_TAB_JS =
            // USAGE_TAB_JS_BEGIN
            "(function(){var els=document.querySelectorAll('button,[role=\"tab\"],[role=\"button\"],a');"
            + "for(var i=0;i<els.length;i++){var t=(els[i].textContent||'').trim().toLowerCase();"
            + "if(t==='umum'||t==='general'){try{els[i].click();return '1';}catch(e){}}}"
            + "return '0';})()";
            // USAGE_TAB_JS_END
    // v3.2: FETCH JSON SUBSCRIPTION (jalur deteksi kedua — endpoint
    // aplikasi resmi dari decompile muse-aura-reverse). Dijalankan di
    // WebView TERSEMBUNYI yang sudah memuat halaman muse.ai, jadi
    // fetch memakai origin + cookie sesi profil itu sendiri
    // (credentials:'include') — TIDAK PERNAH ke host lain (path
    // relatif saja, tanpa https://). Mengembalikan 'SUBJSON|' + isi
    // respons bila HTTP 200, 'SUBJSON_FAIL' bila gagal/timeout 8 detik
    // (Promise.race — fetch yang menggantung tidak menahan callback).
    // (Penanda tes Node: SUBSCRIPTION_JSON_JS_BEGIN/END)
    static String subscriptionJsonJs(String path) {
        // SUBSCRIPTION_JSON_JS_BEGIN
        String p = path == null ? "" : path.replace("'", "");
        return "(function(){var t=new Promise(function(res){setTimeout(function(){res('SUBJSON_FAIL');},8000);});"
                + "var f=fetch('" + p + "',{credentials:'include'})"
                + ".then(function(r){if(!r.ok)throw 0;return r.text();})"
                + ".then(function(x){return 'SUBJSON|'+x;})"
                + ".catch(function(){return 'SUBJSON_FAIL';});"
                + "return Promise.race([t,f]);})()";
        // SUBSCRIPTION_JSON_JS_END
    }
    // v3.20: SERVER ACTION fetchSubscriptionAction (jalur token
    // TERBUKTI untuk sesi web — riset GitHub 28 Des 2026: peraja/
    // muse-multi, ldjx7, seekstars306, CodexBar; tidak ada push/
    // websocket kuota di repo mana pun). POST same-origin dari
    // dalam halaman dengan header Next-Action; action-id berubah
    // tiap deploy muse.ai, jadi ditemukan dengan memindai chunk
    // /_next/static/*.js halaman ini (maks 40), di-cache di
    // localStorage origin, dan ditemukan ulang hanya bila server
    // menjawab 400/404/409. Hanya origin muse.ai (path relatif),
    // credentials include, tanpa isi chat. Balasan RSC diurai
    // ProfileStats.parseSubscriptionAction. Gagal = 'SUBACT_FAIL'
    // -> fallback JSON/DOM seperti biasa, tidak pernah angka palsu.
    // (Penanda tes Node: SUBSCRIPTION_ACTION_JS_BEGIN/END)
    static final String SUBSCRIPTION_ACTION_JS =
            // SUBSCRIPTION_ACTION_JS_BEGIN
            "(function(){"
            + "function discover(){var srcs=[];var seen={};"
            + "var els=document.querySelectorAll('script[src],link[rel=\"preload\"][as=\"script\"]');"
            + "for(var i=0;i<els.length&&srcs.length<40;i++){var u=els[i].src||els[i].href||'';"
            + "if(u.indexOf('/_next/static/')>=0&&!seen[u]){seen[u]=1;srcs.push(u);}}"
            + "var chain=Promise.resolve('');"
            + "srcs.forEach(function(u){chain=chain.then(function(found){"
            + "if(found)return found;"
            + "return fetch(u,{credentials:'include'}).then(function(r){return r.ok?r.text():'';})"
            + ".then(function(t){var ix=t.indexOf('fetchSubscriptionAction');if(ix<0)return '';"
            + "var seg=t.substring(Math.max(0,ix-400),ix);"
            + "var m=seg.match(/[0-9a-f]{40,}/g);return m?m[m.length-1]:'';})"
            + ".catch(function(){return '';});});});"
            + "return chain;}"
            + "function call(id){return fetch('/',{method:'POST',credentials:'include',"
            + "headers:{'Next-Action':id,'Accept':'text/x-component',"
            + "'Content-Type':'text/plain;charset=UTF-8'},"
            + "body:'[{\"includeAgreement\":false}]'})"
            + ".then(function(r){return r.text().then(function(t){return {ok:r.ok,code:r.status,text:t};});});}"
            + "var work=(function(){var id='';"
            + "try{id=localStorage.getItem('mm_sub_action_id')||'';}catch(e){}"
            + "var first=id?call(id):discover().then(function(found){"
            + "if(!found)throw 0;"
            + "try{localStorage.setItem('mm_sub_action_id',found);}catch(e){}"
            + "return call(found);});"
            + "return first.then(function(res){"
            + "if(res.ok&&res.text.indexOf('percentUsed')>=0)return 'SUBACT|'+res.text;"
            + "if(res.code===400||res.code===404||res.code===409){"
            + "try{localStorage.removeItem('mm_sub_action_id');}catch(e){}"
            + "return discover().then(function(found){if(!found)return 'SUBACT_FAIL';"
            + "try{localStorage.setItem('mm_sub_action_id',found);}catch(e){}"
            + "return call(found).then(function(r2){"
            + "return (r2.ok&&r2.text.indexOf('percentUsed')>=0)?'SUBACT|'+r2.text:'SUBACT_FAIL';});});}"
            + "return 'SUBACT_FAIL';});})()"
            + ".catch(function(){return 'SUBACT_FAIL';});"
            + "var t=new Promise(function(res){setTimeout(function(){res('SUBACT_FAIL');},12000);});"
            + "return Promise.race([t,work]);})()";
            // SUBSCRIPTION_ACTION_JS_END
    // v2.0: IKON SITUS MUSE — cari <link rel=icon> / apple-touch-icon
    // di halaman yang dimuat, kembalikan href absolut terbaik:
    // apple-touch-icon diutamakan (+3, biasanya PNG besar), sizes
    // >=180 (+2) / >=96 (+1), .png (+1), .svg (-2, tidak bisa
    // di-decode Android), .ico (-1). '' bila tidak ada. Hanya URL yang
    // diambil — bukan isi halaman. (Penanda tes Node: ICON_JS_BEGIN/END)
    private static final String ICON_JS =
            // ICON_JS_BEGIN
            "(function(){var links=document.querySelectorAll('link[rel]');var best='',bestScore=-1;"
            + "for(var i=0;i<links.length;i++){var l=links[i];"
            + "var rel=(l.getAttribute('rel')||'').toLowerCase();"
            + "if(rel.indexOf('icon')<0)continue;"
            + "var href=l.href||'';if(!href)continue;"
            + "var s=0;if(rel.indexOf('apple-touch-icon')>=0)s+=3;"
            + "var sizes=l.getAttribute('sizes')||'';var m=/(\\d+)x(\\d+)/.exec(sizes);"
            + "if(m){var w=parseInt(m[1],10);if(w>=180)s+=2;else if(w>=96)s+=1;}"
            + "var lw=href.toLowerCase();"
            + "if(lw.indexOf('.png')>=0)s+=1;"
            + "if(lw.indexOf('.svg')>=0)s-=2;"
            + "if(lw.indexOf('.ico')>=0)s-=1;"
            + "if(s>bestScore){bestScore=s;best=href;}}"
            + "return bestScore>=0?best:'';})()";
            // ICON_JS_END
    // v1.8: unduhan avatar sedang berjalan (cegah fetch ganda) + cache
    // bitmap avatar bar bawah (avatar dibaca tiap update toolbar —
    // decode PNG tiap kali akan boros, jadi bitmap di-cache dan hanya
    // di-decode ulang bila file berubah).
    private boolean avatarFetching = false;
    private Bitmap cachedAvatarBitmap = null;
    private int cachedAvatarPid = -1;
    private long cachedAvatarMod = -1;
    // v1.9: avatar bisa lazy-load sesudah halaman selesai — pindai ulang
    // 1/3/5 detik sesudah load bila avatar belum ketemu. Dibatalkan saat
    // pindah halaman/profil atau activity dihancurkan.
    private android.os.Handler avatarRetryHandler = new android.os.Handler();
    private final Runnable avatarRetryRunnable = new Runnable() {
        @Override public void run() {
            if (webView == null || isFinishing() || isDestroyed()) return;
            if (prefs(profileId).getBoolean(MainActivity.KEY_AVATAR_MANUAL, false)) return;
            if (ProfileAvatar.hasAvatar(BrowserActivity.this, profileId)) return;
            if (!LoginStatus.isProfileLoggedIn(
                    prefs(profileId).getString(MainActivity.KEY_COOKIES, ""),
                    prefs(profileId).getBoolean(MainActivity.KEY_LOGIN_CONFIRMED, false))) {
                return;
            }
            fetchAccountAvatar();
        }
    };
    private boolean switching = false;
    // v2.3: PINDAH AKUN — LAYAR KOSONG + "KESALAHAN APLIKASI" (bukti video
    // HP Wily 4 Des 2026 ~08:19 WIB): switch lama menghapus SEMUA
    // (removeAllCookies + WebStorage.deleteAllData() yang ASYNC tanpa
    // callback + clearCache + clearHistory) lalu langsung load URL — halaman
    // dimuat dingin (layar hitam lama) dan SPA muse.ai kehilangan state
    // tersimpannya sehingga menabrak error boundary "Kesalahan Aplikasi".
    // Perbaikan:
    //  - switch HANYA membersihkan COOKIE (clearCookiesOnly, tunggu
    //    callback removeAllCookies); WebStorage/localStorage + cache
    //    TIDAK LAGI dihapus saat switch — halaman dimuat cepat dari cache
    //    dan SPA tidak kehilangan state. Isolasi sesi tetap lewat cookie
    //    (itu yang menentukan akun login). v2.9: BUKA PROFIL dari halaman
    //    awal juga hanya clearCookiesOnly (dulu clearWebViewData penuh —
    //    itulah yang bikin tiap buka web jadi muat dingin + layar hitam
    //    lama; method penuhnya sudah DIHAPUS).
    //  - Overlay loading "Beralih ke <nama>..." menutupi WebView selama
    //    switch (loadingOverlay) — jangan biarkan layar hitam kosong tanpa
    //    kabar, dan jangan biarkan chat lama (profil sebelumnya) mengintip
    //    di balik toolbar baru. v2.9: overlay yang sama dipakai MUAT
    //    AWAL ("Memuat muse.ai...") dan turun HANYA bila konten
    //    benar-benar ter-render (RENDER_CHECK_JS + polling).
    //  - Deteksi "Kesalahan Aplikasi" sesudah load (ERROR_CHECK_JS,
    //    langsung + tunda 1,5 dtk): bila muncul, reload OTOMATIS SEKALI
    //    per load (appErrorReloadedThisLoad). Bila masih error, tombol
    //    "Muat ulang" bawaan halaman yang bekerja.
    //  - Penanda profil aktif di toolbar: titik hijau di sudut avatar
    //    (toolbarActiveDot, v2.6 diperbesar 14dp + ring 2dp supaya
    //    terbaca di atas foto apa pun) + "(aktif)" hijau di samping nama
    //    (updateToolbar) — selalu benar karena toolbar selalu menampilkan
    //    profil yang sedang dibuka.
    //  - v2.6: baris profil AKTIF di dialog Pindah profil menonjol —
    //    border hijau + tint hijau tipis (activeRowBg) + ikon centang
    //    di ujung kanan (buildPickerRow); "(aktif)" tetap ada di nama.
    //    Penanda berubah realtime: dialog dibangun ulang tiap dibuka,
    //    KEY_ACTIVE_PROFILE ditulis di onCreate + switchProfile.
    private LinearLayout loadingOverlay;
    private TextView loadingOverlayText;
    // v2.9: FILE CHOOSER — WebChromeClient.onShowFileChooser. Callback
    // ValueCallback<Uri[]> HARUS dipanggil TEPAT SATU KALI (hasil pilih
    // -> Uri[]; batal -> null) — lihat onActivityResult. File kamera
    // dipisah foto/video supaya hasil kamera yang benar yang dipakai
    // bila pengguna memilih Kamera (data intent kamera kosong).
    private static final int REQ_FILE_CHOOSER = 1001;
    private ValueCallback<Uri[]> fileChooserCallback;
    private Uri cameraPhotoUri;
    private File cameraPhotoFile;
    private Uri cameraVideoUri;
    private File cameraVideoFile;
    // Chooser yang ditangguhkan menunggu izin kamera (lihat
    // onRequestPermissionsResult) — params disimpan, callback tetap
    // pending sampai chooser diluncurkan.
    private WebChromeClient.FileChooserParams pendingChooserParams;
    // v2.9: IZIN MEDIA — requestPermissions. REQ_MEDIA_PERMISSIONS
    // dipakai untuk izin yang diminta saat browser dibuka DAN untuk
    // permintaan web (onPermissionRequest) yang ditangguhkan.
    private static final int REQ_MEDIA_PERMISSIONS = 2001;
    private android.webkit.PermissionRequest pendingPermissionRequest;
    // v3.0 (MIKROFON tidak jalan, bukti HP Wily 5 Des 2026): dialog
    // izin yang muncul di awal browser TANPA penjelasan kemungkinan
    // ditolak Wily — lalu semua permintaan mic ditolak diam-diam.
    //  - KEY_MEDIA_PERM_ASKED (PREF_SETTINGS): true sesudah permintaan
    //    runtime PERTAMA — membedakan "belum pernah ditanya" dari
    //    "ditolak permanen" (shouldShowRequestPermissionRationale
    //    false di kedua keadaan; lihat FileChooserHelper).
    //  - mediaSettingsDialogShown: dialog "Buka Pengaturan" hanya
    //    sekali per sesi browser (jangan spam tiap buka browser).
    private boolean mediaSettingsDialogShown = false;
    // v3.3: lacak izin mikrofon saat dijeda — bila pengguna
    // mengaktifkan mic di Pengaturan lalu kembali, halaman dimuat
    // ulang SEKALI supaya muse.ai menampilkan tombol telepon
    // (halaman yang dimuat saat mic ditolak bisa menyembunyikannya).
    // pauseSeen: onResume pertama (baru dibuat) bukan dari jeda —
    // jangan muat ulang di sana.
    private boolean micGrantedAtPause = false;
    private boolean pauseSeen = false;
    // v2.9: POLLING RENDER overlay loading — overlay HANYA turun bila
    // RENDER_CHECK_JS '1' (konten benar-benar ter-render), atau bila
    // batas 10 detik polling habis (fallback), atau watchdog 15 detik
    // sejak overlay tampil (bila onPageFinished tidak kunjung datang).
    // loadingSeq menjaga polling/watchdog lama tidak menyembunyikan
    // overlay load yang baru.
    private android.os.Handler loadingHandler = new android.os.Handler();
    private int loadingSeq = 0;
    private int loadingWatchdogSeq = 0;
    private long loadingPollDeadlineMs = 0;
    private final Runnable loadingPollRunnable = new Runnable() {
        @Override public void run() {
            if (webView == null || isFinishing() || isDestroyed()) return;
            final int seq = loadingSeq;
            try {
                webView.evaluateJavascript(RENDER_CHECK_JS, new ValueCallback<String>() {
                    @Override public void onReceiveValue(String value) {
                        if (webView == null || isFinishing() || isDestroyed()) return;
                        if (seq != loadingSeq) return; // load sudah berganti
                        String v = value == null ? "" : value.replace("\"", "").trim();
                        if ("1".equals(v)) {
                            hideLoadingOverlay();
                            return;
                        }
                        if (System.currentTimeMillis() < loadingPollDeadlineMs) {
                            loadingHandler.postDelayed(loadingPollRunnable, 400);
                        } else {
                            hideLoadingOverlay(); // fallback: jangan nyangkut
                        }
                    }
                });
            } catch (Exception ignored) {
                hideLoadingOverlay();
            }
        }
    };
    private final Runnable loadingWatchdogRunnable = new Runnable() {
        @Override public void run() {
            if (loadingWatchdogSeq != loadingSeq) return; // load sudah berganti
            hideLoadingOverlay();
        }
    };
    private android.os.Handler switchHandler = new android.os.Handler();
    private android.os.Handler appErrorHandler = new android.os.Handler();
    private boolean appErrorReloadedThisLoad = false;
    private int pageLoadSeq = 0;
    private View toolbarActiveDot;
    private FrameLayout toolbarLogoBox;
    // v2.3: deteksi halaman error SPA muse.ai — '1' bila teks halaman
    // mengandung "Kesalahan Aplikasi", '0' bila tidak / body belum ada.
    // (Penanda untuk tes Node: ERROR_CHECK_JS_BEGIN/END)
    private static final String ERROR_CHECK_JS =
            // ERROR_CHECK_JS_BEGIN
            "(function(){try{var t=(document.body&&document.body.innerText)||'';"
            + "return t.indexOf('Kesalahan Aplikasi')>=0?'1':'0';}catch(e){return '0';}})()";
            // ERROR_CHECK_JS_END
    // v2.9: CEK KONTEN SUDAH TER-RENDER — '1' bila halaman BENAR-BENAR
    // menampilkan konten (teks body > 50 karakter, atau elemen utama
    // <main>/[role=main] sudah ada), '0' bila masih kosong / body belum
    // ada. Dipakai polling overlay loading sesudah onPageFinished:
    // onPageFinished TIDAK berarti konten terlihat — SPA muse.ai masih
    // me-render (itulah layar hitam setengah panel di screenshot Wily
    // 4 Des 2026 ~13:46 WIB). Overlay HANYA turun bila JS ini '1',
    // dengan batas 10 detik supaya tidak nyangkut selamanya.
    // (Penanda untuk tes Node: RENDER_CHECK_JS_BEGIN/END)
    private static final String RENDER_CHECK_JS =
            // RENDER_CHECK_JS_BEGIN
            "(function(){try{var b=document.body;if(!b)return '0';"
            + "var t=(b.innerText||'').trim();if(t.length>50)return '1';"
            + "if(document.querySelector('main,[role=main]'))return '1';"
            + "return '0';}catch(e){return '0';}})()";
            // RENDER_CHECK_JS_END
    // v2.1: GUARD MODE GELAP + SERIALISASI TEMA — ganti total pendekatan
    // v2.0 (bukti video HP Wily 4 Des 2026 ~06:09 WIB): filter invert
    // v2.0 BISA bekerja (satu frame gelap) tapi TIDAK MENETAP — kalah
    // race dengan LIGHT_MODE_JS + siklus verify-reload; native darkening
    // TIDAK PERNAH aktif karena Activity tidak melaporkan uiMode night
    // (hanya ganti warna manual). Perbaikan:
    //  - attachBaseContext membungkus context dengan uiMode night
    //    sungguhan (MainActivity.wrapNightContext) — WebView yang dibuat
    //    di onCreate langsung melihat night mode, jadi native darkening
    //    (setAlgorithmicDarkeningAllowed API 33+ / setForceDark 29-32)
    //    berlaku sejak awal load. Ganti tema yang mengubah nilai gelap
    //    -> recreate() supaya context baru berlaku (state WebView
    //    dipulihkan via onSaveInstanceState).
    //  - DARK_STATE_JS: '2' bila filter invert terpasang (CSS kita),
    //    '1' bila prefers-color-scheme: dark (native darkening / tema
    //    gelap situs), '0' bila tidak ada gelap yang terlihat. CSS
    //    invert HANYA diinjeksikan bila state '0' — jangan pernah
    //    menumpuk invert di atas native darkening (hasilnya jadi terang
    //    lagi / warna aneh).
    //  - Guard periodik 1 detik selama mode gelap: cek state, injeksikan
    //    ulang bila hilang (mengalahkan SPA yang menghapus style dan
    //    race LIGHT/DARK). Verifikasi memakai computed filter /
    //    prefers-color-scheme, BUKAN cuma keberadaan elemen <style>.
    //  - SERIALISASI: webThemeSeq naik tiap applyWebTheme(); semua
    //    runnable guard menangkap seq saat dijadwalkan dan batal bila
    //    seq sudah berubah (tema diganti) — JS gelap yang telat TIDAK
    //    BOLEH menimpa mode terang yang baru, dan sebaliknya.
    //    TIDAK ADA lagi reload otomatis (penyebab race v2.0).
    private android.os.Handler darkGuardHandler = new android.os.Handler();
    private android.os.Handler lightGuardHandler = new android.os.Handler();
    private int webThemeSeq = 0;
    private final Runnable darkGuardRunnable = new Runnable() {
        @Override public void run() {
            if (webView == null || isFinishing() || isDestroyed()) return;
            final int seq = webThemeSeq;
            if (!isDarkTheme()) return;
            String url = webView.getUrl();
            if (url == null || !(url.startsWith("http://")
                    || url.startsWith("https://")) || pageLoadFailed) {
                // v3.19: jangan mati permanen saat URL sesaat kosong.
                darkGuardHandler.postDelayed(this, 1000);
                return;
            }
            webView.evaluateJavascript(DARK_STATE_JS, new ValueCallback<String>() {
                @Override public void onReceiveValue(String value) {
                    if (webView == null || isFinishing() || isDestroyed()) return;
                    if (seq != webThemeSeq) return;
                    if (!isDarkTheme()) return;
                    String v = value == null ? "" : value.replace("\"", "").trim();
                    if ("0".equals(v)) {
                        try { webView.evaluateJavascript(DARK_MODE_JS, null); }
                        catch (Exception ignored) {}
                    }
                }
            });
            // Jadwalkan ulang hanya bila tema masih gelap dan seq belum
            // berubah — kalau tema sudah diganti, guard berhenti sendiri.
            if (isDarkTheme() && webThemeSeq == seq) {
                darkGuardHandler.postDelayed(this, 1000);
            }
        }
    };
    private final Runnable lightGuardRunnable = new Runnable() {
        @Override public void run() {
            if (webView == null || isFinishing() || isDestroyed()) return;
            final int seq = webThemeSeq;
            if (isDarkTheme()) return;
            String url = webView.getUrl();
            if (url == null || !(url.startsWith("http://")
                    || url.startsWith("https://"))) return;
            webView.evaluateJavascript(DARK_STATE_JS, new ValueCallback<String>() {
                @Override public void onReceiveValue(String value) {
                    if (webView == null || isFinishing() || isDestroyed()) return;
                    if (seq != webThemeSeq) return;
                    if (isDarkTheme()) return;
                    String v = value == null ? "" : value.replace("\"", "").trim();
                    // Filter invert kita masih menempel (injeksi gelap
                    // yang telat) -> bersihkan lagi. State '1' (native/
                    // tema situs) dibiarkan — LIGHT_MODE_JS hanya
                    // menghapus filter/observer kita.
                    if ("2".equals(v)) {
                        try { webView.evaluateJavascript(LIGHT_MODE_JS, null); }
                        catch (Exception ignored) {}
                    }
                }
            });
        }
    };
    // v2.0: retry deteksi token 3 detik sesudah load (indikator
    // pemakaian bisa muncul belakangan di SPA).
    private android.os.Handler tokenRetryHandler = new android.os.Handler();
    private boolean tokenFetching = false;
    private final Runnable tokenRetryRunnable = new Runnable() {
        @Override public void run() {
            if (webView == null || isFinishing() || isDestroyed()) return;
            if (!LoginStatus.isProfileLoggedIn(
                    prefs(profileId).getString(MainActivity.KEY_COOKIES, ""),
                    prefs(profileId).getBoolean(MainActivity.KEY_LOGIN_CONFIRMED, false))) {
                return;
            }
            fetchTokenUsage();
        }
    };
    // v2.1: PINDAI TOKEN PERIODIK tiap 5 detik selama browser terbuka
    // dan sudah login (bukan cuma saat load) — indikator pemakaian
    // hampir pasti TIDAK ADA di halaman chat, kemungkinan muncul saat
    // Wily membuka menu avatar/akun situs; pindaian berikutnya
    // menangkapnya. Satu evaluateJavascript kecil per siklus; berhenti
    // saat browser dijeda/ditutup atau login jadi tidak terkonfirmasi.
    private android.os.Handler tokenPeriodicHandler = new android.os.Handler();
    private final Runnable tokenPeriodicRunnable = new Runnable() {
        @Override public void run() {
            if (webView == null || isFinishing() || isDestroyed()) return;
            if (pageLoadFailed) return;
            if (LoginStatus.isProfileLoggedIn(
                    prefs(profileId).getString(MainActivity.KEY_COOKIES, ""),
                    prefs(profileId).getBoolean(MainActivity.KEY_LOGIN_CONFIRMED, false))) {
                fetchTokenUsage();
                injectChatWatch();
                tokenPeriodicHandler.postDelayed(tokenPeriodicRunnable, 5000);
            }
        }
    };

    // v3.2: PENGAWAS BALASAN CHAT (event-driven — inti v3.2).
    // MutationObserver pada SELURUH body: HANYA menghitung simpul DOM
    // yang DITAMBAH (addedNodes.length) — TIDAK PERNAH membaca isi
    // (tanpa textContent/innerText/innerHTML, tanpa isi pesan/chat).
    // Bila 4 detik tidak ada simpul baru sesudah ada aktivitas,
    // balasan asisten dianggap SELESAI lalu bridge dipanggil TANPA
    // argumen (hanya sinyal "selesai", tanpa data apa pun). Balasan
    // yang masih mengetik/streaming terus menambah simpul, jadi tidak
    // memicu sinyal. Guard window.__mmChatWatch: injeksi berulang aman
    // (dipanggil tiap tick periodik karena navigasi SPA tidak selalu
    // memicu onPageFinished). (Penanda tes Node: CHAT_WATCH_JS_BEGIN/END)
    private static final String CHAT_WATCH_JS =
            // CHAT_WATCH_JS_BEGIN
            "(function(){if(window.__mmChatWatch)return;window.__mmChatWatch=true;"
            + "if(!document.body)return;"
            + "var lastAdd=0,reported=false;"
            + "try{new MutationObserver(function(muts){for(var i=0;i<muts.length;i++){"
            + "if(muts[i].addedNodes&&muts[i].addedNodes.length>0){lastAdd=Date.now();reported=false;break;}}})"
            + ".observe(document.body,{childList:true,subtree:true});}catch(e){}"
            + "setInterval(function(){if(lastAdd>0&&!reported&&Date.now()-lastAdd>2500){reported=true;"
            + "try{if(window.MuseMultiBridge)window.MuseMultiBridge.onReplySettled();}catch(e){}}},1000);})()";
            // CHAT_WATCH_JS_END

    /** v3.2: jembatan JS -> Java untuk pengawas balasan chat. Hanya
     *  satu metode TANPA argumen (sinyal "balasan selesai", tanpa data)
     *  — dipanggil di thread WebView, jadi diteruskan ke UI thread
     *  lewat chatWatchHandler. */
    private static class ChatWatchBridge {
        private final java.lang.ref.WeakReference<BrowserActivity> ref;
        ChatWatchBridge(BrowserActivity a) {
            ref = new java.lang.ref.WeakReference<>(a);
        }
        @JavascriptInterface
        public void onReplySettled() {
            final BrowserActivity a = ref.get();
            if (a == null) return;
            a.chatWatchHandler.post(new Runnable() {
                @Override public void run() {
                    a.onChatReplySettled();
                }
            });
        }
    }

    // v3.2: baca token dari halaman Penggunaan di WebView TERSEMBUNYI
    // sesudah balasan chat selesai (cookie sama dengan WebView
    // terlihat — CookieManager itu singleton proses — jadi TIDAK ADA
    // clear/restore cookie di sini; WebView terlihat TIDAK PERNAH
    // dinavigasi ke settings). Throttle: paling cepat 30 detik antar
    // baca-ulang (satu per balasan selesai + debounce 4 detik di JS).
    private android.os.Handler chatWatchHandler = new android.os.Handler();
    private android.os.Handler usageReadHandler = new android.os.Handler();
    private WebView usageWebView;
    private boolean usageReading = false;
    private int usageUrlIndex = 0;
    private int usageScans = 0;
    private boolean usageTabTried = false;
    private boolean usageScanScheduled = false;
    // v3.2: JSON subscription sudah dicoba untuk baca ini (sekali per
    // baca — endpoint itu origin-level; gagal -> fallback pindaian DOM).
    private boolean usageJsonTried = false;
    private boolean usageActionTried = false;
    private long lastChatTokenRead = 0;
    private static final long CHAT_TOKEN_READ_MIN_GAP_MS = TokenRealtime.CHAT_READ_MIN_GAP_MS;
    private static final long USAGE_READ_TIMEOUT_MS = 15000;
    private static final long USAGE_READ_SCAN_DELAY_MS = 1500;
    private static final int USAGE_READ_MAX_SCANS = 2;

    private void startTokenPeriodicScan() {
        tokenPeriodicHandler.removeCallbacks(tokenPeriodicRunnable);
        tokenPeriodicHandler.postDelayed(tokenPeriodicRunnable, 5000);
    }

    /** v3.2: pasang pengawas balasan chat di WebView terlihat
     *  (idempotent — guard di JS; dipanggil tiap tick periodik karena
     *  navigasi SPA tidak selalu memicu onPageFinished). */
    private void injectChatWatch() {
        if (webView == null || isFinishing() || isDestroyed()) return;
        try {
            webView.evaluateJavascript(CHAT_WATCH_JS, null);
        } catch (Exception ignored) {
        }
    }

    private void stopTokenPeriodicScan() {
        tokenPeriodicHandler.removeCallbacks(tokenPeriodicRunnable);
    }
    // v2.0: unduhan ikon situs sedang berjalan (cegah fetch ganda).
    private boolean iconFetching = false;
    // v2.0: referensi chrome aplikasi untuk ganti tema DI TEMPAT
    // (tanpa recreate) — lihat applyAppThemeInPlace().
    private LinearLayout toolbarView;
    private View toolbarLineView;
    private LinearLayout bottomBarView;
    private View bottomLineView;
    private GradientDrawable logoBgDrawable;
    private GradientDrawable themeBtnBgDrawable;
    private GradientDrawable menuBtnBgDrawable;
    private GradientDrawable bottomAvBgDrawable;
    private GradientDrawable menuBgDrawable;

    /**
     * v2.1: laporkan uiMode night SUNGGUHAN ke WebView — bungkus base
     * context dengan Configuration uiMode sesuai tema yang diputuskan
     * (MainActivity.wrapNightContext: MALAM -> NIGHT_YES, SIANG ->
     * NIGHT_NO, SYSTEM -> ikut perangkat). Tanpa ini, native darkening
     * (setAlgorithmicDarkeningAllowed API 33+) TIDAK PERNAH aktif karena
     * Activity hanya mengganti warna manual. WebView dibuat di onCreate
     * sesudah wrap ini, jadi native darkening berlaku sejak awal load.
     */
    @Override
    protected void attachBaseContext(android.content.Context newBase) {
        super.attachBaseContext(MainActivity.wrapNightContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        resolveTheme();
        // v3.7: kunci PIN aktif + sesi sudah lewat 3 menit -> layar
        // kunci dulu (browser ditutup; LockActivity membuka halaman
        // awal lagi sesudah PIN benar).
        if (LockStore.needsLock(this)) {
            Intent lock = new Intent(this, LockActivity.class);
            lock.putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_UNLOCK);
            startActivity(lock);
            finish();
            return;
        }
        // v3.7: isolasi GAGAL di proses Space ini (setDataDirectorySuffix
        // melempar di MuseMultiApp) -> JANGAN buka WebView, katakan
        // jujur dan tutup. Jangan pura-pura terisolasi.
        if (MuseMultiApp.isolationFailed) {
            Toast.makeText(this,
                    "HP ini tidak mendukung isolasi proses — browser "
                            + "tidak dibuka supaya sesi tidak bocor.",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        createdGeneration = MainActivity.settingsPrefs(this)
                .getInt(MainActivity.KEY_PROFILE_GEN, 0);
        profileId = getIntent().getIntExtra("profileId", 1);
        // v3.19: shortcut basi sesudah profil dihapus tidak boleh
        // membuka slot hantu di luar daftar.
        if (!Isolation.isValidProfileId(profileId,
                MainActivity.getProfileCount(this))) {
            Toast.makeText(this, "Profil ini sudah tidak ada.",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        profileName = MainActivity.getProfileName(this, profileId);
        // v2.3: profil ini sedang dibuka di browser — tandai aktif
        // (kartu MainActivity menampilkan "(aktif)" realtime).
        setActiveProfileMarker(profileId);
        // v3.7: true bila activity ini jalan terisolasi di proses
        // :spaceN milik profil ini (slot == profileId). Subclass
        // BrowserActivityN di HP Android < 9 jalan di proses utama
        // (slot -1) -> false -> alur legacy seperti v3.6.
        isolatedSession = MuseMultiApp.isIsolationSupported()
                && Isolation.isIsolatedSlot(profileId)
                && MuseMultiApp.slotForThisProcess(getApplication())
                        == profileId;
        // v3.7: tautan dari aplikasi lain (OpenLinkActivity) — hanya
        // muse.ai; jadikan URL terakhir profil ini supaya dimuat.
        String openUrl = getIntent().getStringExtra("open_url");
        if (openUrl != null && OpenLinkActivity.isMuseAiUrl(openUrl)) {
            prefs(profileId).edit()
                    .putString(MainActivity.KEY_LAST_URL, openUrl).apply();
        }
        // v3.7: daftar receiver hapus sesi (reset cookie / hapus akun
        // dari MainActivity).
        registerWipeReceiver();

        root = new FrameLayout(this);
        root.setBackgroundColor(BG);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        // Toolbar pixel v1.2/v1.5: logo M kotak + judul + tombol hamburger 48dp.
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        toolbar.setBackgroundColor(TOOLBAR_BG);
        toolbar.setPadding(dp(12), dp(10), dp(12), dp(10));
        toolbarView = toolbar; // v2.0: ganti tema di tempat.

        // v2.3: logo + foto avatar dibungkus FrameLayout (logoBox) supaya
        // titik hijau "aktif" bisa menempel di sudut kanan-bawah avatar —
        // penanda profil yang sedang dibuka (selalu benar di toolbar ini).
        FrameLayout logoBox = new FrameLayout(this);
        LinearLayout.LayoutParams logoBoxLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        logoBoxLp.setMargins(0, 0, dp(10), 0);
        logoBox.setLayoutParams(logoBoxLp);
        toolbarLogoBox = logoBox;

        TextView logo = new TextView(this);
        logo.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        logo.setTextSize(14);
        logo.setTextColor(GREEN);
        logo.setGravity(android.view.Gravity.CENTER);
        GradientDrawable logoBg = new GradientDrawable();
        logoBg.setColor(0xFF0F2A1E);
        logoBg.setStroke(dp(2), GREEN);
        logoBg.setCornerRadius(0);
        logoBgDrawable = logoBg; // v2.0: ganti tema di tempat.
        logo.setBackground(logoBg);
        logo.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // Teks logo diisi di updateToolbar() (M1..M5, ikut ganti profil).
        logo.setId(View.generateViewId());
        logoBox.addView(logo);
        toolbarLogo = logo;

        // v1.8: foto avatar akun (40x40) di posisi yang sama dengan logo
        // "M" — tampil bila sudah login dan file avatar ada; logo "M"
        // kembali tampil bila belum login / avatar tidak ada. Latar dan
        // border sama dengan logo supaya tampilannya konsisten.
        toolbarLogoImg = new ImageView(this);
        toolbarLogoImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        toolbarLogoImg.setBackground(logoBg);
        toolbarLogoImg.setPadding(dp(2), dp(2), dp(2), dp(2));
        toolbarLogoImg.setVisibility(View.GONE);
        toolbarLogoImg.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        logoBox.addView(toolbarLogoImg);

        // v2.6: titik hijau "aktif" di sudut kanan-bawah avatar toolbar
        // DIPERBESAR (dulu 10dp + ring 1dp — terlalu kecil di atas foto
        // avatar; Wily 4 Des 2026 ~11:29 WIB minta penanda yang jelas) —
        // kini 14dp + ring 2dp warna TOOLBAR_BG supaya terbaca di atas
        // foto apa pun. Profil yang tampil di browser ini adalah profil
        // aktif.
        View dot = new View(this);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(GREEN);
        dotBg.setStroke(dp(2), TOOLBAR_BG);
        dot.setBackground(dotBg);
        FrameLayout.LayoutParams dotLp = new FrameLayout.LayoutParams(dp(14), dp(14));
        dotLp.gravity = android.view.Gravity.END | android.view.Gravity.BOTTOM;
        dot.setLayoutParams(dotLp);
        logoBox.addView(dot);
        toolbarActiveDot = dot;
        toolbar.addView(logoBox);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleColLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleCol.setLayoutParams(titleColLp);

        toolbarTitle = new TextView(this);
        toolbarTitle.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        toolbarTitle.setTextSize(16);
        toolbarTitle.setTextColor(TEXT);
        toolbarTitle.setSingleLine(true);
        toolbarTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleCol.addView(toolbarTitle);

        toolbarSub = new TextView(this);
        toolbarSub.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        toolbarSub.setTextSize(11);
        toolbarSub.setTextColor(GREEN);
        toolbarSub.setSingleLine(true);
        toolbarSub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        toolbarSub.setPadding(0, dp(2), 0, 0);
        titleCol.addView(toolbarSub);
        toolbar.addView(titleCol);
        updateToolbar();

        // v1.9: tombol TEMA di toolbar browser, pojok kanan atas, di KIRI
        // tombol hamburger — ikon vector sama seperti di home (bulan /
        // matahari / otomatis), siklus SYSTEM -> MALAM -> SIANG -> SYSTEM,
        // tersimpan di KEY_THEME yang sama. 40dp supaya muat berdampingan
        // dengan hamburger 48dp di layar HP sempit.
        ImageButton themeBtn = new ImageButton(this);
        themeBtn.setImageResource(themeIconRes());
        themeBtn.setColorFilter(GREEN);
        GradientDrawable themeBtnBg = new GradientDrawable();
        themeBtnBg.setColor(TOOLBAR_BG);
        themeBtnBg.setStroke(dp(2), GREEN);
        themeBtnBg.setCornerRadius(0);
        themeBtnBgDrawable = themeBtnBg; // v2.0: ganti tema di tempat.
        themeBtn.setBackground(themeBtnBg);
        themeBtn.setPadding(dp(10), dp(10), dp(10), dp(10));
        LinearLayout.LayoutParams themeBtnLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        themeBtnLp.setMargins(dp(8), 0, 0, 0);
        themeBtn.setLayoutParams(themeBtnLp);
        themeBtn.setContentDescription("Tema: " + themeMode());
        themeBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { cycleTheme(); }
        });
        toolbarThemeBtn = themeBtn;
        toolbar.addView(themeBtn);

        // v1.5: SATU tombol hamburger (3 garis) di pojok kanan atas toolbar.
        // Menggantikan tombol SELESAI di toolbar + tombol melayang AKUN
        // (keduanya kini jadi item di menu turun). Tidak menutupi konten.
        ImageButton menuBtn = new ImageButton(this);
        menuBtn.setImageResource(R.drawable.ic_menu);
        menuBtn.setColorFilter(GREEN);
        GradientDrawable menuBtnBg = new GradientDrawable();
        menuBtnBg.setColor(TOOLBAR_BG);
        menuBtnBg.setStroke(dp(2), GREEN);
        menuBtnBg.setCornerRadius(0);
        menuBtnBgDrawable = menuBtnBg; // v2.0: ganti tema di tempat.
        menuBtn.setBackground(menuBtnBg);
        menuBtn.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams menuBtnLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        menuBtnLp.setMargins(dp(10), 0, 0, 0);
        menuBtn.setLayoutParams(menuBtnLp);
        menuBtn.setContentDescription("Menu");
        menuBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleMenu(); }
        });
        toolbar.addView(menuBtn);
        col.addView(toolbar);

        // Garis bawah toolbar: hijau, 2dp, tegas gaya pixel.
        View toolbarLine = new View(this);
        toolbarLine.setBackgroundColor(GREEN_DARK);
        toolbarLine.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));
        toolbarLineView = toolbarLine; // v2.0: ganti tema di tempat.
        col.addView(toolbarLine);

        webView = new WebView(this);
        // v3.2: jembatan pengawas balasan chat (sinyal saja, tanpa data).
        try {
            webView.addJavascriptInterface(new ChatWatchBridge(this),
                    "MuseMultiBridge");
        } catch (Exception ignored) {
        }
        webView.setBackgroundColor(BG);
        webView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // v1.7: frame pembungkus WebView + tampilan error koneksi. Error view
        // menutupi area WebView SAJA (toolbar + bar bawah tetap terlihat),
        // latarnya BG yang tidak transparan supaya halaman error mentah
        // Android di baliknya tidak kelihatan sama sekali.
        FrameLayout webFrame = new FrameLayout(this);
        webFrame.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        webFrame.addView(webView);
        errorView = buildErrorView();
        errorView.setVisibility(View.GONE);
        webFrame.addView(errorView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // v2.3: overlay loading saat PINDAH AKUN — menutupi WebView
        // selama switch (chat lama + layar hitam tidak mengintip),
        // spinner + teks "Beralih ke <nama>...". Disembunyikan di
        // onPageFinished / saat error. Dibangun di sini supaya selalu
        // ada di atas WebView (urutan addView = z-order).
        loadingOverlay = buildLoadingOverlay();
        loadingOverlay.setVisibility(View.GONE);
        webFrame.addView(loadingOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        col.addView(webFrame);

        // Bar status bawah v1.2 (bukan overlay): profil + mode + status sesi,
        // di bawah WebView supaya tidak menutupi konten apa pun.
        View bottomLine = new View(this);
        bottomLine.setBackgroundColor(GREEN_DARK);
        bottomLine.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));
        bottomLineView = bottomLine; // v2.0: ganti tema di tempat.
        col.addView(bottomLine);

        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        bottomBar.setBackgroundColor(TOOLBAR_BG);
        bottomBar.setPadding(dp(12), dp(8), dp(12), dp(8));
        bottomBarView = bottomBar; // v2.0: ganti tema di tempat.
        // v1.6: avatar profil (kotak M1..Mn, sama seperti di daftar) +
        // uptime login realtime — keduanya GONE saat belum login, jadi
        // bar tetap persis seperti v1.5 untuk profil yang belum login.
        bottomAvatar = new TextView(this);
        bottomAvatar.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        bottomAvatar.setTextSize(11);
        bottomAvatar.setTextColor(GREEN);
        bottomAvatar.setGravity(android.view.Gravity.CENTER);
        GradientDrawable bottomAvBg = new GradientDrawable();
        bottomAvBg.setColor(0xFF0F2A1E);
        bottomAvBg.setStroke(dp(2), GREEN);
        bottomAvBg.setCornerRadius(0);
        bottomAvBgDrawable = bottomAvBg; // v2.0: ganti tema di tempat.
        bottomAvatar.setBackground(bottomAvBg);
        bottomAvatar.setVisibility(View.GONE);
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(28), dp(28));
        avLp.setMargins(0, 0, dp(8), 0);
        bottomAvatar.setLayoutParams(avLp);
        bottomBar.addView(bottomAvatar);
        // v1.8: foto avatar akun (28x28) di posisi yang sama dengan kotak
        // "M<n>" bar bawah — tampil bila sudah login dan file avatar ada.
        bottomAvatarImg = new ImageView(this);
        bottomAvatarImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bottomAvatarImg.setBackground(bottomAvBg);
        bottomAvatarImg.setPadding(dp(2), dp(2), dp(2), dp(2));
        bottomAvatarImg.setVisibility(View.GONE);
        LinearLayout.LayoutParams avImgLp = new LinearLayout.LayoutParams(dp(28), dp(28));
        avImgLp.setMargins(0, 0, dp(8), 0);
        bottomAvatarImg.setLayoutParams(avImgLp);
        bottomBar.addView(bottomAvatarImg);
        bottomStatus = new TextView(this);
        bottomStatus.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        bottomStatus.setTextSize(11);
        bottomStatus.setTextColor(GREEN);
        bottomStatus.setSingleLine(true);
        bottomStatus.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bottomBar.addView(bottomStatus, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // v1.9: uptime "LOGIN HH:MM:SS" DIHAPUS dari bar bawah (permintaan
        // Wily — uptime hanya tampil di kartu profil halaman awal).
        col.addView(bottomBar);

        root.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Menu turun hamburger v1.5 (menggantikan tombol melayang AKUN yang
        // DIHAPUS — tidak ada lagi tombol melayang yang menutupi konten).
        // Overlay di bawah toolbar: ketuk di luar panel menutup menu.
        menuOverlay = new View(this);
        menuOverlay.setBackgroundColor(0x40000000);
        menuOverlay.setVisibility(View.GONE);
        menuOverlay.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hideMenu(); }
        });
        FrameLayout.LayoutParams ovLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        ovLp.topMargin = dp(64);
        menuOverlay.setLayoutParams(ovLp);
        root.addView(menuOverlay);

        menuPanel = new LinearLayout(this);
        menuPanel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable menuBg = new GradientDrawable();
        menuBg.setColor(TOOLBAR_BG);
        menuBg.setStroke(dp(2), GREEN);
        menuBg.setCornerRadius(0);
        menuBgDrawable = menuBg; // v2.0: ganti tema di tempat.
        menuPanel.setBackground(menuBg);
        menuPanel.setVisibility(View.GONE);
        FrameLayout.LayoutParams menuLp = new FrameLayout.LayoutParams(
                dp(248), ViewGroup.LayoutParams.WRAP_CONTENT);
        menuLp.gravity = android.view.Gravity.TOP | android.view.Gravity.END;
        menuLp.topMargin = dp(64);
        menuLp.rightMargin = dp(12);
        menuPanel.setLayoutParams(menuLp);
        buildMenuItems();
        root.addView(menuPanel);

        setContentView(root);

        setupWebView();
        applyMode();
        updateToolbar();
        // v2.9: minta izin runtime CAMERA + RECORD_AUDIO saat browser
        // dibuka (untuk menu "+" Kamera dan ikon telepon). Ditolak pun
        // aplikasi tetap jalan — toast jelas di jawabannya.
        requestMediaPermissions();
        // v3.3 (BUG tombol telepon tidak muncul — penyebab kedua):
        // bila mikrofon sudah ditolak PERMANEN, halaman yang memuat
        // akan meminta mic dan langsung DITOLAK — muse.ai bisa
        // menyembunyikan tombol telepon berdasarkan itu sebelum
        // pengguna sempat mengaktifkan izin. Tawarkan "Buka
        // Pengaturan" SEKARANG (sekali per sesi browser), SEBELUM
        // halaman dimuat — bukan sesudah halaman meminta dan ditolak.
        if (isMediaPermanentlyDenied(Manifest.permission.RECORD_AUDIO)) {
            showMediaSettingsDialog();
        }
        // v2.1: BUG SESI BOCOR (bukti HP Wily 4 Des 2026 ~06:18 WIB):
        // CookieManager adalah SINGLETON se-proses — WebView baru di
        // Activity baru MEWARISI cookie profil sebelumnya bila tidak
        // dibersihkan dulu. Dulu onCreate langsung restoreCookies ->
        // load, sehingga buka "Akun Muse 2" (kosong) malah langsung
        // login sebagai Muse 1, lalu saveCookies menyimpan sesi bocor
        // itu ke Muse 2 (Total Cookie jadi dobel 15+15=30). Urutan
        // sekarang HARUS: clear (tunggu callback) -> restore (target)
        // -> load — persis seperti switchProfile(). Jangan load URL apa
        // pun sebelum clear selesai.
        // v2.9: clear di sini HANYA COOKIE (clearCookiesOnly) — v2.1
        // memakai clearWebViewData (cookie + WebStorage + clearCache +
        // clearFormData) padahal yang bocor hanya cookie; penghapusan
        // cache/storage itulah yang membuat tiap buka web jadi MUAT
        // DINGIN (berat, layar hitam lama — bukti HP Wily 4 Des 2026
        // ~13:46 WIB). Cache + localStorage kini DIPERTAHANKAN supaya
        // halaman dimuat cepat dari cache; isolasi sesi tetap lewat
        // cookie (itu yang menentukan akun login).
        // v3.7: profil TERISOLASI — cookie hidup di folder data
        // WebView proses :spaceN ini, BUKAN di proses utama. TIDAK
        // ADA cookie swap: sekali impor (migrasi), sesi tidak pernah
        // lagi dibersihkan/dipulihkan dari snapshot tiap buka.
        final Bundle savedState = savedInstanceState;
        if (isolatedSession) {
            startIsolatedSession(savedState);
        } else if (savedState != null) {
            restoreCookies(profileId, new Runnable() {
                @Override public void run() {
                    // v3.4: terapkan proxy profil ini dulu — override
                    // berlaku untuk semua request berikutnya; kalau state
                    // tidak bisa dipulihkan, muat URL lewat helper yang sama.
                    ProxyApply.applyForProfile(BrowserActivity.this, profileId,
                            new Runnable() {
                        @Override public void run() {
                            if (!restoreWebViewState(savedState)) {
                                loadCurrentProfileUrl();
                            }
                        }
                    });
                }
            });
        } else {
            clearCookiesOnly(new Runnable() {
                @Override public void run() {
                    restoreCookies(profileId, new Runnable() {
                        @Override public void run() {
                            applyProxyThenLoad();
                        }
                    });
                }
            });
        }
    }

    /**
     * v3.7: mulai sesi profil TERISOLASI (proses :spaceN sendiri).
     *  - Reset diminta (KEY_RESET_REQUESTED dari MainActivity):
     *    hapus cookie di proses ini, buang flag + flag migrasi,
     *    lalu lanjut sebagai slot baru (impor ulang = kosong).
     *  - Belum pernah migrasi (KEY_V37_MIGRATED false): impor
     *    SEKALI cookie tersimpan (snapshot v3.6) ke CookieManager
     *    proses ini — kalau snapshot kosong, bersihkan dulu (slot
     *    baru / slot bekas profil yang dihapus). Lalu tandai migrasi.
     *  - Sudah migrasi: JANGAN sentuh cookie — sesi sudah hidup di
     *    folder data WebView proses ini; langsung terapkan proxy +
     *    muat URL (atau pulihkan state bila recreate).
     */
    private void startIsolatedSession(final Bundle savedState) {
        final StateStore p = prefs(profileId);
        if (p.getBoolean(MainActivity.KEY_RESET_REQUESTED, false)) {
            clearCookiesOnly(new Runnable() {
                @Override public void run() {
                    p.edit().remove(MainActivity.KEY_RESET_REQUESTED)
                            .remove(MainActivity.KEY_V37_MIGRATED).apply();
                    importIsolatedCookies(savedState);
                }
            });
            return;
        }
        importIsolatedCookies(savedState);
    }

    private void importIsolatedCookies(final Bundle savedState) {
        final StateStore p = prefs(profileId);
        if (p.getBoolean(MainActivity.KEY_V37_MIGRATED, false)) {
            // Sudah migrasi — sesi sudah di folder ini.
            applyProxyThenLoadOrRestore(savedState);
            return;
        }
        final String stored = p.getString(MainActivity.KEY_COOKIES, "");
        if (stored == null || stored.trim().isEmpty()) {
            // Slot baru / bekas: bersihkan dulu (folder bisa berisi
            // sisa sesi profil lama yang menempati slot ini), lalu
            // tandai migrasi.
            clearCookiesOnly(new Runnable() {
                @Override public void run() {
                    p.edit().putBoolean(MainActivity.KEY_V37_MIGRATED, true)
                            .apply();
                    applyProxyThenLoadOrRestore(savedState);
                }
            });
            return;
        }
        // Impor sekali: bersihkan cookie + storage lama slot ini
        // dulu (v3.19: dulu restore langsung -> cookie lama nama
        // lain ter-merge), lalu snapshot masuk.
        clearCookiesOnly(new Runnable() {
            @Override public void run() {
                try {
                    android.webkit.WebStorage.getInstance().deleteAllData();
                } catch (Exception ignored) {}
                        restoreCookies(profileId, new Runnable() {
                    @Override public void run() {
                        p.edit().putBoolean(MainActivity.KEY_V37_MIGRATED, true)
                                .apply();
                        applyProxyThenLoadOrRestore(savedState);
                    }
                });
            }
        });
    }

    private void applyProxyThenLoadOrRestore(final Bundle savedState) {
        ProxyApply.applyForProfile(BrowserActivity.this, profileId,
                new Runnable() {
                    @Override public void run() {
                        if (savedState != null
                                && restoreWebViewState(savedState)) {
                            return;
                        }
                        loadCurrentProfileUrl();
                    }
                });
    }

    /** v3.7: receiver hapus sesi (reset cookie / hapus akun). */
    private void registerWipeReceiver() {
        android.content.BroadcastReceiver receiver =
                new android.content.BroadcastReceiver() {
                    @Override
                    public void onReceive(android.content.Context context,
                            Intent intent) {
                        if (!MainActivity.ACTION_WIPE_PROFILE.equals(
                                intent.getAction())) return;
                        int target = intent.getIntExtra(
                                MainActivity.EXTRA_WIPE_PROFILE_ID, -1);
                        if (target != profileId) return;
                        // Hapus cookie di proses ini, lalu tutup browser
                        // (sesi profil ini sudah tidak ada lagi).
                        clearCookiesOnly(new Runnable() {
                            @Override
                            public void run() {
                                if (!isFinishing() && !isDestroyed()) {
                                    finish();
                                }
                            }
                        });
                    }
                };
        wipeReceiver = receiver;
        android.content.IntentFilter filter =
                new android.content.IntentFilter(
                        MainActivity.ACTION_WIPE_PROFILE);
        registerReceiver(receiver, filter,
                "com.wily.musemulti.permission.INTERNAL", null);
    }

    // ---------- Tema MALAM/SIANG/SYSTEM (v1.5) ----------

    private String themeMode() {
        return MainActivity.settingsPrefs(this)
                .getString(MainActivity.KEY_THEME, "system");
    }

    private boolean isDarkTheme() {
        return ProfileStats.resolveDark(themeMode(),
                MainActivity.isSystemDark(this));
    }

    private void resolveTheme() {
        appliedDark = isDarkTheme();
        if (appliedDark) {
            BG = 0xFF0B1210; TOOLBAR_BG = 0xFF0F1A15; BORDER = 0xFF2A4A3A;
            GREEN = 0xFF4ADE80; GREEN_DARK = 0xFF16A34A;
            TEXT = 0xFFEAFFF3; MUTED = 0xFF8AA696;
            PRIMARY_BTN_TEXT = 0xFF052E16;
        } else {
            BG = 0xFFF2F5F2; TOOLBAR_BG = 0xFFFFFFFF; BORDER = 0xFFC8D8CE;
            GREEN = 0xFF16A34A; GREEN_DARK = 0xFF15803D;
            TEXT = 0xFF0F1F16; MUTED = 0xFF4B6355;
            PRIMARY_BTN_TEXT = 0xFFFFFFFF;
        }
    }

    private int themeIconRes() {
        String m = themeMode();
        if ("dark".equals(m)) return R.drawable.ic_moon;
        if ("light".equals(m)) return R.drawable.ic_sun;
        return R.drawable.ic_auto;
    }

    /**
     * v2.0: ganti tema TANPA recreate() — dulu recreate() menghancurkan
     * WebView + memuat ulang halaman (posisi chat bisa hilang), dan
     * tetap tidak membuat halaman jadi gelap di HP Wily (v1.9). Sekarang:
     * palet aplikasi diterapkan ulang di tempat (applyAppThemeInPlace),
     * lalu tema web diterapkan ke halaman yang SEDANG dimuat
     * (applyWebTheme: injeksi ulang + verifikasi + reload sekali bila
     * perlu). Ganti cepat berkali-kali aman: handler verifikasi selalu
     * dibatalkan dulu sebelum dijadwalkan ulang, reload dibatasi sekali
     * per URL, dan evaluateJavascript dibungkus try/catch.
     */
    private void cycleTheme() {
        String cur = themeMode();
        String next = "system".equals(cur) ? "dark"
                : "dark".equals(cur) ? "light" : "system";
        boolean wasDark = isDarkTheme();
        MainActivity.settingsPrefs(this)
                .edit().putString(MainActivity.KEY_THEME, next).apply();
        boolean nowDark = isDarkTheme();
        if (wasDark != nowDark) {
            // v2.1: nilai gelap berubah -> Activity HARUS recreate supaya
            // attachBaseContext membungkus config night baru dan WebView
            // membaca uiMode night yang benar (native darkening hanya
            // berlaku bila context melaporkan night). Login aman (cookie
            // disimpan dulu); URL + posisi halaman dipulihkan lewat
            // onSaveInstanceState/restoreWebViewState.
            saveCookies(profileId);
            recreate();
        } else {
            applyAppThemeInPlace();
            applyWebTheme();
        }
    }

    /** v2.0: terapkan palet tema baru ke SEMUA elemen chrome aplikasi
     *  TANPA recreate() — dipakai cycleTheme() + onResume (SYSTEM
     *  berubah saat dijeda). Drawable yang sama di-mutasi (setColor /
     *  setStroke) supaya tidak perlu membangun ulang view; item menu
     *  dibangun ulang (buildMenuItems) karena teks/ikonnya ikut tema;
     *  tampilan error diwarnai ulang di tempat (tombol MUAT ULANG /
     *  KEMBALI tetap memakai warna lama sampai error berikutnya —
     *  kosmetik, hanya saat tampilan error sedang tampil). WebView
     *  TIDAK disentuh di sini (temanya diurus applyWebTheme). */
    private void applyAppThemeInPlace() {
        resolveTheme();
        if (root != null) root.setBackgroundColor(BG);
        if (webView != null) webView.setBackgroundColor(BG);
        if (toolbarView != null) toolbarView.setBackgroundColor(TOOLBAR_BG);
        if (toolbarLineView != null) toolbarLineView.setBackgroundColor(GREEN_DARK);
        if (bottomBarView != null) bottomBarView.setBackgroundColor(TOOLBAR_BG);
        if (bottomLineView != null) bottomLineView.setBackgroundColor(GREEN_DARK);
        if (logoBgDrawable != null) {
            logoBgDrawable.setColor(0xFF0F2A1E);
            logoBgDrawable.setStroke(dp(2), GREEN);
        }
        if (themeBtnBgDrawable != null) {
            themeBtnBgDrawable.setColor(TOOLBAR_BG);
            themeBtnBgDrawable.setStroke(dp(2), GREEN);
        }
        if (menuBtnBgDrawable != null) {
            menuBtnBgDrawable.setColor(TOOLBAR_BG);
            menuBtnBgDrawable.setStroke(dp(2), GREEN);
        }
        if (bottomAvBgDrawable != null) {
            bottomAvBgDrawable.setColor(0xFF0F2A1E);
            bottomAvBgDrawable.setStroke(dp(2), GREEN);
        }
        if (menuBgDrawable != null) {
            menuBgDrawable.setColor(TOOLBAR_BG);
            menuBgDrawable.setStroke(dp(2), GREEN);
        }
        if (toolbarLogo != null) toolbarLogo.setTextColor(GREEN);
        if (toolbarTitle != null) toolbarTitle.setTextColor(TEXT);
        if (toolbarSub != null) toolbarSub.setTextColor(GREEN);
        if (bottomAvatar != null) bottomAvatar.setTextColor(GREEN);
        if (bottomStatus != null) bottomStatus.setTextColor(GREEN);
        if (errorView != null) {
            errorView.setBackgroundColor(BG);
            if (errorTitle != null) errorTitle.setTextColor(TEXT);
            if (errorReason != null) errorReason.setTextColor(MUTED);
        }
        // v2.3: overlay pindah akun ikut tema (dibangun sekali di onCreate).
        if (loadingOverlay != null) {
            loadingOverlay.setBackgroundColor(BG);
            if (loadingOverlayText != null) loadingOverlayText.setTextColor(TEXT);
        }
        updateThemeIcon();
        if (menuPanel != null) buildMenuItems();
        updateToolbar();
    }

    /**
     * v2.1: TERAPKAN TEMA KE HALAMAN WEB yang sedang dimuat (dipanggil
     * tiap onPageFinished + tiap ganti tema di browser + onResume).
     * SERIALISASI: webThemeSeq naik tiap panggilan; semua guard lama
     * dibatalkan dulu — JS gelap yang telat TIDAK BOLEH menimpa mode
     * terang yang baru (dan sebaliknya). MALAM:
     *  1. Native darkening (setForceDark API 29-32 / algorithmic
     *     darkening API 33+) — berlaku karena Activity melaporkan
     *     uiMode night sungguhan via attachBaseContext (v2.1).
     *  2. Cek state gelap (DARK_STATE_JS): bila '1' (native aktif) atau
     *     '2' (filter sudah terpasang) -> JANGAN injeksikan apa-apa.
     *     Bila '0' -> injeksikan DARK_MODE_JS sebagai fallback (jangan
     *     menumpuk invert di atas native darkening).
     *  3. Guard periodik 1 detik (darkGuardRunnable) menjaga gelap
     *     tetap menempel selama mode gelap.
     * SIANG: hapus filter/observer + guard terang 0,5/1,5 dtk yang
     * membersihkan filter gelap yang telat masuk. TIDAK ADA lagi reload
     * otomatis (penyebab race v2.0).
     */
    private void applyWebTheme() {
        if (webView == null) return;
        webThemeSeq++;
        final int seq = webThemeSeq;
        cancelDarkGuards();
        boolean dark = isDarkTheme();
        applyNativeDarkSetting(dark);
        if (dark) {
            checkDarkStateAndFix(seq);
            darkGuardHandler.postDelayed(darkGuardRunnable, 1000);
        } else {
            try {
                webView.evaluateJavascript(LIGHT_MODE_JS, null);
            } catch (Exception ignored) {
            }
            lightGuardHandler.postDelayed(lightGuardRunnable, 500);
            lightGuardHandler.postDelayed(lightGuardRunnable, 1500);
        }
    }

    /** Batalkan semua guard gelap/terang yang tertunda (dipanggil tiap
     *  applyWebTheme, onPageStarted, onPause, onDestroy). */
    private void cancelDarkGuards() {
        darkGuardHandler.removeCallbacks(darkGuardRunnable);
        lightGuardHandler.removeCallbacks(lightGuardRunnable);
    }

    /** Cek state gelap saat ini; bila '0' (tidak ada gelap yang terlihat)
     *  injeksikan DARK_MODE_JS sebagai fallback. Callback batal bila
     *  seq sudah berubah (tema diganti sesudah penjadwalan) atau tema
     *  sudah tidak gelap lagi. */
    private void checkDarkStateAndFix(final int seq) {
        if (webView == null) return;
        try {
            webView.evaluateJavascript(DARK_STATE_JS, new ValueCallback<String>() {
                @Override public void onReceiveValue(String value) {
                    if (webView == null || isFinishing() || isDestroyed()) return;
                    if (seq != webThemeSeq) return;
                    if (!isDarkTheme()) return;
                    String v = value == null ? "" : value.replace("\"", "").trim();
                    if ("0".equals(v)) {
                        try { webView.evaluateJavascript(DARK_MODE_JS, null); }
                        catch (Exception ignored) {}
                    }
                }
            });
        } catch (Exception ignored) {
        }
    }

    /** Native darkening WebView sesuai API perangkat. API 29-32:
     *  setForceDark (deprecated tapi masih jalan); API 33+:
     *  setAlgorithmicDarkeningAllowed (setForceDark diabaikan di
     *  Android 13+). Berlaku sejak AWAL load halaman — ganti di tengah
     *  halaman ditangani v2.1 dengan recreate() (config night baru) +
     *  injeksi CSS sebagai fallback (DARK_MODE_JS + guard periodik). */
    private void applyNativeDarkSetting(boolean dark) {
        if (webView == null) return;
        try {
            WebSettings s = webView.getSettings();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                s.setAlgorithmicDarkeningAllowed(dark);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                s.setForceDark(dark
                        ? WebSettings.FORCE_DARK_ON : WebSettings.FORCE_DARK_OFF);
            }
        } catch (Exception ignored) {
            // Perangkat/WebView lama tanpa API ini — injeksi CSS saja.
        }
    }

    private void updateThemeIcon() {
        updateThemeMenuItem();
        // v1.9: ikon tombol tema di toolbar ikut mode aktif.
        if (toolbarThemeBtn != null) {
            toolbarThemeBtn.setImageResource(themeIconRes());
            toolbarThemeBtn.setColorFilter(GREEN);
            toolbarThemeBtn.setContentDescription("Tema: " + themeMode());
        }
    }

    private void updateThemeMenuItem() {
        if (menuThemeIcon != null) {
            menuThemeIcon.setImageResource(themeIconRes());
            menuThemeIcon.setColorFilter(GREEN);
        }
        if (menuThemeText != null) {
            menuThemeText.setText("Tema: " + themeModeLabel());
        }
    }

    private String themeModeLabel() {
        String m = themeMode();
        if ("dark".equals(m)) return "Malam";
        if ("light".equals(m)) return "Siang";
        return "System";
    }

    private android.graphics.drawable.Drawable icon(int resId, int tint) {
        android.graphics.drawable.Drawable d = getResources().getDrawable(resId);
        d = d.mutate();
        d.setTint(tint);
        d.setBounds(0, 0, dp(20), dp(20));
        return d;
    }

    private android.graphics.drawable.Drawable iconSmall(int resId, int tint) {
        android.graphics.drawable.Drawable d = getResources().getDrawable(resId);
        d = d.mutate();
        d.setTint(tint);
        d.setBounds(0, 0, dp(16), dp(16));
        return d;
    }

    private void updateToolbar() {
        updateThemeIcon();
        if (toolbarLogo != null) toolbarLogo.setText("M" + profileId);
        // v1.8: logo toolbar = foto avatar bila sudah login dan file avatar
        // ada, logo "M" bila belum login / tidak ada avatar.
        refreshToolbarAvatar();
        // v2.3: penanda profil AKTIF di toolbar — nama + "  (aktif)" hijau
        // (profil yang tampil di browser ini adalah yang sedang dipakai).
        // Titik hijau di sudut avatar (toolbarActiveDot) selalu tampil.
        if (toolbarTitle != null) {
            String full = profileName + "  (aktif)";
            android.text.SpannableString ss =
                    new android.text.SpannableString(full);
            ss.setSpan(new android.text.style.ForegroundColorSpan(GREEN),
                    profileName.length(), full.length(),
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            toolbarTitle.setText(ss);
        }
        if (toolbarActiveDot != null) toolbarActiveDot.setVisibility(View.VISIBLE);
        // v1.5: MODE HP/PC dihapus — WebView selalu mode HP.
        if (toolbarSub != null) {
            toolbarSub.setText("M" + profileId + "  •  muse.ai");
        }
        if (bottomStatus != null) {
            // v1.7: saat halaman GAGAL dimuat, JANGAN klaim sesi tersimpan /
            // login — status jadi TIDAK ADA KONEKSI (flag login sesi lama
            // tidak membuat aplikasi mengklaim sedang login).
            if (pageLoadFailed) {
                bottomStatus.setText("M" + profileId + "  •  muse.ai  •  TIDAK ADA KONEKSI");
                bottomStatus.setCompoundDrawablesWithIntrinsicBounds(
                        iconSmall(R.drawable.ic_refresh, GREEN), null, null, null);
                bottomStatus.setCompoundDrawablePadding(dp(6));
            } else {
                String stored = prefs(profileId).getString(MainActivity.KEY_COOKIES, "");
                boolean confirmed = prefs(profileId).getBoolean(
                        MainActivity.KEY_LOGIN_CONFIRMED, false);
                // v1.5: login = flag halaman DAN cookie penanda login bernilai token.
                int c = LoginStatus.isProfileLoggedIn(stored, confirmed)
                        ? LoginStatus.authCookieCount(stored) : 0;
                bottomStatus.setText("M" + profileId + "  •  muse.ai  •  "
                        + (c > 0 ? "SESI TERSIMPAN (" + c + ")" : "BELUM LOGIN"));
                bottomStatus.setCompoundDrawablesWithIntrinsicBounds(
                        iconSmall(c > 0 ? R.drawable.ic_check : R.drawable.ic_circle, GREEN),
                        null, null, null);
                bottomStatus.setCompoundDrawablePadding(dp(6));
            }
        }
        // v1.6: avatar ikut status login terbaru (dipanggil juga
        // dari checkPageLoginStatus setiap kali flag berubah).
        // v1.9: HANYA avatar — uptime sudah dihapus dari bar bawah.
        updateBottomAvatar();
    }

    /** v1.6: avatar profil di bar status bawah.
     *  Hanya tampil saat profil SUDAH LOGIN (flag halaman DAN cookie
     *  token, sinyal yang sama dengan status kartu). Saat BELUM login
     *  GONE — bar bawah tetap "M<n> • muse.ai • BELUM LOGIN".
     *  v1.7: saat halaman GAGAL dimuat (pageLoadFailed) avatar JUGA
     *  GONE — aplikasi tidak boleh mengklaim login saat halaman tidak
     *  termuat sama sekali.
     *  v1.9: uptime "LOGIN HH:MM:SS" DIHAPUS dari bar ini (permintaan
     *  Wily) — uptime hanya tampil di kartu profil halaman awal.
     *  Bar bawah kini hanya: avatar + "M<n> • muse.ai • SESI TERSIMPAN
     *  (n)" saat sukses, atau "... • TIDAK ADA KONEKSI" saat gagal. */
    private void updateBottomAvatar() {
        if (bottomAvatar == null) return;
        if (pageLoadFailed) {
            bottomAvatar.setVisibility(View.GONE);
            if (bottomAvatarImg != null) {
                bottomAvatarImg.setImageBitmap(null);
                bottomAvatarImg.setVisibility(View.GONE);
            }
            return;
        }
        boolean logged = LoginStatus.isProfileLoggedIn(
                prefs(profileId).getString(MainActivity.KEY_COOKIES, ""),
                prefs(profileId).getBoolean(MainActivity.KEY_LOGIN_CONFIRMED, false));
        if (!logged) {
            bottomAvatar.setVisibility(View.GONE);
            if (bottomAvatarImg != null) {
                bottomAvatarImg.setImageBitmap(null);
                bottomAvatarImg.setVisibility(View.GONE);
            }
            return;
        }
        // v1.8: foto avatar bila ada, kotak "M<n>" bila tidak ada.
        Bitmap bmp = getCachedAvatarBitmap(profileId);
        if (bmp != null && bottomAvatarImg != null) {
            bottomAvatarImg.setImageBitmap(bmp);
            bottomAvatarImg.setVisibility(View.VISIBLE);
            bottomAvatar.setVisibility(View.GONE);
        } else {
            if (bottomAvatarImg != null) {
                bottomAvatarImg.setImageBitmap(null);
                bottomAvatarImg.setVisibility(View.GONE);
            }
            bottomAvatar.setText("M" + profileId);
            bottomAvatar.setVisibility(View.VISIBLE);
        }
    }

    /** v1.8: pilih foto avatar atau logo "M" untuk toolbar. */
    private void refreshToolbarAvatar() {
        if (toolbarLogo == null || toolbarLogoImg == null) return;
        boolean logged = LoginStatus.isProfileLoggedIn(
                prefs(profileId).getString(MainActivity.KEY_COOKIES, ""),
                prefs(profileId).getBoolean(MainActivity.KEY_LOGIN_CONFIRMED, false));
        Bitmap bmp = null;
        if (logged && !pageLoadFailed) bmp = getCachedAvatarBitmap(profileId);
        if (bmp != null) {
            toolbarLogoImg.setImageBitmap(bmp);
            toolbarLogoImg.setVisibility(View.VISIBLE);
            toolbarLogo.setVisibility(View.GONE);
        } else {
            toolbarLogoImg.setImageBitmap(null);
            toolbarLogoImg.setVisibility(View.GONE);
            toolbarLogo.setVisibility(View.VISIBLE);
        }
    }

    /**
     * v1.8: bitmap avatar dari file lokal, di-cache berdasarkan profil +
     * waktu modifikasi file. Avatar dibaca tiap update toolbar, jadi
     * decode PNG tiap kali akan boros — cache ini membuat decode hanya
     * terjadi sekali sampai file avatar berubah (diunduh ulang / dihapus).
     * Bitmap lama TIDAK di-recycle di sini: ImageView masih bisa
     * menampilkannya, dan GC yang membebaskannya (file <= 128px, kecil).
     */
    private Bitmap getCachedAvatarBitmap(int pid) {
        java.io.File f = ProfileAvatar.avatarFile(this, pid);
        long mod = (f.exists() && f.length() > 0) ? f.lastModified() : -1;
        if (cachedAvatarBitmap != null && cachedAvatarPid == pid && cachedAvatarMod == mod) {
            return cachedAvatarBitmap;
        }
        cachedAvatarBitmap = null;
        cachedAvatarPid = -1;
        cachedAvatarMod = -1;
        if (mod < 0) return null;
        Bitmap bmp = ProfileAvatar.loadAvatar(this, pid);
        if (bmp != null) {
            cachedAvatarBitmap = bmp;
            cachedAvatarPid = pid;
            cachedAvatarMod = mod;
        }
        return bmp;
    }

    /** Buang cache bitmap avatar (dipanggil saat avatar dihapus / profil
     *  diganti, supaya tampilan berikutnya membaca file yang baru). */
    private void invalidateAvatarCache() {
        cachedAvatarBitmap = null;
        cachedAvatarPid = -1;
        cachedAvatarMod = -1;
    }

    private void setupWebView() {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        // v2.9: file chooser butuh akses file + konten (Uri content://
        // dari picker sistem + provider kamera sendiri). Dulu
        // setAllowFileAccess(false) — file:// memang tidak dipakai lagi,
        // tapi akses file diaktifkan supaya WebView tidak menolak Uri
        // dari picker. setCacheMode LOAD_DEFAULT: muatan ulang memakai
        // cache (halaman tidak dimuat dingin tiap buka/ganti — itulah
        // salah satu penyebab "berat" di v2.8: cache dihapus tiap buka).
        // setMediaPlaybackRequiresUserGesture(false): audio panggilan
        // boleh jalan tanpa ketukan dulu. setRenderPriority(HIGH):
        // render diutamakan (deprecated tapi masih ada di API 34).
        s.setAllowFileAccess(false); // v3.19: file:// tidak dipakai
        s.setAllowContentAccess(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setMediaPlaybackRequiresUserGesture(false);
        // v3.21: zoom teks tetap 100 — skala font sistem yang besar
        // tidak boleh mendorong ikon header muse.ai (telepon,
        // hadiah) keluar layar / menu "+" kepotong.
        s.setTextZoom(100);
        try {
            s.setRenderPriority(WebSettings.RenderPriority.HIGH);
        } catch (Exception ignored) {
            // WebView lama tanpa API ini — abaikan.
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        }
        // v2.0: native darkening (forceDark API 29-32 / algorithmic
        // darkening API 33+) — diterapkan SEBELUM load pertama supaya
        // berlaku sejak awal. Injeksi CSS + verifikasi menyusul di
        // onPageFinished (applyWebTheme).
        applyNativeDarkSetting(isDarkTheme());
        defaultUa = s.getUserAgentString();
        // v3.3 (BUG tombol telepon tidak muncul): UA bawaan WebView
        // mengandung "; wv" + "Version/4.0" — muse.ai bisa mendeteksi
        // WebView in-app dan menyembunyikan UI panggilan suara (akun
        // yang sama menampilkannya di web resmi). Pakai UA Chrome
        // mobile biasa (tanpa penanda WebView) untuk SEMUA WebView
        // aplikasi — ini hanya string UA, bukan bypass.
        chromeUa = ProfileStats.chromeUserAgent(defaultUa);
        s.setUserAgentString(chromeUa);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            cm.setAcceptThirdPartyCookies(webView, true);
        }

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                // v3.20 (laporan Wily 28 Des 2026: "terpental ke
                // browser"): http/https SELALU tetap di panel —
                // kebijakan v3.19 yang melempar tautan eksternal ke
                // browser sistem DIBALIK. Hanya skema non-web
                // (tel:/mailto:/intent:/market: dll.) yang keluar.
                if (NavPolicy.staysInPanel(url)) return false;
                try {
                    Intent ext = new Intent(Intent.ACTION_VIEW,
                            android.net.Uri.parse(url));
                    startActivity(ext);
                    return true;
                } catch (Exception ignored) {
                    return true; // skema tak dikenal: jangan muat di panel
                }
            }

            @Override
            public boolean onRenderProcessGone(WebView view,
                    android.webkit.RenderProcessGoneDetail detail) {
                // v3.19: renderer mati tidak boleh membunuh aplikasi;
                // buat ulang activity (login aman di cookie).
                try {
                    Toast.makeText(BrowserActivity.this,
                            "Panel crash — dimuat ulang. Login aman.",
                            Toast.LENGTH_LONG).show();
                } catch (Exception ignored) {}
                recreate();
                return true;
            }

            /** v3.4: auth proxy HTTP. Bila profil ini memakai node HTTP
             *  dengan user/pass, WebView meminta kredensial ke proxy —
             *  jawab dari node yang sama (TANPA toast/prompt: kredensial
             *  sudah dimasukkan pengguna di halaman Proxy). Host lain
             *  (bukan host node) TIDAK dijawab (biarkan batal) supaya
             *  kredensial proxy tidak bocor ke server sembarangan.
             *  SOCKS5 + auth TIDAK didukung WebView (lihat
             *  ProxyStore.isSocksAuthUnsupported) — tantangan auth
             *  SOCKS tidak akan sampai ke sini. */
            @Override
            public void onReceivedHttpAuthRequest(WebView view,
                    android.webkit.HttpAuthHandler handler, String host,
                    String realm) {
                ProxyStore.Node n = ProxyApply.effectiveNode(
                        BrowserActivity.this, profileId);
                if (n != null && ProxyStore.TYPE_HTTP.equals(n.type)
                        && n.user != null && !n.user.isEmpty()
                        && n.host != null
                        && n.host.trim().equalsIgnoreCase(host)) {
                    handler.proceed(n.user, n.pass == null ? "" : n.pass);
                } else {
                    handler.cancel();
                }
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                // Navigasi baru dimulai: reset flag gagal + sembunyikan
                // tampilan error (kalau load baru ini gagal lagi, error
                // akan ditampilkan ulang oleh onReceivedError).
                pageLoadFailed = false;
                hideErrorView();
                // v2.9: tampilkan overlay loading sejak MULAI muat (bukan
                // layar hitam kosong / halaman setengah render) — kecuali
                // sedang pindah akun (overlay "Beralih ke..." sudah tampil,
                // jangan timpa teksnya).
                if (loadingOverlay == null
                        || loadingOverlay.getVisibility() != View.VISIBLE) {
                    showLoadingOverlay("Memuat muse.ai...");
                }
                // v2.3: load baru = kesempatan reload error baru (sekali).
                pageLoadSeq++;
                appErrorReloadedThisLoad = false;
                appErrorHandler.removeCallbacks(appErrorCheckRunnable);
                // v1.9: batalkan retry avatar halaman sebelumnya.
                avatarRetryHandler.removeCallbacks(avatarRetryRunnable);
                // v2.1: batalkan guard gelap/terang + retry token halaman
                // sebelumnya (guard dinyalakan lagi oleh applyWebTheme
                // di onPageFinished; TIDAK ADA lagi reload otomatis).
                cancelDarkGuards();
                tokenRetryHandler.removeCallbacks(tokenRetryRunnable);
                updateToolbar();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                // v1.7: onPageFinished TETAP dipanggil walau load gagal —
                // jadi kalau flag gagal menyala, JANGAN anggap load ini
                // sukses (jangan simpan URL/cookie, jangan cek status login).
                if (pageLoadFailed) return;
                if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                    loadRetryCount = 0; // load sukses — reset hitungan retry.
                    boolean museUrl = OpenLinkActivity.isMuseAiUrl(url);
                    // v2.9: halaman selesai dimuat BELUM berarti konten
                    // terlihat (SPA masih me-render) — overlay TIDAK
                    // langsung turun; polling RENDER_CHECK_JS yang
                    // menurunkannya bila konten benar-benar ter-render
                    // (batas 10 detik, lalu turun paksa). Dulu
                    // hideLoadingOverlay() langsung di sini — itulah yang
                    // membiarkan layar hitam setengah panel terlihat.
                    startRenderPoll();
                    if (museUrl) {
                        prefs(profileId).edit()
                                .putString(MainActivity.KEY_LAST_URL, url)
                                .putLong(MainActivity.KEY_LAST_OPENED, System.currentTimeMillis())
                                .apply();
                    }
                    saveCookies(profileId);
                    // v2.3: SPA muse.ai bisa menabrak error boundary
                    // "Kesalahan Aplikasi" sesudah load (bukti HP Wily) —
                    // cek sekarang + tunda 1,5 dtk (render SPA bisa telat),
                    // reload OTOMATIS SEKALI bila ketemu.
                    checkAppErrorNow();
                    scheduleAppErrorCheck();
                    // v2.0: tema web diterapkan ulang tiap halaman selesai
                    // dimuat (gelap/terang + guard periodik v2.1).
                    applyWebTheme();
                    // v2.0: ikon situs Muse (diunduh sekali bila belum ada).
                    fetchMuseIcon();
                    checkPageLoginStatus();
                    // v3.17: cek login diulang 1,5 + 4 dtk (render
                    // SPA/cookie sesi bisa telat) + periodik 3 dtk
                    // selama panel di depan (login SPA tanpa load
                    // penuh tetap membalik bacaan secara realtime).
                    scheduleLoginCheckRetries();
                    startLoginPeriodicCheck();
                    // v2.0: token gratis — pindai sekali sesudah load bila
                    // sudah login (menurut status tersimpan), + retry 3 dtk
                    // (indikator pemakaian bisa muncul belakangan di SPA),
                    // + pindai periodik 5 dtk (v2.1) selama browser terbuka.
                    if (LoginStatus.isProfileLoggedIn(
                            prefs(profileId).getString(MainActivity.KEY_COOKIES, ""),
                            prefs(profileId).getBoolean(MainActivity.KEY_LOGIN_CONFIRMED, false))) {
                        fetchTokenUsage();
                        tokenRetryHandler.removeCallbacks(tokenRetryRunnable);
                        tokenRetryHandler.postDelayed(tokenRetryRunnable, 3000);
                        startTokenPeriodicScan();
                    }
                    // v1.9: avatar bisa lazy-load — pindai ulang 1/3/5
                    // detik sesudah load bila belum ketemu.
                    scheduleAvatarRetries();
                }
            }

            // v1.7: error load frame utama (API 23+). Sub-frame diabaikan
            // (isForMainFrame) supaya iklan/iframe gagal tidak memicu error.
            @Override
            @android.annotation.TargetApi(Build.VERSION_CODES.M)
            public void onReceivedError(WebView view, WebResourceRequest request,
                                        WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (request == null || !request.isForMainFrame()) return;
                int code = (error == null) ? -1 : error.getErrorCode();
                handleLoadError(code);
            }

            // v1.7: error load frame utama di API 21-22 (callback lama ini
            // hanya dipanggil untuk frame utama).
            @Override
            @SuppressWarnings("deprecation")
            public void onReceivedError(WebView view, int errorCode,
                                        String description, String failingUrl) {
                super.onReceivedError(view, errorCode, description, failingUrl);
                handleLoadError(errorCode);
            }

            // v1.7: error HTTP frame utama (mis. 404/500/502) — tampilkan
            // error rapi juga (tanpa retry otomatis, ini salah server).
            @Override
            @android.annotation.TargetApi(Build.VERSION_CODES.M)
            public void onReceivedHttpError(WebView view, WebResourceRequest request,
                                            android.webkit.WebResourceResponse errorResponse) {
                super.onReceivedHttpError(view, request, errorResponse);
                if (request == null || !request.isForMainFrame()) return;
                int code = (errorResponse == null) ? 0 : errorResponse.getStatusCode();
                pageLoadFailed = true;
                retryHandler.removeCallbacks(retryRunnable);
                updateToolbar();
                showError("GAGAL MEMUAT",
                        "muse.ai tidak dapat dimuat (server mengembalikan error "
                                + code + "). Coba lagi.");
            }
        });
        // v2.9: WebChromeClient KUSTOM — dulu `new WebChromeClient()`
        // polos: <input type=file> (menu "+" Kamera/Foto/Video/File)
        // dan panggilan suara/video TIDAK BISA jalan sama sekali
        // (bukti HP Wily 4 Des 2026 ~13:46 WIB). Sekarang:
        // onShowFileChooser (chooser galeri + kamera) dan
        // onPermissionRequest (grant mic/kamera bila izin Android ada).
        webView.setWebChromeClient(new WebChromeClient() {

            /**
             * v2.9: FILE CHOOSER — dipanggil WebView saat halaman meminta
             * <input type=file> (menu "+" muse.ai: Kamera/Foto/Video/
             * File). Membangun chooser gabungan: galeri/foto/video/file
             * lewat ACTION_GET_CONTENT (tipe dari acceptTypes halaman;
             * MODE_OPEN_MULTIPLE -> boleh pilih banyak) + intent kamera
             * (foto dan/atau video, bila accept types mengizinkan dan
             * izin CAMERA ada). Callback HARUS dipanggil tepat satu kali
             * — lihat onActivityResult. Bila izin kamera belum ada,
             * chooser DITANGGUHKAN (params disimpan) sampai pengguna
             * menjawab dialog izin — callback tetap pending.
             */
            @Override
            public boolean onShowFileChooser(WebView view,
                                             ValueCallback<Uri[]> callback,
                                             WebChromeClient.FileChooserParams params) {
                if (fileChooserCallback != null) {
                    // Chooser lama yang belum dijawab — jawab batal dulu
                    // supaya callback tidak pernah menggantung dua kali.
                    fileChooserCallback.onReceiveValue(null);
                }
                fileChooserCallback = callback;
                String[] accept = params == null
                        ? new String[0] : params.getAcceptTypes();
                boolean multiple = params != null
                        && params.getMode()
                        == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE;
                boolean capture = params != null
                        && params.isCaptureEnabled();
                // v3.21: izin kamera hanya menggerbangi input
                // CAPTURE ("Kamera" di menu "+"). Foto/Video/File
                // dari galeri tidak butuh izin kamera — dulu
                // ketiganya ikut tertahan dialog izin sehingga
                // menu "+" terasa tidak jalan (laporan Wily
                // 29 Des 2026).
                if (capture && !hasCameraPermission()) {
                    pendingChooserParams = params;
                    // v3.0: JANGAN langsung minta izin tanpa penjelasan
                    // (itulah yang kemungkinan ditolak Wily) — tampilkan
                    // dulu penjelasan singkat, baru minta izin; chooser
                    // tetap ditangguhkan sampai jawabannya datang.
                    requestMediaPermissionsForAction();
                    return true; // callback pending — dijawab sesudah izin
                }
                launchFileChooser(accept, multiple, capture);
                return true;
            }

            /**
             * v2.9: IZIN PANGGILAN — dipanggil WebView saat halaman
             * meminta mic/kamera (ikon telepon / panggilan video muse.ai).
             * Grant HANYA resource yang izin Android-nya sudah diberikan
             * (lihat FileChooserHelper.grantedWebResources); resource
             * lain (MIDI, protected media id) TIDAK PERNAH diberikan.
             * Bila izin Android belum ada, minta dulu dan TANGGUHKAN
             * keputusan sampai onRequestPermissionsResult — jangan
             * langsung deny (panggilan tidak akan pernah jalan).
             */
            @Override
            public void onPermissionRequest(
                    final android.webkit.PermissionRequest request) {
                if (request == null) return;
                // v3.19: mic/kamera HANYA untuk origin muse.ai.
                try {
                    String origin = String.valueOf(request.getOrigin());
                    if (!OpenLinkActivity.isMuseAiUrl(origin)) {
                        request.deny();
                        return;
                    }
                } catch (Exception ignored) {
                    try { request.deny(); } catch (Exception ignored2) {}
                    return;
                }
                String[] resources = request.getResources();
                if (resources == null || resources.length == 0) {
                    try {
                        request.deny();
                    } catch (Exception ignored) {
                    }
                    return;
                }
                boolean audioOk = hasRecordAudioPermission();
                boolean videoOk = hasCameraPermission();
                String[] grant = FileChooserHelper.grantedWebResources(
                        resources, audioOk, videoOk);
                if (!FileChooserHelper.needsAndroidPermission(
                        resources, audioOk, videoOk)) {
                    try {
                        if (grant.length > 0) request.grant(grant);
                        else request.deny();
                    } catch (Exception ignored) {
                    }
                    return;
                }
                if (pendingPermissionRequest != null) {
                    try {
                        pendingPermissionRequest.deny();
                    } catch (Exception ignored) {
                    }
                }
                pendingPermissionRequest = request;
                // v3.0: izin belum ada — JANGAN langsung minta tanpa
                // penjelasan. Tampilkan dulu penjelasan singkat, baru
                // minta izin; keputusan web DITANGGUHKAN sampai
                // onRequestPermissionsResult. Bila izin sudah ditolak
                // permanen, requestMediaPermissionsForAction menjawab
                // pending sekarang + menawarkan "Buka Pengaturan".
                requestMediaPermissionsForAction();
            }
        });
    }

    // ---------- File chooser + izin media (v2.9) ----------

    private boolean hasCameraPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true;
        return checkSelfPermission(Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasRecordAudioPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true;
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * v3.0 (MIKROFON tidak jalan): minta izin runtime CAMERA +
     * RECORD_AUDIO yang belum diberikan — TAPI JANGAN minta izin yang
     * sudah ditolak PERMANEN ("jangan tanya lagi"): sistem tidak akan
     * menampilkan dialognya lagi, dan memintanya berulang tiap buka
     * browser hanya menghasilkan toast yang sama. Kembalikan true bila
     * requestPermissions benar-benar dipanggil (jawabannya datang
     * lewat onRequestPermissionsResult), false bila tidak ada yang
     * bisa diminta. Dipanggil saat browser dibuka (onCreate, diam-diam)
     * dan sesudah penjelasan (requestMediaPermissionsForAction).
     * Flag KEY_MEDIA_PERM_ASKED dicatat sesudah permintaan pertama
     * supaya "belum pernah ditanya" bisa dibedakan dari "ditolak
     * permanen" (lihat FileChooserHelper.shouldOfferSettings).
     */
    private boolean requestMediaPermissions() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false;
        ArrayList<String> missing = new ArrayList<String>();
        if (FileChooserHelper.shouldRequestAgain(mediaPermAsked(),
                shouldShowRequestPermissionRationale(Manifest.permission.CAMERA),
                hasCameraPermission())) {
            missing.add(Manifest.permission.CAMERA);
        }
        if (FileChooserHelper.shouldRequestAgain(mediaPermAsked(),
                shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO),
                hasRecordAudioPermission())) {
            missing.add(Manifest.permission.RECORD_AUDIO);
        }
        if (missing.isEmpty()) return false;
        markMediaPermAsked();
        try {
            requestPermissions(missing.toArray(new String[0]),
                    REQ_MEDIA_PERMISSIONS);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    /** True bila izin runtime ini sudah pernah diminta (flag v3.0). */
    private boolean mediaPermAsked() {
        return MainActivity.settingsPrefs(this)
                .getBoolean(MainActivity.KEY_MEDIA_PERM_ASKED, false);
    }

    /** Catat bahwa izin media sudah pernah diminta (sekali saja). */
    private void markMediaPermAsked() {
        MainActivity.settingsPrefs(this)
                .edit().putBoolean(MainActivity.KEY_MEDIA_PERM_ASKED, true).apply();
    }

    /** True bila izin ini ditolak PERMANEN (pernah ditanya + tidak
     *  diberikan + sistem tidak lagi menampilkan dialognya). */
    private boolean isMediaPermanentlyDenied(String perm) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false;
        return FileChooserHelper.shouldOfferSettings(mediaPermAsked(),
                shouldShowRequestPermissionRationale(perm),
                checkSelfPermission(perm)
                        == PackageManager.PERMISSION_GRANTED);
    }

    /**
     * v3.0: minta izin media SAAT DIPAKAI (chooser kamera / panggilan /
     * tombol mic) — tampilkan DULU penjelasan singkat (dialog), baru
     * minta izin sistem; keputusan web DITANGGUHKAN sampai
     * onRequestPermissionsResult. Bila tidak ada lagi yang bisa
     * diminta (semua yang kurang sudah ditolak permanen), jawab
     * pending SEKARANG dengan yang sudah diberikan + tawarkan
     * "Buka Pengaturan" — jangan menggantung callback WebView.
     * "Izinkan" di dialog -> requestMediaPermissions(); "Nanti" /
     * tutup dialog -> jawab pending dengan penolakan (panggilan tidak
     * jalan, tapi aplikasi tetap jalan).
     */
    private void requestMediaPermissionsForAction() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            resolvePendingMediaDenied();
            return;
        }
        if (pendingPermissionRequest == null && pendingChooserParams == null) return;
        // v3.0: hanya izin yang RELEVAN dengan aksi ini yang dihitung
        // (panggilan suara -> RECORD_AUDIO; panggilan video -> CAMERA;
        // chooser kamera -> CAMERA). Bila tidak ada satu pun yang masih
        // bisa diminta (sudah ditolak permanen), jawab pending sekarang.
        boolean needAudio = false;
        boolean needCamera = false;
        if (pendingPermissionRequest != null) {
            String[] res = pendingPermissionRequest.getResources();
            if (res != null) {
                for (int i = 0; i < res.length; i++) {
                    if ("android.webkit.resource.AUDIO_CAPTURE".equals(res[i])) {
                        needAudio = true;
                    } else if ("android.webkit.resource.VIDEO_CAPTURE".equals(res[i])) {
                        needCamera = true;
                    }
                }
            }
        }
        if (pendingChooserParams != null) needCamera = true;
        boolean anyRequestable = (needAudio && FileChooserHelper.shouldRequestAgain(
                mediaPermAsked(),
                shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO),
                hasRecordAudioPermission()))
                || (needCamera && FileChooserHelper.shouldRequestAgain(
                mediaPermAsked(),
                shouldShowRequestPermissionRationale(Manifest.permission.CAMERA),
                hasCameraPermission()));
        if (!anyRequestable) {
            resolvePendingMediaDenied();
            showMediaSettingsDialog();
            return;
        }
        try {
            AlertDialog dlg = new AlertDialog.Builder(this)
                    .setTitle("Izin Mikrofon & Kamera")
                    .setMessage("Muse Multi butuh izin Mikrofon untuk "
                            + "panggilan & pesan suara, dan Kamera untuk "
                            + "panggilan video & foto. Izinkan supaya "
                            + "fitur ini bisa dipakai seperti di aplikasi "
                            + "Muse resmi.")
                    .setPositiveButton("Izinkan",
                            new android.content.DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(
                                        android.content.DialogInterface d, int which) {
                                    if (!requestMediaPermissions()) {
                                        resolvePendingMediaDenied();
                                    }
                                }
                            })
                    .setNegativeButton("Nanti",
                            new android.content.DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(
                                        android.content.DialogInterface d, int which) {
                                    resolvePendingMediaDenied();
                                }
                            })
                    .setOnCancelListener(
                            new android.content.DialogInterface.OnCancelListener() {
                                @Override
                                public void onCancel(android.content.DialogInterface d) {
                                    resolvePendingMediaDenied();
                                }
                            })
                    .create();
            dlg.show();
        } catch (Exception ignored) {
            if (!requestMediaPermissions()) resolvePendingMediaDenied();
        }
    }

    /**
     * v3.0: jawab pending media SEKARANG dengan yang sudah diberikan
     * (tanpa menunggu izin baru): permintaan panggilan di-grant
     * sebisanya / ditolak bila tidak ada yang bisa diberikan; chooser
     * diluncurkan tanpa kamera (galeri/file tetap jalan). Dipakai bila
     * pengguna menekan "Nanti", menutup dialog penjelasan, atau izin
     * sudah ditolak permanen.
     */
    private void resolvePendingMediaDenied() {
        if (pendingPermissionRequest != null) {
            android.webkit.PermissionRequest req = pendingPermissionRequest;
            pendingPermissionRequest = null;
            if (!isFinishing() && !isDestroyed()) {
                String[] grant = FileChooserHelper.grantedWebResources(
                        req.getResources(), hasRecordAudioPermission(),
                        hasCameraPermission());
                try {
                    if (grant.length > 0) req.grant(grant);
                    else req.deny();
                } catch (Exception ignored) {
                }
            }
        }
        if (pendingChooserParams != null) {
            WebChromeClient.FileChooserParams params = pendingChooserParams;
            pendingChooserParams = null;
            if (isFinishing() || isDestroyed()) {
                if (fileChooserCallback != null) {
                    fileChooserCallback.onReceiveValue(null);
                    fileChooserCallback = null;
                }
            } else {
                String[] accept = params.getAcceptTypes();
                boolean multiple = params.getMode()
                        == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE;
                launchFileChooser(accept, multiple,
                        params.isCaptureEnabled());
                Toast.makeText(this,
                        "Izin kamera belum diberikan — pilih dari galeri/file.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    /**
     * v3.0: dialog "Buka Pengaturan" — hanya bila izin media DITOLAK
     * PERMANEN (sudah pernah ditanya + "jangan tanya lagi"): dialog
     * sistem tidak akan muncul lagi, satu-satunya jalan adalah halaman
     * Pengaturan aplikasi. Ditampilkan MAKSIMAL sekali per sesi
     * browser (mediaSettingsDialogShown) supaya tidak spam tiap
     * ketukan mic/panggilan.
     */
    private void showMediaSettingsDialog() {
        if (mediaSettingsDialogShown) return;
        if (isFinishing() || isDestroyed()) return;
        mediaSettingsDialogShown = true;
        try {
            AlertDialog dlg = new AlertDialog.Builder(this)
                    .setTitle("Izin Mikrofon Dimatikan")
                    .setMessage("Izin Mikrofon (dan Kamera) untuk Muse Multi "
                            + "dimatikan permanen, jadi panggilan & pesan "
                            + "suara tidak bisa dipakai. Aktifkan lagi di "
                            + "Pengaturan aplikasi.")
                    .setPositiveButton("Buka Pengaturan",
                            new android.content.DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(
                                        android.content.DialogInterface d, int which) {
                                    try {
                                        Intent it = new Intent(
                                                android.provider.Settings
                                                        .ACTION_APPLICATION_DETAILS_SETTINGS);
                                        it.setData(Uri.parse("package:"
                                                + getPackageName()));
                                        startActivity(it);
                                    } catch (Exception ignored) {
                                    }
                                }
                            })
                    .setNegativeButton("Nanti", null)
                    .create();
            dlg.show();
        } catch (Exception ignored) {
        }
    }

    /**
     * Luncurkan chooser file: ACTION_GET_CONTENT (tipe dari acceptTypes
     * halaman; "*\/*" bila kosong/lebih dari satu + EXTRA_MIME_TYPES)
     * + intent kamera (foto dan/atau video) sebagai EXTRA_INITIAL_INTENTS.
     * File kamera dibuat dulu di cacheDir/muse-uploads dan dibagikan
     * lewat MuseFileProvider (content://) — file:// dilarang API 24+.
     */
    private void launchFileChooser(String[] acceptTypes, boolean multiple,
            boolean captureEnabled) {
        String[] mimes = FileChooserHelper.mimeTypesForAccept(acceptTypes);
        Intent content = new Intent(Intent.ACTION_GET_CONTENT);
        content.addCategory(Intent.CATEGORY_OPENABLE);
        if (mimes.length == 1) {
            content.setType(mimes[0]);
        } else {
            content.setType("*/*");
            if (mimes.length > 1) {
                content.putExtra(Intent.EXTRA_MIME_TYPES, mimes);
            }
        }
        if (multiple) content.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);

        ArrayList<Intent> extra = new ArrayList<Intent>();
        cameraPhotoUri = null;
        cameraPhotoFile = null;
        cameraVideoUri = null;
        cameraVideoFile = null;
        if (hasCameraPermission()) {
            if (FileChooserHelper.wantsImage(acceptTypes)) {
                try {
                    File photo = MuseFileProvider.newUploadFile(
                            this, "foto", ".jpg");
                    Uri uri = MuseFileProvider.uriForFile(this, photo);
                    Intent cam = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                    cam.putExtra(MediaStore.EXTRA_OUTPUT, uri);
                    cam.setClipData(ClipData.newUri(
                            getContentResolver(), "Foto", uri));
                    cam.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    cameraPhotoUri = uri;
                    cameraPhotoFile = photo;
                    grantCameraUri(cam, uri);
                    extra.add(cam);
                } catch (Exception ignored) {
                }
            }
            if (FileChooserHelper.wantsVideo(acceptTypes)) {
                try {
                    File video = MuseFileProvider.newUploadFile(
                            this, "video", ".mp4");
                    Uri uri = MuseFileProvider.uriForFile(this, video);
                    Intent cam = new Intent(MediaStore.ACTION_VIDEO_CAPTURE);
                    cam.putExtra(MediaStore.EXTRA_OUTPUT, uri);
                    cam.setClipData(ClipData.newUri(
                            getContentResolver(), "Video", uri));
                    cam.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    cameraVideoUri = uri;
                    cameraVideoFile = video;
                    grantCameraUri(cam, uri);
                    extra.add(cam);
                } catch (Exception ignored) {
                }
            }
        }
        // v3.21: "Kamera" (input capture murni gambar/video)
        // langsung membuka kamera seperti web resmi, bukan
        // chooser gabungan. Gagal -> jatuh ke chooser di bawah.
        int captureMode = FileChooserHelper.captureMode(
                captureEnabled, acceptTypes);
        if (captureMode != FileChooserHelper.CAPTURE_NONE
                && hasCameraPermission() && !extra.isEmpty()) {
            Intent direct = null;
            for (Intent it : extra) {
                boolean isVideo = MediaStore.ACTION_VIDEO_CAPTURE
                        .equals(it.getAction());
                if (captureMode == FileChooserHelper.CAPTURE_VIDEO
                        && isVideo) direct = it;
                if (captureMode == FileChooserHelper.CAPTURE_PHOTO
                        && !isVideo) direct = it;
            }
            if (direct != null) {
                try {
                    startActivityForResult(direct, REQ_FILE_CHOOSER);
                    return;
                } catch (Exception ignored) {
                    // jatuh ke chooser gabungan di bawah
                }
            }
        }
        Intent chooser = new Intent(Intent.ACTION_CHOOSER);
        chooser.putExtra(Intent.EXTRA_INTENT, content);
        if (!extra.isEmpty()) {
            chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS,
                    extra.toArray(new Parcelable[0]));
        }
        chooser.putExtra(Intent.EXTRA_TITLE, "Pilih file");
        try {
            startActivityForResult(chooser, REQ_FILE_CHOOSER);
        } catch (Exception e) {
            // Chooser sistem gagal (sebagian OEM) — coba picker
            // langsung sebelum menyerah.
            try {
                startActivityForResult(content, REQ_FILE_CHOOSER);
            } catch (Exception e2) {
                // Tidak ada aplikasi picker/kamera — jawab batal,
                // jangan gantung callback WebView.
                ValueCallback<Uri[]> cb = fileChooserCallback;
                fileChooserCallback = null;
                if (cb != null) cb.onReceiveValue(null);
                Toast.makeText(this,
                        "Tidak ada aplikasi untuk memilih file.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    /** Beri izin baca/tulis Uri kamera ke semua aplikasi kamera
     *  yang bisa menangani intent ini — flag grant pada intent
     *  di dalam EXTRA_INITIAL_INTENTS chooser tidak selalu
     *  diteruskan OEM ke aplikasi kamera terpilih, sehingga
     *  kamera gagal menulis foto (hasil kosong). */
    private void grantCameraUri(Intent camIntent, Uri uri) {
        try {
            java.util.List<android.content.pm.ResolveInfo> apps =
                    getPackageManager().queryIntentActivities(
                            camIntent,
                            PackageManager.MATCH_DEFAULT_ONLY);
            for (android.content.pm.ResolveInfo ri : apps) {
                if (ri.activityInfo != null
                        && ri.activityInfo.packageName != null) {
                    grantUriPermission(
                            ri.activityInfo.packageName, uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                }
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Jawab callback file chooser TEPAT SATU KALI: hasil pilih (satu /
     * banyak Uri dari picker), hasil kamera (data intent kosong —
     * pakai file kamera yang terisi, foto dulu lalu video), atau null
     * bila batal. File kamera kosong yang tidak terpakai dibersihkan.
     */
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_FILE_CHOOSER) return;
        ValueCallback<Uri[]> cb = fileChooserCallback;
        fileChooserCallback = null;
        if (cb == null) return;
        Uri[] result = null;
        if (resultCode == RESULT_OK) {
            if (data != null) {
                if (data.getClipData() != null) {
                    int n = data.getClipData().getItemCount();
                    ArrayList<Uri> list = new ArrayList<Uri>();
                    for (int i = 0; i < n; i++) {
                        Uri u = data.getClipData().getItemAt(i).getUri();
                        if (u != null) list.add(u);
                    }
                    if (!list.isEmpty()) result = list.toArray(new Uri[0]);
                } else if (data.getData() != null) {
                    result = new Uri[]{data.getData()};
                }
            }
            if (result == null) {
                if (cameraPhotoFile != null && cameraPhotoFile.exists()
                        && cameraPhotoFile.length() > 0) {
                    result = new Uri[]{cameraPhotoUri};
                } else if (cameraVideoFile != null && cameraVideoFile.exists()
                        && cameraVideoFile.length() > 0) {
                    result = new Uri[]{cameraVideoUri};
                }
            }
        }
        // Bersihkan file kamera kosong yang tidak terpakai.
        try {
            if (result == null || result.length == 0
                    || (cameraPhotoFile != null && cameraPhotoFile.length() == 0)) {
                if (cameraPhotoFile != null) cameraPhotoFile.delete();
            }
            if (result == null || result.length == 0
                    || (cameraVideoFile != null && cameraVideoFile.length() == 0)) {
                if (cameraVideoFile != null) cameraVideoFile.delete();
            }
        } catch (Exception ignored) {
        }
        cameraPhotoUri = null;
        cameraPhotoFile = null;
        cameraVideoUri = null;
        cameraVideoFile = null;
        cb.onReceiveValue(result); // null = batal
    }

    /**
     * Jawaban dialog izin runtime: (1) keputusan panggilan web yang
     * ditangguhkan — grant resource yang izinnya kini ada, deny sisanya;
     * (2) chooser file yang ditangguhkan — luncurkan (tanpa kamera bila
     * izin kamera tetap ditolak, + toast jelas); (3) bila tidak ada yang
     * tertunda (izin diminta saat browser dibuka) dan masih ada yang
     * ditolak — toast sekali supaya pengguna tahu kenapa Kamera /
     * Panggilan tidak bisa dipakai.
     */
    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_MEDIA_PERMISSIONS) return;
        boolean hadPending = false;
        if (pendingPermissionRequest != null) {
            hadPending = true;
            android.webkit.PermissionRequest req = pendingPermissionRequest;
            pendingPermissionRequest = null;
            if (!isFinishing() && !isDestroyed()) {
                String[] resources = req.getResources();
                String[] grant = FileChooserHelper.grantedWebResources(
                        resources, hasRecordAudioPermission(),
                        hasCameraPermission());
                try {
                    if (grant.length > 0) req.grant(grant);
                    else req.deny();
                } catch (Exception ignored) {
                }
                if (grant.length == 0) {
                    Toast.makeText(this,
                            "Izin mikrofon/kamera belum diberikan — "
                                    + "panggilan tidak bisa dipakai.",
                            Toast.LENGTH_LONG).show();
                }
            }
        }
        if (pendingChooserParams != null) {
            hadPending = true;
            WebChromeClient.FileChooserParams params = pendingChooserParams;
            pendingChooserParams = null;
            if (isFinishing() || isDestroyed()) {
                if (fileChooserCallback != null) {
                    fileChooserCallback.onReceiveValue(null);
                    fileChooserCallback = null;
                }
            } else {
                String[] accept = params.getAcceptTypes();
                boolean multiple = params.getMode()
                        == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE;
                launchFileChooser(accept, multiple,
                        params.isCaptureEnabled());
                if (!hasCameraPermission()
                        && (FileChooserHelper.wantsImage(accept)
                        || FileChooserHelper.wantsVideo(accept))) {
                    Toast.makeText(this,
                            "Izin kamera belum diberikan — pilih dari galeri/file.",
                            Toast.LENGTH_LONG).show();
                }
            }
        }
        if (!hadPending
                && (!hasCameraPermission() || !hasRecordAudioPermission())) {
            Toast.makeText(this,
                    "Izin kamera & mikrofon belum diberikan — "
                            + "Kamera dan Panggilan tidak bisa dipakai.",
                    Toast.LENGTH_LONG).show();
        }
        // v3.0: sesudah jawaban izin dari aksi pengguna (mic/panggilan/
        // kamera), bila ada izin yang kini DITOLAK PERMANEN, tawarkan
        // "Buka Pengaturan" sekali per sesi (dialog sistem tidak akan
        // muncul lagi untuk izin itu). Bukan dari permintaan onCreate —
        // di sana toast di atas sudah cukup.
        if (hadPending
                && (isMediaPermanentlyDenied(Manifest.permission.RECORD_AUDIO)
                || isMediaPermanentlyDenied(Manifest.permission.CAMERA))) {
            showMediaSettingsDialog();
        }
    }

    // ---------- Error koneksi + retry otomatis (v1.7) ----------

    /** True bila HP punya koneksi aktif (WiFi/seluler/Ethernet/VPN).
     *  Hanya untuk memutuskan apakah WebView perlu mencoba load atau
     *  langsung tampilkan error — bukan untuk menyalahkan pengguna. */
    private boolean isOnline() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (cm == null) return true; // tidak bisa memeriksa — biarkan WebView mencoba.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            android.net.Network n = cm.getActiveNetwork();
            if (n == null) return false;
            NetworkCapabilities cap = cm.getNetworkCapabilities(n);
            return cap != null && (cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    || cap.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                    || cap.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                    || cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN));
        } else {
            android.net.NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        }
    }

    /** v3.4: terapkan proxy profil ini (best-effort — callback selalu
     *  jalan <= 2 detik, lihat ProxyApply) SEBELUM memuat halaman.
     *  Dipakai onCreate (jalur baru) + switchProfile. Jalur retry
     *  (retryRunnable / tombol MUAT ULANG) TIDAK memanggil ini —
     *  override ProxyController sudah menetap di proses sampai diubah
     *  atau di-clear, jadi muat ulang langsung pakai proxy yang sama. */
    private void applyProxyThenLoad() {
        ProxyApply.applyForProfile(this, profileId, new Runnable() {
            @Override public void run() {
                loadCurrentProfileUrl();
            }
        });
    }

    /** v1.7: satu pintu untuk memuat URL profil ini — periksa koneksi dulu.
     *  Kalau offline, langsung tampilkan error rapi (jangan biarkan WebView
     *  menampilkan halaman error mentah). Kalau online, muat seperti biasa. */
    private void loadCurrentProfileUrl() {
        if (webView == null) return;
        String url = prefs(profileId).getString(MainActivity.KEY_LAST_URL, MainActivity.HOME_URL);
        if (url == null || url.isEmpty()) url = MainActivity.HOME_URL;
        if (!isOnline()) {
            pageLoadFailed = true;
            retryHandler.removeCallbacks(retryRunnable);
            updateToolbar();
            showError("TIDAK ADA KONEKSI", "muse.ai tidak dapat dimuat, coba lagi.");
            return;
        }
        hideErrorView();
        // v2.9: overlay loading tampil sejak MULAI muat (kecuali sedang
        // pindah akun — overlay "Beralih ke..." sudah tampil, jangan
        // timpa teksnya); turunnya diatur polling render di
        // onPageFinished, bukan langsung di sini.
        if (loadingOverlay == null
                || loadingOverlay.getVisibility() != View.VISIBLE) {
            showLoadingOverlay("Memuat muse.ai...");
        }
        webView.loadUrl(url);
    }

    /**
     * v1.7: satu pintu untuk error load jaringan frame utama. Kode yang
     * layak di-retry otomatis (gagal sesaat, sering pulih sendiri):
     * HOST_LOOKUP (-2, ERR_NAME_NOT_RESOLVED — yang dialami Wily padahal
     * koneksi normal, YouTube lancar), CONNECT (-6), TIMEOUT (-8),
     * IO (-7), UNKNOWN (-1). Setelah 3x percobaan gagal, tampilkan
     * error rapi. Error lain langsung tampilkan error tanpa retry.
     */
    private void handleLoadError(int errorCode) {
        pageLoadFailed = true;
        retryHandler.removeCallbacks(retryRunnable);
        updateToolbar();
        boolean retryable = errorCode == WebViewClient.ERROR_HOST_LOOKUP
                || errorCode == WebViewClient.ERROR_CONNECT
                || errorCode == WebViewClient.ERROR_TIMEOUT
                || errorCode == WebViewClient.ERROR_IO
                || errorCode == WebViewClient.ERROR_UNKNOWN;
        if (retryable && loadRetryCount < MAX_LOAD_RETRIES) {
            loadRetryCount++;
            retryHandler.postDelayed(retryRunnable, RETRY_DELAY_MS);
            return;
        }
        showError("GAGAL MEMUAT", "muse.ai tidak dapat dimuat, coba lagi.");
    }

    private void showError(String title, String reason) {
        if (errorView == null) return;
        // v2.3: overlay pindah akun tidak boleh menutupi tampilan error.
        hideLoadingOverlay();
        if (errorTitle != null) errorTitle.setText(title);
        if (errorReason != null) errorReason.setText(reason);
        errorView.setVisibility(View.VISIBLE);
        // WebView disembunyikan juga supaya halaman error mentah Android
        // di baliknya tidak bisa mengintip lewat celah layout apa pun.
        if (webView != null) webView.setVisibility(View.INVISIBLE);
    }

    private void hideErrorView() {
        if (errorView != null) errorView.setVisibility(View.GONE);
        if (webView != null) webView.setVisibility(View.VISIBLE);
    }

    /** v1.7: tampilan error koneksi DALAM APLIKASI, gaya pixel, terbaca di
     *  kedua tema (latar BG tidak transparan, teks TEXT/MUTED, aksen GREEN).
     *  Pesan TIDAK menyalahkan mode pesawat/WiFi — kegagalan ini terbukti
     *  bisa terjadi saat koneksi normal (DNS muse.ai gagal sesaat). */
    private LinearLayout buildErrorView() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(android.view.Gravity.CENTER);
        box.setBackgroundColor(BG);
        box.setPadding(dp(24), dp(24), dp(24), dp(24));

        ImageView iv = new ImageView(this);
        iv.setImageResource(R.drawable.ic_refresh);
        iv.setColorFilter(GREEN);
        LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        ivLp.setMargins(0, 0, 0, dp(16));
        ivLp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        iv.setLayoutParams(ivLp);
        box.addView(iv);

        errorTitle = new TextView(this);
        errorTitle.setText("GAGAL MEMUAT");
        errorTitle.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        errorTitle.setTextSize(18);
        errorTitle.setTextColor(TEXT);
        errorTitle.setGravity(android.view.Gravity.CENTER);
        errorTitle.setSingleLine(true);
        errorTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        box.addView(errorTitle);

        errorReason = new TextView(this);
        errorReason.setText("muse.ai tidak dapat dimuat, coba lagi.");
        errorReason.setTypeface(Typeface.MONOSPACE);
        errorReason.setTextSize(13);
        errorReason.setTextColor(MUTED);
        errorReason.setGravity(android.view.Gravity.CENTER);
        LinearLayout.LayoutParams rsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rsLp.setMargins(0, dp(10), 0, dp(24));
        errorReason.setLayoutParams(rsLp);
        box.addView(errorReason);

        Button retryBtn = new Button(this);
        retryBtn.setText("MUAT ULANG");
        retryBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        retryBtn.setAllCaps(false);
        retryBtn.setTextSize(14);
        retryBtn.setTextColor(PRIMARY_BTN_TEXT);
        GradientDrawable rb = new GradientDrawable();
        rb.setColor(GREEN);
        rb.setStroke(dp(2), GREEN_DARK);
        rb.setCornerRadius(0);
        retryBtn.setBackground(rb);
        retryBtn.setMinHeight(0);
        retryBtn.setMinimumHeight(0);
        retryBtn.setCompoundDrawablesWithIntrinsicBounds(
                icon(R.drawable.ic_refresh, PRIMARY_BTN_TEXT), null, null, null);
        retryBtn.setCompoundDrawablePadding(dp(8));
        LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        retryBtn.setLayoutParams(rbLp);
        retryBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                loadRetryCount = 0; // percobaan manual — hitungan retry direset.
                hideErrorView();
                loadCurrentProfileUrl();
            }
        });
        box.addView(retryBtn);

        Button backBtn = new Button(this);
        backBtn.setText("KEMBALI KE DAFTAR");
        backBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        backBtn.setAllCaps(false);
        backBtn.setTextSize(14);
        backBtn.setTextColor(TEXT);
        GradientDrawable bb = new GradientDrawable();
        bb.setColor(TOOLBAR_BG);
        bb.setStroke(dp(2), BORDER);
        bb.setCornerRadius(0);
        backBtn.setBackground(bb);
        backBtn.setMinHeight(0);
        backBtn.setMinimumHeight(0);
        backBtn.setCompoundDrawablesWithIntrinsicBounds(
                icon(R.drawable.ic_back, TEXT), null, null, null);
        backBtn.setCompoundDrawablePadding(dp(8));
        LinearLayout.LayoutParams bbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        bbLp.setMargins(0, dp(10), 0, 0);
        backBtn.setLayoutParams(bbLp);
        backBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                saveCurrentAndFinish();
            }
        });
        box.addView(backBtn);

        return box;
    }

    // ---------- Menu hamburger (v1.5) ----------

    private LinearLayout menuItem(int iconRes, String text, View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        row.setOnClickListener(onClick);
        ImageView iv = new ImageView(this);
        iv.setImageResource(iconRes);
        iv.setColorFilter(GREEN);
        LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(24), dp(24));
        ivLp.setMargins(0, 0, dp(12), 0);
        iv.setLayoutParams(ivLp);
        row.addView(iv);
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setTextSize(13);
        tv.setTextColor(TEXT);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(tv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private View menuDivider() {
        View v = new View(this);
        v.setBackgroundColor(BORDER);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        return v;
    }

    private void buildMenuItems() {
        menuPanel.removeAllViews();
        menuPanel.addView(menuItem(R.drawable.ic_back, "SELESAI",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        hideMenu();
                        saveCurrentAndFinish();
                    }
                }));
        menuPanel.addView(menuDivider());
        menuPanel.addView(menuItem(R.drawable.ic_switch, "PINDAH AKUN",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        hideMenu();
                        showProfilePicker();
                    }
                }));
        menuPanel.addView(menuDivider());
        // Item tema: ikon + teks ikut mode aktif (System/Malam/Siang).
        LinearLayout themeRow = menuItem(themeIconRes(),
                "Tema: " + themeModeLabel(),
                new View.OnClickListener() {
                    @Override public void onClick(View v) { cycleTheme(); }
                });
        menuThemeIcon = (ImageView) themeRow.getChildAt(0);
        menuThemeText = (TextView) themeRow.getChildAt(1);
        menuPanel.addView(themeRow);
    }

    private void toggleMenu() {
        if (menuVisible) hideMenu(); else showMenu();
    }

    private void showMenu() {
        if (menuPanel == null) return;
        updateThemeMenuItem();
        menuOverlay.setVisibility(View.VISIBLE);
        menuPanel.setVisibility(View.VISIBLE);
        menuVisible = true;
    }

    private void hideMenu() {
        if (menuPanel == null) return;
        menuOverlay.setVisibility(View.GONE);
        menuPanel.setVisibility(View.GONE);
        menuVisible = false;
    }

    /**
     * v1.5 — sinyal login KEDUA dari halaman (bukan nama cookie saja).
     * JavaScript hanya memeriksa elemen klik tombol login yang
     * TERLIHAT dan keberadaan komposer chat — isi chat/pesan TIDAK
     * dibaca sama sekali. Isi halaman chat yang kebetulan mengandung
     * kata "masuk" tidak ikut terhitung karena yang diperiksa hanya
     * elemen klik, bukan teks halaman mentah.
     *
     * v3.17 (laporan Wily 12 Des 2026: akun 3 sudah login tapi bacaan
     * masih BELUM LOGIN) — sinyal halaman kini TIGA keadaan +
     * REALTIME:
     *  - "2" komposer chat ada ([data-lexical-editor] /
     *    [data-hatch-composer-root], selector dari riset v3.11) =
     *    bukti POSITIF login.
     *  - "0" tombol login terlihat DAN tidak ada komposer = bukti
     *    POSITIF belum login/logout.
     *  - "1" tidak ada keduanya (SPA masih me-render/transisi) =
     *    TIDAK TAHU: vonis lama dipertahankan, tidak menebak.
     * Cara lama hanya jalan SEKALI di onPageFinished dengan vonis
     * dua keadaan (tidak ada tombol login = login): login di SPA
     * muse.ai selesai lewat XHR + ganti rute klien TANPA load
     * penuh, jadi cek tidak pernah jalan lagi dan flag macet di
     * BELUM LOGIN; cookie sesi juga bisa ditetapkan sesudah
     * onPageFinished. Sekarang: cek di onPageFinished + ulangi
     * 1,5 dtk + 4 dtk + PERIODIK tiap 3 dtk selama panel di depan
     * (login maupun logout membalik bacaan dalam hitungan detik,
     * tanpa restart/buka ulang). Cookie disimpan segar dari
     * CookieManager hidup sebelum vonis (saveCookies), dan vonis
     * akhir lewat LoginStatus.resolveLoginVerdict (halaman +
     * cookie hatch_sess/penanda). State ditulis ke StateStore —
     * halaman awal langsung melihatnya (proses utama tidak lagi
     * membaca cache basi).
     */
    private static final String LOGIN_CHECK_JS =
            "(function(){"
            + "if(document.querySelector('[data-lexical-editor=\"true\"]')"
            + "||document.querySelector('[data-hatch-composer-root]'))"
            + "return '2';"
            + "var els=document.querySelectorAll("
            + "'button,a,[role=button],input[type=submit]');"
            + "for(var i=0;i<els.length;i++){var el=els[i];"
            + "var t=((el.innerText||el.value||'').toLowerCase()).trim();"
            // v3.18: regex BERJANGKAR PENUH — teks tombol harus
            // PERSIS "log in"/"sign in"/"login"/"masuk". Regex lama
            // tidak berjangkar sehingga tombol "Riwayat login" /
            // "Login history" di halaman pengaturan (tanpa
            // komposer) terbaca tombol login dan satu tick
            // langsung memvonis logout (laporan Wily 19 Des 2026:
            // logout sendiri sesudah beberapa hari).
            + "if(/^\\s*(log\\s*in|sign\\s*in|login|masuk)\\s*$/.test(t)"
            + "&&(el.offsetParent!==null"
            + "||el.getClientRects().length>0))return '0';}"
            + "return '1';})()";

    // v3.17: cek login periodik 3 detik selama panel di depan.
    private android.os.Handler loginCheckHandler =
            new android.os.Handler();
    private final Runnable loginCheckPeriodicRunnable = new Runnable() {
        @Override public void run() {
            if (webView == null || isFinishing() || isDestroyed()) return;
            checkPageLoginStatus(false);
            loginCheckHandler.postDelayed(loginCheckPeriodicRunnable,
                    3000);
        }
    };
    private final Runnable loginCheckRetryRunnable = new Runnable() {
        @Override public void run() {
            checkPageLoginStatus(false);
        }
    };

    private void startLoginPeriodicCheck() {
        loginCheckHandler.removeCallbacks(loginCheckPeriodicRunnable);
        loginCheckHandler.postDelayed(loginCheckPeriodicRunnable, 3000);
    }

    private void stopLoginPeriodicCheck() {
        loginCheckHandler.removeCallbacks(loginCheckPeriodicRunnable);
        loginCheckHandler.removeCallbacks(loginCheckRetryRunnable);
    }

    /** Jadwalkan cek ulang sesudah load (SPA bisa telat me-render
     *  komposer / menetapkan cookie sesi sesudah onPageFinished). */
    private void scheduleLoginCheckRetries() {
        loginCheckHandler.postDelayed(loginCheckRetryRunnable, 1500);
        loginCheckHandler.postDelayed(loginCheckRetryRunnable, 4000);
    }

    private void checkPageLoginStatus() {
        checkPageLoginStatus(true);
    }

    // v3.18: streak bukti-keluar untuk penjaga vonis logout
    // (LoginStatus.resolveLoginVerdictGuarded). Satu tick halaman
    // menyesatkan tidak lagi menghapus status login; logout
    // sungguhan (cookie sesi live hilang) tetap seketika.
    private int outEvidenceStreak = 0;
    private long outEvidenceFirstAt = 0;

    private void checkPageLoginStatus(final boolean fromPageLoad) {
        if (webView == null || isFinishing() || isDestroyed()) return;
        if (pageLoadFailed) return;
        // Cookie segar dari CookieManager HIDUP dulu — cookie sesi
        // bisa baru ditetapkan sesudah load (login SPA). Vonis
        // memakai cookie LIVE ini, bukan snapshot StateStore
        // (snapshot kini tidak ditimpa keadaan lebih buruk).
        final String liveCookies = saveCookies(profileId);
        try {
            webView.evaluateJavascript(LOGIN_CHECK_JS,
                    new ValueCallback<String>() {
                @Override
                public void onReceiveValue(String value) {
                    if (isFinishing() || isDestroyed()) return;
                    int dom = LoginStatus.domVerdict(value);
                    long nowMs = System.currentTimeMillis();
                    int prevStreak = outEvidenceStreak;
                    outEvidenceStreak = LoginStatus.nextOutStreak(
                            dom, liveCookies, outEvidenceStreak);
                    if (outEvidenceStreak == 0) {
                        outEvidenceFirstAt = 0;
                    } else if (prevStreak == 0) {
                        outEvidenceFirstAt = nowMs;
                    }
                    long streakSpan = outEvidenceFirstAt > 0
                            ? nowMs - outEvidenceFirstAt : 0;
                    boolean wasConfirmed = prefs(profileId).getBoolean(
                            MainActivity.KEY_LOGIN_CONFIRMED, false);
                    boolean confirmed =
                            LoginStatus.resolveLoginVerdictGuarded(
                            dom, liveCookies, wasConfirmed,
                            outEvidenceStreak, streakSpan);
                    if (confirmed == wasConfirmed) {
                        // Tetap login: segarkan avatar/token hanya
                        // pada cek sesudah load (bukan tiap tick
                        // periodik — hindari fetch berulang).
                        if (confirmed && fromPageLoad) {
                            fetchAccountAvatar();
                            fetchTokenUsage();
                            startTokenPeriodicScan();
                        }
                        if (fromPageLoad) updateToolbar();
                        return;
                    }
                    StateStore.Editor e = prefs(profileId).edit()
                            .putBoolean(MainActivity.KEY_LOGIN_CONFIRMED,
                                    confirmed);
                    if (confirmed) {
                        e.putLong(MainActivity.KEY_LOGIN_SINCE,
                                System.currentTimeMillis());
                        // v3.18: login terkonfirmasi — penanda sesi
                        // berakhir + streak INVALID auth/check
                        // dibersihkan.
                        e.remove(MainActivity.KEY_SESSION_EXPIRED)
                                .remove(MainActivity.KEY_AUTH_INVALID_STREAK)
                                .remove(MainActivity.KEY_AUTH_INVALID_FIRST);
                        e.apply();
                        MainActivity.recordLoginEvent(
                                BrowserActivity.this, profileId);
                        fetchAccountAvatar();
                        // Baru saja login — pindai token + periodik.
                        fetchTokenUsage();
                        startTokenPeriodicScan();
                    } else {
                        // v3.18: logout terkoroborasi — chip kartu
                        // jujur "SESI BERAKHIR — LOGIN LAGI".
                        e.remove(MainActivity.KEY_LOGIN_SINCE)
                                .putBoolean(
                                        MainActivity.KEY_SESSION_EXPIRED,
                                        true)
                                .apply();
                        // Logout — hentikan pindai token periodik.
                        stopTokenPeriodicScan();
                        // Logout — hapus avatar, kembali ke logo "M",
                        // termasuk flag avatar manual.
                        ProfileAvatar.deleteAvatar(
                                BrowserActivity.this, profileId);
                        prefs(profileId).edit()
                                .remove(MainActivity.KEY_AVATAR_URL)
                                .remove(MainActivity.KEY_AVATAR_MANUAL)
                                .apply();
                        invalidateAvatarCache();
                    }
                    updateToolbar();
                }
            });
        } catch (Exception ignored) {
        }
    }

    /**
     * v2.2: TOKEN GRATIS vs TOKEN TAMBAHAN — pindai dua indikator
     * pemakaian token di halaman yang SEDANG dimuat (TOKEN_JS:
     * "FC|FP|XC|XP" — progress bar / teks token + % per jenis).
     * v2.4: TOKEN_JS kini "FC|FP|FR|XC|XP|XR" — kolom FR/XR = teks
     * info reset per jenis ("Reset 5 Des", "dalam 3 hari"); disimpan
     * di KEY_TOKEN_RESET / KEY_TOKEN_X_RESET. Reset HANYA ditimpa
     * bila pindaian ini menemukannya — reset lama dipertahankan bila
     * halaman ini tidak menyebut reset (indikatornya bisa ada di
     * halaman/menu lain), dan reset satu jenis tidak menghapus reset
     * jenis lain. TIDAK PERNAH tanggal karangan.
     * Dijalankan tiap halaman selesai dimuat saat sudah login + sekali
     * lagi 3 detik kemudian (indikator bisa muncul belakangan di SPA),
     * dan tiap kali status berubah jadi login; v2.1: DITAMBAH pindai
     * periodik tiap 5 detik selama browser terbuka dan sudah login
     * (indikator bisa muncul saat pengguna membuka menu akun situs).
     * Hasil disimpan PER PROFIL dan PER JENIS (KEY_TOKEN_COUNT/PCT/TIME
     * untuk gratis, KEY_TOKEN_X_COUNT/PCT/TIME untuk tambahan). Jenis
     * yang tidak ketemu di pindaian ini TIDAK menghapus data jenis itu
     * yang tersimpan sebelumnya (indikatornya bisa ada di halaman/menu
     * lain); di dalam satu jenis, nilai yang tidak ketemu menghapus
     * pasangan usangnya supaya jumlah lama tidak dipasangkan dengan %
     * baru (atau sebaliknya). Bila TIDAK ketemu apa-apa, data lama
     * TIDAK ditimpa dan kartu menampilkan "—" (TIDAK PERNAH angka
     * palsu). Hanya teks persentase yang dibaca — isi chat/pesan TIDAK
     * dibaca (TOKEN_JS melewati elemen di dalam wadah chat/pesan).
     */
    private void fetchTokenUsage() {
        if (webView == null || tokenFetching) return;
        final int pid = profileId;
        tokenFetching = true;
        webView.evaluateJavascript(TOKEN_JS, new ValueCallback<String>() {
            @Override public void onReceiveValue(String value) {
                tokenFetching = false;
                if (value == null) return;
                storeTokenScanResult(pid, value);
            }
        });
    }

    /** v3.2: tulis hasil pindaian TOKEN_JS ke pref SATU profil —
     *  aturan tulis SAMA untuk pindaian WebView terlihat
     *  (fetchTokenUsage) maupun WebView tersembunyi (baca sesudah
     *  balasan chat): hanya nilai token (jumlah/%/reset); jenis yang
     *  tidak ketemu tidak menghapus data jenis itu; di dalam satu
     *  jenis, nilai yang hilang menghapus pasangan lamanya; jumlah
     *  Token Gratis TIDAK PERNAH ditulis (kolom FC selalu kosong —
     *  bila % gratis ketemu, jumlah gratis lama dihapus); reset hanya
     *  ditimpa bila pindaian menemukannya. */
    private void storeTokenScanResult(int pid, String value) {
        if (value == null) return;
        long[] r = ProfileStats.parseTokenResult2(value);
        String fr = ProfileStats.parseTokenReset(value, false);
        String xr = ProfileStats.parseTokenReset(value, true);
        if (r[0] < 0 && r[1] < 0 && r[2] < 0 && r[3] < 0
                && fr.isEmpty() && xr.isEmpty()) return;
        StateStore.Editor e = prefs(pid).edit();
        long now = System.currentTimeMillis();
        // Token Gratis (kolom 0-1): hanya bila jenis ini ketemu.
        // v3.0 (BUG B): detektor TIDAK LAGI mengembalikan jumlah
        // gratis (r[0] selalu -1) — bila pindaian ini menemukan
        // % gratis, jumlah gratis lama (mis. "20B" liar) DIHAPUS
        // dari penyimpanan (cabang else di bawah). Kartu tidak
        // pernah lagi menampilkan jumlah gratis.
        if (r[0] >= 0 || r[1] >= 0) {
            if (r[0] >= 0) e.putLong(MainActivity.KEY_TOKEN_COUNT, r[0]);
            else e.remove(MainActivity.KEY_TOKEN_COUNT);
            if (r[1] >= 0) e.putInt(MainActivity.KEY_TOKEN_PCT, (int) r[1]);
            else e.remove(MainActivity.KEY_TOKEN_PCT);
            e.putLong(MainActivity.KEY_TOKEN_TIME, now);
        }
        // v2.4: INFO RESET gratis — hanya ditimpa bila pindaian
        // ini menemukannya (lihat javadoc di atas).
        if (!fr.isEmpty()) e.putString(MainActivity.KEY_TOKEN_RESET, fr);
        // Token Tambahan (kolom 2-3): hanya bila jenis ini ketemu.
        if (r[2] >= 0 || r[3] >= 0) {
            if (r[2] >= 0) e.putLong(MainActivity.KEY_TOKEN_X_COUNT, r[2]);
            else e.remove(MainActivity.KEY_TOKEN_X_COUNT);
            if (r[3] >= 0) e.putInt(MainActivity.KEY_TOKEN_X_PCT, (int) r[3]);
            else e.remove(MainActivity.KEY_TOKEN_X_PCT);
            e.putLong(MainActivity.KEY_TOKEN_X_TIME, now);
        }
        // v2.4: INFO RESET tambahan — sama seperti gratis.
        if (!xr.isEmpty()) e.putString(MainActivity.KEY_TOKEN_X_RESET, xr);
        // v3.8: TULIS STEMPEL SINKRONISASI — sebelumnya HANYA jalur
        // refresh tersembunyi (MainActivity.applyTokenScanResult) +
        // REST (TokenRestClient.applyResult) yang menulis
        // KEY_TOKEN_SYNC_TIME; pindaian DOM saat browsing (jalur
        // ini, yang PALING SERING berhasil) TIDAK menulisnya. Akibat:
        // kartu profil terisolasi (refresh foreground REST-only, dan
        // REST sering ditolak 403) menampilkan "Terakhir diperbarui
        // —" selamanya padahal nilai tokennya terbaca (bukti video
        // HP Wily 7 Des 2026 ~13:15 WIB). Aturan sama seperti jalur
        // lain: stempel ditulis bila pindaian ini menemukan nilai.
        // v3.20: baseline/delta harian teramati (satu aturan).
        TokenRealtime.recordDaily(prefs(pid), e,
                r[1] >= 0 ? (int) r[1] : -1, r[2], now);
        e.putLong(MainActivity.KEY_TOKEN_SYNC_TIME, now);
        e.apply();
    }

    /** v3.2: balasan asisten SELESAI (sinyal dari CHAT_WATCH_JS —
     *  tanpa isi chat). Baca ulang token dari halaman Penggunaan di
     *  WebView tersembunyi — throttle 30 detik, satu baca-ulang per
     *  balasan selesai. Berjalan di UI thread (via chatWatchHandler).
     *  BATAS JUJUR: seberapa cepat angka di halaman Penggunaan berubah
     *  sesudah balasan selesai tergantung server muse.ai — aplikasi
     *  hanya bisa membaca ulang, bukan memaksa server. */
    private void onChatReplySettled() {
        if (webView == null || isFinishing() || isDestroyed()) return;
        if (usageReading) return;
        long now = System.currentTimeMillis();
        if (now - lastChatTokenRead < CHAT_TOKEN_READ_MIN_GAP_MS) return;
        if (!LoginStatus.isProfileLoggedIn(
                prefs(profileId).getString(MainActivity.KEY_COOKIES, ""),
                prefs(profileId).getBoolean(MainActivity.KEY_LOGIN_CONFIRMED, false))) {
            return;
        }
        lastChatTokenRead = now;
        readUsageInHiddenWebView();
    }

    /** v3.2: mulai baca token dari halaman Penggunaan (WebView
     *  tersembunyi 1x1 INVISIBLE — cookie sesi SAMA dengan WebView
     *  terlihat, jadi tidak ada clear/restore; chat yang sedang jalan
     *  tidak terganggu; WebView terlihat TIDAK PERNAH dinavigasi ke
     *  settings). Kandidat URL sama dengan MainActivity (settings
     *  dulu, lalu halaman terakhir, lalu beranda). */
    private void readUsageInHiddenWebView() {
        if (usageReading || isFinishing() || isDestroyed()) return;
        ensureUsageWebView();
        if (usageWebView == null) return;
        usageReading = true;
        usageUrlIndex = 0;
        usageScans = 0;
        usageTabTried = false;
        usageJsonTried = false;
        usageActionTried = false;
        usageScanScheduled = false;
        loadUsageCandidate();
    }

    /** v3.2: muat kandidat URL saat ini untuk baca token tersembunyi;
     *  watchdog 15 detik lanjut ke kandidat berikut bila halaman
     *  tak kunjung selesai. */
    private void loadUsageCandidate() {
        if (usageWebView == null || !usageReading) return;
        java.util.ArrayList<String> cands =
                ProfileStats.refreshUrlCandidates(
                        prefs(profileId).getString(
                                MainActivity.KEY_LAST_URL, ""),
                        MainActivity.HOME_URL);
        if (usageUrlIndex >= cands.size()) {
            finishUsageRead();
            return;
        }
        try {
            usageWebView.loadUrl(cands.get(usageUrlIndex));
        } catch (Exception e) {
            advanceUsageCandidate();
            return;
        }
        usageReadHandler.postDelayed(new Runnable() {
            @Override public void run() {
                if (usageReading && usageWebView != null
                        && !isFinishing() && !isDestroyed()) {
                    advanceUsageCandidate();
                }
            }
        }, USAGE_READ_TIMEOUT_MS);
    }

    /** v3.2: buat WebView tersembunyi untuk baca token (1x1 INVISIBLE,
     *  menempel ke root — bukan ke WebView terlihat). onPageFinished
     *  menjadwalkan pindaian 1,5 detik sesudah halaman selesai;
     *  onReceivedError (frame utama) langsung lanjut kandidat
     *  berikut. TIDAK PERNAH menyimpan URL-nya sebagai KEY_LAST_URL
     *  (itu hanya ditulis onPageFinished WebView terlihat). */
    private void ensureUsageWebView() {
        if (usageWebView != null) return;
        try {
            WebView wv = new WebView(this);
            wv.setVisibility(View.INVISIBLE);
            WebSettings s = wv.getSettings();
            s.setJavaScriptEnabled(true);
            s.setDomStorageEnabled(true);
            s.setCacheMode(WebSettings.LOAD_DEFAULT);
            s.setAllowFileAccess(false);
            s.setAllowContentAccess(false);
            s.setMediaPlaybackRequiresUserGesture(true);
            // v3.3: UA Chrome mobile juga untuk WebView tersembunyi —
            // halaman Penggunaan dibaca sebagai Chrome biasa.
            s.setUserAgentString(chromeUa != null ? chromeUa
                    : ProfileStats.chromeUserAgent(s.getUserAgentString()));
            wv.setWebViewClient(new WebViewClient() {
                @Override
                public void onPageFinished(WebView view, String url) {
                    if (!usageReading || usageScanScheduled) return;
                    usageScanScheduled = true;
                    final int idx = usageUrlIndex;
                    usageReadHandler.postDelayed(new Runnable() {
                        @Override public void run() {
                            if (usageReading && usageWebView != null
                                    && !isFinishing() && !isDestroyed()
                                    && idx == usageUrlIndex) {
                                // v3.2: JSON subscription dulu, lalu DOM.
                                runUsageJsonOrScan(idx);
                            }
                        }
                    }, USAGE_READ_SCAN_DELAY_MS);
                }

                @Override
                public void onReceivedError(WebView view,
                        android.webkit.WebResourceRequest request,
                        android.webkit.WebResourceError error) {
                    if (!usageReading) return;
                    if (request != null && !request.isForMainFrame()) return;
                    advanceUsageCandidate();
                }

                @SuppressWarnings("deprecation")
                @Override
                public void onReceivedError(WebView view, int errorCode,
                        String description, String failingUrl) {
                    if (!usageReading) return;
                    advanceUsageCandidate();
                }
            });
            if (root != null) {
                root.addView(wv, new FrameLayout.LayoutParams(1, 1));
            }
            usageWebView = wv;
        } catch (Exception ignored) {
            usageWebView = null;
        }
    }

    /** v3.2: pintu masuk baca token tersembunyi sesudah halaman
     *  selesai dimuat — JSON subscription dulu (sekali per baca),
     *  lalu pindaian DOM. */
    private void runUsageJsonOrScan(final int idx) {
        // v3.20: Server Action dulu (terbukti sesi web), gagal ->
        // JSON lama -> DOM.
        if (!usageActionTried) {
            usageActionTried = true;
            try {
                usageWebView.evaluateJavascript(
                        SUBSCRIPTION_ACTION_JS,
                        new ValueCallback<String>() {
                            @Override public void onReceiveValue(
                                    String value) {
                                if (!usageReading
                                        || idx != usageUrlIndex) return;
                                String text = value == null ? ""
                                        : AvatarPick.unescapeJsString(value);
                                if (text.startsWith("SUBACT|")) {
                                    long[] r = ProfileStats
                                            .parseSubscriptionAction(
                                                    text.substring(7));
                                    if (r[0] >= 0 || r[1] >= 0
                                            || r[2] >= 0) {
                                        MainActivity
                                                .applySubscriptionAction(
                                                        prefs(profileId), r);
                                        finishUsageRead();
                                        return;
                                    }
                                }
                                runUsageJsonOrScan(idx);
                            }
                        });
                return;
            } catch (Exception e) {
                // lanjut jalur lama di bawah
            }
        }
        if (!usageJsonTried) {
            usageJsonTried = true;
            runUsageJson(idx, 0);
        } else {
            runUsageScan(idx);
        }
    }

    /** v3.2: coba baca JSON subscription (jalur deteksi kedua) di
     *  WebView tersembunyi — path dicoba urut. JSON valid -> tulis
     *  (aturan sama dengan DOM) + selesai. Semua path gagal/kosong
     *  -> fallback runUsageScan (pindaian DOM di kandidat ini).
     *  idx mengunci kandidat saat penjadwalan — callback basi dari
     *  kandidat lama diabaikan. */
    private void runUsageJson(final int idx, final int pathIdx) {
        if (usageWebView == null || !usageReading) return;
        if (pathIdx >= ProfileStats.SUBSCRIPTION_JSON_PATHS.length) {
            runUsageScan(idx);
            return;
        }
        try {
            usageWebView.evaluateJavascript(
                    subscriptionJsonJs(
                            ProfileStats.SUBSCRIPTION_JSON_PATHS[pathIdx]),
                    new ValueCallback<String>() {
                        @Override public void onReceiveValue(String value) {
                            if (!usageReading || idx != usageUrlIndex) return;
                            String text = value == null ? ""
                                    : AvatarPick.unescapeJsString(value);
                            if (text.startsWith("SUBJSON|")) {
                                long[] r = ProfileStats.parseSubscriptionJson(
                                        text.substring(8));
                                if (r[0] >= 0 || r[1] >= 0 || r[2] >= 0) {
                                    MainActivity.applySubscriptionJson(
                                            prefs(profileId), r);
                                    finishUsageRead();
                                    return;
                                }
                            }
                            runUsageJson(idx, pathIdx + 1);
                        }
                    });
        } catch (Exception e) {
            runUsageScan(idx);
        }
    }

    /** v3.2: jalankan TOKEN_JS di WebView tersembunyi untuk kandidat
     *  URL ini. Kosong -> pindai ulang sekali sesudah 3 detik; masih
     *  kosong di halaman settings -> coba klik tab Umum sekali lalu
     *  pindai ulang; masih kosong -> kandidat berikut; tidak ada lagi
     *  -> selesai (nilai lama dipertahankan, tidak pernah angka palsu).
     *  idx mengunci kandidat saat penjadwalan — callback basi dari
     *  kandidat lama diabaikan. */
    private void runUsageScan(final int idx) {
        if (usageWebView == null || !usageReading) return;
        try {
            usageWebView.evaluateJavascript(TOKEN_JS,
                    new ValueCallback<String>() {
                        @Override public void onReceiveValue(String value) {
                            if (!usageReading || idx != usageUrlIndex) return;
                            if (value != null && !isUsageScanEmpty(value)) {
                                storeTokenScanResult(profileId, value);
                                finishUsageRead();
                                return;
                            }
                            usageScans++;
                            if (usageScans < USAGE_READ_MAX_SCANS) {
                                usageReadHandler.postDelayed(new Runnable() {
                                    @Override public void run() {
                                        if (usageReading && usageWebView != null
                                                && !isFinishing()
                                                && !isDestroyed()
                                                && idx == usageUrlIndex) {
                                            runUsageScan(idx);
                                        }
                                    }
                                }, 3000);
                                return;
                            }
                            java.util.ArrayList<String> cands =
                                    ProfileStats.refreshUrlCandidates(
                                            prefs(profileId).getString(
                                                    MainActivity.KEY_LAST_URL, ""),
                                            MainActivity.HOME_URL);
                            String cur = idx < cands.size()
                                    ? cands.get(idx) : "";
                            if (!usageTabTried
                                    && ProfileStats.isSettingsUrl(cur)) {
                                usageTabTried = true;
                                usageScans = 0;
                                try {
                                    usageWebView.evaluateJavascript(
                                            USAGE_TAB_JS, null);
                                } catch (Exception ignored) {
                                }
                                usageReadHandler.postDelayed(new Runnable() {
                                    @Override public void run() {
                                        if (usageReading && usageWebView != null
                                                && !isFinishing()
                                                && !isDestroyed()
                                                && idx == usageUrlIndex) {
                                            runUsageScan(idx);
                                        }
                                    }
                                }, 2500);
                                return;
                            }
                            advanceUsageCandidate();
                        }
                    });
        } catch (Exception e) {
            advanceUsageCandidate();
        }
    }

    /** v3.2: true bila pindaian TOKEN_JS tidak menemukan satu pun
     *  nilai — aturan sama seperti isTokenScanEmpty di MainActivity. */
    private boolean isUsageScanEmpty(String value) {
        if (value == null) return true;
        long[] r = ProfileStats.parseTokenResult2(value);
        if (r[1] >= 0 || r[2] >= 0 || r[3] >= 0) return false;
        String fr = ProfileStats.parseTokenReset(value, false);
        String xr = ProfileStats.parseTokenReset(value, true);
        return fr.isEmpty() && xr.isEmpty();
    }

    /** v3.2: lanjut ke kandidat URL berikut (atau selesai bila habis). */
    private void advanceUsageCandidate() {
        if (!usageReading) return;
        usageUrlIndex++;
        usageScans = 0;
        usageScanScheduled = false;
        usageTabTried = false;
        loadUsageCandidate();
    }

    /** v3.2: akhiri baca token (berhasil/gagal/batal) — hentikan
     *  pemuatan, buang callback tertunda. Nilai lama dipertahankan
     *  bila tidak ada hasil. */
    private void finishUsageRead() {
        usageReading = false;
        usageReadHandler.removeCallbacksAndMessages(null);
        if (usageWebView != null) {
            try { usageWebView.stopLoading(); } catch (Exception ignored) {}
        }
    }

    /**
     * v2.0: IKON SITUS MUSE — cari URL ikon (ICON_JS) lalu unduh ke
     * files/muse_icon.png untuk logo header halaman awal. Hanya diunduh
     * bila file belum ada ATAU URL-nya berubah dari yang tercatat
     * (KEY_MUSE_ICON_URL di PREF_SETTINGS). Dijalankan tiap halaman
     * selesai dimuat — murah karena guard di atas. Gagal apa pun
     * (tidak ketemu / bukan gambar / decode gagal, mis. .ico/.svg) =
     * diam saja, header tetap huruf "M".
     */
    private void fetchMuseIcon() {
        if (webView == null || iconFetching) return;
        final String storedUrl = MainActivity.settingsPrefs(this)
                .getString(MainActivity.KEY_MUSE_ICON_URL, "");
        if (ProfileAvatar.hasMuseIcon(this) && !storedUrl.isEmpty()) return;
        iconFetching = true;
        webView.evaluateJavascript(ICON_JS, new ValueCallback<String>() {
            @Override public void onReceiveValue(String value) {
                iconFetching = false;
                if (value == null) return;
                String url = AvatarPick.normalizeUrl(
                        AvatarPick.unescapeJsString(value));
                if (!AvatarPick.isUsableAvatarUrl(url)) return;
                if (url.equals(storedUrl)
                        && ProfileAvatar.hasMuseIcon(BrowserActivity.this)) return;
                downloadMuseIcon(url);
            }
        });
    }

    /**
     * v2.0: unduh ikon situs di thread background (bukan UI thread),
     * lalu simpan sebagai files/muse_icon.png (di-downscale ke maks
     * 128px). Cookie sesi WebView ikut dikirim (header Cookie) supaya
     * URL ikon yang butuh login tetap bisa diunduh. Gagal apa pun
     * (timeout, bukan gambar, decode gagal) = diam saja, header tetap
     * huruf "M". Tidak pernah crash / menampilkan gambar rusak.
     */
    private void downloadMuseIcon(final String url) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                Bitmap bmp = null;
                HttpURLConnection conn = null;
                try {
                    conn = (HttpURLConnection) new URL(url).openConnection();
                    conn.setConnectTimeout(8000);
                    conn.setReadTimeout(8000);
                    conn.setInstanceFollowRedirects(true);
                    conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                    String cookie = CookieManager.getInstance().getCookie(url);
                    if (cookie != null && !cookie.isEmpty()) {
                        conn.setRequestProperty("Cookie", cookie);
                    }
                    conn.connect();
                    int code = conn.getResponseCode();
                    if (code < 200 || code >= 300) return;
                    String ct = conn.getContentType();
                    if (ct != null && !ct.toLowerCase(Locale.ROOT).startsWith("image/")) return;
                    InputStream in = conn.getInputStream();
                    byte[] data = ProfileAvatar.readCapped(in, 2 * 1024 * 1024);
                    try { in.close(); } catch (Exception ignored) {}
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(data, 0, data.length, o);
                    if (o.outWidth <= 0 || o.outHeight <= 0) return;
                    o.inJustDecodeBounds = false;
                    o.inSampleSize = AvatarPick.sampleSizeFor(
                            o.outWidth, o.outHeight, ProfileAvatar.MAX_PX);
                    o.inPreferredConfig = Bitmap.Config.RGB_565;
                    bmp = BitmapFactory.decodeByteArray(data, 0, data.length, o);
                    if (bmp == null) return;
                } catch (Exception e) {
                    return; // unduhan/decode gagal — tetap huruf "M".
                } finally {
                    if (conn != null) conn.disconnect();
                }
                if (bmp == null) return;
                final boolean saved = ProfileAvatar.saveMuseIcon(
                        BrowserActivity.this, bmp);
                bmp.recycle();
                if (!saved) return;
                MainActivity.settingsPrefs(BrowserActivity.this)
                        .edit().putString(MainActivity.KEY_MUSE_ICON_URL, url).apply();
            }
        }).start();
    }

    /**
     * v1.9: pindai ulang avatar 1/3/5 detik sesudah halaman selesai
     * dimuat — avatar akun bisa lazy-load (muncul belakangan) sehingga
     * pindaian pertama saat onPageFinished belum menemukannya (inilah
     * yang diduga terjadi pada v1.8 di HP Wily). Runnable-nya sendiri
     * berhenti bila avatar sudah ada / avatar manual / sudah logout.
     */
    private void scheduleAvatarRetries() {
        avatarRetryHandler.removeCallbacks(avatarRetryRunnable);
        avatarRetryHandler.postDelayed(avatarRetryRunnable, 1000);
        avatarRetryHandler.postDelayed(avatarRetryRunnable, 3000);
        avatarRetryHandler.postDelayed(avatarRetryRunnable, 5000);
    }

    /**
     * v1.8: ambil URL foto avatar akun dari halaman muse.ai (AVATAR_JS).
     * Dijalankan tiap halaman selesai dimuat saat sudah login, supaya
     * foto profil yang berubah di muse.ai ikut berubah di aplikasi.
     * Kalau URL sama dengan yang sudah tersimpan DAN file avatar sudah
     * ada, unduhan dilewati (tidak buang kuota tiap load). Kalau URL
     * tidak ketemu / tidak valid, diam saja — avatar tetap logo "M".
     * Hanya URL gambar yang diambil; isi chat/pesan TIDAK dibaca.
     * v1.9: DILEWATI bila avatar profil ini DIPILIH MANUAL — foto
     * pilihan pengguna lebih diutamakan dan tidak boleh tertimpa hasil
     * deteksi otomatis.
     */
    private void fetchAccountAvatar() {
        if (webView == null || avatarFetching) return;
        if (prefs(profileId).getBoolean(MainActivity.KEY_AVATAR_MANUAL, false)) return;
        // Tangkap id profil SEKARANG — callback JavaScript bisa datang
        // sesudah pengguna pindah profil; URL avatar harus disimpan
        // untuk profil yang halamannya dipindai, bukan profil yang aktif
        // belakangan.
        final int pid = profileId;
        avatarFetching = true;
        webView.evaluateJavascript(AVATAR_JS, new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                avatarFetching = false;
                if (value == null) return;
                String raw = AvatarPick.unescapeJsString(value);
                String url = AvatarPick.normalizeUrl(raw);
                if (!AvatarPick.isUsableAvatarUrl(url)) return;
                String storedUrl = prefs(pid).getString(MainActivity.KEY_AVATAR_URL, "");
                if (url.equals(storedUrl)
                        && ProfileAvatar.hasAvatar(BrowserActivity.this, pid)) {
                    return; // avatar sudah yang terbaru — tidak perlu unduh lagi.
                }
                downloadAvatar(pid, url);
            }
        });
    }

    /**
     * v1.8: unduh gambar avatar di thread background (bukan UI thread),
     * lalu simpan sebagai files/avatar_<id>.png (di-downscale ke maks
     * 128px). Cookie sesi WebView ikut dikirim (header Cookie) supaya
     * URL avatar yang butuh login tetap bisa diunduh — cookie itu milik
     * pengguna sendiri dan hanya dipakai untuk mengambil foto avatarnya.
     * Gagal apa pun (timeout, bukan gambar, decode gagal) = diam saja,
     * avatar tetap logo "M". Tidak pernah crash / menampilkan gambar rusak.
     */
    private void downloadAvatar(final int pid, final String url) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                Bitmap bmp = null;
                HttpURLConnection conn = null;
                try {
                    conn = (HttpURLConnection) new URL(url).openConnection();
                    conn.setConnectTimeout(8000);
                    conn.setReadTimeout(8000);
                    conn.setInstanceFollowRedirects(true);
                    conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                    String cookie = CookieManager.getInstance().getCookie(url);
                    if (cookie != null && !cookie.isEmpty()) {
                        conn.setRequestProperty("Cookie", cookie);
                    }
                    conn.connect();
                    int code = conn.getResponseCode();
                    if (code < 200 || code >= 300) return;
                    String ct = conn.getContentType();
                    if (ct != null && !ct.toLowerCase(Locale.ROOT).startsWith("image/")) return;
                    InputStream in = conn.getInputStream();
                    byte[] data = ProfileAvatar.readCapped(in, 2 * 1024 * 1024);
                    try { in.close(); } catch (Exception ignored) {}
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(data, 0, data.length, o);
                    if (o.outWidth <= 0 || o.outHeight <= 0) return;
                    o.inJustDecodeBounds = false;
                    o.inSampleSize = AvatarPick.sampleSizeFor(
                            o.outWidth, o.outHeight, ProfileAvatar.MAX_PX);
                    o.inPreferredConfig = Bitmap.Config.RGB_565;
                    bmp = BitmapFactory.decodeByteArray(data, 0, data.length, o);
                    if (bmp == null) return;
                } catch (Exception e) {
                    return; // unduhan/decode gagal — tetap logo "M".
                } finally {
                    if (conn != null) conn.disconnect();
                }
                if (bmp == null) return;
                // v1.9: jangan timpa avatar MANUAL — pengguna bisa saja
                // memilih foto saat unduhan otomatis sedang berjalan.
                if (prefs(pid).getBoolean(MainActivity.KEY_AVATAR_MANUAL, false)) return;
                final boolean saved = ProfileAvatar.saveAvatar(
                        BrowserActivity.this, pid, bmp);
                bmp.recycle();
                if (!saved) return;
                prefs(pid).edit().putString(MainActivity.KEY_AVATAR_URL, url).apply();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        invalidateAvatarCache();
                        updateToolbar();
                    }
                });
            }
        }).start();
    }

    /** v1.5: WebView SELALU mode HP. Tombol MODE
     *  dihapus dari kartu atas permintaan Wily ("itu apaan dah").
     *  v3.3: UA yang dipakai SELALU UA Chrome mobile tanpa penanda
     *  WebView (chromeUa) — JANGAN kembalikan ke defaultUa (UA
     *  bawaan mengandung "; wv" / "Version/4.0" dan muse.ai bisa
     *  menyembunyikan tombol telepon). Dipanggil saat buka + pindah
     *  akun; setupWebView sudah menghitung chromeUa sebelumnya. */
    private void applyMode() {
        WebSettings s = webView.getSettings();
        String ua = chromeUa != null ? chromeUa
                : ProfileStats.chromeUserAgent(s.getUserAgentString());
        chromeUa = ua;
        s.setUserAgentString(ua);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(false);
    }

    private StateStore prefs(int id) {
        // v3.17: StateStore segar dari disk — tulisan proses ini
        // (:spaceN) langsung terlihat proses utama & sebaliknya.
        return MainActivity.profilePrefs(this, id);
    }

    // ---------- Cookie save / restore / clear ----------

    /** Simpan cookie muse.ai profil ini ke StateStore privat
     *  (v3.17). Mengembalikan string cookie LIVE apa adanya.
     *  v3.18 (laporan Wily 19 Des 2026: logout sendiri sesudah
     *  beberapa hari): snapshot TIDAK lagi ditimpa tanpa syarat.
     *  Bacaan live tanpa cookie sesi (CookieManager belum
     *  termuat, halaman error, logout belum terkoroborasi) tidak
     *  boleh mengosongkan snapshot sesi yang bagus —
     *  LoginStatus.shouldReplaceCookieSnapshot yang memutuskan.
     *  Snapshot segar ber-cookie-sesi dicap KEY_COOKIES_SAVED_AT
     *  (kesegaran untuk koroborasi auth/check) dan mereset
     *  streak INVALID lama (vonis atas cookie lama tidak lagi
     *  relevan). CookieManager selalu di-flush ke disk. */
    private String saveCookies(int id) {
        CookieManager cm = CookieManager.getInstance();
        Map<String, String> byName = new LinkedHashMap<String, String>();
        for (String domain : new String[]{"https://muse.ai", "https://www.muse.ai"}) {
            String raw = cm.getCookie(domain);
            if (raw == null) continue;
            for (String part : raw.split(";")) {
                String t = part.trim();
                int eq = t.indexOf('=');
                if (eq > 0) byName.put(t.substring(0, eq).trim(), t);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (String v : byName.values()) {
            if (sb.length() > 0) sb.append("; ");
            sb.append(v);
        }
        // v3.0 (BUG A): saring sekali lagi lewat dedupeCookieString —
        // getCookie bisa mengembalikan entri yang sama dua kali (dua
        // path/domain); string tersimpan tidak boleh punya duplikat.
        String live = LoginStatus.dedupeCookieString(sb.toString());
        String stored = prefs(id).getString(MainActivity.KEY_COOKIES, "");
        if (LoginStatus.shouldReplaceCookieSnapshot(live, stored)) {
            StateStore.Editor e = prefs(id).edit()
                    .putString(MainActivity.KEY_COOKIES, live);
            if (LoginStatus.authCookieCount(live) > 0) {
                e.putLong(MainActivity.KEY_COOKIES_SAVED_AT,
                        System.currentTimeMillis());
                e.remove(MainActivity.KEY_AUTH_INVALID_STREAK)
                        .remove(MainActivity.KEY_AUTH_INVALID_FIRST);
            }
            e.apply();
        }
        cm.flush();
        return live;
    }

    /** Pulihkan cookie tersimpan profil ini ke WebView, lalu jalankan `after`. */
    private void restoreCookies(int id, final Runnable after) {
        String stored = prefs(id).getString(MainActivity.KEY_COOKIES, "");
        CookieManager cm = CookieManager.getInstance();
        if (stored == null || stored.trim().isEmpty()) {
            if (after != null) after.run();
            return;
        }
        // setCookie per cookie; tunggu yang terakhir selesai, lalu flush + lanjut.
        // Guard: callback bisa jalan sinkron di sebagian perangkat, jadi `after`
        // tidak boleh dieksekusi dua kali.
        final String[] parts = stored.split(";");
        final int[] done = {0};
        final boolean[] afterDone = {false};
        final Runnable runAfterOnce = new Runnable() {
            @Override
            public void run() {
                if (afterDone[0]) return;
                afterDone[0] = true;
                CookieManager.getInstance().flush();
                if (after != null) after.run();
            }
        };
        for (String rawPart : parts) {
            final String cookie = rawPart.trim();
            if (!cookie.contains("=")) {
                done[0]++;
                continue;
            }
            // v3.18: pasang sebagai cookie PERSISTEN (Path/Secure/
            // Expires) — restore "nama=nilai" polos menurunkan
            // cookie persisten jadi session cookie yang bisa
            // hilang saat proses mati/reboot ("logout sendiri").
            final String persistent = LoginStatus.persistentCookie(
                    cookie, System.currentTimeMillis());
            cm.setCookie("https://muse.ai", persistent, new ValueCallback<Boolean>() {
                @Override
                public void onReceiveValue(Boolean value) {
                    CookieManager.getInstance().setCookie(
                            "https://www.muse.ai", persistent, null);
                    done[0]++;
                    if (done[0] >= parts.length) runAfterOnce.run();
                }
            });
        }
        if (done[0] >= parts.length) runAfterOnce.run();
    }

    /** Hapus semua cookie + storage WebView, jalankan `after` setelah callback selesai. */
    /** v2.3: HANYA hapus COOKIE (sesi), tunggu callback removeAllCookies.
     *  Dipakai PINDAH AKUN dan BUKA PROFIL (onCreate, v2.9) — WebStorage /
     *  localStorage + cache TIDAK disentuh supaya halaman dimuat cepat
     *  dari cache dan SPA muse.ai tidak kehilangan state (dulu penghapusan
     *  itu yang bikin halaman dimuat dingin + "Kesalahan Aplikasi" saat
     *  switch, dan muat dingin + layar hitam lama saat buka). Isolasi
     *  sesi tetap terjaga: akun login ditentukan cookie, dan cookie lama
     *  sudah bersih sebelum cookie target dipulihkan. v2.9: method
     *  clearWebViewData (penuh: cookie + WebStorage + clearCache +
     *  clearFormData) DIHAPUS — tidak ada lagi pemanggilnya, dan tidak
     *  boleh ada lagi clearCache di alur buka/ganti. */
    private void clearCookiesOnly(final Runnable after) {
        CookieManager cm = CookieManager.getInstance();
        cm.removeAllCookies(new ValueCallback<Boolean>() {
            @Override
            public void onReceiveValue(Boolean value) {
                CookieManager.getInstance().flush();
                if (after != null) after.run();
            }
        });
    }

    /** v2.3/v2.9: overlay loading — latar BG tidak transparan (menutupi
     *  chat lama + layar hitam WebView), spinner + teks. Dibangun sekali
     *  di onCreate (lihat webFrame), dipakai ulang untuk PINDAH AKUN
     *  ("Beralih ke <nama>...") DAN MUAT AWAL / navigasi ("Memuat
     *  muse.ai..."). v2.9: overlay HANYA turun bila konten benar-benar
     *  ter-render (startRenderPoll) — bukan di onPageFinished. */
    private LinearLayout buildLoadingOverlay() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(android.view.Gravity.CENTER);
        box.setBackgroundColor(BG);
        box.setPadding(dp(24), dp(24), dp(24), dp(24));
        ProgressBar spin = new ProgressBar(this);
        spin.setIndeterminate(true);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        spLp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        spLp.setMargins(0, 0, 0, dp(12));
        spin.setLayoutParams(spLp);
        box.addView(spin);
        TextView t = new TextView(this);
        t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        t.setTextSize(13);
        t.setTextColor(TEXT);
        t.setGravity(android.view.Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        box.addView(t);
        loadingOverlayText = t;
        return box;
    }

    /**
     * Tampilkan overlay loading dengan teks yang diberikan. Watchdog
     * 15 detik dijadwalkan: bila load tidak kunjung selesai (mis.
     * onPageFinished tidak datang), overlay tetap turun sendiri —
     * tidak boleh nyangkut selamanya.
     */
    private void showLoadingOverlay(String text) {
        if (loadingOverlay == null) return;
        if (loadingOverlayText != null && text != null) {
            loadingOverlayText.setText(text);
        }
        loadingOverlay.setVisibility(View.VISIBLE);
        // Overlay harus di atas WebView (z-order = urutan addView) —
        // bringToFront menjaga bila errorView sempat naik.
        loadingOverlay.bringToFront();
        loadingSeq++;
        loadingWatchdogSeq = loadingSeq;
        loadingHandler.removeCallbacks(loadingWatchdogRunnable);
        loadingHandler.postDelayed(loadingWatchdogRunnable, 15000);
    }

    private void hideLoadingOverlay() {
        loadingHandler.removeCallbacks(loadingPollRunnable);
        loadingHandler.removeCallbacks(loadingWatchdogRunnable);
        if (loadingOverlay != null) loadingOverlay.setVisibility(View.GONE);
    }

    /**
     * v2.9: mulai polling render sesudah onPageFinished — overlay turun
     * HANYA bila RENDER_CHECK_JS '1' (konten benar-benar ter-render),
     * dicek tiap 400 ms; bila 10 detik belum ter-render, turun paksa
     * (fallback). Dipanggil dari onPageFinished, bukan hide langsung.
     */
    private void startRenderPoll() {
        if (loadingOverlay == null
                || loadingOverlay.getVisibility() != View.VISIBLE) {
            return; // tidak ada overlay yang menunggu — tidak perlu polling
        }
        loadingPollDeadlineMs = System.currentTimeMillis() + 10000;
        loadingHandler.removeCallbacks(loadingPollRunnable);
        loadingHandler.post(loadingPollRunnable);
    }

    /** v2.3: cek SEKARANG apakah halaman menampilkan error boundary SPA
     *  muse.ai ("Kesalahan Aplikasi"). Bila ya dan belum pernah reload
     *  untuk load ini, reload OTOMATIS SEKALI. */
    private void checkAppErrorNow() {
        if (webView == null || appErrorReloadedThisLoad || pageLoadFailed) return;
        try {
            webView.evaluateJavascript(ERROR_CHECK_JS, new ValueCallback<String>() {
                @Override public void onReceiveValue(String value) {
                    if (webView == null || isFinishing() || isDestroyed()) return;
                    if (appErrorReloadedThisLoad || pageLoadFailed) return;
                    boolean err = value != null
                            && value.replace("\"", "").trim().equals("1");
                    if (!err) return;
                    appErrorReloadedThisLoad = true;
                    webView.reload();
                }
            });
        } catch (Exception ignored) {
        }
    }

    /** v2.3: cek tunda 1,5 detik sesudah load — error boundary SPA bisa
     *  muncul belakangan (render async). Dijaga appErrorCheckSeq supaya
     *  cek dari load lama tidak me-reload halaman baru. */
    private int appErrorCheckSeq = -1;
    private final Runnable appErrorCheckRunnable = new Runnable() {
        @Override public void run() {
            if (appErrorCheckSeq != pageLoadSeq) return; // load sudah berganti
            checkAppErrorNow();
        }
    };

    private void scheduleAppErrorCheck() {
        appErrorCheckSeq = pageLoadSeq;
        appErrorHandler.removeCallbacks(appErrorCheckRunnable);
        appErrorHandler.postDelayed(appErrorCheckRunnable, 1500);
    }

    /** v2.3: Ganti profil — simpan -> bersihkan HANYA COOKIE (tunggu
     *  callback) -> pulihkan -> jeda singkat -> load URL tujuan.
     *  WebStorage + cache TIDAK LAGI dihapus saat switch (dulu itu yang
     *  bikin halaman dimuat dingin + SPA menabrak "Kesalahan Aplikasi").
     *  Overlay loading "Beralih ke <nama>..." tampil selama proses;
     *  switching=false sesudah load dimulai. Guard try/catch supaya
     *  switching tidak pernah nyangkut true bila ada yang gagal. */
    private void switchProfile(final int targetId) {
        if (switching || targetId == profileId) return;
        // v3.7: PINDAH PROSES, bukan tukar cookie. Profil target
        // terisolasi hidup di proses :spaceN-nya sendiri — simpan
        // cookie profil ini dulu, tutup activity ini, buka activity
        // target (proses target membaca sesinya sendiri). Cookie swap
        // in-place HANYA untuk target legacy (id > 7 / HP < API 28).
        if (Isolation.isIsolatedSlot(targetId)
                && MuseMultiApp.isIsolationSupported()) {
            try {
                saveCookies(profileId);
            } catch (Exception ignored) {
            }
            Class<?> targetCls;
            try {
                targetCls = Class.forName(
                        Isolation.browserActivityClassName(targetId,
                                    MuseMultiApp.isIsolationSupported()));
            } catch (ClassNotFoundException e) {
                targetCls = BrowserActivity.class;
            }
            Intent it = new Intent(this, targetCls);
            it.putExtra("profileId", targetId);
            it.putExtra("profileName",
                    MainActivity.getProfileName(this, targetId));
            startActivity(it);
            finish();
            return;
        }
        switching = true;
        // v1.9: batalkan retry avatar profil lama.
        avatarRetryHandler.removeCallbacks(avatarRetryRunnable);
        appErrorHandler.removeCallbacks(appErrorCheckRunnable);
        loadRetryCount = 0; // profil baru = hitungan retry baru.
        final String targetName = MainActivity.getProfileName(this, targetId);
        showLoadingOverlay("Beralih ke " + targetName + "...");
        try {
            saveCookies(profileId);
        } catch (Exception ignored) {
        }
        clearCookiesOnly(new Runnable() {
            @Override
            public void run() {
                restoreCookies(targetId, new Runnable() {
                    @Override
                    public void run() {
                        // Jeda singkat: cookie target benar-benar menetap
                        // (flush) sebelum URL dimuat.
                        switchHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                if (isFinishing() || isDestroyed() || webView == null) {
                                    switching = false;
                                    hideLoadingOverlay();
                                    return;
                                }
                                try {
                                    profileId = targetId;
                                    profileName = targetName;
                                    setActiveProfileMarker(targetId);
                                    applyMode();
                                    updateToolbar();
                                    // v1.7: lewat helper — koneksi diperiksa dulu.
                                    // v3.4: terapkan proxy profil TARGET dulu
                                    // (profileId sudah = targetId) baru muat.
                                    applyProxyThenLoad();
                                } catch (Exception ignored) {
                                    hideLoadingOverlay();
                                } finally {
                                    switching = false;
                                }
                            }
                        }, 400);
                    }
                });
            }
        });
    }

    /** v2.3: tandai profil yang sedang dibuka di browser (dibaca kartu
     *  MainActivity — "(aktif)" realtime). Dihapus di onDestroy. */
    private void setActiveProfileMarker(int id) {
        MainActivity.settingsPrefs(this)
                .edit().putInt(MainActivity.KEY_ACTIVE_PROFILE, id).apply();
    }

    private void clearActiveProfileMarker() {
        // v3.19: hanya pemilik penanda yang boleh menghapusnya —
        // Browser lama yang ditutup tidak menghapus penanda Browser
        // baru sesudah switch terisolasi.
        StateStore sp = MainActivity.settingsPrefs(this);
        if (sp.getInt(MainActivity.KEY_ACTIVE_PROFILE, -1) == profileId) {
            sp.edit().remove(MainActivity.KEY_ACTIVE_PROFILE).apply();
        }
    }

    private void showProfilePicker() {
        if (switching) return;
        // v1.5: tampilkan SEMUA profil (jumlah dinamis, tanpa batas) dengan
        // waktu login per baris. Dialog custom (bukan setItems) supaya
        // durasi login bisa berdetik realtime dan baris tidak kepotong.
        final int total = MainActivity.getProfileCount(this);
        pickerTimerViews.clear();

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(8), dp(8), dp(8), dp(8));
        for (int i = 1; i <= total; i++) {
            list.addView(buildPickerRow(i));
            if (i < total) {
                View div = new View(this);
                div.setBackgroundColor(BORDER);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
                dlp.setMargins(dp(8), dp(4), dp(8), dp(4));
                div.setLayoutParams(dlp);
                list.addView(div);
            }
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);

        pickerDialog = new AlertDialog.Builder(this)
                .setTitle("Pindah profil Muse")
                .setView(scroll)
                .setNegativeButton("Batal", null)
                .create();
        pickerDialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) {
                pickerTimerHandler.removeCallbacks(pickerTimerRunnable);
            }
        });
        pickerDialog.show();
        // v2.1: dialog ikut tema aplikasi (lihat themeDialog) — baris
        // profil memakai warna TEXT/MUTED aplikasi yang di mode gelap
        // tidak terbaca di atas dialog putih bawaan.
        themeDialog(pickerDialog);
        startPickerTimer();
    }

    /**
     * v2.1: SAMAKAN DIALOG DENGAN TEMA APLIKASI (sama seperti
     * MainActivity.themeDialog): latar window = BG aplikasi, semua
     * TextView (judul + baris profil) = TEXT, tombol = GREEN. Dipanggil
     * SETELAH dialog.show().
     */
    private void themeDialog(AlertDialog d) {
        if (d == null) return;
        try {
            if (d.getWindow() != null) {
                d.getWindow().setBackgroundDrawable(
                        new android.graphics.drawable.ColorDrawable(BG));
            }
            android.view.View decor = d.getWindow() != null
                    ? d.getWindow().getDecorView() : null;
            if (decor != null) recolorDialogText(decor);
            android.widget.Button pb = d.getButton(AlertDialog.BUTTON_POSITIVE);
            if (pb != null) pb.setTextColor(GREEN);
            android.widget.Button nb = d.getButton(AlertDialog.BUTTON_NEGATIVE);
            if (nb != null) nb.setTextColor(GREEN);
            android.widget.Button zb = d.getButton(AlertDialog.BUTTON_NEUTRAL);
            if (zb != null) zb.setTextColor(GREEN);
        } catch (Exception ignored) {
        }
    }

    /** Traversal view dialog: semua TextView -> TEXT; EditText -> TEXT +
     *  hint MUTED (tombol diwarnai GREEN sesudah traversal oleh
     *  themeDialog, karena Button juga turunan TextView). */
    private void recolorDialogText(android.view.View v) {
        if (v instanceof android.widget.EditText) {
            android.widget.EditText et = (android.widget.EditText) v;
            et.setTextColor(TEXT);
            et.setHintTextColor(MUTED);
            return;
        }
        if (v instanceof TextView) {
            ((TextView) v).setTextColor(TEXT);
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                recolorDialogText(g.getChildAt(i));
            }
        }
    }

    /** Satu baris dialog: nama + durasi login realtime / belum login +
     *  "Login sejak HH:mm" atau "Terakhir login: ...". Rapi di 360px:
     *  monospace 12sp/11sp, single-line + ellipsize, tidak bertumpuk. */
    private LinearLayout buildPickerRow(final int pid) {
        final StateStore p = prefs(pid);
        final String stored = p.getString(MainActivity.KEY_COOKIES, "");
        final boolean confirmed = p.getBoolean(MainActivity.KEY_LOGIN_CONFIRMED, false);
        final boolean loggedIn = LoginStatus.isProfileLoggedIn(stored, confirmed);
        final int c = loggedIn ? LoginStatus.authCookieCount(stored) : 0;
        final long since = p.getLong(MainActivity.KEY_LOGIN_SINCE, 0);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(10), dp(10), dp(10), dp(10));
        // v2.6: baris profil AKTIF menonjol — border hijau + tint hijau
        // tipis (Wily 4 Des 2026 ~11:29 WIB: penanda "(aktif)" + titik
        // kecil saja tidak cukup jelas). Baris lain tetap polos.
        if (pid == profileId) row.setBackground(activeRowBg());
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (pickerDialog != null) pickerDialog.dismiss();
                switchProfile(pid);
            }
        });

        // v1.8: baris atas horizontal — avatar (foto akun bila login,
        // logo "M" bila belum) + kolom teks (nama, status, sub).
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        FrameLayout avatarBox = ProfileAvatar.avatarContainer(
                this, pid, 40, avatarBoxBg(), 12, GREEN);
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        avLp.setMargins(0, 0, dp(10), 0);
        avatarBox.setLayoutParams(avLp);
        ProfileAvatar.refreshAvatarContainer(this, pid, loggedIn, avatarBox);
        topRow.addView(avatarBox);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textCol.setLayoutParams(tcLp);
        topRow.addView(textCol);
        // v2.6: ikon centang di ujung kanan baris AKTIF (bersama "(aktif)"
        // hijau di nama + latar baris yang menonjol). Baris lain tanpa
        // centang. ImageView tidak clickable, jadi ketukan tetap ke row.
        if (pid == profileId) {
            android.widget.ImageView check = new android.widget.ImageView(this);
            check.setImageResource(R.drawable.ic_check);
            check.setColorFilter(GREEN);
            LinearLayout.LayoutParams ckLp = new LinearLayout.LayoutParams(dp(20), dp(20));
            ckLp.setMargins(dp(8), 0, 0, 0);
            check.setLayoutParams(ckLp);
            topRow.addView(check);
        }
        row.addView(topRow);

        TextView nameView = new TextView(this);
        // v2.0: nama tampil custom bila pernah diubah pengguna.
        nameView.setText(MainActivity.getProfileName(this, pid)
                + (pid == profileId ? "  (aktif)" : ""));
        nameView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        nameView.setTextSize(14);
        nameView.setTextColor(pid == profileId ? GREEN : TEXT);
        nameView.setSingleLine(true);
        nameView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        textCol.addView(nameView);

        TextView statusView = new TextView(this);
        statusView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        statusView.setTextSize(12);
        statusView.setSingleLine(true);
        statusView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        statusView.setPadding(0, dp(2), 0, 0);
        if (loggedIn) {
            statusView.setTextColor(GREEN);
            statusView.setText(since > 0
                    ? "LOGIN " + formatElapsed(System.currentTimeMillis() - since)
                            + "  •  " + c + " cookie"
                    : "LOGIN --:--:--  •  " + c + " cookie");
            pickerTimerViews.put(pid, statusView);
        } else {
            statusView.setTextColor(MUTED);
            statusView.setText("Belum login");
        }
        textCol.addView(statusView);

        TextView subView = new TextView(this);
        subView.setTypeface(Typeface.MONOSPACE);
        subView.setTextSize(11);
        subView.setTextColor(MUTED);
        subView.setSingleLine(true);
        subView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        subView.setPadding(0, dp(2), 0, 0);
        if (loggedIn && since > 0) {
            subView.setText("Login sejak " + new SimpleDateFormat("HH:mm",
                    Locale.getDefault()).format(new Date(since)));
            textCol.addView(subView);
        } else if (!loggedIn) {
            String hist = p.getString(MainActivity.KEY_LOGIN_HISTORY, "");
            if (hist != null && !hist.isEmpty()) {
                subView.setText("Terakhir login: " + hist.split("\\|")[0]);
                textCol.addView(subView);
            }
        }
        return row;
    }

    /** Latar kotak avatar di dialog (hijau tua + border hijau, sama
     *  dengan logo toolbar) — dipakai avatarContainer v1.8. */
    private GradientDrawable avatarBoxBg() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0xFF0F2A1E);
        d.setStroke(dp(2), GREEN);
        d.setCornerRadius(0);
        return d;
    }

    /** v2.6: latar baris profil AKTIF di dialog Pindah profil — tint
     *  hijau tipis (~18% alpha, terbaca di BG gelap maupun terang) +
     *  border hijau 2dp, sudut kotak sesuai tema pixel. */
    private GradientDrawable activeRowBg() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x2E4ADE80);
        d.setStroke(dp(2), GREEN);
        d.setCornerRadius(0);
        return d;
    }

    private void startPickerTimer() {
        pickerTimerHandler.removeCallbacks(pickerTimerRunnable);
        updatePickerTimers();
        pickerTimerHandler.postDelayed(pickerTimerRunnable, 1000);
    }

    /** Update HANYA teks durasi di dialog (tiap 1 detik). */
    private void updatePickerTimers() {
        long now = System.currentTimeMillis();
        for (java.util.Map.Entry<Integer, TextView> e : pickerTimerViews.entrySet()) {
            long since = prefs(e.getKey()).getLong(MainActivity.KEY_LOGIN_SINCE, 0);
            TextView tv = e.getValue();
            if (since <= 0) {
                tv.setText("LOGIN --:--:--");
                continue;
            }
            String stored = prefs(e.getKey()).getString(MainActivity.KEY_COOKIES, "");
            boolean confirmed = prefs(e.getKey()).getBoolean(
                    MainActivity.KEY_LOGIN_CONFIRMED, false);
            int cc = LoginStatus.isProfileLoggedIn(stored, confirmed)
                    ? LoginStatus.authCookieCount(stored) : 0;
            tv.setText("LOGIN " + formatElapsed(now - since) + "  •  " + cc + " cookie");
        }
    }

    /** Format konsisten HH:MM:SS — sama dengan timer di kartu profil. */
    private static String formatElapsed(long ms) {
        long s = ms / 1000;
        return String.format(Locale.getDefault(), "%02d:%02d:%02d",
                s / 3600, (s % 3600) / 60, s % 60);
    }



    // ---------- Lifecycle / Back ----------

    // v3.7: tiap sentuhan memperbarui "terakhir dipakai" kunci —
    // supaya tidak terkunci di tengah pemakaian (batas 3 menit idle).
    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        LockStore.touchSession(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveCookies(profileId);
        try { CookieManager.getInstance().flush(); } catch (Exception ignored) {}
        // v3.3: catat keadaan izin mikrofon saat dijeda (untuk
        // reload-on-grant di onResume).
        micGrantedAtPause = hasRecordAudioPermission();
        pauseSeen = true;
        // v2.1: hentikan guard gelap/terang + pindai token saat dijeda
        // (hemat baterai; dinyalakan lagi di onResume/applyWebTheme).
        cancelDarkGuards();
        tokenPeriodicHandler.removeCallbacks(tokenPeriodicRunnable);
        // v3.17: cek login periodik berhenti saat dijeda.
        stopLoginPeriodicCheck();
        if (webView != null) webView.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // v3.7: kunci PIN aktif + sesi sudah lewat 3 menit -> layar
        // kunci dulu (browser ditutup).
        if (LockStore.needsLock(this)) {
            Intent lock = new Intent(this, LockActivity.class);
            lock.putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_UNLOCK);
            startActivity(lock);
            finish();
            return;
        }
        LockStore.touchSession(this);
        // v3.7: daftar profil berubah saat dijeda (hapus profil, id
        // bergeser) -> tutup sendiri, jangan menulis cookie ke profil
        // yang salah.
        int gen = MainActivity.settingsPrefs(this)
                .getInt(MainActivity.KEY_PROFILE_GEN, 0);
        if (createdGeneration >= 0 && gen != createdGeneration) {
            Toast.makeText(this,
                    "Daftar profil berubah — browser ini ditutup supaya "
                            + "sesi tidak tertukar.",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        // v2.1: SYSTEM berubah saat dijeda (perangkat ganti mode gelap)
        // -> nilai gelap berubah -> recreate supaya config night baru
        // berlaku di WebView (login aman di cookie; URL dipulihkan).
        if (appliedDark != isDarkTheme()) {
            saveCookies(profileId);
            recreate();
            return;
        }
        // v3.3: izin mikrofon baru diberikan di Pengaturan saat dijeda
        // (false -> true) — muat ulang SEKALI supaya muse.ai
        // menampilkan tombol telepon. Tanpa reload, halaman yang
        // dimuat saat mic ditolak tetap menyembunyikan tombolnya.
        if (pauseSeen && !micGrantedAtPause
                && hasRecordAudioPermission() && webView != null) {
            webView.reload();
        }
        micGrantedAtPause = hasRecordAudioPermission();
        // Halaman bisa kehilangan filter gelap saat dijeda — terapkan
        // ulang tema web (menyalakan lagi guard periodik bila gelap).
        applyWebTheme();
        if (webView != null) webView.onResume();
        // v3.17: kembali ke panel — cek login SEKARANG + nyalakan
        // lagi cek periodik 3 dtk (bacaan selalu segar).
        checkPageLoginStatus(false);
        startLoginPeriodicCheck();
        startTokenPeriodicScan(); // v3.19: dulu mati sesudah pause
    }

    @Override
    public void onBackPressed() {
        if (menuVisible) {
            hideMenu();
            return;
        }
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        saveCurrentAndFinish();
    }

    private void saveCurrentAndFinish() {
        saveCookies(profileId);
        if (webView != null) {
            String url = webView.getUrl();
            if (url != null && OpenLinkActivity.isMuseAiUrl(url)) {
                prefs(profileId).edit()
                        .putString(MainActivity.KEY_LAST_URL, url)
                        .putLong(MainActivity.KEY_LAST_OPENED, System.currentTimeMillis())
                        .apply();
            }
        }
        finish();
    }

    @Override
    protected void onDestroy() {
        // v3.7: lepas receiver hapus sesi.
        if (wipeReceiver != null) {
            try {
                unregisterReceiver(wipeReceiver);
            } catch (Exception ignored) {
            }
            wipeReceiver = null;
        }
        pickerTimerHandler.removeCallbacks(pickerTimerRunnable);
        avatarRetryHandler.removeCallbacks(avatarRetryRunnable);
        retryHandler.removeCallbacks(retryRunnable);
        // v2.1: batalkan guard gelap/terang + retry token + pindai token.
        cancelDarkGuards();
        tokenPeriodicHandler.removeCallbacks(tokenPeriodicRunnable);
        tokenRetryHandler.removeCallbacks(tokenRetryRunnable);
        // v3.17: batalkan cek login periodik/retry.
        stopLoginPeriodicCheck();
        // v2.3: batalkan jeda switch + cek error tunda; browser ditutup
        // -> tidak ada lagi profil aktif.
        switchHandler.removeCallbacksAndMessages(null);
        appErrorHandler.removeCallbacksAndMessages(null);
        // v2.9: batalkan polling/watchdog overlay loading + buang
        // permintaan izin web yang tertunda (tidak boleh dijawab
        // sesudah activity hancur); callback chooser yang tertunda
        // dijawab batal supaya WebView tidak menggantung.
        loadingHandler.removeCallbacksAndMessages(null);
        // v3.2: batalkan baca token tersembunyi + hancurkan WebView-nya.
        chatWatchHandler.removeCallbacksAndMessages(null);
        usageReadHandler.removeCallbacksAndMessages(null);
        usageReading = false;
        if (usageWebView != null) {
            usageWebView.destroy();
            usageWebView = null;
        }
        pendingPermissionRequest = null;
        pendingChooserParams = null;
        if (fileChooserCallback != null) {
            fileChooserCallback.onReceiveValue(null);
            fileChooserCallback = null;
        }
        clearActiveProfileMarker();
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    /** v2.1: simpan state WebView (URL + riwayat + posisi scroll) supaya
     *  recreate() saat ganti tema tidak kehilangan halaman/chat. */
    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("profileId", profileId);
        if (webView != null) {
            try {
                webView.saveState(outState);
            } catch (Exception ignored) {
            }
        }
    }

    /** Pulihkan state WebView dari savedInstanceState; false bila tidak
     *  ada state yang bisa dipulihkan (panggil loadCurrentProfileUrl). */
    private boolean restoreWebViewState(Bundle savedState) {
        if (webView == null || savedState == null) return false;
        try {
            return webView.restoreState(savedState) != null;
        } catch (Exception ignored) {
            return false;
        }
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
