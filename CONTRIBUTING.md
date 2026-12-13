# Contributing

## Build and test

Needs JDK 21 and an unpacked DBeaver CE (compile input only; the pinned version is in `.github/actions/dbeaver-runtime/install.sh`).

```bash
export JUNIT_DIR="$(bash tools/fetch-junit.sh)"   # JUnit 4 + Hamcrest, checksummed
./build.sh test                                   # unit tests of the core, no DBeaver needed
DBEAVER_DIR=/path/to/dbeaver ./build.sh package   # p2 repository and ZIP in build/
DBEAVER_DIR=/path/to/dbeaver python3 tools/p2-smoke.py build/json-tools-*.zip   # install, uninstall, reinstall in a DISPOSABLE DBeaver copy
```

Never point `DBEAVER_DIR` of the smoke test at your everyday DBeaver: it changes the installation.

## Continuous integration

`.github/workflows/ci.yml` runs on every push to `main`/`develop` and every pull request: unit tests, p2 package, and the install smoke test on Ubuntu, macOS and Windows. `publish-site.yml` (manual) publishes the update site to `gh-pages`; it creates no release.

## Rules for changes

- A bug fix comes with a test that failed before it.
- The UI layer stays thin: logic goes into the core classes that have no SWT or DBeaver dependency, and is unit-tested.
- Check UI changes in a real DBeaver, not only in tests.
- Branch from `develop`, one topic per pull request.
