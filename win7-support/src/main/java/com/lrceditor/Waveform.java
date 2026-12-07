package com.lrceditor;

import javafx.concurrent.Task;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CancellationException;

public class Waveform {
    public final float[] min;
    public final float[] max;
    public final double secPerBucket;

    public Waveform(float[] min, float[] max, double secPerBucket) {
        this.min = min;
        this.max = max;
        this.secPerBucket = secPerBucket;
    }

    public int bucketCount() {
        return min.length;
    }
}

/** 后台线程执行；所有音频统一使用 FFmpeg 流式输出低采样率 PCM。 */
class WaveformTask extends Task<Waveform> {
    private static final int ANALYSIS_RATE = 8000;
    private static final int BYTES_PER_SECOND = ANALYSIS_RATE * 2;

    private final File file;
    private final double bucketSec;

    WaveformTask(File file, double bucketSec) {
        this.file = file;
        this.bucketSec = bucketSec;
    }

    @Override
    protected Waveform call() throws Exception {
        // FFmpeg handles PCM and compressed WAVE consistently across codecs.
        return analyzeWithFfmpeg(file);
    }

    private Waveform analyzeWithFfmpeg(File source) throws Exception {
        Path ffmpeg = LyricVideoExporter.findFfmpeg();
        if (ffmpeg == null) {
            throw new IOException("未找到 FFmpeg，无法分析 " + source.getName() + " 的波形");
        }

        List<String> command = Arrays.asList(
                ffmpeg.toString(),
                "-hide_banner",
                "-loglevel", "error",
                "-nostdin",
                "-i", source.getAbsolutePath(),
                "-map", "0:a:0",
                "-vn",
                "-ac", "1",
                "-ar", String.valueOf(ANALYSIS_RATE),
                "-acodec", "pcm_s16le",
                "-f", "s16le",
                "pipe:1");
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(false);
        Process process = builder.start();
        ByteArrayOutputStream errorLog = new ByteArrayOutputStream();
        Thread errorReader = startErrorReader(process, errorLog);

        try {
            Waveform waveform;
            try (InputStream pcm = new BufferedInputStream(process.getInputStream())) {
                waveform = collect(pcm, -1L);
            }
            int exit;
            try {
                exit = process.waitFor();
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                throw new IOException("波形分析被中断", error);
            }
            errorReader.join(1000L);
            if (isCancelled()) throw new CancellationException("波形分析已取消");
            if (exit != 0 || waveform.bucketCount() == 0) {
                String details = errorLog.toString(StandardCharsets.UTF_8.name()).trim();
                throw new IOException("FFmpeg 波形解码失败"
                        + (details.isEmpty() ? "" : "：" + details));
            }
            return waveform;
        } finally {
            closeProcess(process);
        }
    }

    private Waveform collect(InputStream input, long totalEstimate) throws IOException {
        int chunkBytes = Math.max(2, (int) Math.round(BYTES_PER_SECOND * bucketSec));
        byte[] buffer = new byte[chunkBytes];
        List<float[]> buckets = new ArrayList<>();
        long readTotal = 0L;
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (isCancelled()) throw new CancellationException("波形分析已取消");
            if (count < 2) continue;
            float min = 0f;
            float max = 0f;
            for (int i = 0; i + 1 < count; i += 2) {
                short sample = (short) ((buffer[i] & 0xFF) | (buffer[i + 1] << 8));
                float value = sample / 32768f;
                if (value < min) min = value;
                if (value > max) max = value;
            }
            buckets.add(new float[]{min, max});
            readTotal += count;
            if (totalEstimate > 0) {
                updateProgress(Math.min(readTotal, totalEstimate), totalEstimate);
            }
        }

        int size = buckets.size();
        float[] mins = new float[size];
        float[] maxs = new float[size];
        for (int i = 0; i < size; i++) {
            mins[i] = buckets.get(i)[0];
            maxs[i] = buckets.get(i)[1];
        }
        double seconds = readTotal / (double) BYTES_PER_SECOND;
        double perBucket = size == 0 ? bucketSec : seconds / size;
        return new Waveform(mins, maxs, perBucket);
    }

    private static Thread startErrorReader(Process process, ByteArrayOutputStream log) {
        Thread thread = new Thread(() -> {
            byte[] buffer = new byte[2048];
            int count;
            try (InputStream error = process.getErrorStream()) {
                while ((count = error.read(buffer)) != -1) {
                    log.write(buffer, 0, count);
                }
            } catch (IOException ignored) {
                // The exit code and captured partial log are sufficient for diagnosis.
            }
        }, "lrc-waveform-ffmpeg-errors");
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    private static void closeProcess(Process process) {
        try {
            if (process.isAlive()) process.destroy();
        } catch (RuntimeException ignored) {
        }
    }
}
