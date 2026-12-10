package de.webapp.anime;

import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Verlauf der angesehenen Folgen ("Weiterschauen"). */
final class HistoryStore {
    static final class Entry {
        String url, title, series, seriesKey, siteId;
        String ref; // Folgen-Adresse, die auf der Seite verlinkt ist (z. B. /watch/123 -> /titel/season/1/episode/1)
        int season = -1, episode = -1;
        boolean movie, played;
        long time;
        double pos = -1, dur = -1; // Abspielposition / Laenge in Sekunden

        /** "bei 12:34 von 24:10" oder null */
        String progressLabel() {
            if (pos < 5 || dur <= 0) return null;
            if (pos > dur - 60) return "zu Ende gesehen";
            return "bei " + fmt(pos) + " von " + fmt(dur);
        }

        String label() {
            if (movie) return episode >= 0 ? "Film " + episode : "Film";
            if (season >= 0 && episode >= 0) return "Staffel " + season + " · Folge " + episode;
            if (episode >= 0) return "Folge " + episode;
            return title == null || title.isEmpty() ? url : title;
        }
    }

    private static final int MAX = 300;
    private static final int CI = Pattern.CASE_INSENSITIVE;
    // --- Adressmuster (verschiedene Seiten) ---
    private static final Pattern SEASON = Pattern.compile("(?:staffel|season|saison)[-_/=]?(\\d+)", CI);
    private static final Pattern EPISODE = Pattern.compile("(?:episode|episoden|folge|ep|e)[-_/=]?(\\d+)(?!\\d)", CI);
    private static final Pattern SXE = Pattern.compile("(?<![a-z0-9])s(\\d{1,2})[-_. ]?e(\\d{1,4})(?!\\d)", CI);      // s01e05
    private static final Pattern NXN = Pattern.compile("(?<![0-9a-z])(\\d{1,2})x(\\d{1,4})(?![0-9a-z])", CI);          // 1x05
    private static final Pattern SERIE_NUM = Pattern.compile("/(?:serie|series|anime|show|tv)/([^/]+)/(\\d{1,2})/(\\d{1,4})(?=[-/]|$)", CI); // bs.to
    private static final Pattern MOVIE = Pattern.compile("/filme?/(?:film-(\\d+))?", CI);
    // --- Titelmuster ---
    private static final Pattern T_SXE = Pattern.compile("\\bS(\\d{1,2})\\s*E(\\d{1,4})\\b", CI);
    private static final Pattern T_SEASON = Pattern.compile("\\b(?:Staffel|Season|Saison)\\s*(\\d+)", CI);
    private static final Pattern T_EPISODE = Pattern.compile("\\b(?:Episode|Folge|Ep\\.?)\\s*(\\d+)", CI);

    private final SharedPreferences prefs;
    final List<Entry> entries = new ArrayList<>(); // neueste zuerst

