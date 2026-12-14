<h1 align="center">JSON Tools for DBeaver</h1>

<p align="center">Open a JSON cell as a tree, find a key or value, copy the path as a ready SQL expression.</p>

<p align="center">
  <a href="#install">Install</a> ·
  <a href="#what-it-does">What it does</a> ·
  <a href="#sql-for-your-database">SQL</a> ·
  <a href="#build-and-test">Build and test</a> ·
  <a href="CONTRIBUTING.md">Contributing</a>
</p>

DBeaver Community shows JSON only as text. JSON Tools adds a **JSON Tree** panel to the result set: select a cell, see the structure, click a node, copy `data->'items'->0->>'sku'` (or the form for your database) into your query. Parsing happens off the UI thread, nothing leaves your machine.

> [!NOTE]
> **Not released yet.** Checked in DBeaver CE 26.2.4 on Linux with PostgreSQL-style, SQLite and Snowflake expressions. macOS, Windows and MySQL output are covered by unit tests only. See the [issues](https://github.com/01zhas/dbeaver-json-tools/issues) for known limits.

## Install

There is no public update site yet. Two ways to try it:

- **Platypus bundle:** install the portable ZIP from the [Platypus](https://github.com/01zhas/dbeaver-platypus) repository with **Help → Install New Software… → Add… → Archive**.
- **This plug-in only:** `bash build.sh package` (see below), then add the ZIP from `build/` the same way.

Restart DBeaver. Remove with **Help → Installation Information → Installed Software → JSON Tools → Uninstall**.

## What it does

1. Run a query, select a JSON cell in the grid.
2. Open the **JSON Tree** button on the right edge of the result panel.
3. Browse the tree. Large objects and arrays show in groups of 500 so the editor stays responsive.

| You want to | Do this |
| --- | --- |
| Find a key or value | Type in the filter box, **Enter** for the next match. The tree opens down to each hit |
| Copy a path | Select a node, **Copy path** gives `$.items[0].sku`; the arrow offers more forms |
| Use the node in SQL | **Copy as SQL Expression** or **Copy as WHERE Filter** (for single values) |
| Report a problem | **Report issue…** in the panel menu: a box to copy, no network |

Plain messages replace errors: "Select a JSON cell", "The cell is NULL", "The cell is not valid JSON", "Too large to show". JSON stored inside a string (escaped) is unwrapped automatically.

## SQL for your database

The dialect comes from the connection's driver.

| Database | Node `items[0].sku` of column `data` |
| --- | --- |
| PostgreSQL | `data->'items'->0->>'sku'` |
| MySQL | `data->>'$.items[0].sku'` |
| SQLite | `json_extract(data, '$.items[0].sku')` |
| Snowflake | `data:"items"[0]."sku"` |

Other databases: the SQL actions are disabled and the path copy still works.

## Privacy

No network access, no telemetry. The cell value is only read in memory and never logged. **Report issue…** copies the plug-in, DBeaver and OS versions only.

## Build and test

```bash
bash build.sh test        # unit tests (JUnit 4)
bash build.sh package     # p2 repository ZIP; needs DBEAVER_DIR or DBEAVER_PLUGIN_DIR
```

`JsonPath`, `JsonTree`, `JsonQuery`, `SqlDialect` and `SqlSnippets` have no SWT dependency and are unit tested.

## Documentation

[CHANGELOG](CHANGELOG.md) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) · License: Apache-2.0.
