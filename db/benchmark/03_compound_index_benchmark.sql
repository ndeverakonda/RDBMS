\timing on

-- Compound index benchmark for LogiTrack.
-- Index order matters here: (sensor_id, recorded_at DESC)
-- We benchmark:
-- 1. Full use of the index: filter by sensor_id and order by recorded_at DESC
-- 2. Partial use with the leading column only: filter by sensor_id
-- 3. Partial use with the non-leading column only: filter by recorded_at

DROP INDEX IF EXISTS idx_sensor_reading_sensor_recorded_at;

CREATE INDEX idx_sensor_reading_sensor_recorded_at
    ON sensor_reading (sensor_id, recorded_at DESC);

ANALYZE sensor_reading;

-- Full set of indexed columns.
EXPLAIN (ANALYZE, BUFFERS)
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

-- Partial set: leading column only.
EXPLAIN (ANALYZE, BUFFERS)
SELECT COUNT(*)
FROM sensor_reading
WHERE sensor_id = 4242;

-- Partial set: non-leading column only.
EXPLAIN (ANALYZE, BUFFERS)
SELECT COUNT(*)
FROM sensor_reading
WHERE recorded_at >= TIMESTAMP '2025-01-01 03:10:00'
  AND recorded_at < TIMESTAMP '2025-01-01 03:11:00';
