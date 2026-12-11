# JSON Tools for DBeaver

Work with JSON values in query results: a tree, search, and copy of the path as a ready SQL expression.
Status: planning and core library. No DBeaver UI yet.

## Done
- `JsonPath`: path to a node, rendered as JSONPath (`$.a['b c'][0]`).
- `SqlDialect`: SQL expression for a node (PostgreSQL, MySQL, SQLite, Snowflake).
- `JsonTree`: parse (size limit, escaped JSON unwrapped), search by key or value with ancestors to expand, pretty print, flat view.
- `JsonQuery`: JSONPath subset (`$..price`, `[*]`, `[0]`, `['key']`).
- `SqlSnippets`: `WHERE` filter and `AS` column from a node.

## Next
1. Result-set panel (`org.jkiss.dbeaver.resultset.panel`) with a lazy `TreeViewer`, parsing off the UI thread.
2. Filter box, copy path / SQL / value actions, dialect from the connection.
3. P1: JSONPath search, "filter rows by this value", "extract to column".

## Build and test
`bash build.sh` (needs `lib/gson.jar` from DBeaver `plugins/com.google.gson_*.jar`, and JUnit 4).

License: Apache-2.0.
