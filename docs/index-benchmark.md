# Index Benchmark

## Why this query needs an index

In the LogiTrack domain, dashboards and alert generation often need the latest reading for one sensor:

```sql
SELECT
    reading_id,
    sensor_id,
    latitude,
    longitude,
    humidity,
    tamper_detected,
    recorded_at
FROM sensor_reading
WHERE sensor_id = 4242
ORDER BY recorded_at DESC
LIMIT 1;
```

Without an index, PostgreSQL must scan a large part of `sensor_reading`, filter matching rows, and sort them to find the newest one.
With a composite index on `(sensor_id, recorded_at DESC)`, PostgreSQL can jump directly to the newest row for that sensor and stop after one match.

## Scripts

- Populate a large dataset: `db/benchmark/01_populate_large_dataset.sql`
- Benchmark with and without the index: `db/benchmark/02_index_benchmark.sql`

## How to run

```bash
psql postgresql://myuser:mypassword@localhost:5430/logitrack -f db/benchmark/01_populate_large_dataset.sql
psql postgresql://myuser:mypassword@localhost:5430/logitrack -f db/benchmark/02_index_benchmark.sql
```

## Expected outcome

- Without the index: `Seq Scan` on `sensor_reading` plus a sort/top-N step.
- With the index: `Index Scan` on `idx_sensor_reading_sensor_recorded_at`.
- Execution time should drop substantially because the indexed plan reads only the relevant entries for one sensor.

## Measured result on the local PostgreSQL benchmark

Dataset loaded by `01_populate_large_dataset.sql`:

- `warehouse`: 100 rows
- `item`: 100,000 rows
- `sensor`: 10,000 rows
- `sensor_configuration`: 10,000 rows
- `sensor_item_assignment`: 20,000 rows
- `sensor_reading`: 2,000,000 rows
- `alert`: 436,682 rows

Benchmark query:

```sql
SELECT
    reading_id,
    sensor_id,
    latitude,
    longitude,
    humidity,
    tamper_detected,
    recorded_at
FROM sensor_reading
WHERE sensor_id = 4242
ORDER BY recorded_at DESC
LIMIT 1;
```

Without the index:

- Plan shape: `Parallel Seq Scan` -> `Sort` -> `Gather Merge` -> `Limit`
- Execution time: `23.482 ms`
- Buffers: `shared hit=10209 read=10482`

With `CREATE INDEX idx_sensor_reading_sensor_recorded_at ON sensor_reading (sensor_id, recorded_at DESC)`:

- Plan shape: `Index Scan` -> `Limit`
- Execution time: `0.051 ms`
- Buffers: `shared hit=4 read=3`

Observed improvement:

- Roughly `460x` faster for this query on the benchmark dataset.
- The indexed plan avoids scanning nearly the whole `sensor_reading` table and stops after the first matching entry.

## Compound index use case

In this domain, many operational queries are driven by both:

- `sensor_id`: identify one physical sensor
- `recorded_at`: find the newest reading or a time-ordered slice for that sensor

That is a good fit for a compound index:

```sql
CREATE INDEX idx_sensor_reading_sensor_recorded_at
    ON sensor_reading (sensor_id, recorded_at DESC);
```

This index is especially useful because the leading column matches the equality filter and the second column matches the required sort order.

## Compound index benchmark

Script:

- `db/benchmark/03_compound_index_benchmark.sql`

### 1. Query using the full indexed column set

Query:

```sql
SELECT
    reading_id,
    sensor_id,
    latitude,
    longitude,
    humidity,
    tamper_detected,
    recorded_at
FROM sensor_reading
WHERE sensor_id = 4242
ORDER BY recorded_at DESC
LIMIT 1;
```

Observed plan:

- `Index Scan using idx_sensor_reading_sensor_recorded_at`
- Execution time: `0.044 ms`

Observation:

- This is the best-case scenario for the compound index.
- PostgreSQL uses the leading column (`sensor_id`) to position into the index and the second column (`recorded_at DESC`) to return the newest row immediately.

### 2. Query using a partial set of columns: leading column only

Query:

```sql
SELECT COUNT(*)
FROM sensor_reading
WHERE sensor_id = 4242;
```

Observed plan:

- `Index Only Scan using idx_sensor_reading_sensor_recorded_at`
- Execution time: `0.035 ms`

Observation:

- A compound index can still be used efficiently when the query filters only on the leftmost column.
- PostgreSQL does not need the `recorded_at` predicate here because the index is already grouped by `sensor_id`.
- This is the “leftmost prefix” rule in practice.

### 3. Query using a partial set of columns: non-leading column only

Query:

```sql
SELECT COUNT(*)
FROM sensor_reading
WHERE recorded_at >= TIMESTAMP '2025-01-01 03:10:00'
  AND recorded_at < TIMESTAMP '2025-01-01 03:11:00';
```

Observed plan:

- `Parallel Seq Scan on sensor_reading`
- Execution time: `29.457 ms`

Observation:

- The compound index was not useful for a predicate on `recorded_at` alone.
- Because `recorded_at` is the second column, PostgreSQL cannot use the index efficiently without first constraining the leading column `sensor_id`.
- If this time-window query becomes important on its own, it likely needs a separate index starting with `recorded_at`.

## Summary observations

- Compound indexes are best when query predicates follow the index column order.
- The full-column query and the leading-column-only query both benefited from the same index.
- The non-leading-column-only query did not benefit and fell back to a parallel sequential scan.
- Index column order should reflect the most common filter and sort pattern, not just the set of columns involved.