    HistoryStore(SharedPreferences prefs) {
        this.prefs = prefs;
        try {
            JSONArray a = new JSONArray(prefs.getString("history", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Entry e = new Entry();
                e.url = o.getString("url");
                e.title = o.optString("title");
                e.series = o.optString("series");
                e.seriesKey = o.optString("key");
                e.siteId = o.optString("site", null);
                e.season = o.optInt("s", -1);
                e.episode = o.optInt("e", -1);
                e.movie = o.optBoolean("movie");
                e.played = o.optBoolean("played");
                e.time = o.optLong("time");
                e.pos = o.optDouble("pos", -1);
                e.dur = o.optDouble("dur", -1);
                e.ref = o.optString("ref", null);
                entries.add(e);
            }
        } catch (Exception ignored) {}
    }

    void save() {
        JSONArray a = new JSONArray();
        try {
            for (Entry e : entries) {
                a.put(new JSONObject().put("url", e.url).put("title", e.title).put("series", e.series).put("key", e.seriesKey)
                    .put("site", e.siteId).put("s", e.season).put("e", e.episode).put("movie", e.movie)
                    .put("played", e.played).put("time", e.time).put("pos", e.pos).put("dur", e.dur).put("ref", e.ref));
            }
        } catch (Exception ignored) {}
        prefs.edit().putString("history", a.toString()).apply();
    }

    /** Sieht die Adresse nach einer einzelnen Folge / einem Film aus? */
    static boolean looksLikeEpisode(String url) {
        if (url == null) return false;
        Uri u = Uri.parse(url);
        String p = u.getPath();
        if (p == null) return false;
        String q = u.getQuery() == null ? "" : u.getQuery();
        return Pattern.compile("(?:episode|folge|ep)[-_/]\\d+(?!\\d)", CI).matcher(p).find()
            || SXE.matcher(p).find() || NXN.matcher(p).find() || SERIE_NUM.matcher(p).find()
            || Pattern.compile("(?:^|&)(?:ep|episode|folge)=\\d+", CI).matcher(q).find()
            || p.matches("(?i).*/filme?/film-\\d+.*");
    }

    /** Folge speichern bzw. aktualisieren (gleiche Adresse wird nach oben geschoben). */
    Entry record(String url, String pageTitle, String siteId, boolean played) {
        return record(url, pageTitle, siteId, played, null);
    }

    /**
     * Wie oben; ref = Folgen-Adresse, die auf der Seite verlinkt ist. Dann kommen Staffel/Folge/Serie aus ref
     * (fuer Seiten wie /watch/1548726, deren Adresse nichts ueber die Folge verraet), gespeichert wird aber url.
     */
    Entry record(String url, String pageTitle, String siteId, boolean played, String ref) {
        Entry old = null;
        for (Entry e : entries) if (e.url.equals(url)) { old = e; break; }
        if (ref == null && old != null) ref = old.ref;
        Entry e;
        if (ref != null && !ref.equals(url)) {
            e = parse(ref, pageTitle);
            e.url = url;
            e.ref = ref;
        } else {
            e = parse(url, pageTitle);
        }
        e.siteId = siteId;
        e.played = played || (old != null && old.played);
        if (old != null) {
            entries.remove(old);
            e.pos = old.pos;
            e.dur = old.dur;
            if ((pageTitle == null || pageTitle.startsWith("http")) && old.series != null) { e.series = old.series; e.title = old.title; }
        }
        entries.add(0, e);
        while (entries.size() > MAX) entries.remove(entries.size() - 1);
        save();
        return e;
    }

    static Entry parse(String url, String pageTitle) {
        Entry e = new Entry();
        e.url = url;
        e.time = System.currentTimeMillis();
        Uri u = Uri.parse(url);
        String host = u.getHost() == null ? "" : u.getHost().replaceFirst("^www\\.", "");
        String path = u.getPath() == null ? "" : u.getPath();
        String query = u.getQuery() == null ? "" : u.getQuery();
        String title = pageTitle == null || pageTitle.startsWith("http") ? "" : pageTitle.trim();
        Matcher m;
        String seriesPath = null;

        // 1. Adresse auswerten (verschiedene Seiten-Schemata)
        if ((m = SERIE_NUM.matcher(path)).find()) {                       // /serie/Naruto/1/5-Titel (bs.to)
            e.season = Integer.parseInt(m.group(2));
            e.episode = Integer.parseInt(m.group(3));
            seriesPath = path.substring(0, m.start(2) - 1);
        } else if ((m = SXE.matcher(path)).find()) {                      // …-s01e05
            e.season = Integer.parseInt(m.group(1));
            e.episode = Integer.parseInt(m.group(2));
            seriesPath = path.substring(0, m.start()).replaceAll("[-_./]+$", "");
        } else if ((m = NXN.matcher(path)).find()) {                      // …-1x05
            e.season = Integer.parseInt(m.group(1));
            e.episode = Integer.parseInt(m.group(2));
            seriesPath = path.substring(0, m.start()).replaceAll("[-_./]+$", "");
        } else {
            if ((m = SEASON.matcher(path)).find()) e.season = Integer.parseInt(m.group(1));
            Matcher ep = Pattern.compile("(?:episode|folge|ep)[-_/]?(\\d+)(?!\\d)", CI).matcher(path);
            if (ep.find()) e.episode = Integer.parseInt(ep.group(1));
            Matcher qe = Pattern.compile("(?:^|&)(?:ep|episode|folge)=(\\d+)", CI).matcher(query);
            if (e.episode < 0 && qe.find()) e.episode = Integer.parseInt(qe.group(1));
            Matcher qs = Pattern.compile("(?:^|&)(?:s|season|staffel)=(\\d+)", CI).matcher(query);
            if (e.season < 0 && qs.find()) e.season = Integer.parseInt(qs.group(1));
            if ((m = MOVIE.matcher(path)).find() && path.matches("(?i).*/filme?/film-\\d+.*")) {
                e.movie = true;
                if (m.group(1) != null) e.episode = Integer.parseInt(m.group(1));
            }
            if (e.season >= 0 || e.episode >= 0 || e.movie) {
                seriesPath = path.replaceFirst("(?i)/(staffel|season|saison)[-_/]?\\d+.*$", "").replaceFirst("(?i)/filme?(/.*)?$", "")
                    .replaceFirst("(?i)[-_/](episode|folge|ep)[-_/]?\\d+.*$", "");
            }
        }

        // 2. Titel auswerten (fehlende Staffel/Folge ergaenzen)
        if (!title.isEmpty()) {
            if ((m = T_SXE.matcher(title)).find()) {
                if (e.season < 0) e.season = Integer.parseInt(m.group(1));
                if (e.episode < 0) e.episode = Integer.parseInt(m.group(2));
            }
            if (e.season < 0 && (m = T_SEASON.matcher(title)).find()) e.season = Integer.parseInt(m.group(1));
            if (e.episode < 0 && (m = T_EPISODE.matcher(title)).find()) e.episode = Integer.parseInt(m.group(1));
        }
        e.title = title;

        // 3. Serienname: "… von Serie | Seite" (AniWorld/s.to), sonst aus dem Titel, sonst aus der Adresse
        String name = null;
        if (!title.isEmpty()) {
            Matcher t = Pattern.compile("\\bvon (.+?)\\s*(\\||$)").matcher(title);
            if (t.find()) name = t.group(1).trim();
            else name = seriesFromTitle(title);
        }
        if ((name == null || name.isEmpty()) && seriesPath != null) {
            String slug = seriesPath.replaceAll("/+$", "");
            slug = slug.substring(slug.lastIndexOf('/') + 1);
            if (!slug.isEmpty()) name = prettySlug(slug);
        }
        if (name == null || name.isEmpty()) name = host;
        e.series = name;

        // 4. Serien-Schluessel (gruppiert Folgen einer Serie fuer "Weiterschauen")
        //    Allgemeine Pfade wie "/watch" oder "/stream" (Folge steckt im ?ep=…) -> nach Serienname gruppieren
        boolean genericPath = seriesPath == null
            || seriesPath.replaceAll("/+$", "").matches("(?i)(/(watch|stream|streams|play|player|video|videos|v|embed|e|anime|serie|series|show|tv))*");
        if (!genericPath) e.seriesKey = host + seriesPath;
        else e.seriesKey = host + "/" + name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9äöüß]+", "-");
        return e;
    }

