# v0.1.0 verification record

The packaged application was exercised locally on Windows with Java 21, native PostgreSQL 17.12 and headless Chrome. The last acceptance run was on December 2, 2026. It used a dedicated test database, separate from the database shown in the public demo screenshot.

## Results

| Check | Observed result | Reproduce |
| --- | --- | --- |
| Backend | 20 JUnit domain tests and 9 real PostgreSQL integration tests passed, with zero failures, errors or skips. | In `backend`, run `sh mvnw -B clean verify` or `.\mvnw.cmd -B clean verify`. See the native test database variables in [CONTRIBUTING](../CONTRIBUTING.md). |
| Frontend | ESLint and TypeScript passed. All 8 Vitest component and model tests passed. Vite built the production client. | In `frontend`, run `npm ci`, `npm run lint`, `npm run typecheck`, `npm run test:ci` and `npm run build`. |
| Browser and HTTP contract | All 4 Playwright tests passed against the final JAR. Chrome tested import, both tariffs, download, deep-link refresh and 390/1280 px widths. The contract test compared a real success response and error response to OpenAPI. The OpenAPI linter passed. | In `e2e`, run `npm ci`, `npm run contract:check` and `npm test` with `BASE_URL` pointing to a disposable app. Install Chromium first or set `CHROMIUM_PATH`. |
| Packaged app | All eight files from the final client build, including notices, matched their copies in the JAR by SHA-256. The packaged app served the actual screenshot in the [README](../README.md). | Build the client first, then package the server. For a native smoke test, run `python scripts/smoke_http.py prepare <loopback-url>` on a fresh test database and `verify` after restarting the app. |
| Docker and CI | Compose v2.39.4 rendered the default and alternate-port configurations. The launchers' credential creation and reuse were checked with a command stub. The Docker Engine was unavailable on the verification host. GitHub-hosted jobs have no run recorded for this local release. | On a Docker host use the [quick start](../README.md#run-locally), then run `bash scripts/smoke.sh --browser` from the repository root with test dependencies installed. |

## Acceptance matrix

| ID | Status | Evidence |
| --- | --- | --- |
| A1 First use | Passed on native PostgreSQL and the packaged app | Fresh migrations seeded 672 readings. June 8 displayed 15.52200 kWh, with the last interval at 0.238 kW. The month-to-date estimate was CNY 64.92. Empty Docker volume startup remains part of A9. |
| A2 Assets | Passed | Integration tests exercised meter and device edits, archive and restore. The browser created and selected a real meter. |
| A3 Import and replay | Passed | The four-row file imported four and then skipped four. The concurrent PostgreSQL test verified one stored copy. |
| A4 Validation and rollback | Passed | Conflicts rolled back the batch. Bad records returned record numbers. The HTTP smoke accepted exactly 10,000 rows and rejected 10,001 rows and a file over 2 MiB. |
| A5 Simulation | Passed | The seed-42 golden values, split-range equivalence, replay and source conflicts were checked. |
| A6 Analytics | Passed | The sample totaled 1.10000 kWh with 4/96 coverage. Tests covered missing, pending and measured zero, local calendar boundaries and a 366-day query. |
| A7 Pricing | Passed | The same four readings gave CNY 0.66 flat and CNY 0.90 time-of-use. The fractional-cent regression gave CNY 0.01. |
| A8 Export | Passed | The download contained the four expected UTC instants and W values in order. A second meter imported that CSV and returned the same two bills. |
| A9 Deployment and local access | Partially verified | Restarting the native app preserved the imported data. Stopping the dedicated PostgreSQL instance produced HTTP 503. After the database restarted, readiness returned HTTP 200 and the 672 demo readings still totaled 108.20400 kWh. The HTTP suite checked local write protection. Actual container networking, startup and named-volume persistence require a Docker Engine run. |
| A10 Open-source delivery | Partially verified | English docs, diagrams, screenshot, MIT license, third-party notices, versioned contract and build workflow are included. The outstanding checks are the final Docker image and the hosted workflow. |

The Windows build tested here had SHA-256 `DDFB1BEED5423C13CFA111350C6BDE6EF18F67445629B7479777BA7A87CAF551`. This identifies the local artifact; independent builds may have different timestamps.
