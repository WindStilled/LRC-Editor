package com.lrceditor.mobile.audio;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class AudioFormatSupportTest {
    @Test
    public void recognizesCommonAndroidAudioFormats() {
        assertTrue(AudioFormatSupport.isSupported("song.mp3", null));
        assertTrue(AudioFormatSupport.isSupported("song.WAV", null));
        assertTrue(AudioFormatSupport.isSupported("song.flac", null));
        assertTrue(AudioFormatSupport.isSupported("song.m4a", null));
        assertTrue(AudioFormatSupport.isSupported("song.aac", null));
        assertTrue(AudioFormatSupport.isSupported("song.ogg", null));
        assertTrue(AudioFormatSupport.isSupported("song.opus", null));
        assertTrue(AudioFormatSupport.isSupported("song.webm", null));
        assertTrue(AudioFormatSupport.isSupported("song.mka", null));
        assertFalse(AudioFormatSupport.isSupported("song.wma", null));
        assertFalse(AudioFormatSupport.isSupported("notes.txt", "text/plain"));
    }

    @Test
    public void acceptsAudioProviderMimeTypes() {
        assertTrue(AudioFormatSupport.isSupported("audio", "audio/mpeg"));
        assertTrue(AudioFormatSupport.isSupported("audio", "application/ogg"));
        assertEquals("audio/flac", AudioFormatSupport.mimeTypeForName("track.FLAC"));
    }
}