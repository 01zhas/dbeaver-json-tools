package dev.jsontools;

/** Ready-to-paste SQL built from a tree node: row filter and select-list column. */
public final class SqlSnippets {
    private SqlSnippets() {
    }

    /** {@code col->>'a' = 'x'} for a scalar node; {@code ... IS NULL} for null; numbers and booleans compare as text. */
    public static String where(SqlDialect d, String column, JsonTree.Node n) {
        if (!n.isScalar()) {
            throw new IllegalArgumentException("filter needs a scalar value");
        }
        String expr = d.extract(column, n.path, true);
        if (n.type == JsonTree.Type.NULL) {
            return expr + " IS NULL";
        }
        if (d == SqlDialect.SQLITE && n.type == JsonTree.Type.NUMBER) {
            return expr + " = " + n.value; // json_extract returns a number; a number never equals the text '5'
        }
        if (d == SqlDialect.SQLITE && n.type == JsonTree.Type.BOOLEAN) {
            return expr + " = " + ("true".equals(n.value) ? 1 : 0); // json_extract returns 1/0, not 'true'
        }
        return expr + " = '" + n.value.replace("'", "''") + "'";
    }

    /** {@code col->>'a' AS a}: alias is the last key made safe, or the array name with the index appended. */
    public static String selectColumn(SqlDialect d, String column, JsonTree.Node n) {
        return d.extract(column, n.path, n.isScalar()) + " AS " + alias(n.path);
    }

    static String alias(JsonPath path) {
        StringBuilder sb = new StringBuilder();
        for (Object s : path.segments()) {
            if (sb.length() > 0) {
                sb.append('_');
            }
            sb.append(s.toString());
        }
        String a = sb.toString().replaceAll("[^A-Za-z0-9_]", "_");
        if (a.isEmpty()) {
            return "value";
        }
        return Character.isDigit(a.charAt(0)) ? "_" + a : a;
    }
}
