# Contributing to WattScope

Use Java 21, Node 24, the checked-in Maven Wrapper, and PostgreSQL 17. Start by reading the [architecture](docs/architecture.md) and the [measurement contract](docs/measurements.md). The product specification fixes the scope of v0.1.0.

## Run in development

Create an empty PostgreSQL database named `wattscope` owned by a dedicated local development role. Bind PostgreSQL to loopback. The default Compose deployment keeps its database on the container network; a separate native development database allows a host JVM to connect directly.

In one terminal set the following environment variables, substituting the credentials of your own development database. These Bash commands assume port 5432. In PowerShell set each variable using `$env:NAME = 'value'` and run `.\mvnw.cmd spring-boot:run` in `backend`.

```sh
export SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:5432/wattscope
export SPRING_DATASOURCE_USERNAME=wattscope
read -rs -p 'Development database password: ' SPRING_DATASOURCE_PASSWORD
export SPRING_DATASOURCE_PASSWORD
export SERVER_ADDRESS=127.0.0.1
export WATTSCOPE_ALLOWED_HOSTS=127.0.0.1:8080
export WATTSCOPE_ALLOWED_ORIGINS=http://127.0.0.1:8080,http://127.0.0.1:5173
cd backend
sh mvnw spring-boot:run
```

In another terminal run `npm ci` and `npm run dev` in `frontend`. Open [the development client](http://127.0.0.1:5173). Vite proxies API calls to the backend. Flyway applies schema changes and seeds the fixed demo on first use.

To build the same-origin application, build `frontend` first, then run `sh mvnw -B package` in `backend`. Start the packaged app with the same database settings and `java -jar backend/target/wattscope-0.1.0.jar` from the repository root. The production deployment exposes the single app port.

## Verify changes

- Backend: `sh mvnw -B verify` from `backend`. It runs JUnit and a real PostgreSQL integration suite via Testcontainers. With a dedicated local test database, set `WATTSCOPE_TEST_JDBC_URL`, `WATTSCOPE_TEST_DB_USER` and `WATTSCOPE_TEST_DB_PASSWORD`. Use a disposable database for this suite. Application demo data and personal data belong in separate databases.
- Frontend: `npm ci`, `npm run lint`, `npm run typecheck`, `npm run test:ci` and `npm run build` from `frontend`.
- Contract: `npm ci` and `npm run contract:check` in `e2e`. For a running disposable app set `BASE_URL` and run `npm run contract:live` to check real HTTP representations.
- Full deployment: install Chromium from `e2e` with `npx playwright install --with-deps chromium`, then run `bash scripts/smoke.sh --browser` at the root. The browser suite creates test meters. `CHROMIUM_PATH` can point to an existing Chromium-based browser. To regenerate the README screenshot from the seeded data, set `WATTSCOPE_SCREENSHOT` to the absolute path of `docs/overview.png` before running the suite.
- To check the four-row example manually, follow the [README walk-through](README.md#try-your-first-import) and verify both rates against the [worked example](docs/measurements.md).

## Propose a change

Describe the user-visible behavior, the commands run and any remaining verification gaps. For changes to CSV, time ranges or tariffs, include a hand-checkable example. Add a new Flyway version for schema or seed changes. Retain previously applied migrations so existing volumes can upgrade. Keep API changes synchronized with the frontend types and `docs/openapi.yaml`. When updating frontend dependencies, update the lockfile and the applicable notices distributed with the client.
