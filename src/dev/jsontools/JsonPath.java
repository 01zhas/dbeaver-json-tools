package dev.jsontools;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/** Immutable path to a node: a list of object keys (String) and array indexes (Integer). */
public final class JsonPath {
    public static final JsonPath ROOT = new JsonPath(Collections.emptyList());
    private static final Pattern PLAIN = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    private final List<Object> segments;

    private JsonPath(List<Object> segments) {
        this.segments = segments;
    }

    public JsonPath key(String key) {
        return with(key);
    }

    public JsonPath index(int index) {
        return with(index);
    }

    private JsonPath with(Object segment) {
        List<Object> next = new ArrayList<>(segments);
        next.add(segment);
        return new JsonPath(Collections.unmodifiableList(next));
    }

    public List<Object> segments() {
        return segments;
    }

    public boolean isRoot() {
        return segments.isEmpty();
    }

    /** JSONPath, e.g. {@code $.a.b[0]} or {@code $['a b']}. */
    public String toJsonPath() {
        StringBuilder sb = new StringBuilder("$");
        for (Object s : segments) {
            if (s instanceof Integer) {
                sb.append('[').append(s).append(']');
            } else if (PLAIN.matcher((String) s).matches()) {
                sb.append('.').append(s);
            } else {
                sb.append("['").append(((String) s).replace("\\", "\\\\").replace("'", "\\'")).append("']");
            }
        }
        return sb.toString();
    }

    /** Path in the form MySQL and SQLite accept: {@code $.a."b c"[0]}. */
    public String toDbPath() {
        StringBuilder sb = new StringBuilder("$");
        for (Object s : segments) {
            if (s instanceof Integer) {
                sb.append('[').append(s).append(']');
            } else if (PLAIN.matcher((String) s).matches()) {
                sb.append('.').append(s);
            } else {
                sb.append(".\"").append(((String) s).replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
            }
        }
        return sb.toString();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof JsonPath && ((JsonPath) o).segments.equals(segments);
    }

    @Override
    public int hashCode() {
        return segments.hashCode();
    }

    @Override
    public String toString() {
        return toJsonPath();
    }
}
