package com.drdisagree.teledrive.core.lan


/** What the browser on the other device shows; the words come from the app, in the user's language. */
class SharePage(private val words: Words) {

    data class Words(
        val language: String,
        val title: String,
        val download: String,
        val empty: String,
        val upload: String,
        val choose: String,
        val sending: String,
        val sent: String,
        val failed: String
    )

    data class Offer(val name: String, val size: String, val path: String)

    fun html(offers: List<Offer>, uploads: Boolean): String = buildString {
        append("<!doctype html><html lang=\"").append(words.language.safe()).append("\"><head><meta charset=\"utf-8\">")
        append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>RayDrive</title><style>").append(STYLE)
        append("</style></head><body><main><h1>").append(words.title.safe()).append("</h1>")
        if (offers.isEmpty() && !uploads) append("<p>").append(words.empty.safe()).append("</p>")
        if (offers.isNotEmpty()) {
            append("<ul>")
            offers.forEach { offer ->
                append("<li><span><b>").append(offer.name.safe()).append("</b><small>").append(offer.size.safe())
                append("</small></span><a href=\"").append(offer.path.safe()).append("\" download>").append(words.download.safe()).append("</a></li>")
            }
            append("</ul>")
        }
        if (uploads) {
            append("<h2>").append(words.upload.safe()).append("</h2><label class=\"pick\">").append(words.choose.safe())
            append("<input id=\"f\" type=\"file\" multiple data-sending=\"").append(words.sending.safe())
            append("\" data-sent=\"").append(words.sent.safe()).append("\" data-failed=\"").append(words.failed.safe())
            append("\"></label><ul id=\"s\" aria-live=\"polite\"></ul><script>").append(SCRIPT).append("</script>")
        }
        append("</main></body></html>")
    }

    private fun String.safe(): String = buildString(length) {
        this@safe.forEach {
            when (it) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(it)
            }
        }
    }

    private companion object {
        val STYLE = """
            :root{color-scheme:light dark;--b:#f5f6fc;--c:#fff;--t:#171a24;--m:#5a6072;--a:#3557d6;--o:#fff}
            @media(prefers-color-scheme:dark){:root{--b:#0f1220;--c:#1b2033;--t:#eceffc;--m:#a5adc6;--a:#a9bbff;--o:#10183a}}
            body{margin:0;background:var(--b);color:var(--t);font:16px/1.5 system-ui,sans-serif}
            main{max-width:640px;margin:auto;padding:24px 16px 48px}h1{font-size:24px}h2{font-size:18px;margin-top:32px}
            ul{list-style:none;padding:0;margin:0}
            li{display:flex;align-items:center;gap:12px;background:var(--c);border-radius:20px;padding:14px 16px;margin:8px 0}
            li span{flex:1;min-width:0;overflow-wrap:anywhere}b{font-weight:600}small{display:block;color:var(--m)}
            a,.pick{background:var(--a);color:var(--o);text-decoration:none;border-radius:99px;padding:10px 18px;font-weight:600;display:inline-block;cursor:pointer}
            a:focus-visible,.pick:focus-within{outline:3px solid var(--t);outline-offset:2px}
            input{position:absolute;opacity:0;width:1px;height:1px}progress{width:100%;accent-color:var(--a)}
        """.trimIndent().replace("\n", "")

        /** One file after the other, as its plain bytes, so nothing has to fit into memory. */
        val SCRIPT = """
            const f=document.getElementById('f'),s=document.getElementById('s');let q=Promise.resolve();
            f.onchange=()=>{for(const x of f.files){const l=document.createElement('li'),p=document.createElement('span'),
            b=document.createElement('b'),m=document.createElement('small'),g=document.createElement('progress');
            b.textContent=x.name;m.textContent=f.dataset.sending;g.max=1;g.value=0;p.append(b,m,g);l.append(p);s.append(l);
            q=q.then(()=>new Promise(d=>{const r=new XMLHttpRequest();r.open('POST','up/'+encodeURIComponent(x.name));
            r.upload.onprogress=e=>{if(e.total)g.value=e.loaded/e.total};
            r.onloadend=()=>{m.textContent=r.status==200?f.dataset.sent:f.dataset.failed;g.remove();d()};r.send(x)}))}f.value=''}
        """.trimIndent().replace("\n", "")
    }
}
