package com.downloader.downloader;

import com.downloader.model.ResolvedSong;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.core5.http.io.entity.EntityUtils;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Downloads a single MP3 file from a direct URL with a console progress bar.
 */
public class SongDownloader {

    private final org.apache.hc.client5.http.impl.classic.CloseableHttpClient httpClient;
    private final Path outputDir;

    private static final int BUFFER_SIZE = 8192;
    private static final int PROGRESS_BAR_WIDTH = 30;

    public SongDownloader(org.apache.hc.client5.http.impl.classic.CloseableHttpClient httpClient,
                          Path outputDir) {
        this.httpClient = httpClient;
        this.outputDir = outputDir;
    }

    /**
     * Downloads the song. Returns true if downloaded, false if skipped (already exists).
     *
     * @throws IOException on network / disk errors
     */
    public boolean download(ResolvedSong song) throws IOException {
        String filename = song.toFilename();
        Path outputPath = outputDir.resolve(filename);

        // Ensure output directory exists
        Files.createDirectories(outputDir);

        // Check if file already exists
        if (Files.exists(outputPath)) {
            long size = Files.size(outputPath);
            System.out.printf("[SKIP] %s (already exists, %s)%n", filename, formatSize(size));
            return false;
        }

        // Download to a temp file first, then rename on success
        Path tempPath = outputDir.resolve(filename + ".tmp");

        HttpGet httpGet = new HttpGet(song.getDirectMp3Url());
        httpGet.setHeader("User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
        // Kuwo CDN requires Referer to prevent 403 hotlinking
        if (song.getDirectMp3Url().contains("kuwo.cn")) {
            httpGet.setHeader("Referer", "https://www.kuwo.cn/");
            httpGet.setHeader("Origin", "https://www.kuwo.cn");
        }

        try (CloseableHttpResponse response = httpClient.execute(httpGet)) {
            int status = response.getCode();
            if (status < 200 || status >= 300) {
                EntityUtils.consumeQuietly(response.getEntity());
                throw new IOException("HTTP " + status + " when downloading " + filename);
            }

            // Try to get content length for progress display
            long contentLength = -1;
            org.apache.hc.core5.http.Header clHeader = response.getFirstHeader("Content-Length");
            if (clHeader != null) {
                try {
                    contentLength = Long.parseLong(clHeader.getValue());
                } catch (NumberFormatException e) {
                    // ignore, keep -1
                }
            }

            try (InputStream in = response.getEntity().getContent();
                 FileOutputStream out = new FileOutputStream(tempPath.toFile())) {

                byte[] buffer = new byte[BUFFER_SIZE];
                int bytesRead;
                long totalRead = 0;
                long lastPrintTime = System.currentTimeMillis();

                while ((bytesRead = in.read(buffer)) != -1) {
                    out.write(buffer, 0, bytesRead);
                    totalRead += bytesRead;

                    // Throttle progress updates to not spam the console
                    long now = System.currentTimeMillis();
                    if (now - lastPrintTime >= 200) {
                        printProgress(filename, totalRead, contentLength);
                        lastPrintTime = now;
                    }
                }

                // Final progress line
                printProgress(filename, totalRead, contentLength);
                System.out.println(); // newline after progress
            }

            // Atomically rename temp file to final name
            Files.move(tempPath, outputPath, StandardCopyOption.REPLACE_EXISTING);

            long finalSize = Files.size(outputPath);
            System.out.printf("[OK  ] %s (%s)%n", filename, formatSize(finalSize));
            return true;

        } catch (IOException e) {
            // Clean up partial file on error
            try {
                Files.deleteIfExists(tempPath);
            } catch (IOException ignored) {
                // best-effort cleanup
            }
            throw e;
        }
    }

    private void printProgress(String filename, long downloaded, long total) {
        if (total > 0) {
            double percent = (downloaded * 100.0) / total;
            int filled = (int) (PROGRESS_BAR_WIDTH * downloaded / total);
            StringBuilder bar = new StringBuilder("[");
            for (int i = 0; i < PROGRESS_BAR_WIDTH; i++) {
                bar.append(i < filled ? "=" : " ");
            }
            bar.append("]");

            String displayName = filename.length() > 50
                    ? filename.substring(0, 47) + "..."
                    : filename;

            System.out.printf("\rDownloading: %-50s %s %5.1f%%",
                    displayName, bar.toString(), percent);
        } else {
            // Content-Length unknown, show bytes downloaded
            String displayName = filename.length() > 40
                    ? filename.substring(0, 37) + "..."
                    : filename;
            System.out.printf("\rDownloading: %-40s %s downloaded",
                    displayName, formatSize(downloaded));
        }
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        if (bytes < 1024 * 1024 * 1024) return String.format("%.1f MB", bytes / (1024.0 * 1024));
        return String.format("%.2f GB", bytes / (1024.0 * 1024 * 1024));
    }
}
