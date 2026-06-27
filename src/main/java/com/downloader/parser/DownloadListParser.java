package com.downloader.parser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Reads download_list.txt and returns only valid URL lines.
 * Strips BOM, skips blank lines and comment lines (starting with #).
 */
public class DownloadListParser {

    /**
     * Parse the given file, returning a list of non-comment, non-blank URL strings.
     */
    public List<String> parse(Path filePath) throws IOException {
        List<String> lines = Files.readAllLines(filePath, StandardCharsets.UTF_8);
        if (lines.isEmpty()) {
            return Collections.emptyList();
        }

        List<String> urls = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);

            // Strip BOM from the first line if present
            if (i == 0 && !line.isEmpty() && line.charAt(0) == '﻿') {
                line = line.substring(1);
            }

            line = line.trim();

            // Skip blank lines
            if (line.isEmpty()) {
                continue;
            }

            // Skip comment lines
            if (line.startsWith("#")) {
                continue;
            }

            // Only accept lines that look like URLs
            if (line.startsWith("http://") || line.startsWith("https://")) {
                urls.add(line);
            } else {
                System.out.println("[WARN] Skipping malformed line " + (i + 1) + ": " + line);
            }
        }
        return Collections.unmodifiableList(urls);
    }
}
