# JSON Tools for DBeaver

**Stop reading JSON as one long string.** A tree for the JSON cell you selected in the result grid, search across keys and values, and one click to copy the path as a ready SQL expression for your database.

> **Pre-release.** Checked in DBeaver CE 26.2.4 on Linux (panel, search, copy, p2 install, clean log). Not yet released: install from a built ZIP, see below.

## What it does

- A **JSON Tree** panel next to the result grid (the panel strip on its right edge). Select a cell, see the structure. Big objects and arrays open in groups of 500, parsing never blocks the UI.
- **Find** a key or a value (Enter); ancestors expand so the hit is visible.
- **Copy path**: `$.items[0]['unit price']`.
- **Copy SQL**: the matching extraction for the connection's dialect, with keys quoted correctly. PostgreSQL, MySQL/MariaDB, SQLite, Snowflake.
- **Copy WHERE**: a ready filter from the selected value, to narrow the rows.
- **Copy value**: the scalar, or the pretty-printed sub-tree.
- Escaped JSON (a JSON string that contains JSON) is unwrapped. Size limit on parsing, a clear message when the cell is not JSON.

Nothing runs against your database: the panel works on the value already in the grid.

## Install

Until the first release is published, build the update site yourself:

```bash
export DBEAVER_DIR=/path/to/unpacked/dbeaver
bash build.sh package        # build/json-tools-<version>.zip
```

In DBeaver: **Help → Install New Software… → Add… → Archive…**, pick the ZIP, select *JSON Tools for DBeaver*, finish and restart. Then open a result and choose **JSON Tree** among the panels.

Part of [Platypus](https://github.com/01zhas/dbeaver-platypus), which installs the whole suite at once and has an *Enabled* switch for this plug-in in **Preferences → Platypus**.

## How it is built

`JsonTree`, `JsonPath`, `JsonQuery` (a JSONPath subset), `SqlDialect` and `SqlSnippets` have no DBeaver dependency and are unit-tested; the panel is a thin `TreeViewer` on top. Parsing uses Gson (`lib/gson.jar`, Apache-2.0, the version DBeaver itself ships). See [CONTRIBUTING.md](CONTRIBUTING.md).

Independent of, and installable alongside, [SQL Ghost Text](https://github.com/01zhas/dbeaver-sql-autocomplete), [Data Profiler](https://github.com/01zhas/dbeaver-data-profiler), [Workspace Tabs](https://github.com/01zhas/dbeaver-workspace-tabs) and [Multi-Caret](https://github.com/01zhas/dbeaver-multi-caret).

[Changelog](CHANGELOG.md) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) · License: Apache-2.0.
