package com.lrceditor;

import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;

public final class Win7EncodingSmoke {
    private Win7EncodingSmoke() { }

    public static void main(String[] args) {
        check("[00:01.000]测试", "GB18030", "GB18030");
        check("[00:01.000]사랑", "x-windows-949", "Windows-949");
        check("[00:01.000]사랑은 언제나 눈물처럼\n[00:05.000]너의 목소리가 들려\n",
                "x-windows-949", "Windows-949");
        check("[00:01.000]君の声が聞こえる\n[00:05.000]涙はきっと星になる\n",
                "windows-31j", "Windows-31J");
        check("[00:01.000]君の声が聞こえる\n[00:05.000]涙はきっと星になる\n",
                "EUC-JP", "EUC-JP");
        check("[00:01.000]测试歌词能否正确识别\n[00:05.000]我们终于等到这一刻\n",
                "GBK", "GB18030");
        check("[00:01.000]測試歌詞能否正確識別\n[00:05.000]我們終於等到這一刻\n",
                "Big5", "Big5");

        String mixed = "[00:01.000]我爱你 사랑해요 愛してる\n"
                + "[00:05.000]一起唱歌 함께 노래해 一緒に歌おう\n";
        check(mixed, "UTF-8", "UTF-8");
        check(mixed, "GB18030", "GB18030");
        checkExplicitFile("manual Korean",
                "[00:01.000]사랑은 언제나 눈물처럼\n", "x-windows-949",
                "CP949 / Windows-949");
        String value = "[00:01.000]한국어\n[00:02.000]日本語\n";
        checkUtf16(value, false, StandardCharsets.UTF_16LE, "UTF-16LE");
        checkUtf16("\uFEFF" + value, true, StandardCharsets.UTF_16LE, "UTF-16LE");
        checkUtf16("\uFEFF" + value, true, StandardCharsets.UTF_16BE, "UTF-16BE");
        System.out.println("win7EncodingSmoke=passed");
    }

    private static void checkUtf16(String source, boolean bom, Charset charset,
                                   String encoding) {
        String expected = source.startsWith("\uFEFF") ? source.substring(1) : source;
        TextEncodingDetector.Result result = TextEncodingDetector.decode(
                source.getBytes(charset));
        check(expected.equals(result.text), encoding + " text");
        check(encoding.equals(result.encoding), encoding + " encoding");
        check(bom == result.hasBom, encoding + " BOM");
    }

    private static void checkExplicitFile(String name, String source, String charset,
                                          String label) {
        Path file = null;
        try {
            file = Files.createTempFile("lrc-win7-encoding-", ".lrc");
            Files.write(file, source.getBytes(Charset.forName(charset)));
            TextEncodingDetector.Result result =
                    read(file, Charset.forName(charset), label);
            check(label.equals(result.encoding), name + " encoding");
            check(source.equals(result.text), name + " text");
            check(result.hasBom == false, name + " BOM");
        } catch (Exception error) {
            throw new AssertionError(name, error);
        } finally {
            if (file != null) {
                try {
                    Files.deleteIfExists(file);
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static TextEncodingDetector.Result read(Path file, Charset charset,
                                                    String label) throws Exception {
        LrcIo.ReadResult result = LrcIo.read(file.toFile(), charset, label);
        return new TextEncodingDetector.Result(result.text, result.encoding, result.hasBom);
    }
    private static void check(String source, String charset, String expected) {
        TextEncodingDetector.Result result = TextEncodingDetector.decode(
                source.getBytes(Charset.forName(charset)));
        check(expected.equals(result.encoding), expected + " encoding");
        check(source.equals(result.text), expected + " text");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}