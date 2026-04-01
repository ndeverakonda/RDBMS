package com.logitrack.service;

import com.logitrack.dao.AlertDao;
import com.logitrack.dao.SensorReadingDao;
import com.logitrack.db.JdbcTemplate;
import com.logitrack.model.SensorReading;

public class AcidConsistencyDemoService {

    private final JdbcTemplate jdbcTemplate;
    private final SensorReadingDao sensorReadingDao;
    private final AlertDao alertDao;

    public AcidConsistencyDemoService(JdbcTemplate jdbcTemplate,
                                      SensorReadingDao sensorReadingDao,
                                      AlertDao alertDao) {
        this.jdbcTemplate = jdbcTemplate;
        this.sensorReadingDao = sensorReadingDao;
        this.alertDao = alertDao;
    }

    public void demonstrateWithoutTransaction(SensorReading reading) {
        System.out.println("CASE: a critical sensor reading must be stored together with its alerts.");
        System.out.println("Simulating a failure after inserting the reading but before inserting alerts.");
        runScenario("WITHOUT TRANSACTION", reading, false);
    }

    public void demonstrateWithTransaction(SensorReading reading) {
        runScenario("WITH TRANSACTION", reading, true);
    }

    private void runScenario(String label, SensorReading reading, boolean transactional) {
        long sensorId = reading.getSensorId();
        int readingsBefore = sensorReadingDao.countBySensorId(sensorId);
        int alertsBefore = alertDao.countBySensorId(sensorId);

        try {
            if (transactional) {
                jdbcTemplate.executeInTransaction(() -> persistCriticalReadingAndFail(reading));
            } else {
                persistCriticalReadingAndFail(reading);
            }
        } catch (RuntimeException e) {
            System.out.println(label + " -> failure: " + e.getMessage());
        }

        int readingsAfter = sensorReadingDao.countBySensorId(sensorId);
        int alertsAfter = alertDao.countBySensorId(sensorId);

        System.out.println(label + " -> sensor_reading delta: " + (readingsAfter - readingsBefore));
        System.out.println(label + " -> alert delta: " + (alertsAfter - alertsBefore));

        if (!transactional) {
            System.out.println(label + " -> inconsistent state: reading committed, alerts missing.");
        } else {
            System.out.println(label + " -> consistent state: rollback removed the partial change.");
        }
    }

    private void persistCriticalReadingAndFail(SensorReading reading) {
        sensorReadingDao.save(reading);
        throw new IllegalStateException("Simulated crash before alert creation");
    }
}
