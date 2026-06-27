package com.downloader.resolver;

import com.downloader.model.ResolvedSong;

import java.net.MalformedURLException;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Handles direct MP3 / audio URLs (e.g., kuwo CDN addresses copied from F12).
 *
 * These URLs point directly to audio files and need no API resolution —
 * we just extract a reasonable filename from the URL path, or from
 * the Content-Disposition header at download time.
 */
public class DirectMp3UrlResolver implements UrlResolver {

    // kuwo CDN pattern: https://xxx.kuwo.cn/.../resource/.../songid.mp3
    private static final Pattern KUWO_CDN_PATTERN =
            Pattern.compile("resource/\\w+/(\\d+)\\.\\w+");

    // Look for song ID in URL path
    private static final Pattern NUMERIC_ID_PATTERN =
            Pattern.compile("/(\\d{5,})\\.(mp3|wma|aac|m4a|flac|ogg)", Pattern.CASE_INSENSITIVE);

    @Override
    public boolean canHandle(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase();
        // Match .mp3, .wma, .aac, .m4a, .flac, .ogg URLs
        // AND kuwo CDN domains
        return lower.matches(".*\\.(mp3|wma|aac|m4a|flac|ogg)(\\?.*)?$")
                || lower.contains("kuwo.cn/resource/");
    }

    @Override
    public ResolvedSong resolve(String url) {
        String songId = extractSongIdFromUrl(url);
        String artist = "Direct Download";
        String songName = "Song_" + songId;

        // Try to get a nicer name from the URL path
        try {
            String path = new URL(url).getPath();
            String filename = path.substring(path.lastIndexOf('/') + 1);
            // Remove extension
            int dot = filename.lastIndexOf('.');
            if (dot > 0) {
                filename = filename.substring(0, dot);
            }
            // If filename looks reasonable (not just a number), use it as song name
            if (!filename.matches("\\d+")) {
                songName = filename;
            }
        } catch (MalformedURLException e) {
            // use defaults
        }

        return new ResolvedSong(songId, artist, songName, url);
    }

    @Override
    public String getPlatformName() {
        return "Direct";
    }

    private String extractSongIdFromUrl(String url) {
        // Try kuwo CDN pattern first
        Matcher m = KUWO_CDN_PATTERN.matcher(url);
        if (m.find()) {
            return m.group(1);
        }
        // Try numeric ID before extension
        m = NUMERIC_ID_PATTERN.matcher(url);
        if (m.find()) {
            return m.group(1);
        }
        // Fallback: hash of URL
        return String.valueOf(Math.abs(url.hashCode()));
    }
}
