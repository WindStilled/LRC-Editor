package com.lrceditor;

import java.io.File;

public final class Win7AudioFormatSmoke {
    private Win7AudioFormatSmoke() {
    }

    public static void main(String[] args) throws Exception {
        File dir = new File(args[0]);
        check(new File(dir, "tone.wav"));
        check(new File(dir, "tone-adpcm.wav"));
        check(new File(dir, "tone.mp3"));
        check(new File(dir, "tone.flac"));
        check(new File(dir, "tone.ogg"));
        check(new File(dir, "tone.m4a"));
        check(new File(dir, "tone.wma"));
        System.out.println("win7AudioFormatSmoke=passed");
    }

    private static void check(File source) throws Exception {
        if (!AudioIo.isSupportedAudio(source)) {
            throw new AssertionError("unsupported: " + source.getName());
        }
        File playable = AudioIo.preparePlayable(source);
        if (!playable.isFile() || playable.length() == 0) {
            throw new AssertionError("prepare failed: " + source.getName());
        }
        Waveform waveform = new WaveformTask(playable, 0.01).call();
        if (waveform.bucketCount() < 150) {
            throw new AssertionError("too few buckets for " + source.getName());
        }
        boolean nonSilent = false;
        for (int i = 0; i < waveform.bucketCount(); i++) {
            if (waveform.max[i] > 0.05f) {
                nonSilent = true;
                break;
            }
        }
        if (!nonSilent) throw new AssertionError("silent waveform: " + source.getName());
        if (waveform.secPerBucket < 0.008 || waveform.secPerBucket > 0.012) {
            throw new AssertionError("bucket duration wrong: " + source.getName());
        }
        System.out.println(source.getName() + " buckets=" + waveform.bucketCount()
                + " secPerBucket=" + waveform.secPerBucket);
    }
}