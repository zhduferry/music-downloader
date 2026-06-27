package com.downloader.manager;

import com.downloader.downloader.SongDownloader;
import com.downloader.model.ResolvedSong;
import com.downloader.parser.DownloadListParser;
import com.downloader.resolver.DirectMp3UrlResolver;
import com.downloader.resolver.KuwoUrlResolver;
import com.downloader.resolver.UrlResolver;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.util.Timeout;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Orchestrates the full pipeline: parse file → resolve URLs → download songs.
 * This is the only class that knows about all the components and their wiring.
 */
public class DownloadManager {

    private static final Path DOWNLOAD_LIST_PATH = Paths.get("download_list.txt");
    private static final Path OUTPUT_DIR = Paths.get("downloads");

    private final List<UrlResolver> resolvers;
    private final DownloadListParser parser;
    private final SongDownloader downloader;
    private final CloseableHttpClient httpClient;
    private final ObjectMapper objectMapper;

    public DownloadManager() {
        // Create a shared HttpClient with reasonable timeouts
        this.httpClient = HttpClients.custom()
                .useSystemProperties()
                .setDefaultRequestConfig(org.apache.hc.client5.http.config.RequestConfig.custom()
                        .setConnectTimeout(Timeout.of(15, TimeUnit.SECONDS))
                        .setResponseTimeout(Timeout.of(60, TimeUnit.SECONDS))
                        .build())
                .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .build();

        this.objectMapper = new ObjectMapper();
        this.parser = new DownloadListParser();
        this.downloader = new SongDownloader(httpClient, OUTPUT_DIR);

        // Register resolvers — add new platforms here
        this.resolvers = new ArrayList<>();
        this.resolvers.add(new KuwoUrlResolver(httpClient, objectMapper));
        this.resolvers.add(new DirectMp3UrlResolver());
    }

    /**
     * Runs the full batch download pipeline.
     */
    public void run() {
        System.out.println("=== Music Downloader v1.0 ===\n");

        // Check download_list.txt exists
        if (!Files.exists(DOWNLOAD_LIST_PATH)) {
            printHelpAndExit();
            return;
        }

        // Parse the URL list
        List<String> urls;
        try {
            urls = parser.parse(DOWNLOAD_LIST_PATH);
        } catch (IOException e) {
            System.err.println("[ERROR] Failed to read " + DOWNLOAD_LIST_PATH + ": " + e.getMessage());
            System.exit(1);
            return;
        }

        if (urls.isEmpty()) {
            System.out.println("No valid URLs found in " + DOWNLOAD_LIST_PATH);
            System.out.println("Add some kuwo.cn play_detail URLs and try again.");
            System.exit(0);
            return;
        }

        System.out.println("Found " + urls.size() + " URL(s) to process.\n");

        // Process each URL
        int success = 0;
        int skipped = 0;
        int failed = 0;

        for (int i = 0; i < urls.size(); i++) {
            String url = urls.get(i);
            System.out.printf("[%d/%d] %s%n", i + 1, urls.size(), url);

            // Find matching resolver
            UrlResolver resolver = resolvers.stream()
                    .filter(r -> r.canHandle(url))
                    .findFirst()
                    .orElse(null);

            if (resolver == null) {
                System.out.println("  [WARN] No resolver available for this URL. Skipping.\n");
                failed++;
                continue;
            }

            // Resolve
            ResolvedSong song;
            try {
                song = resolver.resolve(url);
                System.out.println("  [INFO] " + resolver.getPlatformName() + " resolved: "
                        + song.getArtist() + " - " + song.getSongName());
            } catch (IOException e) {
                System.out.println("  [ERROR] Failed to resolve: " + e.getMessage() + "\n");
                failed++;
                continue;
            }

            // Download
            try {
                boolean downloaded = downloader.download(song);
                if (downloaded) {
                    success++;
                } else {
                    skipped++;
                }
            } catch (IOException e) {
                System.out.println("  [ERROR] Download failed: " + e.getMessage() + "\n");
                failed++;
            }

            // Small delay to avoid rate limiting
            if (i < urls.size() - 1) {
                sleep(300);
            }
        }

        // Summary
        int total = urls.size();
        System.out.println("\n======================================");
        System.out.printf("Done: %d succeeded, %d skipped, %d failed out of %d total%n",
                success, skipped, failed, total);
        System.out.println("Files saved to: " + OUTPUT_DIR.toAbsolutePath());
        System.out.println("======================================");

        // Clean up
        try {
            httpClient.close();
        } catch (IOException ignored) {
        }
    }

    private void printHelpAndExit() {
        System.out.println("ERROR: download_list.txt not found!");
        System.out.println();
        System.out.println("Please create a file named 'download_list.txt' in the project directory,");
        System.out.println("and paste your kuwo.cn song URLs into it (one per line).");
        System.out.println();
        System.out.println("Example download_list.txt:");
        System.out.println("  # Songs to download");
        System.out.println("  https://kuwo.cn/play_detail/594551679");
        System.out.println("  https://kuwo.cn/play_detail/123456");
        System.out.println();
        System.out.println("Lines starting with '#' are treated as comments.");
        System.out.println("Blank lines are ignored.");
        System.exit(1);
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
