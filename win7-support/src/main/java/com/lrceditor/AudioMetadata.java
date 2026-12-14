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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** 使用 FFmpeg 读取和更新音频容器元数据。 */
public final class AudioMetadata {
    public static final String[][] EDITABLE_FIELDS = {
            {"title", "标题"},
            {"artist", "艺术家"},
            {"album", "专辑"},
            {"album_artist", "专辑艺术家"},
            {"date", "年份 / 日期"},
            {"track", "音轨号"},
            {"disc", "碟号"},
            {"genre", "流派"},
            {"composer", "作曲"},
            {"comment", "注释"}
    };

    private static final long TIMEOUT_MINUTES = 15L;

    private AudioMetadata() {
    }

    public static Map<String, String> read(File audio) throws IOException {
        if (audio == null || !audio.isFile()) return new LinkedHashMap<>();
        Path ffmpeg = ffmpeg();
        List<String> command = Arrays.asList(
                ffmpeg.toString(),
                "-hide_banner", "-loglevel", "error", "-nostdin",
                "-i", audio.getAbsolutePath(),
                "-map_metadata", "0",
                "-map_metadata", "0:s:a:0",
                "-f", "ffmetadata", "pipe:1");
        ProcessResult result = run(command, "读取歌曲元数据");
        if (result.exitCode != 0) {
            throw new IOException("读取元数据失败：" + shortLog(result.output));
        }
        return parseFfMetadata(result.output);
    }

    public static void writeCopy(File source, File target,
                                 Map<String, String> values) throws IOException {
        if (source == null || !source.isFile()) throw new IOException("音频文件不存在");
        if (target == null) throw new IOException("未指定输出文件");
        if (sameFile(source, target)) {
            throw new IOException("另存副本不能覆盖原始音频");
        }
        Path parent = target.getAbsoluteFile().toPath().getParent();
        if (parent == null) throw new IOException("无法确定输出目录");
        Files.createDirectories(parent);
        String ext = extension(source);
        Path temp = Files.createTempFile(parent, ".lrc-metadata-", "." + ext);
        try {
            buildMetadataFile(source, temp.toFile(), values);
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

    public static void writeInPlace(File source, Map<String, String> values)
            throws IOException {
        if (source == null || !source.isFile()) throw new IOException("音频文件不存在");
        Path parent = source.getAbsoluteFile().toPath().getParent();
        if (parent == null) throw new IOException("无法确定音频目录");
        String ext = extension(source);
        Path temp = Files.createTempFile(parent, ".lrc-metadata-", "." + ext);
        try {
            buildMetadataFile(source, temp.toFile(), values);
            try {
                Files.move(temp, source.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp, source.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static void buildMetadataFile(File source, File target,
                                          Map<String, String> values) throws IOException {
        Path ffmpeg = ffmpeg();
        List<String> command = new ArrayList<>(Arrays.asList(
                ffmpeg.toString(),
                "-hide_banner", "-loglevel", "error", "-nostdin", "-y",
                "-i", source.getAbsolutePath(),
                "-map", "0", "-map_metadata", "0", "-map_chapters", "0",
                "-c", "copy"));
        for (String[] field : EDITABLE_FIELDS) {
            String key = field[0];
            String value = values == null ? "" : values.get(key);
            command.add("-metadata");
            command.add(key + "=" + (value == null ? "" : value));
        }
        command.add(target.getAbsolutePath());
        ProcessResult result = run(command, "写入歌曲元数据");
        if (result.exitCode != 0 || !target.isFile() || target.length() == 0) {
            throw new IOException("写入元数据失败：" + shortLog(result.output));
        }
    }

    private static Path ffmpeg() throws IOException {
        Path path = LyricVideoExporter.findFfmpeg();
        if (path == null) throw new IOException("未找到内置 FFmpeg");
        return path;
    }

    private static ProcessResult run(List<String> command, String action)
            throws IOException {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        byte[] output;
        try (InputStream input = process.getInputStream()) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int count;
            while ((count = input.read(chunk)) >= 0) buffer.write(chunk, 0, count);
            output = buffer.toByteArray();
        }
        try {
            if (!process.waitFor(TIMEOUT_MINUTES, TimeUnit.MINUTES)) {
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

    private static Map<String, String> parseFfMetadata(String raw) {
        Map<String, String> metadata = new LinkedHashMap<>();
        if (raw == null) return metadata;
        StringBuilder current = null;
        List<String> logical = new ArrayList<>();
        for (String physical : raw.replace("\r\n", "\n").replace('\r', '\n')
                .split("\n", -1)) {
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
            int separate = unescapedEquals(line);
            if (separate <= 0) continue;
            String key = unescape(line.substring(0, separate))
                    .trim().toLowerCase(Locale.ROOT);
            if (!key.isEmpty() && !metadata.containsKey(key)) {
                metadata.put(key, unescape(line.substring(separate + 1)));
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
            if (escaped) escaped = false;
            else if (ch == '\\') escaped = true;
            else if (ch == '=') return i;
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

    private static boolean sameFile(File first, File second) {
        try {
            return first.getCanonicalFile().equals(second.getCanonicalFile());
        } catch (IOException ignored) {
            return first.getAbsoluteFile().equals(second.getAbsoluteFile());
        }
    }    public static String extension(File file) {
        String name = file.getName().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1);
    }

    private static String shortLog(String value) {
        String text = value == null ? "" : value.trim();
        return text.length() <= 500 ? text : text.substring(text.length() - 500);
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
