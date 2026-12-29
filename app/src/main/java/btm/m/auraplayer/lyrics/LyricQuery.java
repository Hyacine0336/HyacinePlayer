// SPDX-License-Identifier: AGPL-3.0-or-later
// Derived from HyperMusicCover / Aura Player NcmLyrics shared query & normalization utilities.
package btm.m.auraplayer.lyrics;

import org.json.JSONObject;

public final class LyricQuery {

    private LyricQuery() {
    }

    public static final class Query {
        final String title;
        final String artist;
        final String album;
        final long durationMs;
        final String kugouHash;
        final String kugouRef;

        Query(String title, String artist, String album, long durationMs) {
            this(title, artist, album, durationMs, null, null);
        }

        Query(String title, String artist, String album, long durationMs,
              String kugouHash, String kugouRef) {
            this.title = title;
            this.artist = artist;
            this.album = album;
            this.durationMs = durationMs;
            this.kugouHash = blankToNull(kugouHash);
            this.kugouRef = blankToNull(kugouRef);
        }

        private static String blankToNull(String value) {
            if (value == null) return null;
            String s = value.trim();
            return s.isEmpty() ? null : s;
        }

        String key() {
            return title + '|' + artist + '|' + album + '|' + durationMs
                    + '|' + kugouHash + '|' + kugouRef;
        }

        @Override
        public String toString() {
            return "title=" + q(title) + " artist=" + q(artist) + " album=" + q(album)
                    + " dur=" + durationMs;
        }

        private static String q(String s) {
            return s == null || s.isEmpty() ? "(none)" : '"' + s + '"';
        }
    }

    public static Query build(String title, String artist, String album, long dur) {
        title = title == null ? "" : title.trim();
        artist = artist == null ? "" : artist.trim();
        album = album == null ? "" : album.trim();
        title = TrackName.undecorated(title);
        java.util.List<TrackName.Split> em = TrackName.splits(artist);
        if (!em.isEmpty() && artist.contains(TrackName.EM)) {
            title = em.get(0).song;
            artist = em.get(0).singer;
        }
        int dash = artist.indexOf(" - ");
        if (dash > 0) {
            String head = artist.substring(0, dash).trim();
            String tail = artist.substring(dash + 3).trim();
            if (!head.isEmpty() && !tail.isEmpty()) {
                if (title.isEmpty()) {
                    title = tail;
                    artist = head;
                } else if (tail.equals(title)) {
                    artist = head;
                } else if (tail.equals(album)) {
                    title = tail;
                    artist = head;
                }
            }
        }
        if (title.isEmpty()) {
            title = album;
        }
        if (title.isEmpty() && artist.isEmpty()) {
            return null;
        }
        return new Query(title, artist, album, dur);
    }

    public static Query build(String title, String artist, String album, long dur,
                              String kugouHash, String kugouRef) {
        Query base = build(title, artist, album, dur);
        if (base == null) return null;
        return new Query(base.title, base.artist, base.album, base.durationMs,
                kugouHash, kugouRef);
    }

    static String str(JSONObject o, String key) {
        if (o == null || !o.has(key) || o.isNull(key)) {
            return "";
        }
        String s = o.optString(key, "");
        return s == null ? "" : s.trim();
    }

    static String norm(String s) {
        if (s == null) {
            return "";
        }
        s = folded(s);
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (Character.isLetterOrDigit(ch)) {
                sb.append(Character.toLowerCase(ch));
            }
        }
        return sb.toString();
    }

    static String folded(String s) {
        android.icu.text.Transliterator t = TRANSLIT;
        if (t == null) {
            return s;
        }
        try {
            synchronized (t) {
                return t.transliterate(s);
            }
        } catch (Throwable e) {
            return s;
        }
    }

    private static final android.icu.text.Transliterator TRANSLIT = transliterator();

    private static android.icu.text.Transliterator transliterator() {
        try {
            return android.icu.text.Transliterator.getInstance("Traditional-Simplified");
        } catch (Throwable t) {
            Xp.log("[LyricQuery] no traditional-to-simplified transform here: " + t);
            return null;
        }
    }
}
