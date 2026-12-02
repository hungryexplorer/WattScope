# WattScope v0.1.0

The initial version covers a meter and device registry, deterministic simulation, CSV ingestion, a dashboard, historical trends, flat and time-of-use cost estimates, and CSV export. The [verification record](verification.md) links to the hosted Docker and GitHub Actions results and describes the native Windows checks.

## First installation

Start against an empty PostgreSQL database. Versioned migrations create the schema, two illustrative tariffs and a seven-day simulated meter. Restarting the application preserves existing data. The [README](../README.md) includes the first-run and import walkthroughs.

## Known limits

- One site, one selected meter per report, Asia/Shanghai calendar and CNY billing.
- Import requires complete 15-minute average power intervals. A spot reading or a cumulative register needs a separately validated conversion.
- The cost estimate covers observed electricity consumption. Reports expose data gaps.
- CSV and deterministic simulation are the two ingestion sources. Hardware integration, anomaly alerts, PV/storage, multi-site management and Internet-facing authentication remain future work.
