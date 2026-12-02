CREATE TABLE meter (
    id varchar(40) PRIMARY KEY CHECK (id ~ '^[a-z0-9][a-z0-9-]{0,39}$'),
    name varchar(80) NOT NULL CHECK (length(btrim(name)) > 0),
    location varchar(120),
    archived boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE device (
    meter_id varchar(40) NOT NULL REFERENCES meter(id),
    id varchar(40) NOT NULL CHECK (id ~ '^[a-z0-9][a-z0-9-]{0,39}$'),
    name varchar(80) NOT NULL CHECK (length(btrim(name)) > 0),
    archived boolean NOT NULL DEFAULT false,
    PRIMARY KEY (meter_id, id)
);
CREATE TABLE interval_reading (
    meter_id varchar(40) NOT NULL REFERENCES meter(id),
    start_at timestamptz NOT NULL CHECK (mod(extract(epoch FROM start_at),900) = 0),
    avg_power_w integer NOT NULL CHECK (avg_power_w BETWEEN 0 AND 1000000),
    source varchar(12) NOT NULL CHECK (source IN ('SIMULATED','CSV')),
    PRIMARY KEY (meter_id,start_at)
);
CREATE TABLE tariff_plan (
    id varchar(40) PRIMARY KEY CHECK (id ~ '^[a-z0-9][a-z0-9-]{0,39}$'),
    name varchar(80) NOT NULL CHECK (length(btrim(name)) > 0),
    kind varchar(4) NOT NULL CHECK (kind IN ('FLAT','TOU')),
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE tariff_period (
    plan_id varchar(40) NOT NULL REFERENCES tariff_plan(id),
    start_min smallint NOT NULL CHECK (start_min BETWEEN 0 AND 1425 AND start_min % 15 = 0),
    end_min smallint NOT NULL CHECK (end_min BETWEEN 15 AND 1440 AND end_min % 15 = 0),
    label varchar(40) NOT NULL CHECK (length(btrim(label)) > 0),
    rate numeric(7,4) NOT NULL CHECK (rate BETWEEN 0 AND 999.9999),
    PRIMARY KEY (plan_id,start_min),
    CHECK (start_min < end_min)
);
