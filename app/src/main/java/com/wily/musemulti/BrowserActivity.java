package com.wily.musemulti;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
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
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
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
    private int profileId;
    private String profileName;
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
    // v1.9: DARK MODE HALAMAN WEB — injeksi CSS saat MALAM (best-effort).
    // filter invert pada html + invert balik pada img/video/canvas dan
    // elemen ber-background-image, supaya foto/gambar tetap normal
    // sementara teks + latar halaman jadi gelap. Dipasang ulang tiap
    // halaman selesai dimuat (halaman baru = DOM baru). ID unik
    // 'muse-multi-dark' mencegah injeksi ganda. Bila di HP Wily tidak
    // berpengaruh, halaman tetap seperti bawaan situs — tidak crash,
    // tidak ada error. (Penanda untuk tes Node: DARK_MODE_JS_BEGIN/END)
    private static final String DARK_MODE_JS =
            // DARK_MODE_JS_BEGIN
            "(function(){if(document.getElementById('muse-multi-dark'))return;"
            + "var s=document.createElement('style');s.id='muse-multi-dark';"
            + "s.textContent='html{filter:invert(1) hue-rotate(180deg) !important;"
            + "background:#0B1210 !important}"
            + "img,video,canvas,[style*=\"background-image\"]"
            + "{filter:invert(1) hue-rotate(180deg) !important}';"
            + "(document.head||document.documentElement).appendChild(s);})()";
            // DARK_MODE_JS_END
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        resolveTheme();
        profileId = getIntent().getIntExtra("profileId", 1);
        profileName = getIntent().getStringExtra("profileName");
        if (profileName == null) profileName = "Akun Muse " + profileId;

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

        TextView logo = new TextView(this);
        logo.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        logo.setTextSize(14);
        logo.setTextColor(GREEN);
        logo.setGravity(android.view.Gravity.CENTER);
        GradientDrawable logoBg = new GradientDrawable();
        logoBg.setColor(0xFF0F2A1E);
        logoBg.setStroke(dp(2), GREEN);
        logoBg.setCornerRadius(0);
        logo.setBackground(logoBg);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        logoLp.setMargins(0, 0, dp(10), 0);
        logo.setLayoutParams(logoLp);
        // Teks logo diisi di updateToolbar() (M1..M5, ikut ganti profil).
        logo.setId(View.generateViewId());
        toolbar.addView(logo);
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
        LinearLayout.LayoutParams logoImgLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        logoImgLp.setMargins(0, 0, dp(10), 0);
        toolbarLogoImg.setLayoutParams(logoImgLp);
        toolbar.addView(toolbarLogoImg);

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
        themeBtn.setBackground(themeBtnBg);
        themeBtn.setPadding(dp(10), dp(10), dp(10), dp(10));
        LinearLayout.LayoutParams themeBtnLp = new LinearLayout.LayoutParams(dp(40), dp(40));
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
        col.addView(toolbarLine);

        webView = new WebView(this);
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
        col.addView(webFrame);

        // Bar status bawah v1.2 (bukan overlay): profil + mode + status sesi,
        // di bawah WebView supaya tidak menutupi konten apa pun.
        View bottomLine = new View(this);
        bottomLine.setBackgroundColor(GREEN_DARK);
        bottomLine.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));
        col.addView(bottomLine);

        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        bottomBar.setBackgroundColor(TOOLBAR_BG);
        bottomBar.setPadding(dp(12), dp(8), dp(12), dp(8));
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
        // Pulihkan cookie profil ini, lalu buka URL terakhirnya.
        // v1.7: lewat loadCurrentProfileUrl() — koneksi diperiksa dulu,
        // kalau offline langsung tampil error rapi (bukan error mentah).
        restoreCookies(profileId, new Runnable() {
            @Override
            public void run() {
                loadCurrentProfileUrl();
            }
        });
    }

    // ---------- Tema MALAM/SIANG/SYSTEM (v1.5) ----------

    private String themeMode() {
        return getSharedPreferences(MainActivity.PREF_SETTINGS, MODE_PRIVATE)
                .getString(MainActivity.KEY_THEME, "system");
    }

    private boolean isDarkTheme() {
        String m = themeMode();
        if ("dark".equals(m)) return true;
        if ("light".equals(m)) return false;
        int night = getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return night == Configuration.UI_MODE_NIGHT_YES;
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

    private void cycleTheme() {
        String cur = themeMode();
        String next = "system".equals(cur) ? "dark"
                : "dark".equals(cur) ? "light" : "system";
        getSharedPreferences(MainActivity.PREF_SETTINGS, MODE_PRIVATE)
                .edit().putString(MainActivity.KEY_THEME, next).apply();
        recreate();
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
        if (toolbarTitle != null) toolbarTitle.setText(profileName);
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
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        }
        // v1.9: halaman web ikut GELAP saat tema MALAM (best-effort).
        // setForceDark (API 29+) membuat Chromium menggelapkan konten
        // web secara native — aman untuk layout. Ditambah injeksi CSS
        // invert di onPageFinished (applyDarkModeToPage). Bila tidak
        // berpengaruh di HP pengguna, halaman tetap seperti bawaan situs.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            s.setForceDark(isDarkTheme()
                    ? WebSettings.FORCE_DARK_ON : WebSettings.FORCE_DARK_OFF);
        }
        defaultUa = s.getUserAgentString();

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            cm.setAcceptThirdPartyCookies(webView, true);
        }

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                // Semua navigasi (termasuk login Google) tetap di dalam WebView.
                return false;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                // Navigasi baru dimulai: reset flag gagal + sembunyikan
                // tampilan error (kalau load baru ini gagal lagi, error
                // akan ditampilkan ulang oleh onReceivedError).
                pageLoadFailed = false;
                hideErrorView();
                // v1.9: batalkan retry avatar halaman sebelumnya.
                avatarRetryHandler.removeCallbacks(avatarRetryRunnable);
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
                    prefs(profileId).edit()
                            .putString(MainActivity.KEY_LAST_URL, url)
                            .putLong(MainActivity.KEY_LAST_OPENED, System.currentTimeMillis())
                            .apply();
                    saveCookies(profileId);
                    // v1.9: halaman web ikut gelap saat tema MALAM.
                    applyDarkModeToPage();
                    checkPageLoginStatus();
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
        webView.setWebChromeClient(new WebChromeClient());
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
     * Dijalankan tiap halaman selesai load. JavaScript hanya memeriksa
     * tombol login yang TERLIHAT (button/a/[role=button]/submit berisi
     * "Log in"/"Sign in"/"Masuk") — isi chat/pesan TIDAK dibaca sama
     * sekali. Isi halaman chat yang kebetulan mengandung kata "masuk"
     * tidak ikut terhitung karena yang diperiksa hanya elemen klik,
     * bukan teks halaman mentah.
     * Flag true hanya bila halaman TIDAK menampilkan tombol login DAN ada
     * cookie penanda login bernilai token. Kalau DOM muse.ai ternyata
     * memakai elemen login yang tidak tertangkap selector ini, flag tetap
     * false (aman: status tampil BELUM LOGIN, pengguna tetap bisa memakai
     * WebView seperti biasa).
     */
    private void checkPageLoginStatus() {
        if (webView == null) return;
        String js = "(function(){var els=document.querySelectorAll('button,a,[role=button],input[type=submit]');"
                + "for(var i=0;i<els.length;i++){var t=((els[i].innerText||els[i].value||'').toLowerCase()).trim();"
                + "if(/log\\s*in|sign\\s*in|^masuk$/.test(t))return '0';}return '1';})()";
        webView.evaluateJavascript(js, new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                if (value == null) return;
                String v = value.replace("\"", "").trim();
                boolean pageShowsLoggedOut = "0".equals(v);
                boolean wasConfirmed = prefs(profileId).getBoolean(
                        MainActivity.KEY_LOGIN_CONFIRMED, false);
                boolean confirmed = !pageShowsLoggedOut
                        && LoginStatus.authCookieCount(prefs(profileId)
                                .getString(MainActivity.KEY_COOKIES, "")) > 0;
                if (confirmed == wasConfirmed) {
                    // v1.8: sudah login dan halaman dimuat lagi — cek ulang
                    // avatar (foto profil bisa berubah di muse.ai).
                    if (confirmed) fetchAccountAvatar();
                    updateToolbar();
                    return;
                }
                SharedPreferences.Editor e = prefs(profileId).edit()
                        .putBoolean(MainActivity.KEY_LOGIN_CONFIRMED, confirmed);
                if (confirmed) {
                    e.putLong(MainActivity.KEY_LOGIN_SINCE, System.currentTimeMillis());
                    e.apply();
                    MainActivity.recordLoginEvent(BrowserActivity.this, profileId);
                    fetchAccountAvatar();
                } else {
                    e.remove(MainActivity.KEY_LOGIN_SINCE).apply();
                    // v1.8: logout — hapus avatar, kembali ke logo "M".
                    // v1.9: hapus juga flag avatar manual.
                    ProfileAvatar.deleteAvatar(BrowserActivity.this, profileId);
                    prefs(profileId).edit().remove(MainActivity.KEY_AVATAR_URL)
                            .remove(MainActivity.KEY_AVATAR_MANUAL).apply();
                    invalidateAvatarCache();
                }
                updateToolbar();
            }
        });
    }

    /**
     * v1.9: halaman web ikut GELAP saat tema MALAM (best-effort, bersama
     * setForceDark di setupWebView). Injeksi CSS invert dipasang ulang
     * tiap halaman selesai dimuat. Bila tidak berpengaruh di HP pengguna,
     * halaman tetap seperti bawaan situs — tidak crash, tidak ada error.
     * Hanya dijalankan saat tema gelap; saat tema terang tidak ada yang
     * diinjeksikan (dan recreate() saat ganti tema membangun WebView baru
     * tanpa style lama).
     */
    private void applyDarkModeToPage() {
        if (webView == null || !isDarkTheme()) return;
        try {
            webView.evaluateJavascript(DARK_MODE_JS, null);
        } catch (Exception ignored) {
            // WebView belum siap — halaman tetap seperti bawaan situs.
        }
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

    /** v1.5: WebView SELALU mode HP (User-Agent bawaan). Tombol MODE
     *  dihapus dari kartu atas permintaan Wily ("itu apaan dah"). */
    private void applyMode() {
        WebSettings s = webView.getSettings();
        s.setUserAgentString(defaultUa);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(false);
    }

    private SharedPreferences prefs(int id) {
        return getSharedPreferences(MainActivity.PREF_PREFIX + id, MODE_PRIVATE);
    }

    // ---------- Cookie save / restore / clear ----------

    /** Simpan cookie muse.ai profil ini ke SharedPreferences privat. */
    private void saveCookies(int id) {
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
        prefs(id).edit().putString(MainActivity.KEY_COOKIES, sb.toString()).apply();
        cm.flush();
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
            cm.setCookie("https://muse.ai", cookie, new ValueCallback<Boolean>() {
                @Override
                public void onReceiveValue(Boolean value) {
                    CookieManager.getInstance().setCookie(
                            "https://www.muse.ai", cookie, null);
                    done[0]++;
                    if (done[0] >= parts.length) runAfterOnce.run();
                }
            });
        }
        if (done[0] >= parts.length) runAfterOnce.run();
    }

    /** Hapus semua cookie + storage WebView, jalankan `after` setelah callback selesai. */
    private void clearWebViewData(final Runnable after) {
        CookieManager cm = CookieManager.getInstance();
        cm.removeAllCookies(new ValueCallback<Boolean>() {
            @Override
            public void onReceiveValue(Boolean value) {
                WebStorage.getInstance().deleteAllData();
                if (webView != null) {
                    webView.clearCache(true);
                    webView.clearHistory();
                    webView.clearFormData();
                }
                CookieManager.getInstance().flush();
                if (after != null) after.run();
            }
        });
    }

    /** Ganti profil: simpan -> bersihkan (tunggu) -> pulihkan -> load URL tujuan. */
    private void switchProfile(final int targetId) {
        if (switching || targetId == profileId) return;
        switching = true;
        // v1.9: batalkan retry avatar profil lama.
        avatarRetryHandler.removeCallbacks(avatarRetryRunnable);
        loadRetryCount = 0; // profil baru = hitungan retry baru.
        Toast.makeText(this, "Menyimpan sesi " + profileName + "...", Toast.LENGTH_SHORT).show();
        saveCookies(profileId);
        final String targetName = "Akun Muse " + targetId;
        clearWebViewData(new Runnable() {
            @Override
            public void run() {
                restoreCookies(targetId, new Runnable() {
                    @Override
                    public void run() {
                        profileId = targetId;
                        profileName = targetName;
                        applyMode();
                        updateToolbar();
                        // v1.7: lewat helper — koneksi diperiksa dulu.
                        loadCurrentProfileUrl();
                        Toast.makeText(BrowserActivity.this,
                                "Beralih ke " + targetName, Toast.LENGTH_SHORT).show();
                        switching = false;
                    }
                });
            }
        });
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
        startPickerTimer();
    }

    /** Satu baris dialog: nama + durasi login realtime / belum login +
     *  "Login sejak HH:mm" atau "Terakhir login: ...". Rapi di 360px:
     *  monospace 12sp/11sp, single-line + ellipsize, tidak bertumpuk. */
    private LinearLayout buildPickerRow(final int pid) {
        final SharedPreferences p = prefs(pid);
        final String stored = p.getString(MainActivity.KEY_COOKIES, "");
        final boolean confirmed = p.getBoolean(MainActivity.KEY_LOGIN_CONFIRMED, false);
        final boolean loggedIn = LoginStatus.isProfileLoggedIn(stored, confirmed);
        final int c = loggedIn ? LoginStatus.authCookieCount(stored) : 0;
        final long since = p.getLong(MainActivity.KEY_LOGIN_SINCE, 0);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(10), dp(10), dp(10), dp(10));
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
        row.addView(topRow);

        TextView nameView = new TextView(this);
        nameView.setText("Akun Muse " + pid + (pid == profileId ? "  (aktif)" : ""));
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

    @Override
    protected void onPause() {
        super.onPause();
        saveCookies(profileId);
        if (webView != null) webView.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (appliedDark != isDarkTheme()) {
            recreate();
            return;
        }
        if (webView != null) webView.onResume();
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
            if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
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
        pickerTimerHandler.removeCallbacks(pickerTimerRunnable);
        avatarRetryHandler.removeCallbacks(avatarRetryRunnable);
        retryHandler.removeCallbacks(retryRunnable);
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
