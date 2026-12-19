package com.govrag.desensitize;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 企业级敏感信息（PII）脱敏器：
 * 严格按「身份证 -> 银行卡 -> 手机号 -> 邮箱 -> 企业工号」顺序处理，避免长号码被手机号正则误截取。
 */
@Component
public class PiiDesensitizer {

    private static final Pattern ID_CARD_PATTERN = Pattern.compile("(?<!\\d)([1-9]\\d{5}(?:19|20)\\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\\d|3[01])\\d{3}[0-9Xx])(?!\\d)");
    private static final Pattern BANK_CARD_PATTERN = Pattern.compile("(?<!\\d)(\\d{16,19})(?!\\d)");
    private static final Pattern PHONE_PATTERN = Pattern.compile("(?<!\\d)(1[3-9]\\d{9})(?!\\d)");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("([A-Za-z0-9._%+-]{1,64})@([A-Za-z0-9.-]+\\.[A-Za-z]{2,})");
    private static final Pattern EMP_NO_PATTERN = Pattern.compile("(?<![A-Za-z0-9])((?:EMP|GH)[-_]?\\d{4,10})(?![A-Za-z0-9])", Pattern.CASE_INSENSITIVE);

    public DesensitizeResult desensitize(String input) {
        if (input == null || input.isEmpty()) {
            return new DesensitizeResult("", false, new ArrayList<>());
        }

        Set<String> hitTypes = new LinkedHashSet<>();
        String current = input;

        current = maskPattern(current, ID_CARD_PATTERN, "ID_CARD", hitTypes, m -> {
            String v = m.group(1);
            return v.substring(0, 3) + "***********" + v.substring(v.length() - 4);
        });

        current = maskPattern(current, BANK_CARD_PATTERN, "BANK_CARD", hitTypes, m -> {
            String v = m.group(1);
            int stars = Math.max(4, v.length() - 8);
            return v.substring(0, 4) + "*".repeat(stars) + v.substring(v.length() - 4);
        });

        current = maskPattern(current, PHONE_PATTERN, "PHONE", hitTypes, m -> {
            String v = m.group(1);
            return v.substring(0, 3) + "****" + v.substring(7);
        });

        current = maskPattern(current, EMAIL_PATTERN, "EMAIL", hitTypes, m -> {
            String user = m.group(1);
            String domain = m.group(2);
            String prefix = user.length() <= 1 ? "*" : user.substring(0, 1) + "***";
            return prefix + "@" + domain;
        });

        current = maskPattern(current, EMP_NO_PATTERN, "EMP_NO", hitTypes, m -> {
            String v = m.group(1);
            if (v.length() <= 5) {
                return v.substring(0, 2) + "***";
            }
            return v.substring(0, 3) + "****" + v.substring(v.length() - 2);
        });

        return new DesensitizeResult(current, !hitTypes.isEmpty(), new ArrayList<>(hitTypes));
    }

    @FunctionalInterface
    private interface Replacer {
        String replace(Matcher matcher);
    }

    private String maskPattern(String text, Pattern pattern, String type, Set<String> hitTypes, Replacer replacer) {
        Matcher matcher = pattern.matcher(text);
        StringBuffer sb = new StringBuffer();
        boolean matched = false;
        while (matcher.find()) {
            matched = true;
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacer.replace(matcher)));
        }
        if (matched) {
            hitTypes.add(type);
            matcher.appendTail(sb);
            return sb.toString();
        }
        return text;
    }
}
