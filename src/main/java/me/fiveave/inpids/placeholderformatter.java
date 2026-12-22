package me.fiveave.inpids;

import java.util.Map;

public final class placeholderformatter {
    /**
     * Full pipeline:
     * 1. Replaces %placeholders in a single pass (longest key wins)
     * 2. Evaluates $apply_spacing(text, length) functions
     */
    static String format(String template, Map<String, String> placeholders) {
        if (template == null || template.isEmpty()) {
            return "";
        }
        String replaced = replacePlaceholders(template, placeholders);
        return evaluateSpacing(replaced);
    }

    public static String format(String template, String[] keys, String[] values) {
        if (template == null || template.isEmpty()) {
            return "";
        }
        String replaced = replacePlaceholders(template, keys, values);
        return evaluateSpacing(replaced);
    }

    /**
     * Single-pass % placeholder replacer.
     * Always matches the longest key starting at '%' so prefixes like %type and %type_color never collide.
     */
    static String replacePlaceholders(String text, Map<String, String> placeholders) {
        if (text == null || text.isEmpty() || placeholders == null || placeholders.isEmpty()) {
            return text;
        }

        int len = text.length();
        StringBuilder sb = new StringBuilder(len + 32);
        int i = 0;

        while (i < len) {
            int pct = text.indexOf('%', i);
            if (pct == -1) {
                sb.append(text, i, len);
                break;
            }

            sb.append(text, i, pct);

            String bestKey = null;
            String bestVal = null;
            for (Map.Entry<String, String> entry : placeholders.entrySet()) {
                String key = entry.getKey();
                if (text.startsWith(key, pct) && (bestKey == null || key.length() > bestKey.length())) {
                    bestKey = key;
                    bestVal = entry.getValue();
                }
            }

            if (bestKey != null) {
                sb.append(bestVal != null ? bestVal : "");
                i = pct + bestKey.length();
            } else {
                sb.append('%');
                i = pct + 1;
            }
        }

        return sb.toString();
    }

    public static String replacePlaceholders(String text, String[] keys, String[] values) {
        if (text == null || text.isEmpty() || keys == null || keys.length == 0) {
            return text;
        }

        int len = text.length();
        StringBuilder sb = new StringBuilder(len + 32);
        int i = 0;

        while (i < len) {
            int pct = text.indexOf('%', i);
            if (pct == -1) {
                sb.append(text, i, len);
                break;
            }

            sb.append(text, i, pct);

            boolean matched = false;
            for (int k = 0; k < keys.length; k++) {
                String key = keys[k];
                if (text.startsWith(key, pct)) {
                    sb.append(values[k] != null ? values[k] : "");
                    i = pct + key.length();
                    matched = true;
                    break;
                }
            }

            if (!matched) {
                sb.append('%');
                i = pct + 1;
            }
        }

        return sb.toString();
    }

    /**
     * Parses and evaluates all $apply_spacing(text, targetLength) calls in a single pass.
     */
    static String evaluateSpacing(String text) {
        if (text == null || !text.contains("$apply_spacing(")) {
            return text;
        }

        final String prefix = "$apply_spacing(";
        int len = text.length();
        StringBuilder sb = new StringBuilder(len);
        int pos = 0;

        while (pos < len) {
            int start = text.indexOf(prefix, pos);
            if (start == -1) {
                sb.append(text, pos, len);
                break;
            }

            sb.append(text, pos, start);

            int argStart = start + prefix.length();
            int end = text.indexOf(')', argStart);
            if (end == -1) {
                sb.append(text, start, len);
                break;
            }

            String args = text.substring(argStart, end);
            int comma = args.lastIndexOf(',');
            if (comma != -1) {
                String rawText = stripQuotes(args.substring(0, comma).trim());
                String rawLen = args.substring(comma + 1).trim();
                try {
                    int targetLength = Integer.parseInt(rawLen);
                    sb.append(applySpacing(rawText, targetLength));
                } catch (NumberFormatException e) {
                    sb.append(text, start, end + 1);
                }
            } else {
                sb.append(text, start, end + 1);
            }

            pos = end + 1;
        }

        return sb.toString();
    }

    static String applySpacing(String s, int targetLength) {
        if (s == null || s.isEmpty()) {
            return "";
        }

        int len = s.length();
        StringBuilder result = new StringBuilder(len + 16);
        int i = 0;

        while (i < len) {
            int cp = s.codePointAt(i);
            int charLen = Character.charCount(cp);

            if (isNonAscii(cp)) {
                // Collect the full contiguous non-ASCII segment
                int runStart = i;
                int nonAsciiCount = 0;
                while (i < len) {
                    int nextCp = s.codePointAt(i);
                    if (!isNonAscii(nextCp)) {
                        break;
                    }
                    nonAsciiCount++;
                    i += Character.charCount(nextCp);
                }
                appendSpacedRun(result, s, runStart, i, nonAsciiCount, targetLength);
            } else {
                // Leave ASCII characters (0x00 - 0x7F) unchanged
                result.appendCodePoint(cp);
                i += charLen;
            }
        }

        return result.toString();
    }

    private static void appendSpacedRun(StringBuilder sb, String s, int start, int end, int charCount, int targetLength) {
        if (charCount <= 1 || charCount >= targetLength) {
            sb.append(s, start, end);
            return;
        }

        int gaps = charCount - 1;
        int totalHalfSpaces = (targetLength - charCount) * 2;
        int spacesPerGap = totalHalfSpaces / gaps;

        if (spacesPerGap <= 0) {
            sb.append(s, start, end);
            return;
        }

        String gapStr = " ".repeat(spacesPerGap);
        int offset = start;
        for (int idx = 0; idx < charCount; idx++) {
            int cp = s.codePointAt(offset);
            sb.appendCodePoint(cp);
            offset += Character.charCount(cp);

            if (idx < gaps) {
                sb.append(gapStr);
            }
        }
    }

    private static boolean isNonAscii(int cp) {
        return cp > 0x7F;
    }


    private static String stripQuotes(String s) {
        if (s.length() >= 2 &&
                ((s.startsWith("\"") && s.endsWith("\"")) ||
                        (s.startsWith("'") && s.endsWith("'")))) {
            return s.substring(1, s.length() - 1);
        }
        return s;
    }
}
