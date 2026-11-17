package com.lrceditor;

import java.io.*;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LrcIo {

    /** 匹配 [mm:ss]、[mm:ss.xx]、[mm:ss.xxx]、[mm:ss:xx] */
    public static final Pattern LRC_TAG =
            Pattern.compile("^\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?\\](.*)$");

    public static long parseTimeMs(Matcher m) {
        int min = Integer.parseInt(m.group(1));
        int sec = Integer.parseInt(m.group(2));
        int ms  = 0;
        String frac = m.group(3);
        if (frac != null) {
            if (frac.length() == 1) {
                ms = Integer.parseInt(frac) * 100;
            } else if (frac.length() == 2) {
                ms = Integer.parseInt(frac) * 10;
            } else {
                ms = Integer.parseInt(frac);
            }
        }
        return min * 60_000L + sec * 1000L + ms;
    }

    public static String formatTime(long ms) {
        long min = ms / 60_000;
        long s   = (ms / 1000) % 60;
        long mil = ms % 1000;
        return String.format("[%02d:%02d.%03d]", min, s, mil);
    }

    public static String formatDuration(double sec) {
        long ms = (long) (sec * 1000);
        return formatTime(ms).replace('[', ' ').replace(']', ' ').trim();
    }

    // ---------------------------------------------------------------
    // 读取（自动识别 Unicode 与中日韩常用编码）
    // ---------------------------------------------------------------
    public static class ReadResult {
        public final String text;
        public final String encoding;
        public final boolean hasBom;
        ReadResult(String t, String e, boolean b) { text = t; encoding = e; hasBom = b; }
    }

    public static ReadResult read(File f) throws IOException {
        byte[] bytes = Files.readAllBytes(f.toPath());
        TextEncodingDetector.Result detected = TextEncodingDetector.decode(bytes);
        return new ReadResult(detected.text, detected.encoding, detected.hasBom);
    }

    public static ReadResult read(File f, Charset charset, String label)
            throws IOException {
        byte[] bytes = Files.readAllBytes(f.toPath());
        try {
            TextEncodingDetector.Result detected =
                    TextEncodingDetector.decode(bytes, charset, label);
            return new ReadResult(detected.text, detected.encoding, detected.hasBom);
        } catch (CharacterCodingException ex) {
            throw new IOException("文件内容不符合 " + label + " 编码，请更换编码后重试。", ex);
        }
    }
    /** withBom = true 时写出 UTF-8 BOM（兼容部分老播放器中文显示） */
    public static void write(File f, String text, boolean withBom) throws IOException {
        try (OutputStream os = new BufferedOutputStream(new FileOutputStream(f))) {
            if (withBom) os.write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
            os.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    // ---------------------------------------------------------------
    // LRC 文本 <-> LyricLine 列表
    // ---------------------------------------------------------------
    public static List<LyricLine> parse(String text) {
        List<LyricLine> out = new ArrayList<>();
        if (text.isEmpty()) return out;
        for (String raw : text.split("\\R", -1)) {
            if (raw.isEmpty()) continue;
            Matcher m = LRC_TAG.matcher(raw);
            if (m.matches()) out.add(new LyricLine(parseTimeMs(m), m.group(4)));
            else             out.add(new LyricLine(null, raw));
        }
        return out;
    }
}
