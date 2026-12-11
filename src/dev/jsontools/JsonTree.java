package dev.jsontools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.LinkedHashSet;

/** Parsed JSON value as a tree of nodes. No UI dependencies; safe to build off the UI thread. */
public final class JsonTree {
    public enum Type { OBJECT, ARRAY, STRING, NUMBER, BOOLEAN, NULL }

    public static final int DEFAULT_MAX_CHARS = 5_000_000;

    public static final class Node {
        public final JsonPath path;
        public final String label;
        public final Type type;
        public final String value;
        public final List<Node> children;

        Node(JsonPath path, String label, Type type, String value, List<Node> children) {
            this.path = path;
            this.label = label;
            this.type = type;
            this.value = value;
            this.children = children;
        }

        public boolean isScalar() {
            return type != Type.OBJECT && type != Type.ARRAY;
        }
    }

    private final Node root;
    private final JsonElement element;

    private JsonTree(Node root, JsonElement element) {
        this.root = root;
        this.element = element;
    }

    public Node root() {
        return root;
    }

    /** @throws IllegalArgumentException if the text is not JSON or is longer than maxChars */
    public static JsonTree parse(String text, int maxChars) {
        if (text == null || text.trim().isEmpty()) {
            throw new IllegalArgumentException("empty");
        }
        if (text.length() > maxChars) {
            throw new IllegalArgumentException("too large: " + text.length() + " chars, limit " + maxChars);
        }
        try {
            JsonElement el = JsonParser.parseString(text);
            // A JSON string that itself contains JSON (escaped JSON in logs) is unwrapped once.
            if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
                String inner = el.getAsString().trim();
                if (inner.startsWith("{") || inner.startsWith("[")) {
                    el = JsonParser.parseString(inner);
                }
            }
            return new JsonTree(build(JsonPath.ROOT, "$", el), el);
        } catch (JsonSyntaxException e) {
            throw new IllegalArgumentException("not JSON: " + e.getMessage(), e);
        }
    }

    public static JsonTree parse(String text) {
        return parse(text, DEFAULT_MAX_CHARS);
    }

    private static Node build(JsonPath path, String label, JsonElement el) {
        if (el.isJsonObject()) {
            List<Node> kids = new ArrayList<>();
            for (Map.Entry<String, JsonElement> e : ((JsonObject) el).entrySet()) {
                kids.add(build(path.key(e.getKey()), e.getKey(), e.getValue()));
            }
            return new Node(path, label, Type.OBJECT, "{" + kids.size() + "}", kids);
        }
        if (el.isJsonArray()) {
            List<Node> kids = new ArrayList<>();
            JsonArray arr = (JsonArray) el;
            for (int i = 0; i < arr.size(); i++) {
                kids.add(build(path.index(i), "[" + i + "]", arr.get(i)));
            }
            return new Node(path, label, Type.ARRAY, "[" + kids.size() + "]", kids);
        }
        if (el.isJsonNull()) {
            return new Node(path, label, Type.NULL, "null", List.of());
        }
        if (el.getAsJsonPrimitive().isBoolean()) {
            return new Node(path, label, Type.BOOLEAN, el.getAsString(), List.of());
        }
        if (el.getAsJsonPrimitive().isNumber()) {
            return new Node(path, label, Type.NUMBER, el.getAsString(), List.of());
        }
        return new Node(path, label, Type.STRING, el.getAsString(), List.of());
    }

    /** Nodes whose key or scalar value contains the text, case-insensitive, in document order. */
    public List<Node> find(String text) {
        List<Node> out = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return out;
        }
        collect(root, text.toLowerCase(Locale.ROOT), out);
        return out;
    }

    private static void collect(Node n, String q, List<Node> out) {
        boolean key = !n.path.isRoot() && n.label.toLowerCase(Locale.ROOT).contains(q);
        boolean val = n.isScalar() && n.value.toLowerCase(Locale.ROOT).contains(q);
        if (key || val) {
            out.add(n);
        }
        for (Node c : n.children) {
            collect(c, q, out);
        }
    }

    /** Paths that must be expanded so every match is visible (all ancestors of the matches). */
    public static Set<JsonPath> ancestorsOf(List<Node> matches) {
        Set<JsonPath> out = new LinkedHashSet<>();
        for (Node m : matches) {
            JsonPath p = JsonPath.ROOT;
            out.add(p);
            List<Object> segs = m.path.segments();
            for (int i = 0; i < segs.size() - 1; i++) {
                p = segs.get(i) instanceof Integer ? p.index((Integer) segs.get(i)) : p.key((String) segs.get(i));
                out.add(p);
            }
        }
        return out;
    }

    /** Pretty-printed JSON of the subtree at the node. */
    public String pretty(Node n) {
        JsonElement el = element;
        for (Object s : n.path.segments()) {
            el = s instanceof Integer ? el.getAsJsonArray().get((Integer) s) : el.getAsJsonObject().get((String) s);
        }
        return new com.google.gson.GsonBuilder().setPrettyPrinting().serializeNulls().create().toJson(el);
    }

    /** Flat view: path to scalar value, in document order. */
    public Map<String, String> flatten() {
        Map<String, String> out = new LinkedHashMap<>();
        flatten(root, out);
        return out;
    }

    private static void flatten(Node n, Map<String, String> out) {
        if (n.isScalar()) {
            out.put(n.path.toJsonPath(), n.value);
        }
        for (Node c : n.children) {
            flatten(c, out);
        }
    }
}
