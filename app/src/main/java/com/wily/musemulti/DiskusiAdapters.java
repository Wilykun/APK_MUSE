package com.wily.musemulti;

/**
 * DiskusiAdapters — adapter JS untuk panel Muse di Ruangan Diskusi
 * v3.7 (port DiskusiAdapters.kt seed949, HANYA situs Muse —
 * panel Claude TIDAK ADA di v3.7).
 *
 * MURNI Java (tanpa import Android) supaya bisa dites standalone.
 * Satu file ini satu-satunya tempat yang tahu DOM muse.ai.
 *
 * v3.11 (7 Des 2026, verdict HP Wily ~16:01 WIB: panel Diskusi
 * MASIH "AI engga mau balas" sesudah v3.10 — "cari di github coba
 * atau fix bisa engga"): selector + cara kirim v3.7–v3.10 TERBUKTI
 * SALAH dari riset GitHub (bukan tebakan):
 *  - duclm1x1/Muse-Chat-MCP, muse-driver.mjs (driver Playwright
 *    Chrome ASLI yang jalan — selector dipanen dari client JS /
 *    HAR muse.ai): komposer = [data-lexical-editor="true"] —
 *    LEXICAL contenteditable (framework editor Meta sendiri),
 *    root [data-hatch-composer-root]; kirim = tombol Enter
 *    (analytics "composer_enter_key") — TIDAK ADA tombol Send
 *    ber-aria-label; stop = [data-testid=
 *    "hatch-composer-stop-button"]; pesan = [data-message-item]
 *    dengan data-message-role user|assistant.
 *  - sunnycho100/ai-hub, docs/TEXT_INSERTION_RESEARCH.md +
 *    satyakiabhijit/Kairo issue #28: execCommand('insertText')
 *    GAGAL DIAM-DIAM pada editor Lexical/ProseMirror (teks
 *    terlihat di DOM tapi model internal editor tidak berubah,
 *    jadi pesan tidak bisa terkirim); textContent=... punya cacat
 *    yang sama; event sintetis (KeyboardEvent/InputEvent) tidak
 *    dipercaya editor (isTrusted=false) dan diabaikan.
 *  - seed949/muse-multi-hp DiskusiAdapters.kt: cara yang SAMA
 *    dengan v3.7–v3.10 kami (native setter / execCommand /
 *    tombol aria-label Send, tanpa verifikasi kirim) — kena
 *    tembok yang sama; BUKAN solusi.
 *  - ldjx7/multi-agent-account-manager + SantuyBosque/AI-Office:
 *    kirim lewat PROTOKOL NATIVE (jabat-tangan terenkripsi + soket
 *    ke server Meta) — DILARANG Wily
 *    (reverse-engineering tidak resmi, rawan flag). TIDAK DIPAKAI.
 *
 * AKAR MASALAH v3.10 (R1–R5, terbukti dari riset + kode + video):
 *  (R1) Komposer muse.ai adalah LEXICAL contenteditable, bukan
 *    textarea — "textarea pertama yang terlihat" bisa jadi kotak
 *    yang salah (mis. input prehydration), dan execCommand pada
 *    Lexical gagal diam-diam memperbarui model editor.
 *  (R2) Penugasan textContent langsung hanya mengecat DOM — model Lexical
 *    tetap kosong, tombol kirim tetap mati / teks hilang saat
 *    re-render.
 *  (R3) TIDAK ADA tombol Send ber-aria-label — klik kirim tidak
 *    mengenai apa-apa, lalu jatuh ke KeyboardEvent Enter
 *    SINTETIS yang diabaikan Lexical (untrusted + model kosong).
 *  (R4) Konfirmasi kirim v3.10 punya FALSE POSITIVE:
 *    "kotak kosong" membaca pemilih textarea pertama
 *    (bukan kotak yang diketik) dan "ekor teks di teks seluruh halaman"
 *    salah untuk komposer contenteditable — teks yang diketik
 *    tapi BELUM terkirim memang sudah ada di DOM — jadi kirim
 *    hantu "dikonfirmasi" dan kartu jadi "Menjawab" padahal AI
 *    tidak pernah menerima apa-apa. KEDUANYA DIHAPUS di v3.11.
 *  (R5) Balapan lintas proses: bringSelfToFront() jalan SEBELUM
 *    kirim — activity panel dijeda (WebView tak fokus) tepat
 *    saat JS kirim jalan.
 *
 * STRATEGI v3.11 (mengikuti driver di atas, disesuaikan ke
 * WebView Android — TANPA CDP/debugger, TANPA protokol native):
 *  - Cari komposer dengan URUTAN selector driver (Lexical dulu),
 *    pilih kandidat terbaik (skor: di dalam composer root,
 *    data-lexical-editor, urutan selector), tolak kotak di dalam
 *    header/nav/search; wajib terlihat.
 *  - Ketik lewat IME InputConnection (commitText) — padanan
 *    WebView dari pengetikan tepercaya (keyboard.insertText
 *    driver) — lalu execCommand, lalu native setter (textarea),
 *    lalu paste; TIAP strategi DIVERIFIKASI dengan membaca balik
 *    isi komposer (harus SAMA dengan teks terkirim). textContent
 *    TIDAK PERNAH dihitung sebagai ketik berhasil.
 *  - Kirim dengan KeyEvent Enter ASLI (dispatchKeyEvent di
 *    DiskusiActivity, bukan KeyboardEvent JS); fallback klik
 *    tombol TERAKHIR di [data-hatch-composer-action-slot] lalu
 *    Control+Enter; tombol aria-label Send hanya jalan terakhir.
 *  - "ok" HANYA bila pesan pengguna BARU dengan teks yang SAMA
 *    PERSIS muncul sebagai [data-message-item][data-message-role
 *    ="user"] (jumlah sebelum vs sesudah kirim). Kotak kosong /
 *    tombol Stop / ekor teks di body TIDAK PERNAH cukup sendiri.
 *
 * Hasil JS selalu string sederhana:
 *  - focus: "ready" | "no-input" | "not-empty" | "error:<pesan>"
 *  - type: "typed" | "failed" | "no-input" | "unsupported" |
 *    "error:<pesan>" | "timeout" (dari Activity, bukan JS)
 *  - composerText/kind: teks isi komposer / "textarea" |
 *    "lexical" | "other" | "none"
 *  - sendAction: "clicked" | "no-button" | "error:<pesan>"
 *  - userMessageCount: jumlah pesan pengguna dengan teks itu
 *    ("0", "1", ...)
 *  - readLast: teks pesan ("" kalau tidak ketemu)
 *  - isGenerating: "1" | "0"
 */
