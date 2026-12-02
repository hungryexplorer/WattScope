# Architecture and data model

WattScope is a single-site application. In the packaged build, the browser and the API share an origin. React reads server-computed results. PostgreSQL owns the interval and tariff records.

```mermaid
flowchart LR
  B["Browser · React, TypeScript, ECharts"] -->|Same-origin HTTP| A["Java 21 · Spring Boot"]
  A --> M["Meter and device registry"]
  A --> I["CSV parser / deterministic simulator"]
  I --> W["Validate, lock meter, compare, write"]
  A --> Q["Calendar buckets and tariff calculations"]
  M --> DB[(PostgreSQL)]
  W --> DB
  Q --> DB
```

```mermaid
erDiagram
  METER ||--o{ DEVICE : describes
  METER ||--o{ INTERVAL_READING : records
  TARIFF_PLAN ||--|{ TARIFF_PERIOD : defines
```

| Table | Row identity | Contents and lifetime |
| --- | --- | --- |
| meter | id | Display name, optional location, archive state and creation time. Archiving preserves the history. |
| device | meter_id, id | A named item in a meter's inventory. The parent meter provides the measurements. |
| interval_reading | meter_id, start_at | Average active power in W and the CSV or SIMULATED source. The composite key supports time range scans. |
| tariff_plan | id | Name, creation time and FLAT or TOU type. Each revision gets a new ID. |
| tariff_period | plan_id, start_min | End minute, label and exact CNY/kWh price. Ordered periods partition the local day. |

A write locks the target meter before it checks archive state and compares interval keys. A match on time, power and source is a replay. An existing key with different content aborts the entire batch. Exporting simulated readings and importing them into a fresh meter preserves time and power and records CSV as the new source. Importing them into the original simulated meter produces a source conflict.

A report chooses one meter and, for costs, one tariff ID. This keeps tariff changes independent of the original reading. PostgreSQL stores instants and the application groups them by the Asia/Shanghai calendar. A day spans local midnight to the next local midnight. Query bounds and bucket bounds use exclusive ends. Empty buckets remain visible. The API returns monetary and energy decimals as strings so clients can display the server's precision.

See the [HTTP contract](openapi.yaml), [input and billing guide](measurements.md) and [versioned product specification](../WattScope-SPEC.md).
