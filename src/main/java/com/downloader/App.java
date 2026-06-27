package com.downloader;

import com.downloader.manager.DownloadManager;

/**
 * Entry point for the Music Downloader application.
 */
public class App {
    public static void main(String[] args) {
        new DownloadManager().run();
    }
}