public final class DiskusiAdapters {

    private DiskusiAdapters() {}

    /** Kutip string Java menjadi literal string JSON ("..."). */
    static String jsonQuote(String s) {
        if (s == null) return "\"\"";
        StringBuilder sb = new StringBuilder(s.length() + 2);
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                    break;
            }
        }
        sb.append('"');
        return sb.toString();
    }

    private static String quoteArray(String[] items) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(jsonQuote(items[i]));
        }
        sb.append(']');
        return sb.toString();
    }

    /**
     * v3.11: pencari komposer BERSAMA — dipakai semua skrip kirim /
     * baca komposer. Urutan selector = urutan driver muse-driver.mjs
     * (duclm1x1/Muse-Chat-MCP): Lexical dulu, lalu textarea di dalam
     * composer root, input prehydration, contenteditable di dalam
     * root; selector lama (textarea sembarang / contenteditable /
     * role=textbox) HANYA jalan terakhir. Kandidat DISKOR (bukan
     * "pertama yang terlihat"): +10 bila di dalam
     * [data-hatch-composer-root], +5 bila data-lexical-editor, +
     * bonus urutan selector (selector awal = lebih spesifik).
     * DITOLAK: kotak di dalam header/nav/banner/search (kotak
     * pencari / navigasi bukan komposer chat), kotak tidak terlihat
     * (offsetParent null / lebar 0 — ini yang menolak input
     * prehydration yang tersembunyi bila editor Lexical ada).
     * Kembalikan elemen komposer terbaik, atau null.
     */
    private static final String FIND_BOX_FN =
            "function findBox(){"
            + "var root=document.querySelector("
            + "'[data-hatch-composer-root]');"
            + "function bad(el){try{return !!el.closest("
            + "'header,nav,[role=\"banner\"],[role=\"search\"],"
            + "[data-testid*=\"search\" i]');}catch(e){return false;}}"
            + "function vis(el){return !!el&&el.offsetParent!==null"
            + "&&el.getBoundingClientRect().width>0;}"
            + "var best=null,bestScore=-1;"
            + "for(var i=0;i<COMPOSER.length;i++){"
            + "var els=document.querySelectorAll(COMPOSER[i]);"
            + "for(var j=0;j<els.length;j++){var el=els[j];"
            + "if(!vis(el)||bad(el))continue;"
            + "var s=(COMPOSER.length-i);"
            + "if(root&&root.contains(el))s+=10;"
            + "if(el.getAttribute&&el.getAttribute("
            + "'data-lexical-editor')==='true')s+=5;"
            + "if(s>bestScore){bestScore=s;best=el;}}}"
            + "return best;}";

    /** v3.11: samakan dua teks untuk verifikasi (sisi Java) —
     *  spasi/baris baru dirapikan, lalu bandingkan persis. Dipakai
     *  DiskusiActivity untuk membandingkan isi komposer hasil baca
     *  balik dengan teks yang dikirim. */
    public static boolean sameText(String a, String b) {
        if (a == null || b == null) return false;
        String na = a.replaceAll("\\s+", " ").trim();
        String nb = b.replaceAll("\\s+", " ").trim();
        return na.equals(nb);
    }

    /**
     * v3.11: JS fokus editor + kosongkan + letakkan kursor di akhir.
     * Dipanggil SEBELUM mengetik (jalur IME commitText maupun JS):
     * IME butuh editor fokus + seleksi, execCommand butuh fokus.
     * Textarea: nilai dikosongkan lewat native setter + event
     * input. Contenteditable: select-all + execCommand('delete')
     * (perintah edit ASLI, bukan textContent — Lexical
     * memperbaruinya lewat modelnya) lalu Range collapse ke akhir.
     * Hasil: "ready" | "no-input" | "not-empty" (gagal kosongkan —
     * mengetik akan menempel, jadi percobaan gagal jujur) |
     * "error:<pesan>".
     */
    public static String museFocusEditorScript() {
        return "(function(){"
                + "var COMPOSER=" + quoteArray(MUSE_COMPOSER) + ";"
                + FIND_BOX_FN
                + "try{"
                + "var box=findBox();"
                + "if(!box)return 'no-input';"
                + "box.focus();"
                + "if(box.tagName==='TEXTAREA'||box.tagName==='INPUT'){"
                + "var proto=box.tagName==='TEXTAREA'"
                + "?window.HTMLTextAreaElement.prototype"
                + ":window.HTMLInputElement.prototype;"
                + "var setter=Object.getOwnPropertyDescriptor("
                + "proto,'value').set;"
                + "setter.call(box,'');"
                + "try{box.dispatchEvent(new InputEvent('input',"
                + "{bubbles:true}));}catch(e){"
                + "try{box.dispatchEvent(new Event('input',"
                + "{bubbles:true}));}catch(e2){}}"
                + "try{box.setSelectionRange(0,0);}catch(e){}"
                + "}else{"
                + "try{var sel=window.getSelection();"
                + "sel.selectAllChildren(box);}catch(e){}"
                + "try{document.execCommand('delete',false,null);}"
                + "catch(e){}"
                + "try{var sel2=window.getSelection();"
                + "var r=document.createRange();"
                + "r.selectNodeContents(box);r.collapse(false);"
                + "sel2.removeAllRanges();sel2.addRange(r);}"
                + "catch(e){}"
                + "}"
                + "var t='';"
                + "if(box.tagName==='TEXTAREA'||box.tagName==='INPUT'){"
                + "t=box.value||'';"
                + "}else{t=box.innerText||box.textContent||'';}"
                + "if(t.trim().length>0)return 'not-empty';"
                + "return 'ready';"
                + "}catch(e){return 'error:'+(e&&e.message?e.message:'unknown');}"
                + "})()";
    }

    /** v3.11: JS baca isi komposer (teks saja) — dipakai verifikasi
     *  baca-balik sesudah mengetik: isi HARUS sama dengan teks yang
     *  dikirim, kalau tidak strategi ketik itu GAGAL (bukan
     *  "terkirim"). "" bila komposer tidak ketemu. */
    public static String museComposerTextScript() {
        return "(function(){"
                + "var COMPOSER=" + quoteArray(MUSE_COMPOSER) + ";"
                + FIND_BOX_FN
                + "try{"
                + "var box=findBox();"
                + "if(!box)return '';"
                + "if(box.tagName==='TEXTAREA'||box.tagName==='INPUT'){"
                + "return box.value||'';"
                + "}"
                + "return box.innerText||box.textContent||'';"
                + "}catch(e){return '';}"
                + "})()";
    }

    /** v3.11: JS jenis komposer — "textarea" (TEXTAREA/INPUT),
     *  "lexical" (data-lexical-editor=true), "other"
     *  (contenteditable lain), "none" (tidak ketemu). Dipakai
     *  DiskusiActivity memilih strategi ketik percobaan ke-2:
     *  textarea -> native setter, Lexical -> execCommand. */
    public static String museComposerKindScript() {
        return "(function(){"
                + "var COMPOSER=" + quoteArray(MUSE_COMPOSER) + ";"
                + FIND_BOX_FN
                + "try{"
                + "var box=findBox();"
                + "if(!box)return 'none';"
                + "if(box.tagName==='TEXTAREA'||box.tagName==='INPUT')"
                + "return 'textarea';"
                + "if(box.getAttribute&&box.getAttribute("
                + "'data-lexical-editor')==='true')return 'lexical';"
                + "return 'other';"
                + "}catch(e){return 'none';}"
                + "})()";
    }

    /**
     * v3.11: JS ketik teks ke komposer dengan SATU strategi.
     * strategy: "exec" | "setter" | "paste".
     *  - "exec": textarea/input -> native setter (execCommand tidak
     *    andal di sana); contenteditable -> select-all +
     *    execCommand('insertText') + event input. (ai-hub: "Good"
     *    untuk contenteditable, TAPI Kairo #28 membuktikan bisa
     *    gagal diam-diam pada Lexical — makanya hasilnya SELALU
     *    diverifikasi baca-balik di bawah.)
     *  - "setter": textarea/input saja via native setter +
     *    InputEvent('input') (jalur React yang benar); pada
     *    contenteditable kembalikan "unsupported" — JANGAN paksa
     *    setter ke Lexical.
     *  - "paste": ClipboardEvent('paste') dengan DataTransfer
     *    text/plain (jalur paste yang ditangani Lexical sebagai
     *    SATU update state React — ai-hub: fallback universal;
     *    wingman-x: paste menggantikan execCommand sebagai jalur
     *    utama untuk Lexical). Event sintetis paste BISA diabaikan
     *    editor — verifikasi baca-balik yang menentukan.
     * Hasil: "typed" HANYA bila isi komposer sesudah ketik SAMA
     * dengan teks (baca balik); "failed" bila tidak sama / insert
     * gagal; "no-input" bila komposer tidak ketemu; "unsupported"
     * bila strategi tidak berlaku untuk jenis komposer ini.
     * TIDAK ADA penugasan textContent langsung di sini — itu hanya mengecat
     * DOM tanpa memperbarui model Lexical (R2) dan TIDAK PERNAH
     * dihitung sebagai ketik berhasil.
     */
    public static String museTypeScript(String text, String strategy) {
        String strat = strategy == null ? "exec" : strategy;
        return "(function(){"
                + "var TEXT=" + jsonQuote(text) + ";"
                + "var STRAT=" + jsonQuote(strat) + ";"
                + "var COMPOSER=" + quoteArray(MUSE_COMPOSER) + ";"
                + FIND_BOX_FN
                + "function norm(s){"
                + "return (s||'').replace(/\\s+/g,' ').trim();}"
                + "function boxText(box){"
                + "if(box.tagName==='TEXTAREA'||box.tagName==='INPUT')"
                + "return box.value||'';"
                + "return box.innerText||box.textContent||'';}"
                + "function fireInput(box){"
                + "try{box.dispatchEvent(new InputEvent('input',"
                + "{bubbles:true}));}catch(e){"
                + "try{box.dispatchEvent(new Event('input',"
                + "{bubbles:true}));}catch(e2){}}}"
                + "function nativeSet(box){"
                + "var proto=box.tagName==='TEXTAREA'"
                + "?window.HTMLTextAreaElement.prototype"
                + ":window.HTMLInputElement.prototype;"
                + "var setter=Object.getOwnPropertyDescriptor("
                + "proto,'value').set;"
                + "setter.call(box,TEXT);"
                + "fireInput(box);}"
                + "try{"
                + "var box=findBox();"
                + "if(!box)return 'no-input';"
                + "box.focus();"
                + "var isTa=box.tagName==='TEXTAREA'"
                + "||box.tagName==='INPUT';"
                + "if(STRAT==='setter'){"
                + "if(!isTa)return 'unsupported';"
                + "nativeSet(box);"
                + "}else if(STRAT==='paste'){"
                + "var dt=null;"
                + "try{dt=new DataTransfer();"
                + "dt.setData('text/plain',TEXT);}catch(e){}"
                + "try{var ev=new ClipboardEvent('paste',"
                + "{bubbles:true,cancelable:true,clipboardData:dt});"
                + "box.dispatchEvent(ev);}catch(e){}"
                + "fireInput(box);"
                + "}else{"
                + "if(isTa){nativeSet(box);}"
                + "else{"
                + "try{document.execCommand('selectAll',false,null);}"
                + "catch(e){}"
                + "var okIns=false;"
                + "try{okIns=document.execCommand('insertText',false,TEXT);}"
                + "catch(e){}"
                + "if(!okIns)return 'failed';"
                + "fireInput(box);"
                + "}"
                + "}"
                + "if(norm(boxText(box))===norm(TEXT))return 'typed';"
                + "return 'failed';"
                + "}catch(e){return 'error:'+(e&&e.message?e.message:'unknown');}"
                + "})()";
    }

    /**
     * v3.11: JS klik tombol kirim — tombol TERAKHIR yang terlihat +
     * aktif di [data-hatch-composer-action-slot] (jalur fallback
     * driver muse-driver.mjs), lalu aria-label Send/Kirim,
     * type=submit sebagai jalan terakhir. "clicked" | "no-button".
     * Dipakai HANYA bila KeyEvent Enter asli tidak ditangani
     * WebView — sebelum itu Activity mengirim Control+Enter asli.
     */
    public static String museSendActionScript() {
        return "(function(){"
                + "var SELS=" + quoteArray(MUSE_SEND) + ";"
                + "try{"
                + "for(var i=0;i<SELS.length;i++){"
                + "var btns=document.querySelectorAll(SELS[i]);"
                + "for(var j=btns.length-1;j>=0;j--){var b=btns[j];"
                + "if(b.offsetParent!==null&&!b.disabled){"
                + "b.click();return 'clicked';}}"
                + "}"
                + "return 'no-button';"
                + "}catch(e){return 'error:'+(e&&e.message?e.message:'unknown');}"
                + "})()";
    }

    /**
     * v3.11: JS hitung pesan PENGGUNA dengan teks yang dikirim —
     * SATU-SATUNYA bukti kirim yang dihitung. Menghitung elemen
     * [data-message-item][data-message-role="user"] yang teksnya
     * (spasi dirapikan) MENGANDUNG teks terkirim — label "You:"
     * di depan pesan tidak menggagalkan hitungan. Kembalikan jumlah
     * sebagai string ("0", "1", ...). DiskusiActivity membandingkan
     * jumlah SEBELUM vs SESUDAH Enter: "ok" HANYA bila jumlah
     * bertambah.
     * SENGAJA TIDAK ADA di sini (false positive v3.10 yang
     * DIHAPUS): kotak kosong saja, tombol Stop saja, ekor teks di
     * teks seluruh halaman (teks yang diketik tapi belum
     * terkirim memang sudah ada di DOM komposer contenteditable).
     * Bila DOM tidak punya [data-message-item] sama sekali,
     * hasilnya "0" — tidak pernah ditebak dari body.
     */
    public static String museUserMessageCountScript(String sentText) {
        return "(function(){"
                + "var TEXT=" + jsonQuote(sentText) + ";"
                + "function norm(s){"
                + "return (s||'').replace(/\\s+/g,' ').trim();}"
                + "try{"
                + "var want=norm(TEXT);"
                + "if(!want)return '0';"
                + "var els=document.querySelectorAll("
                + "'[data-message-item][data-message-role=\"user\"]');"
                + "var n=0;"
                + "for(var i=0;i<els.length;i++){"
                + "var t=norm(els[i].innerText||els[i].textContent||'');"
                + "if(t.indexOf(want)>=0)n++;}"
                + "return String(n);"
                + "}catch(e){return '0';}"
                + "})()";
    }

    /** JS: teks pesan asisten TERAKHIR, atau "".
     *  v3.9: fallback blok teks terdalam (60 kandidat terakhir).
     *  v3.11: selector utama = [data-message-item]
     *  [data-message-role="assistant"] (driver muse-driver.mjs) —
     *  selector lama tetap sebagai jalan berikut + fallback blok
     *  terdalam tetap ada. Hanya MEMBACA teks jawaban.
     *  v3.13: selektor UTAMA (primaryCount pertama — elemen pesan
     *  asli [data-message-item]) menerima teks berapa pun panjangnya
     *  (>= 1): jawaban pendek ("Halo juga!", "Hai!") adalah jawaban
     *  sungguhan dan TIDAK BOLEH dilewati — bila dilewati, baca jatuh
     *  ke jawaban SEBELUMNYA (yang panjang) dan poll mengira jawaban
     *  basi (itu gagal sistemik v3.12: semua panel menjawab sapaan
     *  pendek, poll membaca jawaban lama terus). Batas >= 20 HANYA
     *  untuk selektor generik + fallback blok terdalam (menyingkirkan
     *  chrome UI seperti label/saran). */
    public static String buildReadJs(String[] messageSelectors) {
        return buildReadJs(messageSelectors, 0);
    }

    public static String buildReadJs(String[] messageSelectors,
            int primaryCount) {
        return "(function(){"
                + "var SELS=" + quoteArray(messageSelectors) + ";"
                + "var PRIM=" + primaryCount + ";"
                + "function txt(el){return (el.innerText||el.textContent||'').trim();}"
                + "try{"
                + "for(var i=0;i<SELS.length;i++){"
                + "var minLen=(i<PRIM)?1:20;"
                + "var els=document.querySelectorAll(SELS[i]);"
                + "for(var j=els.length-1;j>=0;j--){var t=txt(els[j]);"
                + "if(t.length>=minLen)return t;}"
                + "}"
                + "var cands=document.querySelectorAll('div,p,section,article,li');"
                + "var checked=0;"
                + "for(var k=cands.length-1;k>=0&&checked<60;k--){"
                + "var el=cands[k];"
                + "if(!el||el.offsetParent===null)continue;"
                + "if(el.closest('textarea,[contenteditable=true],header,nav,footer'))continue;"
                + "if(el.querySelector('textarea,input,[contenteditable=true]'))continue;"
                + "var hasKid=false;"
                + "var kids=el.querySelectorAll('div,p,section,article,li');"
                + "for(var q=0;q<kids.length;q++){if(txt(kids[q]).length>=20){hasKid=true;break;}}"
                + "if(hasKid)continue;"
                + "checked++;"
                + "var t2=txt(el);"
                + "if(t2.length>=20&&t2.length<=20000)return t2;"
                + "}"
                + "return '';"
                + "}catch(e){return '';}"
                + "})()";
    }

    /** JS: "1" kalau AI sedang menjawab, "0" kalau tidak. */
    public static String buildGeneratingJs(String[] stopSelectors) {
        return "(function(){"
                + "var SELS=" + quoteArray(stopSelectors) + ";"
                + "try{"
                + "for(var i=0;i<SELS.length;i++){"
                + "var els=document.querySelectorAll(SELS[i]);"
                + "for(var j=0;j<els.length;j++){if(els[j].offsetParent!==null)return '1';}"
                + "}"
                + "return '0';"
                + "}catch(e){return '0';}"
                + "})()";
    }

    /** Fallback generik untuk pesan asisten — dipakai di ekor. */
    private static final String[] GENERIC_MSG = {
            "[data-message-author-role='assistant']",
            "[data-message-author-role='model']",
            "[class*='assistant-message']",
            "article"
    };

    private static final String[] GENERIC_STOP = {
            "button[aria-label*='Stop' i]",
            "button[aria-label*='Berhenti' i]"
    };

    /**
     * v3.11: selector komposer muse.ai — URUTAN driver
     * muse-driver.mjs (duclm1x1/Muse-Chat-MCP), dipanen dari
     * client JS / HAR muse.ai. [data-lexical-editor="true"] DULU
     * (komposer ASLI = Lexical contenteditable); lalu textarea di
     * dalam composer root; input prehydration (fallback driver —
     * biasanya tersembunyi, ditolak findBox bila tak terlihat);
     * contenteditable di dalam root; selector lama HANYA jalan
     * terakhir bila DOM berubah.
     */
    private static final String[] MUSE_COMPOSER = {
            "[data-lexical-editor=\"true\"]",
            "[data-hatch-composer-root] textarea",
            "[data-hatch-composer-prehydration-input]",
            "[data-hatch-composer-root] [contenteditable=\"true\"]",
            "textarea",
            "[contenteditable='true']",
            "div[role='textbox']"
    };

    /**
     * v3.11: tombol kirim — TIDAK ADA tombol Send ber-aria-label
     * di muse.ai (driver: kirim = Enter). Urutan: tombol di action
     * slot dulu, aria-label Send/Kirim + type=submit HANYA jalan
     * terakhir.
     */
    private static final String[] MUSE_SEND = {
            "[data-hatch-composer-action-slot] button",
            "button[aria-label*='Send' i]",
            "button[aria-label*='Kirim' i]",
            "button[type='submit']"
    };

    /** v3.11: pesan asisten — data-message-item dulu (driver). */
    private static final String[] MUSE_MESSAGES = {
            "[data-message-item][data-message-role=\"assistant\"]",
            "[class*='assistant']"
    };

    /** v3.11: tombol Stop — testid dulu (driver). */
    private static final String[] MUSE_STOP = {
            "[data-testid=\"hatch-composer-stop-button\"]",
            "button[aria-label*='Stop' i]"
    };

    /**
     * v3.8: JS cek panel SIAP dikirimi — "1" bila ada kotak input
     * chat yang terlihat, "0" bila tidak (halaman belum dimuat /
     * belum login / DOM berubah). v3.11: memakai findBox yang sama
     * (Lexical dulu, tolak header/nav/search). Hanya membaca
     * KEBERADAAN elemen — tidak membaca isi chat. Dipakai warm-up
     * sebelum kirim (CMD_READY).
     */
    public static String museInputReadyScript() {
        return "(function(){"
                + "var COMPOSER=" + quoteArray(MUSE_COMPOSER) + ";"
                + FIND_BOX_FN
                + "try{"
                + "return findBox()!==null?'1':'0';"
                + "}catch(e){return '0';}"
                + "})()";
    }

    /**
     * v3.8: JS baca DRAF di kotak input panel — teks yang pengguna
     * ketik sendiri di kotak chat panel tapi belum terkirim,
     * dipotong 2000 karakter, "" bila kosong. v3.11: memakai
     * findBox yang sama. Hanya membaca KOTAK INPUT — bukan isi
     * chat/pesan.
     */
    public static String museComposerDraftScript() {
        return "(function(){"
                + "var COMPOSER=" + quoteArray(MUSE_COMPOSER) + ";"
                + FIND_BOX_FN
                + "try{"
                + "var box=findBox();"
                + "if(!box)return '';"
                + "var t='';"
                + "if(box.tagName==='TEXTAREA'||box.tagName==='INPUT'){"
                + "t=box.value||'';"
                + "}else{"
                + "t=box.innerText||box.textContent||'';"
                + "}"
                + "if(t.length>2000)t=t.substring(0,2000);"
                + "return t;"
                + "}catch(e){return '';}"
                + "})()";
    }

    /** JS baca pesan asisten terakhir panel Muse. v3.13: dua
     *  selektor utama ([data-message-item] asisten) adalah pesan
     *  asli — teks pendek pun dikembalikan (lihat buildReadJs). */
    public static String museReadLastScript() {
        String[] all = new String[MUSE_MESSAGES.length + GENERIC_MSG.length];
        System.arraycopy(MUSE_MESSAGES, 0, all, 0, MUSE_MESSAGES.length);
        System.arraycopy(GENERIC_MSG, 0, all, MUSE_MESSAGES.length,
                GENERIC_MSG.length);
        return buildReadJs(all, MUSE_MESSAGES.length);
    }

    /** v3.13: JS baca baseline jawaban — jumlah pesan asisten +
     *  teks pesan asisten terakhir, dalam SATU evaluasi:
     *  "jumlah\nteks". Dipakai (a) SEBELUM kirim (di sendOwnAttempt,
     *  langkah 2 — baseline HARUS dari sebelum pesan dikirim, bukan
     *  sesudah "ok"), dan (b) tiap tick poll (jumlah naik = jawaban
     *  baru walau teksnya sama persis dengan jawaban lama).
     *  Jumlah dihitung dari [data-message-item] yang sama dengan
     *  verifikasi kirim (museUserMessageCountScript); teks memakai
     *  buildReadJs yang sama dengan museReadLastScript. */
    public static String museAssistantBaselineScript() {
        String[] all = new String[MUSE_MESSAGES.length + GENERIC_MSG.length];
        System.arraycopy(MUSE_MESSAGES, 0, all, 0, MUSE_MESSAGES.length);
        System.arraycopy(GENERIC_MSG, 0, all, MUSE_MESSAGES.length,
                GENERIC_MSG.length);
        return "(function(){"
                + "try{"
                + "var c=document.querySelectorAll("
                + "'[data-message-item][data-message-role=\"assistant\"]')"
                + ".length;"
                + "var t=(" + buildReadJs(all, MUSE_MESSAGES.length)
                + ")();"
                + "return c+'\\n'+t;"
                + "}catch(e){return '0\\n';}"
                + "})()";
    }

    /** v3.13: hasil museAssistantBaselineScript — jumlah pesan
     *  asisten + teks jawaban terakhir. count < 0 = tidak diketahui
     *  (baca gagal / format rusak). */
    public static final class AssistantBaseline {
        public final int count;
        public final String text;
        public AssistantBaseline(int count, String text) {
            this.count = count;
            this.text = text == null ? "" : text;
        }
    }

    /** v3.13: urai "jumlah\nteks" dari museAssistantBaselineScript.
     *  null bila masukan null; count -1 bila baris pertama bukan
     *  angka (teks tetap dipakai). */
    public static AssistantBaseline parseAssistantBaseline(String raw) {
        if (raw == null) return null;
        int nl = raw.indexOf('\n');
        if (nl < 0) return new AssistantBaseline(-1, raw);
        int c;
        try {
            c = Integer.parseInt(raw.substring(0, nl).trim());
        } catch (NumberFormatException e) {
            c = -1;
        }
        return new AssistantBaseline(c, raw.substring(nl + 1));
    }

    /** JS cek panel Muse sedang menjawab. */
    public static String museIsGeneratingScript() {
        String[] all = new String[MUSE_STOP.length + GENERIC_STOP.length];
        System.arraycopy(MUSE_STOP, 0, all, 0, MUSE_STOP.length);
        System.arraycopy(GENERIC_STOP, 0, all, MUSE_STOP.length,
                GENERIC_STOP.length);
        return buildGeneratingJs(all);
    }

    /**
     * Buka bungkus hasil evaluateJavascript (selalu string JSON):
     * "\"ok\"" -> "ok", "null" -> null. Dipakai DiskusiActivity.
     */
    public static String unquoteJs(String raw) {
        if (raw == null || "null".equals(raw)) return null;
        String s = raw.trim();
        if (s.length() >= 2 && s.charAt(0) == '"'
                && s.charAt(s.length() - 1) == '"') {
            String inner = s.substring(1, s.length() - 1);
            StringBuilder sb = new StringBuilder(inner.length());
            for (int i = 0; i < inner.length(); i++) {
                char c = inner.charAt(i);
                if (c == '\\' && i + 1 < inner.length()) {
                    char n = inner.charAt(i + 1);
                    if (n == 'n') { sb.append('\n'); i++; }
                    else if (n == 'r') { sb.append('\r'); i++; }
                    else if (n == 't') { sb.append('\t'); i++; }
                    else if (n == '"') { sb.append('"'); i++; }
                    else if (n == '\\') { sb.append('\\'); i++; }
                    else if (n == 'u' && i + 5 < inner.length()) {
                        try {
                            int code = Integer.parseInt(
                                    inner.substring(i + 2, i + 6), 16);
                            sb.append((char) code);
                            i += 5;
                        } catch (NumberFormatException e) {
                            sb.append(c);
                        }
                    } else {
                        sb.append(c);
                    }
                } else {
                    sb.append(c);
                }
            }
            return sb.toString();
        }
        return s;
    }
}