    /** "Naruto – Staffel 1 Folge 5 | Seite.de" -> "Naruto" */
    static String seriesFromTitle(String title) {
        // 1. Staffel/Folge-Angaben entfernen (S01E05, 1x05, "Staffel 1", "Folge 5" …)
        String t = title.replaceAll("(?i)\\bS\\d{1,2}\\s*E\\d{1,4}\\b", " ")
            .replaceAll("(?i)(?<![0-9a-z])\\d{1,2}x\\d{1,4}(?![0-9a-z])", " ")
            .replaceAll("(?i)\\b(Staffel|Season|Saison|Episode|Folge|Ep\\.?)\\s*\\d+\\b", " ");
        // 2. An Trennern teilen ("Serie - … - Seitenname", "Serie | Seite") – der erste Teil mit Buchstaben ist die Serie
        String best = "";
        for (String part : t.split("\\s+[|–—-]\\s+|\\s*\\|\\s*")) {
            String p = part.replaceAll("(?i)\\b(stream|streams|online|ansehen|anschauen|kostenlos|gratis|deutsch|german|ger sub|ger dub|watch|free|hd|full)\\b", " ")
                .replaceAll("\\s*\\((19|20)\\d{2}\\)", "")  // "Breaking Bad (2008)" -> "Breaking Bad"
                .replaceAll("[\\s:–—-]+$", "").replaceAll("^[\\s:–—-]+", "").replaceAll("\\s{2,}", " ").trim();
            if (p.matches(".*\\p{L}.*")) { best = p; break; }
        }
        return best;
    }

