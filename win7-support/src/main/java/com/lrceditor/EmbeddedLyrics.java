package com.lrceditor;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** 读取和写入音频容器中的同步歌词标签。 */
public final class EmbeddedLyrics {
    private static final long PROCESS_TIMEOUT_MINUTES = 15L;
    private static final Set<String> EMBEDDABLE_EXTENSIONS =
            new HashSet<>(Arrays.asList("mp3", "flac", "m4a", "mp4",
                    "ogg", "opus", "mka", "webm", "wma"));
    private static final String[] LYRICS_KEYS = {
            "lyrics", "unsyncedlyrics", "unsynced_lyrics",
            "syncedlyrics", "synced_lyrics"
    };

    private EmbeddedLyrics() {
    }

    public static String extension(File file) {
        if (file == null) return "";
        String name = file.getName().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1);
    }

    public static boolean supportsEmbedding(File audio) {
        return audio != null && audio.isFile()
                && EMBEDDABLE_EXTENSIONS.contains(extension(audio));
    }

    public static String readLyrics(File audio) throws IOException {
        if (audio == null || !audio.isFile()) return null;
        Path ffmpeg = ffmpeg();
        List<String> command = Arrays.asList(
                ffmpeg.toString(),
                "-hide_banner", "-loglevel", "error", "-nostdin",
                "-i", audio.getAbsolutePath(),
                "-map_metadata", "0",
                "-map_metadata", "0:s:a:0",
                "-f", "ffmetadata", "pipe:1");
        ProcessResult result = run(command, "读取内嵌歌词");
        if (result.exitCode != 0) {
            throw new IOException("无法读取音频元数据：" + shortLog(result.output));
        }
        Map<String, String> metadata = parseFfMetadata(result.output);
        for (String key : LYRICS_KEYS) {
            String value = metadata.get(key);
            if (value != null && !value.trim().isEmpty()) {
                return normalizeNewlines(value);
            }
        }
        for (Map.Entry<String, String> entry : metadata.entrySet()) {
            if (entry.getKey().contains("lyric")
                    && entry.getValue() != null
                    && !entry.getValue().trim().isEmpty()) {
                return normalizeNewlines(entry.getValue());
            }
        }
        return null;
    }

    public static void write(File audio, File target, String lyrics) throws IOException {
        write(audio, target, lyrics, null);
    }

    public static void write(File audio, File target, String lyrics,
                                 Map<String, String> metadata) throws IOException {
        if (!supportsEmbedding(audio)) {
            throw new IOException("该音频容器不支持写入歌词标签：." + extension(audio));
        }
        if (target == null) throw new IOException("未指定输出音频路径");
        if (sameFile(audio, target)) {
            throw new IOException("内嵌导出不能覆盖原始音频，请选择新的文件名");
        }
        Path parent = target.getAbsoluteFile().toPath().getParent();
        if (parent == null) throw new IOException("无法确定输出目录");
        Files.createDirectories(parent);

        String ext = extension(target);
        if (ext.isEmpty()) ext = extension(audio);
        Path temp = Files.createTempFile(parent, ".lrc-embedded-", "." + ext);
        try {
            Path ffmpeg = ffmpeg();
            String tag = metadataKey(audio);
            List<String> command = new ArrayList<>(Arrays.asList(
                    ffmpeg.toString(),
                    "-hide_banner", "-loglevel", "error", "-nostdin", "-y",
                    "-i", audio.getAbsolutePath(),
                    "-map", "0", "-map_metadata", "0", "-map_chapters", "0",
                    "-c", "copy",
                    "-metadata", tag + "=" + normalizeNewlines(lyrics)));
            if (metadata != null) {
                for (String[] field : AudioMetadata.EDITABLE_FIELDS) {
                    String value = metadata.get(field[0]);
                    command.add("-metadata");
                    command.add(field[0] + "=" + (value == null ? "" : value));
                }
            }
            command.add(temp.toAbsolutePath().toString());
            ProcessResult result = run(command, "写入内嵌歌词");
            if (result.exitCode != 0 || !Files.isRegularFile(temp)
                    || Files.size(temp) <= 0) {
                throw new IOException("写入内嵌歌词失败：" + shortLog(result.output));
            }
            try {
                Files.move(temp, target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public static File defaultExportFile(File audio) {
        String ext = extension(audio);
        String base = audio.getName();
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        String suffix = ext.isEmpty() ? "" : "." + ext;
        File parent = audio.getAbsoluteFile().getParentFile();
        return new File(parent, base + suffix);
    }

    private static String metadataKey(File audio) {
        String ext = extension(audio);
        if ("mp3".equals(ext) || "m4a".equals(ext) || "mp4".equals(ext)
                || "wma".equals(ext)) {
            return "lyrics";
        }
        return "LYRICS";
    }

    private static Path ffmpeg() throws IOException {
        Path path = LyricVideoExporter.findFfmpeg();
        if (path == null) {
            throw new IOException("未找到内置 FFmpeg，无法处理内嵌歌词");
        }
        return path;
    }

    private static ProcessResult run(List<String> command, String action)
            throws IOException {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        byte[] output;
        try (InputStream input = process.getInputStream()) {
            output = readAll(input);
        }
        try {
            if (!process.waitFor(PROCESS_TIMEOUT_MINUTES, TimeUnit.MINUTES)) {
                process.destroyForcibly();
                throw new IOException(action + "超时");
            }
        } catch (InterruptedException error) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException(action + "被中断", error);
        }
        return new ProcessResult(process.exitValue(),
                new String(output, StandardCharsets.UTF_8));
    }

    private static byte[] readAll(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) >= 0) {
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private static Map<String, String> parseFfMetadata(String raw) {
        Map<String, String> metadata = new java.util.LinkedHashMap<>();
        if (raw == null) return metadata;
        List<String> logical = new ArrayList<>();
        StringBuilder current = null;
        for (String physical : normalizeNewlines(raw).split("\n", -1)) {
            if (physical.startsWith(";")) continue;
            String line = physical;
            boolean continued = hasContinuation(line);
            if (continued) line = line.substring(0, line.length() - 1);
            if (current == null) current = new StringBuilder(line);
            else current.append('\n').append(line);
            if (!continued) {
                logical.add(current.toString());
                current = null;
            }
        }
        if (current != null) logical.add(current.toString());

        for (String line : logical) {
            int separator = unescapedEquals(line);
            if (separator <= 0) continue;
            String key = unescape(line.substring(0, separator))
                    .trim().toLowerCase(Locale.ROOT);
            String value = unescape(line.substring(separator + 1));
            if (!key.isEmpty() && !metadata.containsKey(key)) {
                metadata.put(key, value);
            }
        }
        return metadata;
    }

    private static boolean hasContinuation(String line) {
        int slashes = 0;
        for (int i = line.length() - 1; i >= 0 && line.charAt(i) == '\\'; i--) {
            slashes++;
        }
        return (slashes & 1) == 1;
    }

    private static int unescapedEquals(String line) {
        boolean escaped = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (escaped) {
                escaped = false;
            } else if (ch == '\\') {
                escaped = true;
            } else if (ch == '=') {
                return i;
            }
        }
        return -1;
    }

    private static String unescape(String value) {
        StringBuilder result = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '\\' && i + 1 < value.length()) {
                char next = value.charAt(++i);
                result.append(next == 'n' ? '\n' : next);
            } else {
                result.append(ch);
            }
        }
        return result.toString();
    }

    private static String normalizeNewlines(String value) {
        return value == null ? "" : value.replace("\r\n", "\n").replace('\r', '\n');
    }

    private static String shortLog(String output) {
        String value = normalizeNewlines(output).trim();
        if (value.length() <= 500) return value;
        return value.substring(value.length() - 500);
    }

    private static boolean sameFile(File first, File second) {
        try {
            return first.getCanonicalFile().equals(second.getCanonicalFile());
        } catch (IOException ignored) {
            return first.getAbsoluteFile().equals(second.getAbsoluteFile());
        }
    }

    private static final class ProcessResult {
        final int exitCode;
        final String output;

        ProcessResult(int exitCode, String output) {
            this.exitCode = exitCode;
            this.output = output;
        }
    }
}