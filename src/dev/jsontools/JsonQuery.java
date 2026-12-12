package dev.jsontools;

import java.util.ArrayList;
import java.util.List;

/**
 * Small JSONPath subset over a {@link JsonTree}: {@code $}, {@code .key}, {@code ['key']},
 * {@code [n]}, {@code [*]}, {@code .*}, and recursive descent {@code ..key}.
 * Enough to find nodes; not a full JSONPath implementation (no filters or slices).
 */
public final class JsonQuery {
    private JsonQuery() {
    }

    /** @throws IllegalArgumentException on a path this subset does not understand */
    public static List<JsonTree.Node> select(JsonTree tree, String path) {
        String p = path.trim();
        if (!p.startsWith("$")) {
            throw new IllegalArgumentException("path must start with $");
        }
        List<JsonTree.Node> cur = new ArrayList<>();
        cur.add(tree.root());
        int i = 1;
        while (i < p.length()) {
            char c = p.charAt(i);
            if (c == '.' && i + 1 < p.length() && p.charAt(i + 1) == '.') {
                i += 2;
                int[] end = {i};
                String key = name(p, end);
                i = end[0];
                List<JsonTree.Node> next = new ArrayList<>();
                for (JsonTree.Node n : cur) {
                    descend(n, key, next);
                }
                cur = next;
            } else if (c == '.') {
                i++;
                int[] end = {i};
                String key = name(p, end);
                i = end[0];
                cur = children(cur, key);
            } else if (c == '[') {
                int close = closeBracket(p, i);
                if (close < 0) {
                    throw new IllegalArgumentException("missing ]");
                }
                String in = p.substring(i + 1, close).trim();
                i = close + 1;
                if (in.equals("*")) {
                    cur = children(cur, "*");
                } else if (in.startsWith("'") && in.endsWith("'") && in.length() >= 2) {
                    cur = children(cur, in.substring(1, in.length() - 1).replace("\\'", "'").replace("\\\\", "\\"));
                } else {
                    int idx;
                    try {
                        idx = Integer.parseInt(in);
                    } catch (NumberFormatException e) {
                        throw new IllegalArgumentException("unsupported: [" + in + "]");
                    }
                    List<JsonTree.Node> next = new ArrayList<>();
                    for (JsonTree.Node n : cur) {
                        if (n.type == JsonTree.Type.ARRAY && idx >= 0 && idx < n.children.size()) {
                            next.add(n.children.get(idx));
                        }
                    }
                    cur = next;
                }
            } else {
                throw new IllegalArgumentException("unexpected '" + c + "' at " + i);
            }
        }
        return cur;
    }

    /** Index of the ] that closes the [ at {@code open}; a ] inside a quoted key does not count. */
    private static int closeBracket(String p, int open) {
        int j = open + 1;
        while (j < p.length() && p.charAt(j) == ' ') {
            j++;
        }
        if (j < p.length() && p.charAt(j) == '\'') {
            for (j++; j < p.length(); j++) {
                if (p.charAt(j) == '\\') {
                    j++;
                } else if (p.charAt(j) == '\'') {
                    break;
                }
            }
        }
        return p.indexOf(']', Math.min(j, p.length()));
    }

    private static String name(String p, int[] pos) {
        int i = pos[0];
        int s = i;
        if (i < p.length() && p.charAt(i) == '*') {
            pos[0] = i + 1;
            return "*";
        }
        while (i < p.length() && p.charAt(i) != '.' && p.charAt(i) != '[') {
            i++;
        }
        if (i == s) {
            throw new IllegalArgumentException("empty name at " + s);
        }
        pos[0] = i;
        return p.substring(s, i);
    }

    private static List<JsonTree.Node> children(List<JsonTree.Node> nodes, String key) {
        List<JsonTree.Node> out = new ArrayList<>();
        for (JsonTree.Node n : nodes) {
            if (n.type == JsonTree.Type.OBJECT) {
                for (JsonTree.Node c : n.children) {
                    if (key.equals("*") || c.label.equals(key)) {
                        out.add(c);
                    }
                }
            } else if (n.type == JsonTree.Type.ARRAY && key.equals("*")) {
                out.addAll(n.children);
            }
        }
        return out;
    }

    private static void descend(JsonTree.Node n, String key, List<JsonTree.Node> out) {
        for (JsonTree.Node c : n.children) {
            if (n.type == JsonTree.Type.OBJECT && (key.equals("*") || c.label.equals(key))) {
                out.add(c);
            }
            descend(c, key, out);
        }
    }
}
