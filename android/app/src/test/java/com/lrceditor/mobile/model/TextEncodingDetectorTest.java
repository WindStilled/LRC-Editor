package com.lrceditor.mobile.model;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class TextEncodingDetectorTest {
    @Test
    public void detectsCommonAsianLegacyEncodings() {
        check("[00:01.000]测试", "GB18030", "GB18030");
        check("[00:01.000]사랑", "x-windows-949", "Windows-949");
        check("[00:01.000]사랑은 언제나 눈물처럼\n[00:05.000]너의 목소리가 들려\n", "x-windows-949", "Windows-949");
        check("[00:01.000]君の声が聞こえる\n[00:05.000]涙はきっと星になる\n", "windows-31j", "Windows-31J");
        check("[00:01.000]君の声が聞こえる\n[00:05.000]涙はきっと星になる\n", "EUC-JP", "EUC-JP");
        check("[00:01.000]测试歌词能否正确识别\n[00:05.000]我们终于等到这一刻\n", "GBK", "GB18030");
        check("[00:01.000]測試歌詞能否正確識別\n[00:05.000]我們終於等到這一刻\n", "Big5", "Big5");
    }

    @Test
    public void manualEncodingOverridesAutomaticDetection() throws Exception {
        String korean = "[00:01.000]사랑은 언제나 눈물처럼\n";
        byte[] cp949 = korean.getBytes(Charset.forName("x-windows-949"));
        LrcIo.ReadResult result = LrcIo.read(
                new ByteArrayInputStream(cp949),
                Charset.forName("x-windows-949"),
                "CP949 / Windows-949");
        assertEquals("CP949 / Windows-949", result.encoding);
        assertEquals(korean, result.text);

        try {
            LrcIo.read(new ByteArrayInputStream(new byte[]{(byte) 0xFF}),
                    StandardCharsets.UTF_8, "UTF-8");
            throw new AssertionError("Invalid UTF-8 content should fail");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("UTF-8"));
        }
    }
    @Test
    public void detectsMixedChineseKoreanJapaneseLyrics() {
        String mixed = "[00:01.000]我爱你 사랑해요 愛してる\n"
                + "[00:05.000]一起唱歌 함께 노래해 一緒に歌おう\n"
                + "[00:09.000]时间流逝 시간이 흘러 時が流れる\n";
        check(mixed, "UTF-8", "UTF-8");
        check(mixed, "GB18030", "GB18030");

        String translations = "[00:01.000]中文歌词\n"
                + "[00:01.000]한국어 가사\n"
                + "[00:01.000]日本語の歌詞\n";
        check(translations, "GB18030", "GB18030");
    }    @Test
    public void detectsUtf16WithAndWithoutBom() {
        String value = "[00:01.000]한국어\n[00:02.000]日本語\n";
        checkUtf16(value, false, StandardCharsets.UTF_16LE, "UTF-16LE");
        checkUtf16("\uFEFF" + value, true, StandardCharsets.UTF_16LE, "UTF-16LE");
        checkUtf16("\uFEFF" + value, true, StandardCharsets.UTF_16BE, "UTF-16BE");
    }

    private static void checkUtf16(String source, boolean bom, Charset charset, String encoding) {
        String expected = source.startsWith("\uFEFF") ? source.substring(1) : source;
        TextEncodingDetector.Result result = TextEncodingDetector.decode(
                source.getBytes(charset));
        assertEquals(expected, result.text);
        assertEquals(encoding, result.encoding);
        assertEquals(bom, result.hasBom);
    }

    private static void check(String source, String charset, String expected) {
        TextEncodingDetector.Result result = TextEncodingDetector.decode(
                source.getBytes(Charset.forName(charset)));
        assertEquals(expected, result.encoding);
        assertEquals(source, result.text);
    }
}