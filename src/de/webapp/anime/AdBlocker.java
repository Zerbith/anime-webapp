package de.webapp.anime;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Werbe-/Tracker-Domains (gleiche Liste wie die Desktop-Erweiterung). */
final class AdBlocker {
    private static final Set<String> DOMAINS = new HashSet<>(Arrays.asList(
        "2mdn.net", "a-ads.com", "acint.net", "ad-maven.com", "ad.mail.ru", "adcash.com", "adfox.ru",
        "adform.net", "adition.com", "admaven.com", "adnxs.com", "adservice.google.com", "adskeeper.co.uk",
        "adskeeper.com", "adspyglass.com", "adsrvr.org", "adsterra.com", "adsterratech.com",
        "amazon-adsystem.com", "an.yandex.ru", "bidgear.com", "bitmedia.io", "casalemedia.com",
        "clickadu.com", "clickaine.com", "coinzilla.com", "cpmstar.com", "criteo.com", "criteo.net",
        "displayvertising.com", "dolohen.com", "doubleclick.net", "effectivegatecpm.com",
        "effectiveratecpm.com", "ero-advertising.com", "exoclick.com", "exosrv.com", "galaksion.com",
        "googleadservices.com", "googlesyndication.com", "googletagservices.com",
        "highperformancecpm.com", "highperformanceformat.com", "hilltopads.com", "hilltopads.net",
        "histats.com", "hotjar.com", "juicyads.com", "ligatus.com", "lkqd.net", "mc.yandex.ru",
        "mgid.com", "moatads.com", "monetag.com", "onclicka.com", "onclickads.net", "onclkds.com",
        "openx.net", "plista.com", "plugrush.com", "popads.net", "popcash.net", "popmyads.com",
        "poptm.com", "popunder.net", "profitablecpmrate.com", "profitablegatecpm.com",
        "propellerads.com", "propellerclick.com", "pubmatic.com", "pushground.com", "pushnami.com",
        "quantserve.com", "realsrv.com", "revcontent.com", "richads.com", "richpartners.co",
        "rubiconproject.com", "scorecardresearch.com", "smartadserver.com", "spotxchange.com",
        "statcounter.com", "stroeerdigitalgroup.de", "taboola.com", "trafficjunky.com",
        "trafficjunky.net", "tsyndicate.com", "wpadmngr.com", "yandexadexchange.net", "yieldlab.net",
        "yieldlove.com", "yllix.com", "zedo.com", "outbrain.com",
        // Monetag/Propeller "In-Page-Push" (falsche Benachrichtigungen), gesehen auf aniworld.to
        "rtmark.net", "llvpn.com", "ueuee.com", "axgbr.com", "luugy.com",
        // Monetag/Adsterra im Player von moflix-stream (gupload.site)
        "cdn4ads.com", "4xfreedom.com", "cruzswim.org", "dcengg.org", "tamperscollins.cyou", "gibboncaliver.cfd"
    ));

    /** Zusaetzliche Domains aus der Online-Sperrliste (GitHub), wird zur Laufzeit gesetzt. */
    static volatile Set<String> remote = new HashSet<>();

    /** Monetag-Muster: <zufall>.com/tag.min.js bzw. /400/<zone>, /5/<zone>/ … */
    private static final java.util.regex.Pattern AD_PATH = java.util.regex.Pattern.compile(
        "^/(tag\\.min\\.js|sw\\.js|(4|5|400|401|500|501)/\\d{6,9}(/.*)?)$");
    /** Monetag-Skripte/Direktlinks mit wechselnden Domains: /1/<32 hex>, /4/<32 hex>, /14/<32 hex> */
    private static final java.util.regex.Pattern AD_HASH_PATH = java.util.regex.Pattern.compile(
        "^/\\d{1,3}/[0-9a-f]{32}/?$");
    /** Adsterra-Popunder: pl.<zufall>.<tld>/<hex>/<zone> */
    private static final java.util.regex.Pattern ADSTERRA_PATH = java.util.regex.Pattern.compile(
        "^/r?[0-9a-f]{10,}/\\d{4,}/?$");

    /** Domain auf der Liste ODER typisches Werbe-Muster bei einer fremden (Dritt-)Domain. */
    static boolean isAdRequest(String host, String path, String pageHost) {
        if (isAd(host)) return true;
        if (host == null || path == null) return false;
        boolean thirdParty = pageHost == null || !baseDomain(host).equals(baseDomain(pageHost));
        if (!thirdParty) return false;
        return AD_PATH.matcher(path).matches() || AD_HASH_PATH.matcher(path).matches()
            || (host.toLowerCase().startsWith("pl.") && ADSTERRA_PATH.matcher(path).matches());
    }

    static final String COSMETIC_CSS =
        "ins.adsbygoogle,.adsbygoogle,[id^=\"google_ads_\"],[id^=\"div-gpt-ad\"]," +
        "iframe[src*=\"doubleclick.net\"],iframe[src*=\"googlesyndication\"],iframe[id^=\"google_ads_iframe\"]," +
        "[id^=\"taboola-\"],.OUTBRAIN,[class*=\"ad-banner\"],[class*=\"adsbox\"],[id*=\"ad-banner\"]," +
        "a[href*=\"/aff_c?\"],a[href*=\"exoclick\"],a[href*=\"popads\"]," +
        ".ad-host{display:none!important}"; // moflix-stream: Werbeplatz mit falschen "Watch Now/Free Download"-Knoepfen

