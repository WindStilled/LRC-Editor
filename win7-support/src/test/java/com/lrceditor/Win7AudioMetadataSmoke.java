package com.lrceditor;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

public final class Win7AudioMetadataSmoke {
    private Win7AudioMetadataSmoke() {
    }

    public static void main(String[] args) throws Exception {
        File source = new File(args[0]);
        File outputDir = new File(args[1]);
        outputDir.mkdirs();
        File copy = new File(outputDir, "metadata-copy.mp3");
        File inPlace = new File(outputDir, "metadata-inplace.mp3");
        Map<String, String> values = new LinkedHashMap<String, String>();
        values.put("title", "LRC 元数据测试");
        values.put("artist", "测试艺术家");
        values.put("album", "测试专辑");
        values.put("album_artist", "专辑艺术家");
        values.put("date", "2026");
        values.put("track", "3");
        values.put("disc", "1");
        values.put("genre", "Test");
        values.put("composer", "LRC");
        values.put("comment", "metadata smoke");
        AudioMetadata.writeCopy(source, copy, values);
        verify(copy, values);
        Files.copy(source.toPath(), inPlace.toPath(), StandardCopyOption.REPLACE_EXISTING);
        AudioMetadata.writeInPlace(inPlace, values);
        verify(inPlace, values);
        File combo = new File(outputDir, "metadata-lyrics-combo.mp3");
        EmbeddedLyrics.write(source, combo, "[00:01.00]组合歌词\n", values);
        verify(combo, values);
        if (EmbeddedLyrics.readLyrics(combo) == null) {
            throw new AssertionError("combo lyrics");
        }
        System.out.println("win7AudioMetadataSmoke=passed");
    }

    private static void verify(File file, Map<String, String> expected) throws Exception {
        Map<String, String> actual = AudioMetadata.read(file);
        for (Map.Entry<String, String> entry : expected.entrySet()) {
            if (!entry.getValue().equals(actual.get(entry.getKey()))) {
                throw new AssertionError(entry.getKey());
            }
        }
    }
}