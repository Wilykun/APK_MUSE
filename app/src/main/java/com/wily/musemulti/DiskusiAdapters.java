package com.wily.musemulti;

/**
 * DiskusiAdapters — adapter JS untuk panel Muse di Ruangan Diskusi
 * v3.7 (port DiskusiAdapters.kt seed949, HANYA situs Muse —
 * panel Claude TIDAK ADA di v3.7).
 *
 * MURNI Java (tanpa import Android) supaya bisa dites standalone.
 * Satu file ini satu-satunya tempat yang tahu DOM muse.ai.
 *
 * PERINGATAN — FRAGILE: selector di bawah adalah tebakan terbaik
 * dari struktur DOM umum (textarea / contenteditable, tombol kirim
 * ber-aria-label, wadah pesan asisten). Pemilik situs bisa mengubah
 * DOM kapan saja — kalau tombol "Kirim ke semua" berhenti bekerja,
 * kemungkinan besar DOM berubah, bukan aplikasinya yang rusak.
 * Fallback yang selalu tersedia: ketik manual di panel itu (panel
 * tetap WebView biasa). Perbaiki file ini dengan selector baru.
 *
 * Strategi (sama seperti seed949):
 *  - Cari kotak input dengan DAFTAR selector berurutan, ambil yang
 *    pertama yang terlihat (offsetParent != null).
 *  - Isi teks dengan native setter (textarea/input, supaya React
 *    mendeteksinya) atau execCommand('insertText') (contenteditable).
 *  - Kirim lewat tombol kirim (aria-label) kalau ketemu; kalau
 *    tidak, fallback tekan Enter di kotak input.
 *  - Baca pesan asisten terakhir dengan DAFTAR selector berurutan,
 *    ambil yang terakhir dan panjangnya >= 20 karakter.
 *  - Deteksi "sedang menjawab" lewat tombol Stop yang terlihat.
 *
 * Hasil JS selalu string sederhana:
 *  - send: "ok" | "ok-enter" | "no-input" | "error:<pesan>"
 *    (tidak ada "no-send": bila tombol kirim tidak ketemu, fallback
 *    tekan Enter dan hasilnya "ok-enter" — pengguna tetap bisa kirim
 *    manual di tab itu bila Enter pun tidak bekerja)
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

    /** JS: isi kotak input dengan teks lalu kirim. */
    public static String buildSendJs(String textJson,
            String[] composer, String[] send) {
        return "(function(){"
                + "var TEXT=" + textJson + ";"
                + "var COMPOSER=" + quoteArray(composer) + ";"
                + "var SEND=" + quoteArray(send) + ";"
                + "function vis(el){return !!el && el.offsetParent!==null;}"
                + "try{"
                + "var box=null;"
                + "for(var i=0;i<COMPOSER.length;i++){"
                + "var els=document.querySelectorAll(COMPOSER[i]);"
                + "for(var j=0;j<els.length;j++){if(vis(els[j])){box=els[j];break;}}"
                + "if(box)break;"
                + "}"
                + "if(!box)return 'no-input';"
                + "box.focus();"
                + "if(box.tagName==='TEXTAREA'||box.tagName==='INPUT'){"
                + "var proto=box.tagName==='TEXTAREA'?window.HTMLTextAreaElement.prototype:window.HTMLInputElement.prototype;"
                + "var setter=Object.getOwnPropertyDescriptor(proto,'value').set;"
                + "setter.call(box,TEXT);"
                + "}else{"
                + "try{document.execCommand('selectAll',false,null);}catch(e){}"
                + "var okIns=false;"
                + "try{okIns=document.execCommand('insertText',false,TEXT);}catch(e){}"
                + "if(!okIns){box.textContent=TEXT;}"
                + "}"
                + "box.dispatchEvent(new Event('input',{bubbles:true}));"
                + "box.dispatchEvent(new Event('change',{bubbles:true}));"
                + "for(var k=0;k<SEND.length;k++){"
                + "var btns=document.querySelectorAll(SEND[k]);"
                + "for(var m=0;m<btns.length;m++){var b=btns[m];"
                + "if(vis(b)&&!b.disabled){b.click();return 'ok';}}"
                + "}"
                + "var ev=new KeyboardEvent('keydown',{key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true,cancelable:true});"
                + "box.dispatchEvent(ev);"
                + "return 'ok-enter';"
                + "}catch(e){return 'error:'+(e&&e.message?e.message:'unknown');}"
                + "})()";
    }

    /** JS: teks pesan asisten TERAKHIR, atau "".
     *  v3.9 (BUKTI HP v3.8: kartu cuma "Menjawab" + "—" — baca
     *  jawaban tidak pernah berhasil): sesudah daftar selector
     *  (jalur utama), ada FALLBACK blok teks TERDALAM — 60
     *  kandidat terakhir di halaman, diambil yang paling bawah,
     *  yang terlihat, bukan wadah chat utuh (punya anak blok
     *  teks), bukan kotak input / header / nav / footer. Tanpa
     *  fallback ini, DOM yang berubah sedikit saja membuat baca
     *  selalu "" dan poll tidak pernah selesai. Hanya MEMBACA
     *  teks jawaban — bukan mengirim / mengubah apa pun.
     *  JUJUR: fallback membaca blok teks terakhir yang terlihat;
     *  jawaban yang terpecah jadi beberapa paragraf bisa terbaca
     *  hanya paragraf terakhirnya — buka tab panel untuk jawaban
     *  lengkap. */
    public static String buildReadJs(String[] messageSelectors) {
        return "(function(){"
                + "var SELS=" + quoteArray(messageSelectors) + ";"
                + "function txt(el){return (el.innerText||el.textContent||'').trim();}"
                + "try{"
                + "for(var i=0;i<SELS.length;i++){"
                + "var els=document.querySelectorAll(SELS[i]);"
                + "for(var j=els.length-1;j>=0;j--){var t=txt(els[j]);"
                + "if(t.length>=20)return t;}"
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

    /** Selector Muse (muse.ai). */
    private static final String[] MUSE_COMPOSER = {
            "textarea",
            "[contenteditable='true']",
            "div[role='textbox']"
    };

    private static final String[] MUSE_SEND = {
            "button[aria-label*='Send' i]",
            "button[aria-label*='Kirim' i]",
            "button[type='submit']"
    };

    private static final String[] MUSE_MESSAGES = {
            "[class*='assistant']"
    };

    private static final String[] MUSE_STOP = {
            "button[aria-label*='Stop' i]"
    };

    /** JS kirim teks ke panel Muse. */
    public static String museSendScript(String text) {
        return buildSendJs(jsonQuote(text), MUSE_COMPOSER, MUSE_SEND);
    }

    /** v3.10: konfirmasi kirim — "1" bila pesan benar-benar masuk
     *  ke chat panel, "0" bila tidak. Bukti masuk: (a) tombol Stop
     *  terlihat (AI sedang menjawab), atau (b) kotak chat SUDAH
     *  KOSONG (teks meninggalkan kotak = terkirim — React
     *  mengosongkan kotak saat kirim), atau (c) ekor teks terkirim
     *  (60 karakter terakhir — itu pesan pengguna, karena
     *  buildSendText menaruh pesan pengguna paling akhir) muncul
     *  di teks halaman. "0" bila teks masih duduk di kotak chat
     *  (klik sintetis diabaikan / kotak salah) atau tidak ditemukan
     *  di mana pun. Ini akar bug v3.9: buildSendJs mengembalikan
     *  'ok' begitu tombol terklik, tanpa memeriksa pesan masuk
     *  atau tidak — kartu jadi "Menjawab" padahal AI tidak pernah
     *  menerima apa-apa. Hanya membaca keberadaan/isi kotak input
     *  + tombol Stop + teks halaman untuk mencocokkan teks yang
     *  BARU SAJA dikirim aplikasi sendiri — bukan membaca isi
     *  chat pengguna. */
    public static String museSentCheckScript(String sentText) {
        String tail = sentText == null ? "" : sentText;
        if (tail.length() > 60) {
            tail = tail.substring(tail.length() - 60);
        }
        tail = tail.replaceAll("\\s+", " ").trim();
        String esc = jsonQuote(tail);
        return "(function(){"
                + "try{"
                + "var t=" + esc + ";"
                + "var btns=document.querySelectorAll('button');"
                + "for(var i=0;i<btns.length;i++){var b=btns[i];"
                + "if(b.offsetParent!==null){"
                + "var l=(b.getAttribute('aria-label')"
                + "||b.textContent||'').toLowerCase();"
                + "if(l.indexOf('stop')>=0"
                + "||l.indexOf('berhenti')>=0)return '1';}}"
                + "var norm=function(s){"
                + "return (s||'').replace(/\\s+/g,' ').trim();};"
                + "var comp=null;"
                + "var ta=document.querySelector('textarea');"
                + "if(ta&&ta.offsetParent!==null)comp=ta.value;"
                + "var ce=document.querySelector("
                + "'[contenteditable=\"true\"]');"
                + "if(comp==null&&ce&&ce.offsetParent!==null)"
                + "comp=ce.textContent;"
                + "if(comp!=null&&t&&t.length>=3"
                + "&&norm(comp).indexOf(t)>=0)return '0';"
                + "if(comp!=null&&norm(comp).length===0)return '1';"
                + "if(t&&t.length>=3){"
                + "var body=norm(document.body"
                + "?document.body.innerText:'');"
                + "return body.indexOf(t)>=0?'1':'0';}"
                + "return comp!=null?'1':'0';"
                + "}catch(e){return '0';}"
                + "})()";
    }

    /**
     * v3.8: JS cek panel SIAP dikirimi — "1" bila ada kotak input
     * chat yang terlihat, "0" bila tidak (halaman belum dimuat /
     * belum login / DOM berubah). Hanya membaca KEBERADAAN elemen —
     * tidak membaca isi chat. Dipakai warm-up sebelum kirim
     * (CMD_READY).
     */
    public static String museInputReadyScript() {
        return "(function(){"
                + "var COMPOSER=" + quoteArray(MUSE_COMPOSER) + ";"
                + "function vis(el){return !!el && el.offsetParent!==null;}"
                + "try{"
                + "for(var i=0;i<COMPOSER.length;i++){"
                + "var els=document.querySelectorAll(COMPOSER[i]);"
                + "for(var j=0;j<els.length;j++){if(vis(els[j]))return '1';}}"
                + "return '0';"
                + "}catch(e){return '0';}"
                + "})()";
    }

    /**
     * v3.8: JS baca DRAF di kotak input panel — teks yang pengguna
     * ketik sendiri di kotak chat panel tapi belum terkirim,
     * dipotong 2000 karakter, "" bila kosong. Hanya membaca KOTAK
     * INPUT — bukan isi chat/pesan. Dipakai saat KIRIM ditekan
     * dengan kolom diskusi kosong: draf dipindah ke kolom diskusi
     * supaya pengguna tidak ditegur toast sesudah mengetik di kotak
     * yang salah.
     */
    public static String museComposerDraftScript() {
        return "(function(){"
                + "var COMPOSER=" + quoteArray(MUSE_COMPOSER) + ";"
                + "function vis(el){return !!el && el.offsetParent!==null;}"
                + "try{"
                + "var box=null;"
                + "for(var i=0;i<COMPOSER.length;i++){"
                + "var els=document.querySelectorAll(COMPOSER[i]);"
                + "for(var j=0;j<els.length;j++){if(vis(els[j])){box=els[j];break;}}"
                + "if(box)break;"
                + "}"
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

    /** JS baca pesan asisten terakhir panel Muse. */
    public static String museReadLastScript() {
        String[] all = new String[MUSE_MESSAGES.length + GENERIC_MSG.length];
        System.arraycopy(MUSE_MESSAGES, 0, all, 0, MUSE_MESSAGES.length);
        System.arraycopy(GENERIC_MSG, 0, all, MUSE_MESSAGES.length,
                GENERIC_MSG.length);
        return buildReadJs(all);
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
