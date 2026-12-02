# v0.1.0 verification record

On December 2, 2026, all three GitHub Actions jobs passed on hosted Ubuntu 24.04 runners for release source commit `ebe117b`. The backend ran 20 domain tests and 9 PostgreSQL integration tests. The frontend ran 8 tests and validated OpenAPI. The smoke job built the final image and ran the browser and HTTP contract suite against it. [Full run](https://github.com/hungryexplorer/WattScope/actions/runs/46871115388) · [Backend](https://github.com/hungryexplorer/WattScope/actions/runs/46871115388/job/143425229806) · [Frontend](https://github.com/hungryexplorer/WattScope/actions/runs/46871115388/job/143425229155) · [Docker smoke](https://github.com/hungryexplorer/WattScope/actions/runs/46871115388/job/143425695529)

The Windows native acceptance run used Java 21, PostgreSQL 17.12 and headless Chrome with a dedicated local test database. The container deployment used Docker Engine 28.0.4 and Compose v2.38.2 on Linux.

## Results

| Check | Observed result | Reproduce |
| --- | --- | --- |
| Backend | 20 JUnit domain tests and 9 real PostgreSQL integration tests passed, with zero failures, errors or skips. | In `backend`, run `sh mvnw -B clean verify` or `.\mvnw.cmd -B clean verify`. See the native test database variables in [CONTRIBUTING](../CONTRIBUTING.md). |
| Frontend | ESLint and TypeScript passed. All 8 Vitest component and model tests passed. Vite built the production client. | In `frontend`, run `npm ci`, `npm run lint`, `npm run typecheck`, `npm run test:ci` and `npm run build`. |
| Browser and HTTP contract | All 4 Playwright tests passed against the final JAR. Chrome tested import, both tariffs, download, deep-link refresh and 390/1280 px widths. The contract test compared a real success response and error response to OpenAPI. The OpenAPI linter passed. | In `e2e`, run `npm ci`, `npm run contract:check` and `npm test` with `BASE_URL` pointing to a disposable app. Install Chromium first or set `CHROMIUM_PATH`. |
| Packaged app | All eight files from the final client build, including notices, matched their copies in the JAR by SHA-256. The packaged app served the actual screenshot in the [README](../README.md). | Build the client first, then package the server. For a native smoke test, run `python scripts/smoke_http.py prepare <loopback-url>` on a fresh test database and `verify` after restarting the app. |
| Docker and CI | Starting from an empty named volume, the packaged app and PostgreSQL became healthy. The job verified a loopback-only app port, an unpublished DB port, real imports, both tariffs, CSV round-trip and upload limits. A full Compose down/up retained the samples and 672 demo readings. All four Playwright checks passed; stopping the DB produced HTTP 503. | Run `bash scripts/smoke.sh --browser` on a Docker host with test dependencies installed. [Hosted Docker job](https://github.com/hungryexplorer/WattScope/actions/runs/46871115388/job/143425695529) |

## Acceptance matrix

| ID | Status | Evidence |
| --- | --- | --- |
| A1 First use | Passed | Fresh migrations seeded 672 readings on native PostgreSQL and on an empty Docker volume. June 8 displayed 15.52200 kWh, with the last interval at 0.238 kW. The month-to-date estimate was CNY 64.92. |
| A2 Assets | Passed | Integration tests exercised meter and device edits, archive and restore. The browser created and selected a real meter. |
| A3 Import and replay | Passed | The four-row file imported four and then skipped four. The concurrent PostgreSQL test verified one stored copy. |
| A4 Validation and rollback | Passed | Conflicts rolled back the batch. Bad records returned record numbers. The HTTP smoke accepted exactly 10,000 rows and rejected 10,001 rows and a file over 2 MiB. |
| A5 Simulation | Passed | The seed-42 golden values, split-range equivalence, replay and source conflicts were checked. |
| A6 Analytics | Passed | The sample totaled 1.10000 kWh with 4/96 coverage. Tests covered missing, pending and measured zero, local calendar boundaries and a 366-day query. |
| A7 Pricing | Passed | The same four readings gave CNY 0.66 flat and CNY 0.90 time-of-use. The fractional-cent regression gave CNY 0.01. |
| A8 Export | Passed | The download contained the four expected UTC instants and W values in order. A second meter imported that CSV and returned the same two bills. |
| A9 Deployment and local access | Passed | The Docker job verified actual port bindings, cross-origin write rejection, named-volume persistence, readiness and loss of database connectivity. The native Windows run also verified recovery to HTTP 200 after restarting PostgreSQL. |
| A10 Open-source delivery | Passed | The public repository includes the English docs, diagrams, screenshot, license and third-party notices. GitHub Actions built the client, backend and final Docker image and ran PostgreSQL, contract and browser checks. [Workflow history](https://github.com/hungryexplorer/WattScope/actions/workflows/ci.yml?query=branch%3Amain) |

The Windows build tested here had SHA-256 `DDFB1BEED5423C13CFA111350C6BDE6EF18F67445629B7479777BA7A87CAF551`. This identifies the local artifact; independent builds may have different timestamps.
