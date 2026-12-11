package dev.jsontools;

/** Builds a SQL expression that extracts the node at a path from a JSON column. */
public enum SqlDialect {
    POSTGRES, MYSQL, SQLITE, SNOWFLAKE;

    /**
     * @param column column expression, already quoted by the caller
     * @param scalar true for string/number/boolean nodes (extract as text), false for objects and arrays
     */
    public String extract(String column, JsonPath path, boolean scalar) {
        if (path.isRoot()) {
            return column;
        }
        switch (this) {
            case POSTGRES:
                return postgres(column, path, scalar);
            case MYSQL:
                return (scalar ? column + "->>" : column + "->") + "'" + escape(path.toJsonPath()) + "'";
            case SQLITE:
                return "json_extract(" + column + ", '" + escape(path.toJsonPath()) + "')";
            default:
                return snowflake(column, path);
        }
    }

    private static String postgres(String column, JsonPath path, boolean scalar) {
        StringBuilder sb = new StringBuilder(column);
        int last = path.segments().size() - 1;
        for (int i = 0; i <= last; i++) {
            Object s = path.segments().get(i);
            sb.append(i == last && scalar ? "->>" : "->");
            sb.append(s instanceof Integer ? s.toString() : "'" + escape((String) s) + "'");
        }
        return sb.toString();
    }

    private static String snowflake(String column, JsonPath path) {
        StringBuilder sb = new StringBuilder(column).append(':');
        boolean first = true;
        for (Object s : path.segments()) {
            if (s instanceof Integer) {
                sb.append('[').append(s).append(']');
            } else {
                if (!first) {
                    sb.append('.');
                }
                sb.append('"').append(((String) s).replace("\"", "\"\"")).append('"');
            }
            first = false;
        }
        return sb.toString();
    }

    private static String escape(String s) {
        return s.replace("'", "''");
    }
}
