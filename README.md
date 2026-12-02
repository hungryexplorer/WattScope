# WattScope

WattScope is an open-source building energy monitor for a home, dormitory, apartment or small commercial site. Import quarter-hour average power from a CSV, see which intervals were recorded, and compare flat and time-of-use tariffs against the same measurements. A seeded local demo works without a meter or an account.

![WattScope overview for the simulated meter on June 8, 2025](docs/overview.png)

## Run locally

Install Docker with the Compose v2 plugin (including `up --wait`). From the repository root, run the command for your shell. The first build downloads dependencies. The launcher creates a local database password in `.env` and waits for the app and database to become healthy.

**Windows PowerShell**

```powershell
.\scripts\start.ps1
```

**Linux, macOS or Bash**

```sh
bash scripts/start.sh
```

Open [the local demo](http://127.0.0.1:8080). On a fresh volume, Overview selects the example meter and June 8, 2025. Expect **15.52200 kWh** on that date and **108.20400 kWh / CNY 64.92** for the recorded portion of June through that date. The dataset contains June 2–8. June 1 has no readings.

## Try your first import

1. In **Meters**, create a meter named *Lab A* with ID `lab-a`. Add a device if you want to inventory equipment on that meter.
2. In **Data**, select the new meter and upload [four-intervals.csv](examples/four-intervals.csv). The first submission adds four records. Repeating it skips all four.
3. In **History**, set both dates to June 2, 2025. The table shows **1.10000 kWh** for **4 of 96** windows at daily granularity. Switch to Hour to see the gaps.
4. In **Costs**, select the same date range. The example flat tariff gives **CNY 0.66**. The example time-of-use tariff gives **CNY 0.90**. Check the [line-by-line calculation](docs/measurements.md).
5. In **History**, choose **Export CSV**. Import it into a second empty meter to reproduce the timestamps, powers and estimated bill.

## What v0.1.0 supports

| Task | Scope |
| --- | --- |
| Manage assets | Create, edit, archive and restore meters and their devices. Archived meters retain queryable history. |
| Add data | Deterministic seed-based generation and atomic CSV uploads with record-level validation and replay detection. |
| Read the overview | Recent interval average kW, daily and month-to-date kWh, estimated cost, coverage and source. |
| Explore history | Shanghai calendar hours, days and months with chart and table views. Missing and pending windows stay visible. |
| Estimate charges | Immutable flat or daily time-of-use plans, CNY/kWh, one rounding step after exact accumulation. |
| Export readings | Single-meter, UTC-ordered CSV for a range of up to 90 days. |

This version serves one trusted operator at one site. An asset does not gain device-level readings merely by being listed under a meter. The example rates are illustrative. Future directions include real meter adapters, MQTT, and new rate structures once verified against field data. The [specification](WattScope-SPEC.md) records deferred work and acceptance criteria.

## Operation

- Stop with `docker compose down`. The named PostgreSQL volume keeps readings and plans. Start again with the same project name and `.env`.
- To use another web port, set `WATTSCOPE_PORT` in `.env`, rerun the launcher and open the address it prints. The database stays on the Compose network.
- For startup failures, use `docker compose ps -a` and `docker compose logs --tail 80 db app`. A missing Docker command requires a running Engine with Compose v2. A port binding error usually requires another `WATTSCOPE_PORT`. With an existing volume, reuse its original password in `.env`.
- The health endpoint at `/health/ready` returns HTTP 200 when PostgreSQL answers and 503 when it becomes unavailable.
- Keep the app loopback-only. The [security guide](SECURITY.md) describes the local trust boundary and reporting procedure.

## Development and verification

The client uses React, strict TypeScript, Vite and Apache ECharts. The server uses Java 21, Spring Boot, JDBC and Flyway. Development and integration tests use PostgreSQL 17. The packaged Spring Boot JAR also serves the compiled client. Node 24 and the Maven Wrapper keep local and CI builds aligned.

```sh
(cd frontend && npm ci && npm run lint && npm run typecheck && npm run test:ci && npm run build)
(cd backend && sh mvnw -B verify)
(cd e2e && npm ci && npm run contract:check && npx playwright install --with-deps chromium)
bash scripts/smoke.sh --browser
```

Use `.\mvnw.cmd -B verify` in Windows PowerShell from `backend`. The default backend integration tests need a Docker engine for Testcontainers. The [contributing guide](CONTRIBUTING.md) includes a native PostgreSQL option, separate development processes and instructions for repackaging the JAR.

The isolated smoke test creates a fresh Compose project, tests import limits, pricing and export, restarts it, runs the browser workflow, then tests a database outage. It cleans up its own project and volume. It needs Python 3.9+ and Bash. On the hosted Linux runner, CI also starts a fresh deployment with the Bash launcher and reopens it with the PowerShell launcher. [GitHub Actions runs](https://github.com/hungryexplorer/WattScope/actions/workflows/ci.yml)

See the [architecture and ER diagram](docs/architecture.md), [OpenAPI contract](docs/openapi.yaml), [release notes](docs/release-0.1.0.md) and [verification record](docs/verification.md).

## License

WattScope is released under the [MIT License](LICENSE). The web client includes its [third-party notices](frontend/public/third-party-notices.txt). Java dependency JARs retain their own license and notice resources inside the packaged application.
