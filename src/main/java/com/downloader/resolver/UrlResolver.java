package com.downloader.resolver;

import com.downloader.model.ResolvedSong;

import java.io.IOException;

/**
 * Strategy interface for resolving a platform-specific song URL
 * into a {@link ResolvedSong} containing metadata and a direct download link.
 */
public interface UrlResolver {

    /**
     * Returns true if this resolver can handle the given URL.
     */
    boolean canHandle(String url);

    /**
     * Resolves a URL into song metadata and a direct MP3 download link.
     * Only called after {@link #canHandle(String)} returns true.
     *
     * @throws IOException on network errors or unexpected API responses
     */
    ResolvedSong resolve(String url) throws IOException;

    /**
     * Human-readable name of the platform this resolver handles,
     * used in log messages (e.g., "Kuwo").
     */
    String getPlatformName();
}
