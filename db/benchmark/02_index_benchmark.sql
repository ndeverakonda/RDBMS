\timing on

-- Domain query:
-- Fetch the latest reading for a specific sensor.
-- This is used by operational dashboards and alert checks.

DROP INDEX IF EXISTS idx_sensor_reading_sensor_recorded_at;
ANALYZE sensor_reading;

SELECT COUNT(*) AS total_readings FROM sensor_reading;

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

CREATE INDEX idx_sensor_reading_sensor_recorded_at
    ON sensor_reading (sensor_id, recorded_at DESC);

ANALYZE sensor_reading;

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
