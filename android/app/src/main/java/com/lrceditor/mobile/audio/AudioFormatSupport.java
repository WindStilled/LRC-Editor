package com.lrceditor.mobile.audio;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class AudioFormatSupport {
    private static final Map<String, String> MIME_BY_EXTENSION;
    private static final Set<String> CONTAINER_MIME_TYPES = new LinkedHashSet<>(Arrays.asList(
            "application/ogg", "audio/ogg", "audio/webm", "audio/x-matroska"));

    static {
        Map<String, String> formats = new LinkedHashMap<>();
        formats.put("mp3", "audio/mpeg");
        formats.put("wav", "audio/wav");
        formats.put("wave", "audio/wav");
        formats.put("flac", "audio/flac");
        formats.put("m4a", "audio/mp4");
        formats.put("aac", "audio/aac");
        formats.put("ogg", "audio/ogg");
        formats.put("opus", "audio/opus");
        formats.put("webm", "audio/webm");
        formats.put("mka", "audio/x-matroska");
        MIME_BY_EXTENSION = Collections.unmodifiableMap(formats);
    }

    private AudioFormatSupport() {
    }

    public static String extension(String fileName) {
        if (fileName == null) return "";
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) return "";
        return fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public static String mimeTypeForName(String fileName) {
        return MIME_BY_EXTENSION.get(extension(fileName));
    }

    public static boolean isSupportedName(String fileName) {
        return MIME_BY_EXTENSION.containsKey(extension(fileName));
    }

    public static boolean isSupportedMimeType(String mimeType) {
        if (mimeType == null) return false;
        String normalized = mimeType.toLowerCase(Locale.ROOT);
        return normalized.startsWith("audio/") || CONTAINER_MIME_TYPES.contains(normalized);
    }

    public static boolean isSupported(String fileName, String mimeType) {
        return isSupportedName(fileName) || isSupportedMimeType(mimeType);
    }

    public static String[] openMimeTypes() {
        Set<String> result = new LinkedHashSet<>(MIME_BY_EXTENSION.values());
        result.add("application/ogg");
        result.add("audio/*");
        return result.toArray(new String[0]);
    }

    public static String supportedLabel() {
        return "MP3、WAV、FLAC、AAC/M4A、OGG/Opus、WebM、MKA";
    }
}