    static String prettySlug(String slug) {
        StringBuilder sb = new StringBuilder();
        for (String w : slug.replace('_', '-').split("-")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    /** Zuletzt gesehene Folge je Serie (fuer "Weiterschauen"). */
    List<Entry> continueList(int max) {
        List<Entry> res = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Entry e : entries) {
            if (e.episode < 0 && !e.movie && !e.played) continue; // Folgen, Filme und alles, wo wirklich ein Video lief
            if (seen.add(e.seriesKey.toLowerCase(Locale.ROOT))) res.add(e);
            if (res.size() >= max) break;
        }
        return res;
    }

    /** Adresse der naechsten Folge (episode-N -> episode-N+1), sonst null. */
    static String nextUrl(Entry e) {
        if (e.movie || e.episode < 0) return null;
        String u = e.ref != null ? e.ref : e.url; // /watch/123 -> naechste Folge ueber die verlinkte Folgen-Adresse
        Matcher m;
        // /serie/Name/1/5-Titel  ->  /serie/Name/1/6  (Titel der naechsten Folge ist unbekannt)
        if ((m = Pattern.compile("(/(?:serie|series|anime|show|tv)/[^/]+/\\d{1,2}/)(\\d{1,4})(?:-[^/?#]*)?", CI).matcher(u)).find())
            return u.substring(0, m.start()) + m.group(1) + (Integer.parseInt(m.group(2)) + 1) + u.substring(m.end());
        if ((m = Pattern.compile("((?<![a-z0-9])s\\d{1,2}[-_. ]?e)(\\d{1,4})(?!\\d)", CI).matcher(u)).find())
            return replaceNum(u, m, 2);
        if ((m = Pattern.compile("((?<![0-9a-z])\\d{1,2}x)(\\d{1,4})(?![0-9a-z])", CI).matcher(u)).find())
            return replaceNum(u, m, 2);
        if ((m = Pattern.compile("((?:episode|folge|ep)[-_/]?)(\\d+)(?!\\d)", CI).matcher(u)).find())
            return replaceNum(u, m, 2);
        if ((m = Pattern.compile("([?&](?:ep|episode|folge)=)(\\d+)", CI).matcher(u)).find())
            return replaceNum(u, m, 2);
        return null;
    }

    private static String replaceNum(String u, Matcher m, int g) {
        String num = m.group(g);
        String next = String.valueOf(Integer.parseInt(num) + 1);
        while (next.length() < num.length()) next = "0" + next; // fuehrende Nullen erhalten (e05 -> e06)
        return u.substring(0, m.start(g)) + next + u.substring(m.end(g));
    }

    Entry find(String url) {
        for (Entry e : entries) if (e.url.equals(url)) return e;
        return null;
    }

    /** Abspielposition merken; true, wenn die Folge im Verlauf steht. */
    boolean setPosition(String url, double pos, double dur, boolean persist) {
        Entry e = find(url);
        if (e == null) return false;
        e.pos = pos;
        e.dur = dur;
        e.played = true;
        e.time = System.currentTimeMillis();
        if (persist) save();
        return true;
    }

    double getPosition(String url) {
        Entry e = find(url);
        if (e == null || e.pos < 15 || e.dur <= 0 || e.pos > e.dur - 60) return -1;
        return e.pos;
    }

    static String fmt(double sec) {
        int s = (int) Math.round(sec), h = s / 3600, m = (s % 3600) / 60;
        return h > 0 ? String.format(Locale.GERMANY, "%d:%02d:%02d", h, m, s % 60) : String.format(Locale.GERMANY, "%d:%02d", m, s % 60);
    }

    void removeSeries(String key) {
        for (int i = entries.size() - 1; i >= 0; i--) if (entries.get(i).seriesKey.equalsIgnoreCase(key)) entries.remove(i);
        save();
    }

    void clear() { entries.clear(); save(); }
}
