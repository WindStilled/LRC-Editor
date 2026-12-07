package com.lrceditor.mobile.audio;

import android.content.Context;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

public final class WaveformExtractor {
    private static final int ENCODING_PCM_24BIT_PACKED = 21;
    private static final int ENCODING_PCM_32BIT = 22;

    public interface Callback {
        void onProgress(int percent);
        void onWaveform(float[] minimum, float[] maximum, long durationMs);
        void onError(String message);
    }

    private WaveformExtractor() {
    }

    public static void extract(Context context, Uri uri, float bucketSeconds,
                               Callback callback) {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;
        try {
            extractor.setDataSource(context, uri, null);
            int trackIndex = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat candidate = extractor.getTrackFormat(i);
                String mime = candidate.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    trackIndex = i;
                    format = candidate;
                    break;
                }
            }
            if (trackIndex < 0 || format == null) {
                callback.onError("音频轨道不存在");
                return;
            }
            extractor.selectTrack(trackIndex);
            String mime = format.getString(MediaFormat.KEY_MIME);
            int sampleRate = getInt(format, MediaFormat.KEY_SAMPLE_RATE, 44_100);
            int channelCount = getInt(format, MediaFormat.KEY_CHANNEL_COUNT, 1);
            long durationUs = getLong(format, MediaFormat.KEY_DURATION, 0);
            int pcmEncoding = getInt(format, MediaFormat.KEY_PCM_ENCODING,
                    AudioFormat.ENCODING_PCM_16BIT);
            int bucketSamples = Math.max(1, Math.round(sampleRate * bucketSeconds));
            int initialBuckets = durationUs > 0
                    ? Math.max(1, (int) Math.ceil(durationUs / 1_000_000.0 / bucketSeconds))
                    : 2048;

            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(format, null, null, 0);
            codec.start();

            float[] minimum = new float[initialBuckets];
            float[] maximum = new float[initialBuckets];
            Arrays.fill(minimum, 1f);
            Arrays.fill(maximum, -1f);

            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false;
            boolean outputDone = false;
            int bucket = 0;
            int bucketSampleCount = 0;
            long lastProgressCheckUs = 0;

