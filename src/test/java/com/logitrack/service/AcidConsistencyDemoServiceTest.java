package com.logitrack.service;

import com.logitrack.dao.AlertDao;
import com.logitrack.dao.SensorReadingDao;
import com.logitrack.db.DataSourceConnectionProvider;
import com.logitrack.db.JdbcTemplate;
import com.logitrack.db.TestDatabaseSupport;
import com.logitrack.model.SensorReading;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AcidConsistencyDemoServiceTest {

    private static DataSource dataSource;

    private SensorReadingDao sensorReadingDao;
    private AlertDao alertDao;
    private AcidConsistencyDemoService acidConsistencyDemoService;

    @BeforeAll
    static void setupSchema() {
        dataSource = TestDatabaseSupport.createDataSource();
        TestDatabaseSupport.runScript(dataSource, "db/schema.sql");
    }

    @BeforeEach
    void setUp() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(new DataSourceConnectionProvider(dataSource));
        jdbcTemplate.execute("DELETE FROM alert");
        jdbcTemplate.execute("DELETE FROM sensor_configuration");
        jdbcTemplate.execute("DELETE FROM sensor_reading");
        jdbcTemplate.execute("DELETE FROM sensor");
        jdbcTemplate.execute("DELETE FROM item");
        jdbcTemplate.execute("DELETE FROM warehouse");
        TestDatabaseSupport.runScript(dataSource, "db/test-data.sql");

        sensorReadingDao = new SensorReadingDao(jdbcTemplate);
        alertDao = new AlertDao(jdbcTemplate);
        acidConsistencyDemoService = new AcidConsistencyDemoService(jdbcTemplate, sensorReadingDao, alertDao);
    }

    @Test
    void shouldLeavePartialStateWithoutTransaction() {
        SensorReading reading = buildCriticalReading();

        int readingsBefore = sensorReadingDao.countBySensorId(reading.getSensorId());
        int alertsBefore = alertDao.countBySensorId(reading.getSensorId());

        acidConsistencyDemoService.demonstrateWithoutTransaction(reading);

        assertEquals(readingsBefore + 1, sensorReadingDao.countBySensorId(reading.getSensorId()));
        assertEquals(alertsBefore, alertDao.countBySensorId(reading.getSensorId()));
    }

    @Test
    void shouldRollbackPartialStateWithTransaction() {
        SensorReading reading = buildCriticalReading();

        int readingsBefore = sensorReadingDao.countBySensorId(reading.getSensorId());
        int alertsBefore = alertDao.countBySensorId(reading.getSensorId());

        acidConsistencyDemoService.demonstrateWithTransaction(reading);

        assertEquals(readingsBefore, sensorReadingDao.countBySensorId(reading.getSensorId()));
        assertEquals(alertsBefore, alertDao.countBySensorId(reading.getSensorId()));
    }

    private SensorReading buildCriticalReading() {
        return new SensorReading(
                null,
                101L,
                17.3859,
                78.4879,
                95.0,
                true,
                LocalDateTime.now()
        );
    }
}
