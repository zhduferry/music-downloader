package com.downloader.resolver;

import com.downloader.model.ResolvedSong;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.message.BasicClassicHttpRequest;
import org.apache.hc.core5.http.message.BasicHeader;
import org.apache.hc.core5.net.URIBuilder;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resolves kuwo.cn play_detail URLs into downloadable MP3 links.
 *
 * Uses the antiserver.kuwo.cn API (no CSRF token required)
 * for the MP3 URL, and parses the play_detail page HTML &lt;title&gt;
 * for song name and artist metadata.
 */
public class KuwoUrlResolver implements UrlResolver {

    private static final Pattern PLAY_DETAIL_PATTERN =
            Pattern.compile("kuwo\\.cn/play_detail/(\\d+)");

    private static final String ANTI_SERVER_URL =
            "https://antiserver.kuwo.cn/anti.s";

    private final org.apache.hc.client5.http.classic.HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public KuwoUrlResolver(org.apache.hc.client5.http.classic.HttpClient httpClient,
                           ObjectMapper objectMapper) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean canHandle(String url) {
        if (url == null) return false;
        return PLAY_DETAIL_PATTERN.matcher(url).find();
    }

    @Override
    public ResolvedSong resolve(String url) throws IOException {
        String songId = extractSongId(url);
        String playDetailUrl = buildPlayDetailUrl(songId);

        // Step 1: Get the direct MP3 URL from anti.s
        String directMp3Url = fetchDirectMp3Url(songId);

        // Step 2: Get song metadata from the play_detail page title
        String[] metadata = fetchMetadataFromPage(playDetailUrl, songId);
        String artist = metadata[0];
        String songName = metadata[1];

        return new ResolvedSong(songId, artist, songName, directMp3Url);
    }

    @Override
    public String getPlatformName() {
        return "Kuwo";
    }

    // ---- private helpers ----

    private String extractSongId(String url) {
        Matcher m = PLAY_DETAIL_PATTERN.matcher(url);
        if (!m.find()) {
            throw new IllegalArgumentException("Not a valid kuwo play_detail URL: " + url);
        }
        return m.group(1);
    }

    private String buildPlayDetailUrl(String songId) {
        return "https://www.kuwo.cn/play_detail/" + songId;
    }

    /**
     * Calls the anti.s endpoint to convert a song ID into a direct MP3 URL.
     */
    private String fetchDirectMp3Url(String songId) throws IOException {
        URI uri;
        try {
            uri = new URIBuilder(ANTI_SERVER_URL)
                    .addParameter("type", "convert_url3")
                    .addParameter("rid", songId)
                    .addParameter("format", "mp3")
                    .build();
        } catch (URISyntaxException e) {
            throw new IOException("Failed to build anti.s URL", e);
        }

        BasicClassicHttpRequest request = new BasicClassicHttpRequest("GET", uri);
        request.setHeader(new BasicHeader("User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"));

        return httpClient.execute(request, response -> {
            int status = response.getCode();
            if (status != HttpStatus.SC_SUCCESS) {
                throw new IOException("anti.s returned HTTP " + status + " for ID=" + songId);
            }
            String body = EntityUtils.toString(response.getEntity(), "UTF-8");
            return parseAntiResponse(body, songId);
        });
    }

    /**
     * Parse the anti.s response. Typically JSON like:
     * {"code":200,"msg":"success","url":"https://nf-sycdn.kuwo.cn/...mp3"}
     */
    private String parseAntiResponse(String body, String songId) throws IOException {
        String trimmed = body.trim();
        if (trimmed.isEmpty()) {
            throw new IOException("anti.s returned empty body for ID=" + songId);
        }

        // If it looks like a URL, use it directly
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }

        // Try parsing as JSON
        if (trimmed.startsWith("{")) {
            try {
                JsonNode root = objectMapper.readTree(trimmed);
                JsonNode urlNode = root.get("url");
                if (urlNode != null && !urlNode.asText().isEmpty()) {
                    return urlNode.asText();
                }

                // Check for error code
                JsonNode codeNode = root.get("code");
                if (codeNode != null && codeNode.asInt() != 200) {
                    JsonNode msgNode = root.get("msg");
                    throw new IOException("anti.s API error for ID=" + songId
                            + ": code=" + codeNode.asInt()
                            + ", msg=" + (msgNode != null ? msgNode.asText() : "unknown"));
                }
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                // JSON parse error — fall through
            }
        }

        throw new IOException("Unexpected anti.s response for ID=" + songId + ": "
                + (trimmed.length() > 200 ? trimmed.substring(0, 200) + "..." : trimmed));
    }

    /**
     * Fetches the play_detail page and extracts song name + artist from the HTML &lt;title&gt;.
     *
     * Title format: "{songName}_{artist}_单曲在线试听_酷我音乐"
     * Example: "黄昏（纵然青丝如霜）(R&B版)_落日微醺_单曲在线试听_酷我音乐"
     *
     * Returns [artist, songName].
     */
    private String[] fetchMetadataFromPage(String playDetailUrl, String songId) throws IOException {
        BasicClassicHttpRequest request = new BasicClassicHttpRequest("GET", playDetailUrl);
        request.setHeader(new BasicHeader("User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"));

        try {
            return httpClient.execute(request, response -> {
                int status = response.getCode();
                if (status != HttpStatus.SC_SUCCESS) {
                    throw new IOException("play_detail page returned HTTP " + status);
                }
                String body = EntityUtils.toString(response.getEntity(), "UTF-8");
                return parseTitle(body, songId);
            });
        } catch (IOException e) {
            // Metadata failure is non-fatal — use defaults
            System.out.println("  [WARN] Could not fetch song info from page, using defaults. "
                    + e.getMessage());
            return new String[]{"Unknown Artist", "Unknown Song"};
        }
    }

    /**
     * Extracts [artist, songName] from the HTML &lt;title&gt; tag.
     */
    String[] parseTitle(String html, String songId) {
        Pattern titlePattern = Pattern.compile("<title>([^<]+)</title>");
        Matcher m = titlePattern.matcher(html);
        if (!m.find()) {
            return new String[]{"Unknown Artist", "Unknown Song_" + songId};
        }

        String title = m.group(1).trim();

        // Title format: "{songName}_{artist}_单曲在线试听_酷我音乐"
        // Split by the last two underscores to extract songName and artist
        // Since suffixes are fixed, we strip them and parse the rest

        // Remove known suffixes
        title = title.replace("_单曲在线试听_酷我音乐", "");
        // Also handle older/variant suffixes
        title = title.replace("_酷我音乐", "");

        // Decode HTML entities (&amp; → &, etc.)
        title = decodeHtmlEntities(title);

        // Now title should be "{songName}_{artist}" or just "{songName}"
        int lastUnderscore = title.lastIndexOf('_');
        if (lastUnderscore > 0 && lastUnderscore < title.length() - 1) {
            String songName = title.substring(0, lastUnderscore).trim();
            String artist = title.substring(lastUnderscore + 1).trim();
            return new String[]{artist, songName};
        }

        // Can't split — return the whole thing as song name
        return new String[]{"Unknown Artist", title.isBlank() ? "Unknown Song_" + songId : title};
    }

    /**
     * Decodes common HTML entities in the text.
     */
    private static String decodeHtmlEntities(String text) {
        return text.replace("&amp;", "&")
                   .replace("&lt;", "<")
                   .replace("&gt;", ">")
                   .replace("&quot;", "\"")
                   .replace("&#39;", "'")
                   .replace("&nbsp;", " ");
    }
}
