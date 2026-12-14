package com.lrceditor.mobile.audio;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import org.jaudiotagger.audio.AudioFile;
import org.jaudiotagger.audio.AudioFileIO;
import org.jaudiotagger.tag.FieldKey;
import org.jaudiotagger.tag.Tag;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Android 音频标签读取和写入，使用 Jaudiotagger。 */
public final class AudioMetadataStore {
    public static final String[] FIELD_KEYS = {
            "TITLE", "ARTIST", "ALBUM", "ALBUM_ARTIST", "YEAR",
            "TRACK", "DISC_NO", "GENRE", "COMPOSER", "COMMENT"
    };
    public static final String[] FIELD_LABELS = {
            "标题", "艺术家", "专辑", "专辑艺术家", "年份 / 日期",
            "音轨号", "碟号", "流派", "作曲", "注释"
    };

    public static final class Snapshot {
        public final String displayName;
        public final Map<String, String> values;

        Snapshot(String displayName, Map<String, String> values) {
            this.displayName = displayName;
            this.values = values;
        }
    }

    private AudioMetadataStore() {
    }

    public static Snapshot read(Context context, Uri uri) throws Exception {
        String name = displayName(context, uri);
        File temp = copyToCache(context, uri, name);
        try {
            return new Snapshot(name, readFile(temp));
        } finally {
            temp.delete();
        }
    }

    public static void write(Context context, Uri source, Uri target,
                             Map<String, String> values) throws Exception {
        String name = displayName(context, source);
        File temp = copyToCache(context, source, name);
        try {
            writeFile(temp, values);
            try (InputStream input = new FileInputStream(temp);
                 OutputStream output = context.getContentResolver()
                         .openOutputStream(target, "wt")) {
                if (output == null) throw new IOException("无法写入目标文件");
                byte[] buffer = new byte[65536];
                int count;
                while ((count = input.read(buffer)) >= 0) {
                    output.write(buffer, 0, count);
                }
                output.flush();
            }
        } finally {
            temp.delete();
        }
    }

    static Map<String, String> readFile(File file) throws Exception {
        AudioFile audio = AudioFileIO.read(file);
        Tag tag = audio.getTag();
        Map<String, String> values = new LinkedHashMap<>();
        for (String key : FIELD_KEYS) {
            values.put(key, tagValue(tag, key));
        }
        return values;
    }

    static void writeFile(File file, Map<String, String> values) throws Exception {
        AudioFile audio = AudioFileIO.read(file);
        Tag tag = audio.getTagOrCreateAndSetDefault();
        for (String key : FIELD_KEYS) {
            String value = values.get(key);
            value = value == null ? "" : value.trim();
            FieldKey field = fieldKey(key);
            if (value.isEmpty()) {
                try {
                    tag.deleteField(field);
                } catch (Exception ignored) {
                }
            } else {
                tag.setField(field, value);
            }
        }
        audio.commit();
    }

    public static String extension(String name) {
        if (name == null) return "audio";
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return "audio";
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static File copyToCache(Context context, Uri uri, String name)
            throws IOException {
        File file = new File(context.getCacheDir(), "metadata-"
                + UUID.randomUUID().toString() + "." + extension(name));
        try (InputStream input = context.getContentResolver().openInputStream(uri);
             OutputStream output = new FileOutputStream(file)) {
            if (input == null) throw new IOException("无法读取音频文件");
            byte[] buffer = new byte[65536];
            int count;
            while ((count = input.read(buffer)) >= 0) {
                output.write(buffer, 0, count);
            }
        } catch (IOException error) {
            file.delete();
            throw error;
        }
        return file;
    }

    private static String displayName(Context context, Uri uri) {
        try (Cursor cursor = context.getContentResolver()
                .query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (column >= 0) {
                    String value = cursor.getString(column);
                    if (value != null && !value.isEmpty()) return value;
                }
            }
        } catch (Throwable ignored) {
        }
        String value = uri.getLastPathSegment();
        return value == null ? "audio" : value;
    }

    private static String tagValue(Tag tag, String key) {
        if (tag == null) return "";
        try {
            String value = tag.getFirst(fieldKey(key));
            return value == null ? "" : value;
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static FieldKey fieldKey(String key) {
        if ("TITLE".equals(key)) return FieldKey.TITLE;
        if ("ARTIST".equals(key)) return FieldKey.ARTIST;
        if ("ALBUM".equals(key)) return FieldKey.ALBUM;
        if ("ALBUM_ARTIST".equals(key)) return FieldKey.ALBUM_ARTIST;
        if ("YEAR".equals(key)) return FieldKey.YEAR;
        if ("TRACK".equals(key)) return FieldKey.TRACK;
        if ("DISC_NO".equals(key)) return FieldKey.DISC_NO;
        if ("GENRE".equals(key)) return FieldKey.GENRE;
        if ("COMPOSER".equals(key)) return FieldKey.COMPOSER;
        return FieldKey.COMMENT;
    }
}