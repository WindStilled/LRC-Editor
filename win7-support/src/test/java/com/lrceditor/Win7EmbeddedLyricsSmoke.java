package com.lrceditor;

import java.io.File;

public final class Win7EmbeddedLyricsSmoke {
    private Win7EmbeddedLyricsSmoke() {
    }

    public static void main(String[] args) throws Exception {
        File sourceDir = new File(args[0]);
        File outputDir = new File(args[1]);
        outputDir.mkdirs();
        String lyrics = "[00:01.00]第一句歌词\n[00:02.50]第二句歌词\n";
        for (String ext : new String[]{"mp3", "flac", "m4a", "ogg", "wma"}) {
            File source = new File(sourceDir, "tone." + ext);
            File output = new File(outputDir, "embedded." + ext);
            EmbeddedLyrics.write(source, output, lyrics);
            String restored = EmbeddedLyrics.readLyrics(output);
            if (restored == null || !restored.contains("[00:01.00]第一句歌词")
                    || !restored.contains("[00:02.50]第二句歌词")) {
                throw new AssertionError(ext + " lyric round-trip failed");
            }
            System.out.println(ext + " embedded lyrics passed");
        }
        System.out.println("win7EmbeddedLyricsSmoke=passed");
    }
}