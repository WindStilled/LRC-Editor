package com.lrceditor.mobile.model;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

public final class TextEncodingDetector {

    public static final class Result {
        public final String text;
        public final String encoding;
        public final boolean hasBom;

        Result(String text, String encoding, boolean hasBom) {
            this.text = text;
            this.encoding = encoding;
            this.hasBom = hasBom;
        }
    }

    private static final String[][] CANDIDATES = {
            {"GB18030", "GB18030", "ZH"},
            {"Big5", "Big5", "ZH"},
            {"windows-31j", "Windows-31J", "JP"},
            {"EUC-JP", "EUC-JP", "JP"},
            {"x-windows-949", "Windows-949", "KR"},
            {"EUC-KR", "EUC-KR", "KR"}
    };

    private static final String COMMON_HANGUL =
            "이다는의에가을를한하로서기고리지사내정수니아대자어나도시라구일인우게개무보소재장마동조성주경연세적전만중국계위부생결과그여러회학공미제비실행선물금명문원민관방식안녕요랑해";
    private static final String COMMON_KANA =
            "あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほまみむめもやゆよらりるれろわをん"
                    + "アイウエオカキクケコサシスセソタチツテトナニヌネノハヒフヘホマミムメモヤユヨラリルレロワヲン";
    private static final String COMMON_CJK =
            "的一是不了在人有我他這中大來上國個到說們為子和你地出道也時年得就那要下以生會自著去之過家學對可她裡後小麼心多天而能好都然沒日於起還發成事只作當想看文無開手十用主行方又如前所本見經頭面公同三已老從動兩長知民樣現分將外但身些與高意進把法此實回二理美點月明其種聲全工己話兒者向情部正名定女問力機給等幾很業最間新什打便位因重被走電四第門相次東政海口使教西再平真聽世氣信北少關並內加化由卻代軍產入先山五太水萬市眼體別處總才場師書比住員九笑性通目華報立馬命張活難神數件安表原車白應路期叫死常提感金何更反合放做系計或司利受光王果親界及今京務制解各任至清物台象記邊共風戰干接它許八特覺望直服毛林題建南度統色字請交愛讓認算論百吃義科怎元社術結六功指思非流每青管夫連遠資隊跟帶花快條院變聯言權往展該領傳近留紅治決周保達辦運武半候七必城父強步完革深區即求品士轉量空甚眾技輕程告江語英基派滿式李息寫呢識極令黃德收臉錢黨倒未持取設始版雙歷越史商千片容研像找友孩站廣改議形委早房音火際則首單據導影失拿網香似斯專石若兵弟誰校讀志飛觀爭究包組造落視濟喜離雖坐集編寶談府拉黑且隨格盡劍講布殺微怕母調局根曾準團段終樂切級克精哪官示冷草料你世界";    private TextEncodingDetector() {
    }

    public static Result decode(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return new Result("", "UTF-8", false);
        }
        if (startsWith(bytes, 0xEF, 0xBB, 0xBF)) {
            return decoded(bytes, 3, StandardCharsets.UTF_8, "UTF-8", true);
        }
        if (startsWith(bytes, 0xFF, 0xFE)) {
            return decoded(bytes, 2, StandardCharsets.UTF_16LE, "UTF-16LE", true);
        }
        if (startsWith(bytes, 0xFE, 0xFF)) {
            return decoded(bytes, 2, StandardCharsets.UTF_16BE, "UTF-16BE", true);
        }

        Charset heuristicUtf16 = detectBomlessUtf16(bytes);
        if (heuristicUtf16 != null) {
            String text = tryDecode(bytes, heuristicUtf16);
            if (text != null) return new Result(text, heuristicUtf16.name(), false);
        }

        String utf8 = tryDecode(bytes, StandardCharsets.UTF_8);
        if (utf8 != null) return new Result(utf8, "UTF-8", false);

        String bestText = null;
        String bestLabel = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (String[] candidate : CANDIDATES) {
            Charset charset;
            try {
                if (!Charset.isSupported(candidate[0])) continue;
                charset = Charset.forName(candidate[0]);
            } catch (RuntimeException ignored) {
                continue;
            }
            String text = tryDecode(bytes, charset);
            if (text == null) continue;
            double score = score(text, candidate[2]);
            if (score > bestScore) {
                bestScore = score;
                bestText = text;
                bestLabel = candidate[1];
            }
        }
        if (bestText != null) return new Result(bestText, bestLabel, false);

