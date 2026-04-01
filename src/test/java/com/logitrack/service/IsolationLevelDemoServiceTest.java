package com.logitrack.service;

import com.logitrack.dao.ItemDao;
import com.logitrack.dao.WarehouseDao;
import com.logitrack.db.DataSourceConnectionProvider;
import com.logitrack.db.JdbcTemplate;
import com.logitrack.db.TestDatabaseSupport;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IsolationLevelDemoServiceTest {

    private static DataSource dataSource;

    private JdbcTemplate jdbcTemplate;
    private ItemDao itemDao;
    private WarehouseDao warehouseDao;
    private IsolationLevelDemoService isolationLevelDemoService;

    @BeforeAll
    static void setupSchema() {
        dataSource = TestDatabaseSupport.createDataSource();
        TestDatabaseSupport.runScript(dataSource, "db/schema.sql");
    }

    @BeforeEach
    void setUp() {
        jdbcTemplate = new JdbcTemplate(new DataSourceConnectionProvider(dataSource));
        itemDao = new ItemDao(jdbcTemplate);
        warehouseDao = new WarehouseDao(jdbcTemplate, itemDao);
        isolationLevelDemoService = new IsolationLevelDemoService(jdbcTemplate, warehouseDao, itemDao);

        jdbcTemplate.execute("DELETE FROM alert");
        jdbcTemplate.execute("DELETE FROM sensor_configuration");
        jdbcTemplate.execute("DELETE FROM sensor_reading");
        jdbcTemplate.execute("DELETE FROM sensor");
        jdbcTemplate.execute("DELETE FROM item");
        jdbcTemplate.execute("DELETE FROM warehouse");
    }

    @Test
    void shouldAllowNonRepeatableReadAtDefaultIsolation() {
        IsolationLevelDemoService.SnapshotResult result =
                isolationLevelDemoService.demonstrateDefaultIsolation();

        assertEquals(2, itemDao.findByWarehouseId(50L).size());
        assertEquals(1, result.firstCount());
        assertEquals(2, result.secondCount());
    }

    @Test
    void shouldKeepStableSnapshotAtRepeatableRead() {
        IsolationLevelDemoService.SnapshotResult result =
                isolationLevelDemoService.demonstrateRepeatableReadIsolation();

        assertEquals(2, itemDao.findByWarehouseId(50L).size());
        assertEquals(1, result.firstCount());
        assertEquals(1, result.secondCount());
    }
}
