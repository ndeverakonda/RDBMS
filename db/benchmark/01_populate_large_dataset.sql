-- Large benchmark dataset for LogiTrack.
-- Total row count is a little over 2 million, with sensor_reading dominating the workload.

\timing on

BEGIN;

TRUNCATE TABLE alert, sensor_item_assignment, sensor_configuration, sensor_reading, item, sensor, warehouse
RESTART IDENTITY CASCADE;

INSERT INTO warehouse (warehouse_id, location, capacity, created_at)
SELECT
    warehouse_id,
    'Benchmark Warehouse ' || warehouse_id,
    5000,
    CURRENT_TIMESTAMP - (warehouse_id || ' days')::interval
FROM generate_series(1, 100) AS warehouse_id;

INSERT INTO item (item_id, item_name, warehouse_id, created_at)
SELECT
    item_id,
    'Benchmark Item ' || item_id,
    ((item_id - 1) % 100) + 1,
    CURRENT_TIMESTAMP - ((item_id % 365) || ' days')::interval
FROM generate_series(1, 100000) AS item_id;

INSERT INTO sensor (sensor_id, warehouse_id, status, last_active_at, created_at)
SELECT
    sensor_id,
    ((sensor_id - 1) % 100) + 1,
    CASE WHEN sensor_id % 20 = 0 THEN 'INACTIVE' ELSE 'ACTIVE' END,
    CURRENT_TIMESTAMP - ((sensor_id % 1440) || ' minutes')::interval,
    CURRENT_TIMESTAMP - ((sensor_id % 180) || ' days')::interval
FROM generate_series(1, 10000) AS sensor_id;

INSERT INTO sensor_configuration (
    sensor_id,
    humidity_threshold,
    tamper_monitoring_enabled,
    reporting_interval_seconds,
    updated_at
)
SELECT
    sensor_id,
    60 + (sensor_id % 20),
    (sensor_id % 3) <> 0,
    30 + (sensor_id % 6) * 15,
    CURRENT_TIMESTAMP - ((sensor_id % 90) || ' days')::interval
FROM generate_series(1, 10000) AS sensor_id;

INSERT INTO sensor_item_assignment (sensor_id, item_id, assigned_at)
SELECT
    sensor_id,
    sensor_id * 10 - item_offset,
    CURRENT_TIMESTAMP - ((sensor_id % 30) || ' days')::interval
FROM generate_series(1, 10000) AS sensor_id
CROSS JOIN generate_series(0, 1) AS item_offset;

INSERT INTO sensor_reading (
    sensor_id,
    latitude,
    longitude,
    humidity,
    tamper_detected,
    recorded_at
)
SELECT
    ((reading_no - 1) % 10000) + 1 AS sensor_id,
    12.9000 + ((((reading_no - 1) % 10000) + 1) * 0.0001),
    77.5000 + ((((reading_no - 1) % 10000) + 1) * 0.0001),
    45 + (reading_no % 55),
    reading_no % 5000 = 0,
    TIMESTAMP '2025-01-01 00:00:00'
        + (reading_no / 10000) * INTERVAL '1 minute'
        + (((reading_no - 1) % 10000) * INTERVAL '1 second')
FROM generate_series(1, 2000000) AS reading_no;

INSERT INTO alert (
    sensor_id,
    reading_id,
    alert_type,
    message,
    severity,
    created_at
)
SELECT
    sr.sensor_id,
    sr.reading_id,
    CASE
        WHEN sr.tamper_detected THEN 'TAMPER_ALERT'
        WHEN sr.humidity >= 90 THEN 'CRITICAL_HUMIDITY'
        ELSE 'HUMIDITY_HIGH'
    END,
    CASE
        WHEN sr.tamper_detected THEN 'Tamper detected during benchmark load'
        WHEN sr.humidity >= 90 THEN 'Humidity reached critical benchmark level'
        ELSE 'Humidity exceeded benchmark threshold'
    END,
    CASE
        WHEN sr.tamper_detected OR sr.humidity >= 90 THEN 'CRITICAL'
        ELSE 'HIGH'
    END,
    sr.recorded_at + INTERVAL '5 seconds'
FROM sensor_reading sr
WHERE sr.tamper_detected = TRUE
   OR sr.humidity >= 88;

COMMIT;

VACUUM ANALYZE warehouse;
VACUUM ANALYZE item;
VACUUM ANALYZE sensor;
VACUUM ANALYZE sensor_configuration;
VACUUM ANALYZE sensor_item_assignment;
VACUUM ANALYZE sensor_reading;
VACUUM ANALYZE alert;