        String fallback = tryDecode(bytes, Charset.forName("windows-1252"));
        return new Result(fallback == null
                ? new String(bytes, StandardCharsets.ISO_8859_1)
                : fallback, "Windows-1252", false);
    }

    public static Result decode(byte[] bytes, Charset charset, String label)
            throws CharacterCodingException {
        if (bytes == null) bytes = new byte[0];
        int offset = 0;
        boolean bom = false;
        if (charset.equals(StandardCharsets.UTF_8)
                && startsWith(bytes, 0xEF, 0xBB, 0xBF)) {
            offset = 3;
            bom = true;
        } else if (charset.equals(StandardCharsets.UTF_16LE)
                && startsWith(bytes, 0xFF, 0xFE)) {
            offset = 2;
            bom = true;
        } else if (charset.equals(StandardCharsets.UTF_16BE)
                && startsWith(bytes, 0xFE, 0xFF)) {
            offset = 2;
            bom = true;
        }
        String text = charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes, offset, bytes.length - offset))
                .toString();
        return new Result(text, label, bom);
    }

    private static Result decoded(byte[] bytes, int offset, Charset charset,
                                  String label, boolean bom) {
        String text = tryDecodeRange(bytes, offset, charset);
        if (text == null) text = new String(bytes, offset, bytes.length - offset, charset);
        return new Result(text, label, bom);
    }

    private static String tryDecode(byte[] bytes, Charset charset) {
        return tryDecodeRange(bytes, 0, charset);
    }

    private static String tryDecodeRange(byte[] bytes, int offset, Charset charset) {
        try {
            CharBuffer chars = charset.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes, offset, bytes.length - offset));
            return chars.toString();
        } catch (CharacterCodingException | RuntimeException ignored) {
            return null;
        }
    }

    private static Charset detectBomlessUtf16(byte[] bytes) {
        int sample = Math.min(bytes.length, 4096);
        if (sample < 8) return null;
        int evenZero = 0;
        int oddZero = 0;
        for (int i = 0; i < sample; i++) {
            if (bytes[i] == 0) {
                if ((i & 1) == 0) evenZero++;
                else oddZero++;
            }
        }
        int pairs = Math.max(1, sample / 2);
        if (oddZero > pairs * 0.25 && oddZero > evenZero * 3) {
            return StandardCharsets.UTF_16LE;
        }
        if (evenZero > pairs * 0.25 && evenZero > oddZero * 3) {
            return StandardCharsets.UTF_16BE;
        }
        return null;
    }

    private static double score(String text, String language) {
        double score = 0;
        int useful = 0;
        int hangul = 0;
        int kana = 0;
        int cjk = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == '\n' || cp == '\r' || cp == '\t' || cp == ' ') {
                score += 0.15;
            } else if (isHangul(cp)) {
                score += COMMON_HANGUL.indexOf(cp) >= 0 ? 9 : 0.5;
                useful++;
                hangul++;
            } else if (isKana(cp)) {
                score += COMMON_KANA.indexOf(cp) >= 0 ? 9 : 1.5;
                useful++;
                kana++;
            } else if (isCjk(cp)) {
                score += COMMON_CJK.indexOf(cp) >= 0 ? 4.5 : 0.5;
                useful++;
                cjk++;
            } else if (isHalfWidthKana(cp)) {
                score -= 1.5;
            } else if (Character.isISOControl(cp)
                    || cp == 0xFFFD || cp == 0xFFFF) {
                score -= 30;
            } else if (Character.getType(cp) == Character.PRIVATE_USE) {
                score -= 12;
            } else if (Character.isLetterOrDigit(cp)) {
                score += 0.35;
                useful++;
            } else if (isCommonPunctuation(cp)) {
                score += 0.25;
            } else {
                score -= 0.2;
            }
        }

        int eastAsian = hangul + kana + cjk;
        if ("JP".equals(language)) {
            if (kana >= 2 && kana * 5 >= eastAsian) {
                score += Math.min(90.0, kana * 3.0);
            } else if (kana == 0) {
                score -= Math.min(40.0, cjk * 2.0);
            }
        } else if ("KR".equals(language)) {
            if (hangul >= 2 && hangul * 10 >= eastAsian * 7) {
                score += Math.min(90.0, hangul * 2.5);
            } else if (hangul == 0) {
                score -= Math.min(30.0, cjk);
            }
        } else {
            if (kana > 0) score -= Math.min(90.0, kana * 3.0);
            if (hangul > 0) score -= Math.min(45.0, hangul * 1.5);
        }

        if (useful == 0) score -= 100;
        return score;
    }

    private static boolean isHangul(int cp) {
        return (cp >= 0xAC00 && cp <= 0xD7AF)
                || (cp >= 0x1100 && cp <= 0x11FF)
                || (cp >= 0x3130 && cp <= 0x318F);
    }

    private static boolean isKana(int cp) {
        return (cp >= 0x3040 && cp <= 0x30FF)
                || (cp >= 0x31F0 && cp <= 0x31FF);
    }

    private static boolean isHalfWidthKana(int cp) {
        return cp >= 0xFF61 && cp <= 0xFF9F;
    }

    private static boolean isCjk(int cp) {
        return (cp >= 0x3400 && cp <= 0x4DBF)
                || (cp >= 0x4E00 && cp <= 0x9FFF)
                || (cp >= 0xF900 && cp <= 0xFAFF);
    }

    private static boolean isCommonPunctuation(int cp) {
        return "，。！？、；：“”‘’（）《》…—,.!?;:'\"()[]-_/".indexOf(cp) >= 0;
    }

    private static boolean startsWith(byte[] bytes, int... prefix) {
        if (bytes.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) {
            if ((bytes[i] & 0xFF) != prefix[i]) return false;
        }
        return true;
    }
}