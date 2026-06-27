package com.downloader.model;

/**
 * Immutable value object carrying everything needed to download one song.
 */
public class ResolvedSong {

    private final String songId;
    private final String artist;
    private final String songName;
    private final String directMp3Url;

    public ResolvedSong(String songId, String artist, String songName, String directMp3Url) {
        this.songId = songId;
        this.artist = (artist != null && !artist.isBlank()) ? artist.trim() : "Unknown Artist";
        this.songName = (songName != null && !songName.isBlank()) ? songName.trim() : "Unknown Song";
        this.directMp3Url = directMp3Url;
    }

    public String getSongId() {
        return songId;
    }

    public String getArtist() {
        return artist;
    }

    public String getSongName() {
        return songName;
    }

    public String getDirectMp3Url() {
        return directMp3Url;
    }

    /**
     * Builds a safe filename in the format "{artist} - {songName}.mp3".
     * Replaces Windows-forbidden characters with hyphens.
     */
    public String toFilename() {
        String raw = artist + " - " + songName;
        return sanitize(raw) + ".mp3";
    }

    /**
     * Sanitize a string for use as a filename.
     * Replaces: \ / : * ? " < > | with '-', trims whitespace,
     * truncates to 240 chars to avoid Windows long-path issues.
     */
    public static String sanitize(String raw) {
        if (raw == null || raw.isBlank()) {
            return "unknown";
        }
        String cleaned = raw.trim()
                .replaceAll("[\\\\/:*?\"<>|]", "-")
                .replaceAll("\\s+", " ")
                .replaceAll("-{2,}", "-")
                .replaceAll("\\.{2,}", ".");
        if (cleaned.length() > 240) {
            cleaned = cleaned.substring(0, 240).trim();
        }
        return cleaned;
    }

    @Override
    public String toString() {
        return "ResolvedSong{id=" + songId + ", artist='" + artist + "', song='" + songName + "'}";
    }
}
