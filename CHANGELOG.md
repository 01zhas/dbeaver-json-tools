# Changelog

## Unreleased

Fixed: SQL generated for MariaDB used the MySQL `->`/`->>` operators, which MariaDB does not have; it now uses JSON_EXTRACT / JSON_UNQUOTE.

First public repository. No release yet; install from a built ZIP (see README).
