# Measuring energy and estimating cost

## Prepare an import

Select one meter on the Data page. Use a UTF-8 CSV with the exact header `interval_start,avg_power_w`. A row describes the **average** active power across the 15 minutes beginning at its timestamp. W is an integer from 0 to 1,000,000. UTC and explicit offsets are accepted. Each timestamp must normalize to a UTC quarter-hour, without fractional seconds. The last window must have ended. A billing statement, a cumulative meter register or a spot reading needs its own conversion model before it can be imported.

The importer accepts a BOM, LF or CRLF, and standard CSV quoting. One upload may contain up to 10,000 readings in up to 2 MiB. Duplicate instants within one file are an error even if their offsets differ. The error list uses logical record numbers starting at 1 for the header. A failed batch writes zero rows. Replaying an identical valid CSV counts the stored readings as skipped.

Export a range of up to 90 days to obtain the same two columns in ascending UTC order. Rows missing from the database are omitted. The [four-interval example](../examples/four-intervals.csv) can be used for import and round-trip testing.

## Check a bill by hand

One 15-minute window at 800 W contains `800 × 0.25 / 1000 = 0.20000 kWh`. Apply the rate selected by the **local start** of the window. The sample file spans June 2, 2025 in Shanghai.

| Local start | W | kWh | Example time-of-use rate (CNY/kWh) | Cost (CNY) |
| --- | ---: | ---: | ---: | ---: |
| 07:45 | 800 | 0.20000 | 0.3000 | 0.06 |
| 08:00 | 1200 | 0.30000 | 0.6000 | 0.18 |
| 17:45 | 400 | 0.10000 | 0.6000 | 0.06 |
| 18:00 | 2000 | 0.50000 | 1.2000 | 0.60 |
| Total | | 1.10000 | | 0.90 |

The flat plan at 0.6000 produces CNY 0.66. Costs sum at full precision, then round once to cents using half-up. Two 400 W windows at 0.0550 cost 0.0055 each, total 0.0110, displayed as CNY 0.01. Free windows and measured zero consumption produce a measured zero cost. A range without readings returns null.

A complete Shanghai day contains 96 windows. The sample has four measured windows. For historical dates, the other 92 are missing. For a query covering today, only ended windows can be missing. At noon, with 47 readings, the day has 96 expected, 48 elapsed, 47 observed, 1 missing and 48 pending. The estimate only prices actual observations. The daily rates repeat every day and omit fixed charges, taxes, tiers and holidays.

## Reproduce the demo

The seed-42 simulator generates one week from 2025-06-02 00:00 to 2025-06-09 00:00 Shanghai time. The first four W values are 280, 257, 260 and 243. The final window is 238 W. The 672 readings sum to 108.20400 kWh. See section 5 of the [specification](../WattScope-SPEC.md) for the frozen hash algorithm and daily load bands.
