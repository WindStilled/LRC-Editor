package com.lrceditor.mobile.audio;

import android.app.Instrumentation;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

public final class AudioSmokeInstrumentation extends Instrumentation {
    private static final String TAG = "LRC_AUDIO_SMOKE";

    @Override
    public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override
    public void onStart() {
        Bundle result = new Bundle();
        int code = 0;
        try {
            File dir = new File(getTargetContext().getFilesDir(), "audio-smoke");
            Log.i(TAG, "audioDir=" + dir.getAbsolutePath());
            String[] names = {"tone.mp3", "tone.wav", "tone.flac", "tone.ogg", "tone.m4a"};
            for (String name : names) {
                File file = new File(dir, name);
                check(file.isFile(), name + " missing");
                verifyWaveform(file);
                verifyPlayback(file);
                Log.i(TAG, name + " playback and waveform passed");
            }
            for (String name : names) {
                verifyTagWrite(new File(dir, name));
            }
            result.putString("result", "audioSmoke=passed files=" + names.length);
            Log.i(TAG, "audioSmoke=passed files=" + names.length);
        } catch (Throwable error) {
            code = 1;
            String message = error.getMessage() == null
                    ? error.getClass().getSimpleName() : error.getMessage();
            result.putString("failure", message);
            Log.e(TAG, "audioSmoke=failed", error);
        } finally {
            finish(code, result);
        }
    }

    private void verifyTagWrite(File file) throws Exception {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("TITLE", "Android 标签测试");
        values.put("ARTIST", "LRC Mobile");
        values.put("ALBUM", "Metadata");
        AudioMetadataStore.writeFile(file, values);
        Map<String, String> restored = AudioMetadataStore.readFile(file);
        check("Android 标签测试".equals(restored.get("TITLE")), file.getName() + " tag title");
        check("LRC Mobile".equals(restored.get("ARTIST")), file.getName() + " tag artist");
        check("Metadata".equals(restored.get("ALBUM")), file.getName() + " tag album");
        Log.i(TAG, "metadata store write passed");
        File uriCopy = new File(file.getParentFile(), "uri-" + file.getName());
        AudioMetadataStore.write(getTargetContext(), Uri.fromFile(file),
                Uri.fromFile(uriCopy), values);
        Map<String, String> uriRestored = AudioMetadataStore.read(
                getTargetContext(), Uri.fromFile(uriCopy)).values;
        check("Android 标签测试".equals(uriRestored.get("TITLE")),
                file.getName() + " uri title");
    }    private void verifyWaveform(File file) {
        final AtomicReference<String> error = new AtomicReference<>();
        final AtomicReference<float[]> maximum = new AtomicReference<>();
        WaveformExtractor.extract(getTargetContext(), Uri.fromFile(file), 0.04f,
                new WaveformExtractor.Callback() {
                    @Override
                    public void onProgress(int percent) {
                    }

                    @Override
                    public void onWaveform(float[] minimum, float[] max, long durationMs) {
                        check(durationMs > 500, file.getName() + " duration");
                        maximum.set(max);
                    }

                    @Override
                    public void onError(String message) {
                        error.set(message);
                    }
                });
        check(error.get() == null, file.getName() + " waveform error: " + error.get());
        check(maximum.get() != null, file.getName() + " missing waveform");
        check(maximum.get().length > 10, file.getName() + " too few buckets");
        boolean nonSilent = false;
        for (float value : maximum.get()) {
            if (value > 0.05f) {
                nonSilent = true;
                break;
            }
        }
        check(nonSilent, file.getName() + " silent waveform");
    }

    private void verifyPlayback(File file) throws Exception {
        MediaPlayer player = new MediaPlayer();
        try {
            player.setDataSource(getTargetContext(), Uri.fromFile(file));
            player.prepare();
            check(player.getDuration() > 500, file.getName() + " invalid duration");
            player.start();
            Thread.sleep(220L);
            check(player.getCurrentPosition() > 0, file.getName() + " did not advance");
        } finally {
            player.release();
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}