    /**
     * Entfernt unsichtbare Klick-Faenger: ein fast fensterfuellender Link (target=_blank, fremde Domain,
     * ohne Text/Bild) in einem durchsichtigen, fest positionierten Kasten ueber dem Player. Laeuft in allen Fenstern.
     */
    static final String OVERLAY_JS =
        "(function(){if(window.__watOv)return;window.__watOv=1;"
        + "function on(){try{return WebAppTools.adblockOn()}catch(e){return true}}"
        + "function empty(el){return !(el.textContent||'').trim()&&!el.querySelector('img,video,svg,picture,canvas,iframe,input,button,select,textarea')}"
        + "function big(el){var r=el.getBoundingClientRect();return r.width>=innerWidth*0.6&&r.height>=innerHeight*0.6}"
        + "function sweep(){if(!on()||!document.body)return;"
        // 1. fester Kasten direkt im body, ganz oben, nur mit Link(s) und ohne Inhalt (href wird oft erst beim Klick gesetzt)
        + "Array.prototype.forEach.call(document.body.children,function(el){try{var cs=getComputedStyle(el);"
        + "if(cs.position!=='fixed'||(parseInt(cs.zIndex,10)||0)<1000)return;"
        + "if(!(el.tagName==='A'||el.querySelector('a')))return;"
        + "if(empty(el)&&big(el))el.remove()}catch(e){}});"
        // 2. einzelner fensterfuellender Link zu einer fremden Domain
        + "document.querySelectorAll('a[target=_blank],a[href^=\"http\"]').forEach(function(a){try{"
        + "var u=new URL(a.href,location.href);if(u.host===location.host)return;"
        + "if(!empty(a)||!big(a))return;"
        + "var n=a,top=a;while(n.parentElement&&n.parentElement!==document.body&&n.parentElement.children.length===1){n=n.parentElement;top=n}"
        + "var cs=getComputedStyle(top);if(cs.position!=='fixed'&&cs.position!=='absolute'&&top!==a)top=a;"
        + "top.remove()}catch(e){}})}"
        // 3. Werbe-Vorspann im Player-Fenster: kurze .mp4 (<= 2 Min.), waehrend die Folge per HLS (hls.js) kommt
        //    -> stumm schalten und ans Ende spulen; der Player wechselt dann selbst zur Folge
        + "function preroll(){if(!on()||window.top===window||typeof window.Hls!=='function')return;"
        + "var vs=document.getElementsByTagName('video');for(var i=0;i<vs.length;i++){var v=vs[i];try{"
        + "var s=v.currentSrc||v.src||'';if(!/\\.mp4(\\?|#|$)/i.test(s))continue;"
        + "if(!(v.duration>0)||v.duration>120||!isFinite(v.duration))continue;"
        + "if(v.currentTime<v.duration-0.3){v.muted=true;v.playbackRate=16;v.currentTime=v.duration-0.1;v.__watAd=1}"
        + "}catch(e){}}"
        + "for(var j=0;j<vs.length;j++){var w=vs[j];if(w.__watAd&&!/\\.mp4/i.test(w.currentSrc||'')){w.__watAd=0;w.muted=false;w.playbackRate=1}}}"
        + "setInterval(preroll,300);"
        + "setInterval(sweep,800);document.addEventListener('DOMContentLoaded',sweep)})();";

    /**
     * Werbe-Weiterleitungen (Monetag "Fake-Captcha"/Traffic-Verteiler), die das Hoster-Fenster
     * auf eine Werbeseite umleiten, z. B. /l/DMP_picture_captcha?s=..  oder  /xyz/83540?param_4=..&param_5=..
     * Die Domains wechseln staendig, das URL-Muster bleibt.
     */
    private static final java.util.regex.Pattern TRAP = java.util.regex.Pattern.compile(
        "(/l/DMP_[a-z_]*captcha)|([?&]param_4=\\d+&param_5=)", java.util.regex.Pattern.CASE_INSENSITIVE);

    static boolean isTrafficTrap(String url) {
        return url != null && TRAP.matcher(url).find();
    }

    private AdBlocker() {}

    static boolean isAd(String host) {
        if (host == null) return false;
        String h = host.toLowerCase();
        while (true) {
            if (DOMAINS.contains(h) || remote.contains(h)) return true;
            int dot = h.indexOf('.');
            if (dot < 0 || h.indexOf('.', dot + 1) < 0) return false;
            h = h.substring(dot + 1);
        }
    }

    /** "a.b.example.com" -> "example.com" (einfache Naeherung). */
    static String baseDomain(String host) {
        if (host == null) return "";
        String[] p = host.toLowerCase().split("\\.");
        if (p.length <= 2) return host.toLowerCase();
        return p[p.length - 2] + "." + p[p.length - 1];
    }
}
