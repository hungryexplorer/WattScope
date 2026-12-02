package org.wattscope.web;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.util.MultiValueMap;

public final class Input {
    private Input() {}
    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9-]{0,39}");
    public static void fields(JsonNode body, String... names) {
        if (body == null || !body.isObject() || body.isEmpty()) throw bad("body");
        var allowed = Set.of(names);
        body.fieldNames().forEachRemaining(key -> { if (!allowed.contains(key)) throw bad(key); });
    }
    public static Failure bad(String field) { return Failure.invalid("INVALID_FIELD", "Invalid or missing field: " + field); }
    public static String text(JsonNode body, String key, int max) {
        String string = boundedText(body,key,max);
        if (string.isEmpty()) throw bad(key);
        return string;
    }
    public static String boundedText(JsonNode body, String key, int max) {
        JsonNode value = body.path(key);
        if (!value.isTextual()) throw bad(key);
        String raw = value.textValue();
        int start = 0, end = raw.length();
        while (start < end && space(raw.charAt(start))) start++;
        while (end > start && space(raw.charAt(end-1))) end--;
        String string = raw.substring(start,end);
        if (string.codePointCount(0,string.length()) > max || string.indexOf(0) >= 0) throw bad(key);
        return string;
    }
    private static boolean space(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c) || c == '\u0085' || c == '\uFEFF';
    }
    public static String string(JsonNode body, String key) {
        if (!body.path(key).isTextual()) throw bad(key);
        return body.get(key).textValue();
    }
    public static String id(String value) {
        if (value == null || !ID.matcher(value).matches()) throw bad("id");
        return value;
    }
    public static int integer(JsonNode body, String key, int min, int max) {
        var val = body.path(key);
        if (!val.isIntegralNumber() || !val.canConvertToInt() || val.intValue() < min || val.intValue() > max) throw bad(key);
        return val.intValue();
    }
    public static boolean bool(JsonNode body, String key) {
        if (!body.path(key).isBoolean()) throw bad(key);
        return body.get(key).booleanValue();
    }
    public static String query(MultiValueMap<String,String> q, String key) {
        String result = q.getFirst(key);
        if (result == null || result.isBlank()) throw bad(key);
        return result;
    }
    public static record Page(int page, int size, boolean includeArchived) {
        public long offset() { return (long) page * size; }
        public static Page parse(MultiValueMap<String,String> q) {
            String include = q.getFirst("includeArchived");
            if (include != null && !Set.of("true","false").contains(include)) throw bad("includeArchived");
            return new Page(number(q,"page",0,0,Integer.MAX_VALUE),number(q,"size",25,1,100),Boolean.parseBoolean(include));
        }
        private static int number(MultiValueMap<String,String> q, String key, int fallback, int min, int max) {
            String raw = q.getFirst(key);
            if (raw == null) return fallback;
            try {
                int n = Integer.parseInt(raw);
                if (n >= min && n <= max && raw.matches("[0-9]+")) return n;
            } catch (NumberFormatException ignored) { }
            throw bad(key);
        }
    }
}
