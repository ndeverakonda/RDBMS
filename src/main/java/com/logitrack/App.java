package com.logitrack;

import com.logitrack.consumer.SensorConsumer;
import com.logitrack.dao.AlertDao;
import com.logitrack.dao.ItemDao;
import com.logitrack.dao.SensorReadingDao;
import com.logitrack.dao.WarehouseDao;
import com.logitrack.db.ConnectionProvider;
import com.logitrack.db.DriverManagerConnectionProvider;
import com.logitrack.db.JdbcTemplate;
import com.logitrack.model.SensorReading;
import com.logitrack.producer.SensorProducer;
import com.logitrack.queue.SensorQueueManager;
import com.logitrack.service.AcidConsistencyDemoService;
import com.logitrack.service.AlertService;
import com.logitrack.service.IsolationLevelDemoService;
import com.logitrack.service.SensorService;

import java.time.LocalDateTime;

public class App {

    public static void main(String[] args) {
        String url = "jdbc:postgresql://localhost:5430/logitrack";
        String username = "myuser";
        String password = "mypassword";

        ConnectionProvider connectionProvider =
                new DriverManagerConnectionProvider(url, username, password);

        JdbcTemplate jdbcTemplate = new JdbcTemplate(connectionProvider);

        SensorReadingDao sensorReadingDao = new SensorReadingDao(jdbcTemplate);
        AlertDao alertDao = new AlertDao(jdbcTemplate);
        ItemDao itemDao = new ItemDao(jdbcTemplate);
        WarehouseDao warehouseDao = new WarehouseDao(jdbcTemplate, itemDao);

        AlertService alertService = new AlertService(alertDao);
        SensorService sensorService = new SensorService(sensorReadingDao, alertService);
        AcidConsistencyDemoService acidConsistencyDemoService =
                new AcidConsistencyDemoService(jdbcTemplate, sensorReadingDao, alertDao);
        IsolationLevelDemoService isolationLevelDemoService =
                new IsolationLevelDemoService(jdbcTemplate, warehouseDao, itemDao);

        if (args.length == 0 || "isolation-demo".equalsIgnoreCase(args[0])) {
            runIsolationDemo(isolationLevelDemoService);
            return;
        }

        if ("acid-demo".equalsIgnoreCase(args[0])) {
            runAcidDemo(acidConsistencyDemoService);
            return;
        }

        SensorQueueManager queueManager = new SensorQueueManager(100);

        Thread producer1 = new Thread(
                new SensorProducer(queueManager.getQueue(), 101L),
                "producer-101"
        );
        Thread producer2 = new Thread(
                new SensorProducer(queueManager.getQueue(), 102L),
                "producer-102"
        );

        Thread consumer1 = new Thread(
                new SensorConsumer(queueManager.getQueue(), sensorService),
                "consumer-1"
        );
        Thread consumer2 = new Thread(
                new SensorConsumer(queueManager.getQueue(), sensorService),
                "consumer-2"
        );

        consumer1.start();
        consumer2.start();
        producer1.start();
        producer2.start();
    }

    private static void runAcidDemo(AcidConsistencyDemoService acidConsistencyDemoService) {
        SensorReading criticalReading = new SensorReading(
                null,
                101L,
                17.3859,
                78.4879,
                95.0,
                true,
                LocalDateTime.now()
        );

        acidConsistencyDemoService.demonstrateWithoutTransaction(criticalReading);
        System.out.println();
        acidConsistencyDemoService.demonstrateWithTransaction(criticalReading);
    }

    private static void runIsolationDemo(IsolationLevelDemoService isolationLevelDemoService) {
        isolationLevelDemoService.demonstrateDefaultIsolation();
        System.out.println();
        isolationLevelDemoService.demonstrateRepeatableReadIsolation();
    }
}
