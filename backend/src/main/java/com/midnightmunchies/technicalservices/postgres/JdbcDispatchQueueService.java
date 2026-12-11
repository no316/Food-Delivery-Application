package com.midnightmunchies.technicalservices.postgres;

import com.midnightmunchies.application.dlv.DispatchQueueService;
import com.midnightmunchies.domain.ord.Order;
import com.midnightmunchies.domain.ord.OrderStatus;
import com.midnightmunchies.technicalservices.PostgresStorage;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** First-in, first-out queue of ready orders waiting for a courier, kept in the database. */
@Service
@PostgresStorage
public class JdbcDispatchQueueService extends DispatchQueueService {
    private final JdbcClient db;

    public JdbcDispatchQueueService(JdbcClient db) {
        this.db = db;
    }

    @Override
    public void enqueue(Order order) {
        if (order == null || order.getStatus() != OrderStatus.READY) {
            throw new IllegalArgumentException("Only READY orders can enter the dispatch queue");
        }
        db.sql("insert into dispatch_queue (order_id) values (:order) on conflict do nothing")
                .param("order", order.getId()).update();
    }

    @Override
    public Optional<UUID> peek() {
        return db.sql("select order_id from dispatch_queue order by position limit 1").query(UUID.class).optional();
    }

    @Override
    public void remove(UUID orderId) {
        db.sql("delete from dispatch_queue where order_id = :order").param("order", orderId).update();
    }

    @Override
    public List<UUID> view() {
        return db.sql("select order_id from dispatch_queue order by position").query(UUID.class).list();
    }

    /** Queued orders are stored with every other order, so a restart has nothing to restore. */
    @Override
    public List<Order> restoreOrders() {
        return List.of();
    }

    @Override
    public void resetToInitialState() {
        db.sql("delete from dispatch_queue").update();
    }
}
