package com.logitrack.service;

import com.logitrack.dao.ItemDao;
import com.logitrack.dao.WarehouseDao;
import com.logitrack.db.JdbcTemplate;
import com.logitrack.model.Item;
import com.logitrack.model.Warehouse;

import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

public class IsolationLevelDemoService {

    private final JdbcTemplate jdbcTemplate;
    private final WarehouseDao warehouseDao;
    private final ItemDao itemDao;

    public IsolationLevelDemoService(JdbcTemplate jdbcTemplate,
                                     WarehouseDao warehouseDao,
                                     ItemDao itemDao) {
        this.jdbcTemplate = jdbcTemplate;
        this.warehouseDao = warehouseDao;
        this.itemDao = itemDao;
    }

    public SnapshotResult demonstrateDefaultIsolation() {
        System.out.println("CASE: a warehouse utilization report should use one consistent snapshot.");
        System.out.println("A concurrent item insert happens between two reads in the same transaction.");
        return runStableSnapshotScenario("DEFAULT ISOLATION", Connection.TRANSACTION_READ_COMMITTED);
    }

    public SnapshotResult demonstrateRepeatableReadIsolation() {
        return runStableSnapshotScenario("REPEATABLE READ", Connection.TRANSACTION_REPEATABLE_READ);
    }

    private SnapshotResult runStableSnapshotScenario(String label, int isolationLevel) {
        prepareWarehouseWithOneItem();

        CountDownLatch firstReadDone = new CountDownLatch(1);
        CountDownLatch go = new CountDownLatch(1);
        AtomicReference<SnapshotResult> snapshotResult = new AtomicReference<>();

        Thread reader = new Thread(
                () -> snapshotResult.set(readItemCountTwice(isolationLevel, firstReadDone, go)),
                "snapshot-reader"
        );
        Thread writer = new Thread(
                () -> insertConcurrentItem(firstReadDone, go),
                "snapshot-writer"
        );

        reader.start();
        writer.start();

        join(reader);
        join(writer);

        SnapshotResult result = snapshotResult.get();

        System.out.println(label + " -> first count: " + result.firstCount());
        System.out.println(label + " -> second count: " + result.secondCount());
        System.out.println(label + " -> final committed count: " + itemDao.countByWarehouseId(50L));

        if (result.firstCount() != result.secondCount()) {
            System.out.println(label + " -> anomaly: transaction saw two different snapshots.");
        } else {
            System.out.println(label + " -> consistent: transaction kept one stable snapshot.");
        }

        return result;
    }

    private SnapshotResult readItemCountTwice(int isolationLevel,
                                              CountDownLatch firstReadDone,
                                              CountDownLatch go) {
        return jdbcTemplate.executeInTransaction(isolationLevel, () -> {
            int firstCount = itemDao.countByWarehouseId(50L);
            firstReadDone.countDown();
            await(go);
            int secondCount = itemDao.countByWarehouseId(50L);
            return new SnapshotResult(firstCount, secondCount);
        });
    }

    private void insertConcurrentItem(CountDownLatch firstReadDone, CountDownLatch go) {
        await(firstReadDone);
        jdbcTemplate.executeInTransaction(() ->
                itemDao.save(new Item(9002L, "Concurrent Item", 50L, LocalDateTime.now()))
        );
        go.countDown();
    }

    private void prepareWarehouseWithOneItem() {
        jdbcTemplate.execute("DELETE FROM item WHERE warehouse_id = ?", 50L);
        jdbcTemplate.execute("DELETE FROM warehouse WHERE warehouse_id = ?", 50L);
        warehouseDao.save(new Warehouse(50L, "Isolation Demo Warehouse", 1, LocalDateTime.now()));
        itemDao.save(new Item(9001L, "Baseline Item", 50L, LocalDateTime.now()));
    }

    private void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Thread interrupted while waiting", e);
        }
    }

    private void join(Thread thread) {
        try {
            thread.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Thread interrupted while joining", e);
        }
    }

    public record SnapshotResult(int firstCount, int secondCount) {
    }
}