            while (!outputDone) {
                if (!inputDone) {
                    int inputIndex = codec.dequeueInputBuffer(10_000);
                    if (inputIndex >= 0) {
                        ByteBuffer input = codec.getInputBuffer(inputIndex);
                        int size = input == null ? -1 : extractor.readSampleData(input, 0);
                        if (size < 0) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, size,
                                    extractor.getSampleTime(), 0);
                            extractor.advance();
                        }
                    }
                }

                int outputIndex = codec.dequeueOutputBuffer(info, 10_000);
                if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat outputFormat = codec.getOutputFormat();
                    sampleRate = getInt(outputFormat, MediaFormat.KEY_SAMPLE_RATE, sampleRate);
                    channelCount = Math.max(1, Math.min(8,
                            getInt(outputFormat, MediaFormat.KEY_CHANNEL_COUNT, channelCount)));
                    pcmEncoding = getInt(outputFormat, MediaFormat.KEY_PCM_ENCODING, pcmEncoding);
                    bucketSamples = Math.max(1, Math.round(sampleRate * bucketSeconds));
                } else if (outputIndex >= 0) {
                    if (durationUs > 0 && info.presentationTimeUs - lastProgressCheckUs
                            >= durationUs / 100) {
                        lastProgressCheckUs = info.presentationTimeUs;
                        int percent = (int) Math.max(0, Math.min(99,
                                info.presentationTimeUs * 100L / durationUs));
                        callback.onProgress(percent);
                    }
                    ByteBuffer output = codec.getOutputBuffer(outputIndex);
                    if (output != null && info.size > 0) {
                        output.position(info.offset);
                        output.limit(info.offset + info.size);
                        output.order(ByteOrder.nativeOrder());
                        int sampleBytes = sampleBytes(pcmEncoding);
                        int frameBytes = sampleBytes * channelCount;
                        while (output.remaining() >= frameBytes) {
                            while (bucket >= maximum.length) {
                                int oldLength = maximum.length;
                                minimum = Arrays.copyOf(minimum, oldLength * 2);
                                maximum = Arrays.copyOf(maximum, oldLength * 2);
                                Arrays.fill(minimum, oldLength, minimum.length, 1f);
                                Arrays.fill(maximum, oldLength, maximum.length, -1f);
                            }
                            float frameMin = 1f;
                            float frameMax = -1f;
                            for (int channel = 0; channel < channelCount; channel++) {
                                float sample = readSample(output, pcmEncoding);
                                if (Float.isNaN(sample) || Float.isInfinite(sample)) sample = 0f;
                                sample = Math.max(-1f, Math.min(1f, sample));
                                if (sample < frameMin) frameMin = sample;
                                if (sample > frameMax) frameMax = sample;
                            }
                            maximum[bucket] = Math.max(maximum[bucket], frameMax);
                            minimum[bucket] = Math.min(minimum[bucket], frameMin);
                            bucketSampleCount++;
                            if (bucketSampleCount >= bucketSamples) {
                                bucket++;
                                bucketSampleCount = 0;
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outputIndex, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true;
                    }
                }
            }

            int bucketCount = bucket + (bucketSampleCount > 0 ? 1 : 0);
            if (bucketCount <= 0) {
                callback.onError("没有可用的音频采样");
                return;
            }
            float[] finalMin = new float[bucketCount];
            float[] finalMax = new float[bucketCount];
            for (int i = 0; i < bucketCount; i++) {
                if (maximum[i] < minimum[i]) {
                    finalMin[i] = 0;
                    finalMax[i] = 0;
                } else {
                    finalMin[i] = Math.max(-1f, minimum[i]);
                    finalMax[i] = Math.min(1f, maximum[i]);
                }
            }
            long durationMs = durationUs > 0 ? durationUs / 1000
                    : Math.round(bucketCount * bucketSamples * 1000.0 / sampleRate);
            callback.onWaveform(finalMin, finalMax, durationMs);
        } catch (Throwable error) {
            callback.onError(error.getMessage() == null
                    ? error.getClass().getSimpleName() : error.getMessage());
        } finally {
            try {
                extractor.release();
            } catch (Throwable ignored) {
            }
            if (codec != null) {
                try {
                    codec.stop();
                } catch (Throwable ignored) {
                }
                try {
                    codec.release();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static int getInt(MediaFormat format, String key, int fallback) {
        try {
            return format.containsKey(key) ? format.getInteger(key) : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static long getLong(MediaFormat format, String key, long fallback) {
        try {
            return format.containsKey(key) ? format.getLong(key) : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static int sampleBytes(int encoding) {
        if (encoding == AudioFormat.ENCODING_PCM_FLOAT
                || encoding == ENCODING_PCM_32BIT) return 4;
        if (encoding == ENCODING_PCM_24BIT_PACKED) return 3;
        if (encoding == AudioFormat.ENCODING_PCM_8BIT) return 1;
        return 2;
    }

    private static float readSample(ByteBuffer input, int encoding) {
        if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
            return input.getFloat();
        }
        if (encoding == ENCODING_PCM_32BIT) {
            return input.getInt() / 2147483648f;
        }
        if (encoding == ENCODING_PCM_24BIT_PACKED) {
            int low = input.get() & 0xFF;
            int middle = input.get() & 0xFF;
            int high = input.get() & 0xFF;
            int value = low | (middle << 8) | (high << 16);
            if ((value & 0x800000) != 0) value |= 0xFF000000;
            return value / 8388608f;
        }
        if (encoding == AudioFormat.ENCODING_PCM_8BIT) {
            return ((input.get() & 0xFF) - 128) / 128f;
        }
        return input.getShort() / 32768f;
    }
}