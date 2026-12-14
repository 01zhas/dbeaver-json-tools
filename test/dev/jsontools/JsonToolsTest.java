package dev.jsontools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.List;
import org.junit.Test;

public class JsonToolsTest {
    private static final JsonPath P = JsonPath.ROOT.key("a").key("b c").index(0);

    @Test
    public void jsonPathQuotesOddKeys() {
        assertEquals("$.a['b c'][0]", P.toJsonPath());
        assertEquals("$['it''s']".replace("''", "\\'"), JsonPath.ROOT.key("it's").toJsonPath());
    }

    @Test
    public void postgres() {
        JsonPath p = JsonPath.ROOT.key("a").key("b").index(0);
        assertEquals("t.col->'a'->'b'->>0", SqlDialect.POSTGRES.extract("t.col", p, true));
        assertEquals("t.col->'a'->'b'->0", SqlDialect.POSTGRES.extract("t.col", p, false));
        assertEquals("c->'o''x'", SqlDialect.POSTGRES.extract("c", JsonPath.ROOT.key("o'x"), false));
    }

    @Test
    public void mysqlSqliteSnowflake() {
        JsonPath p = JsonPath.ROOT.key("a").key("b").index(0);
        assertEquals("c->>'$.a.b[0]'", SqlDialect.MYSQL.extract("c", p, true));
        assertEquals("c->'$.a.b[0]'", SqlDialect.MYSQL.extract("c", p, false));
        assertEquals("json_extract(c, '$.a.b[0]')", SqlDialect.SQLITE.extract("c", p, true));
        assertEquals("c:\"a\".\"b\"[0]::string", SqlDialect.SNOWFLAKE.extract("c", p, true));
        assertEquals("c:\"a\".\"b\"[0]", SqlDialect.SNOWFLAKE.extract("c", p, false));
        assertEquals("c", SqlDialect.MYSQL.extract("c", JsonPath.ROOT, false));
    }

    @Test
    public void treeShape() {
        JsonTree t = JsonTree.parse("{\"id\":1,\"tags\":[\"x\",null],\"ok\":true}");
        assertEquals(JsonTree.Type.OBJECT, t.root().type);
        assertEquals(3, t.root().children.size());
        assertEquals("[2]", t.root().children.get(1).value);
        assertEquals(JsonTree.Type.NULL, t.root().children.get(1).children.get(1).type);
        assertEquals("$.tags[0]", t.root().children.get(1).children.get(0).path.toJsonPath());
    }

    @Test
    public void unwrapsEscapedJson() {
        JsonTree t = JsonTree.parse("\"{\\\"k\\\":1}\"");
        assertEquals(JsonTree.Type.OBJECT, t.root().type);
    }

    @Test
    public void findByKeyAndValueWithAncestors() {
        JsonTree t = JsonTree.parse("{\"user\":{\"name\":\"Ann\",\"roles\":[\"admin\"]}}");
        List<JsonTree.Node> m = t.find("ADMIN");
        assertEquals(1, m.size());
        assertEquals("$.user.roles[0]", m.get(0).path.toJsonPath());
        assertTrue(JsonTree.ancestorsOf(m).contains(JsonPath.ROOT.key("user").key("roles")));
        assertEquals(1, t.find("name").size());
    }

    @Test
    public void prettyAndFlatten() {
        JsonTree t = JsonTree.parse("{\"a\":{\"b\":[1,2]}}");
        JsonTree.Node arr = t.root().children.get(0).children.get(0);
        assertEquals("[\n  1,\n  2\n]", t.pretty(arr));
        assertEquals("{$.a.b[0]=1, $.a.b[1]=2}", t.flatten().toString());
    }

    @Test
    public void rejectsBadAndHuge() {
        for (String s : new String[] {"", "{oops", "x".repeat(20)}) {
            try {
                JsonTree.parse(s, 10);
                fail(s);
            } catch (IllegalArgumentException expected) {
                // ok
            }
        }
    }
}
