package com.lrceditor;

import org.jflac.FLACDecoder;
import org.jflac.PCMProcessor;
import org.jflac.metadata.StreamInfo;
import org.jflac.util.ByteData;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** 音频工具：统一处理常见格式的播放准备和缓存。 */
public class AudioIo {

    private static final Set<String> DIRECT_PLAYBACK = new HashSet<>(Arrays.asList(
            "mp3", "wav", "wave"));
    private static final Set<String> SUPPORTED_AUDIO = new HashSet<>(Arrays.asList(
            "mp3", "wav", "wave", "flac", "m4a", "aac", "ogg", "opus",
            "wma", "aiff", "aif", "ape", "mka"));
    private static final Map<File, File> cache = new HashMap<>();

    public static String extension(File f) {
        String name = f.getName().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1);
    }

    public static boolean isFlac(File f) {
        return "flac".equals(extension(f));
    }

    public static boolean isWav(File f) {
        String ext = extension(f);
        return "wav".equals(ext) || "wave".equals(ext);
    }

    public static boolean isDirectPlayable(File f) {
        String ext = extension(f);
        if ("mp3".equals(ext)) return true;
        if ("wav".equals(ext) || "wave".equals(ext)) return isPcmWav(f);
        return DIRECT_PLAYBACK.contains(ext);
    }

    /** JavaFX/Java Sound 只能稳定直读未压缩 PCM WAV。 */
    public static boolean isPcmWav(File file) {
        if (file == null || !file.isFile()) return false;
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            byte[] header = new byte[12];
            if (input.read(header) != header.length) return false;
            String riff = new String(header, 0, 4, "ASCII");
            String wave = new String(header, 8, 4, "ASCII");
            if ((!"RIFF".equals(riff) && !"RF64".equals(riff))
                    || !"WAVE".equals(wave)) return false;

            long length = input.length();
            while (input.getFilePointer() + 8 <= length) {
                byte[] idBytes = new byte[4];
                if (input.read(idBytes) != 4) return false;
                String id = new String(idBytes, "ASCII");
                long size = readLittleEndianUnsignedInt(input);
                long dataStart = input.getFilePointer();
                if ("fmt ".equals(id)) {
                    if (size < 16 || dataStart + size > length) return false;
                    int formatTag = readLittleEndianUnsignedShort(input);
                    readLittleEndianUnsignedShort(input);
                    readLittleEndianUnsignedInt(input);
                    readLittleEndianUnsignedInt(input);
                    readLittleEndianUnsignedShort(input);
                    readLittleEndianUnsignedShort(input);
                    if (formatTag == 1) return true;
                    if (formatTag != 0xFFFE || size < 40) return false;
                    readLittleEndianUnsignedShort(input);
                    readLittleEndianUnsignedShort(input);
                    readLittleEndianUnsignedInt(input);
                    return readLittleEndianUnsignedShort(input) == 1;
                }
                long next = dataStart + size + (size & 1L);
                if (next <= dataStart || next > length) return false;
                input.seek(next);
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return false;
    }

    private static int readLittleEndianUnsignedShort(RandomAccessFile input)
            throws IOException {
        int b0 = input.read();
        int b1 = input.read();
        if (b1 < 0) throw new EOFException();
        return b0 | (b1 << 8);
    }

    private static long readLittleEndianUnsignedInt(RandomAccessFile input)
            throws IOException {
        long b0 = input.read();
        long b1 = input.read();
        long b2 = input.read();
        long b3 = input.read();
        if (b3 < 0) throw new EOFException();
        return b0 | (b1 << 8) | (b2 << 16) | (b3 << 24);
    }

    public static boolean isSupportedAudio(File f) {
        return SUPPORTED_AUDIO.contains(extension(f));
    }

    /**
     * MP3/WAV 保留原文件直接播放；FLAC、M4A、OGG 等先由 FFmpeg
     * 转为缓存 WAV。转换在后台执行，并按源文件缓存。
     */
    public static File preparePlayable(File f) throws IOException {
        if (isDirectPlayable(f)) return f;
        return prepareTranscoded(f);
    }

    /** 强制生成 PCM WAV，用于 JavaFX 拒绝直读时的自动重试。 */
    public static File preparePlayableForced(File f) throws IOException {
        return prepareTranscoded(f);
    }

    private static File prepareTranscoded(File f) throws IOException {
        if (!isSupportedAudio(f)) {
            throw new IOException("不支持的音频格式：." + extension(f));
        }
        synchronized (AudioIo.class) {
            File cached = cache.get(f);
            if (cached != null && cached.exists()
                    && cached.lastModified() >= f.lastModified()) {
                return cached;
            }

            File wav = Files.createTempFile("lrceditor_", ".wav").toFile();
            wav.deleteOnExit();
            try {
                boolean decoded = decodeWithFfmpeg(f, wav);
                if (!decoded && isFlac(f)) {
                    decodeFlacToWav(f, wav);
                } else if (!decoded) {
                    throw new IOException("FFmpeg 无法解码该音频文件：" + f.getName());
                }
                if (!wav.exists() || wav.length() <= 44) {
                    throw new IOException("音频解码后没有得到有效 WAV 数据");
                }
                cache.put(f, wav);
                return wav;
            } catch (IOException | RuntimeException error) {
                if (wav.exists()) wav.delete();
                throw error;
            }
        }
    }

    private static boolean decodeWithFfmpeg(File source, File wav) throws IOException {
        Path ffmpeg = LyricVideoExporter.findFfmpeg();
        if (ffmpeg == null) return false;

        List<String> command = Arrays.asList(
                ffmpeg.toString(),
                "-hide_banner",
                "-loglevel", "error",
                "-nostdin",
                "-y",
                "-i", source.getAbsolutePath(),
                "-vn",
                "-ac", "2",
                "-ar", "48000",
                "-acodec", "pcm_s16le",
                wav.getAbsolutePath());
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String output;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), "UTF-8"))) {
            StringBuilder log = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                if (log.length() > 0) log.append('\n');
                log.append(line);
            }
            output = log.toString();
        }
        try {
            if (!process.waitFor(15, TimeUnit.MINUTES)) {
                process.destroyForcibly();
                return false;
            }
        } catch (InterruptedException error) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("音频解码被中断", error);
        }
        int exit = process.exitValue();
        if (exit == 0 && wav.exists() && wav.length() > 44) {
            return true;
        }
        if (wav.exists()) wav.delete();
        System.err.println("FFmpeg 音频转码失败：" + output);
        return false;
    }

    private static void decodeFlacToWav(File flac, File wav) throws IOException {
        RandomAccessFile output = new RandomAccessFile(wav, "rw");
        final long[] written = {0};
        final IOException[] failure = {null};
        try (InputStream in = new BufferedInputStream(new FileInputStream(flac))) {
            FLACDecoder decoder = new FLACDecoder(in);
            final int[] fmt = new int[3];                    // sampleRate, channels, bits
            output.setLength(0);
            output.write(new byte[44]);

            decoder.addPCMProcessor(new PCMProcessor() {
                @Override public void processStreamInfo(StreamInfo info) {
                    fmt[0] = (int) info.getSampleRate();
                    fmt[1] = info.getChannels();
                    fmt[2] = info.getBitsPerSample();
                }
                @Override public void processPCM(ByteData data) {
                    try {
                        output.write(data.getData(), 0, data.getLen());
                        written[0] += data.getLen();
                    } catch (IOException error) {
                        failure[0] = error;
                        throw new RuntimeException(error);
                    }
                }
            });
            try {
                decoder.decode();
            } catch (RuntimeException error) {
                if (failure[0] != null) throw failure[0];
                throw error;
            }
            if (failure[0] != null) throw failure[0];
            if (fmt[0] <= 0 || fmt[1] <= 0 || fmt[2] <= 0) {
                throw new IOException("FLAC 流信息无效");
            }
            long dataLength = written[0];
            if (dataLength > Integer.MAX_VALUE - 36L) {
                throw new IOException("FLAC 音频过大，无法转换为标准 WAV");
            }
            output.seek(0);
            writeWavHeader(output, (int) dataLength, fmt[0], fmt[1], fmt[2]);
        } finally {
            output.close();
        }
    }

    private static void writeWavHeader(RandomAccessFile os, int dataLen,
                                       int sampleRate, int channels, int bits) throws IOException {
        int byteRate   = sampleRate * channels * bits / 8;
        int blockAlign = channels * bits / 8;

        ascii(os, "RIFF"); intLE(os, 36 + dataLen); ascii(os, "WAVE");
        ascii(os, "fmt "); intLE(os, 16); shortLE(os, 1);
        shortLE(os, channels); intLE(os, sampleRate);
        intLE(os, byteRate);   shortLE(os, blockAlign); shortLE(os, bits);
        ascii(os, "data");     intLE(os, dataLen);
    }

    private static void ascii  (RandomAccessFile o, String s) throws IOException { o.write(s.getBytes("ASCII")); }
    private static void intLE  (RandomAccessFile o, int v)  throws IOException {
        o.write(v & 0xFF); o.write((v >>> 8) & 0xFF); o.write((v >>> 16) & 0xFF); o.write((v >>> 24) & 0xFF);
    }
    private static void shortLE(RandomAccessFile o, int v)  throws IOException {
        o.write(v & 0xFF); o.write((v >>> 8) & 0xFF);
    }
}
