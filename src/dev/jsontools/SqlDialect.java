package dev.jsontools;

/** Builds a SQL expression that extracts the node at a path from a JSON column. */
public enum SqlDialect {
    POSTGRES, MYSQL, MARIADB, SQLITE, SNOWFLAKE;

    /** Maps a DBeaver SQL dialect name ("PostgreSQL", "MySQL", ...) to a dialect, or null if not supported. */
    public static SqlDialect fromName(String name) {
        if (name == null) {
            return null;
        }
        String n = name.toLowerCase(java.util.Locale.ROOT);
        if (n.contains("postgres") || n.contains("greenplum")) {
            return POSTGRES;
        }
        if (n.contains("mariadb")) {
            return MARIADB; // no -> / ->> operators in MariaDB
        }
        if (n.contains("mysql")) {
            return MYSQL;
        }
        if (n.contains("sqlite")) {
            return SQLITE;
        }
        return n.contains("snowflake") ? SNOWFLAKE : null;
    }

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
                return (scalar ? column + "->>" : column + "->") + "'" + escape(path.toDbPath()) + "'";
            case MARIADB: {
                String get = "JSON_EXTRACT(" + column + ", '" + escape(path.toDbPath()) + "')";
                return scalar ? "JSON_UNQUOTE(" + get + ")" : get;
            }
            case SQLITE:
                return "json_extract(" + column + ", '" + escape(path.toDbPath()) + "')";
            default:
                return snowflake(column, path, scalar);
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

    private static String snowflake(String column, JsonPath path, boolean scalar) {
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
        // A VARIANT scalar shows with JSON quotes and does not equal text; ::string gives the plain value.
        return scalar ? sb.append("::string").toString() : sb.toString();
    }

    private static String escape(String s) {
        return s.replace("'", "''");
    }
}
