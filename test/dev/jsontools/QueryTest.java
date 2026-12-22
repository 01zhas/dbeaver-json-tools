package dev.jsontools;

import static org.junit.Assert.assertEquals;

import java.util.List;
import org.junit.Test;

public class QueryTest {
    private static final JsonTree T = JsonTree.parse(
        "{\"items\":[{\"id\":1,\"price\":2.5},{\"id\":2,\"sub\":{\"price\":9}}],\"x y\":null,\"o'k\":\"it's\"}");

    private static String paths(List<JsonTree.Node> l) {
        StringBuilder sb = new StringBuilder();
        for (JsonTree.Node n : l) {
            sb.append(sb.length() > 0 ? " " : "").append(n.path.toJsonPath());
        }
        return sb.toString();
    }

    @Test
    public void sqliteFiltersOnNumbersAndBooleansCompareAsValues() {
        JsonTree t = JsonTree.parse("{\"a\":5,\"b\":true,\"c\":false}");
        assertEquals("json_extract(j, '$.a') = 5", SqlSnippets.where(SqlDialect.SQLITE, "j", t.root().children.get(0)));
        assertEquals("json_extract(j, '$.b') = 1", SqlSnippets.where(SqlDialect.SQLITE, "j", t.root().children.get(1)));
        assertEquals("json_extract(j, '$.c') = 0", SqlSnippets.where(SqlDialect.SQLITE, "j", t.root().children.get(2)));
        assertEquals("j->>'$.a' = '5'", SqlSnippets.where(SqlDialect.MYSQL, "j", t.root().children.get(0)));
    }

    @Test
    public void copiedPathOfKeyWithBracketFindsTheNodeAgain() {
        JsonTree t = JsonTree.parse("{\"a]b\":1,\"c\":2}");
        String path = t.root().children.get(0).path.toJsonPath();
        assertEquals("$['a]b']", path);
        assertEquals(path, paths(JsonQuery.select(t, path)));
    }

    @Test
    public void basics() {
        assertEquals("$.items[0].id", paths(JsonQuery.select(T, "$.items[0].id")));
        assertEquals("$.items[0].id $.items[1].id", paths(JsonQuery.select(T, "$.items[*].id")));
        assertEquals("$['x y']", paths(JsonQuery.select(T, "$['x y']")));
        assertEquals("", paths(JsonQuery.select(T, "$.items[5]")));
    }

    @Test
    public void recursive() {
        assertEquals("$.items[0].price $.items[1].sub.price", paths(JsonQuery.select(T, "$..price")));
    }

    @Test(expected = IllegalArgumentException.class)
    public void unsupportedFilter() {
        JsonQuery.select(T, "$.items[?(@.id>1)]");
    }

    @Test
    public void sqlSnippets() {
        JsonTree.Node id = JsonQuery.select(T, "$.items[1].sub.price").get(0);
        assertEquals("t.c->'items'->1->'sub'->>'price' = '9'", SqlSnippets.where(SqlDialect.POSTGRES, "t.c", id));
        assertEquals("JSON_UNQUOTE(JSON_EXTRACT(c, '$.items[1].sub.price')) AS items_1_sub_price", SqlSnippets.selectColumn(SqlDialect.MARIADB, "c", id));
        assertEquals("c->>'$.items[1].sub.price' AS items_1_sub_price", SqlSnippets.selectColumn(SqlDialect.MYSQL, "c", id));
        JsonTree.Node nul = JsonQuery.select(T, "$['x y']").get(0);
        assertEquals("json_extract(c, '$.\"x y\"') IS NULL", SqlSnippets.where(SqlDialect.SQLITE, "c", nul));
        JsonTree.Node s = JsonQuery.select(T, "$['o\\'k']").get(0);
        assertEquals("c->>'$.\"o''k\"' = 'it''s'", SqlSnippets.where(SqlDialect.MYSQL, "c", s));
        assertEquals("c->>'o''k' = 'it''s'", SqlSnippets.where(SqlDialect.POSTGRES, "c", s));
    }

    @Test
    public void dialectByName() {
        assertEquals(SqlDialect.POSTGRES, SqlDialect.fromName("PostgreSQL"));
        assertEquals(SqlDialect.MARIADB, SqlDialect.fromName("MariaDB"));
        assertEquals(SqlDialect.MYSQL, SqlDialect.fromName("MySQL"));
        assertEquals(null, SqlDialect.fromName("Oracle"));
        assertEquals(null, SqlDialect.fromName(null));
    }
}
