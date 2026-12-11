package com.midnightmunchies.technicalservices.postgres;

import com.midnightmunchies.domain.ord.OrderEvent;
import com.midnightmunchies.domain.ord.OrderEventLog;
import com.midnightmunchies.domain.ord.OrderStatus;
import com.midnightmunchies.domain.reg.UserRole;
import com.midnightmunchies.technicalservices.PostgresStorage;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
@PostgresStorage
public class JdbcOrderEventLog implements OrderEventLog {
    private static final RowMapper<OrderEvent> ROW = (row, index) -> new OrderEvent(Sql.uuid(row, "id"),
            Sql.uuid(row, "order_id"), Sql.uuid(row, "restaurant_id"),
            OrderStatus.valueOf(row.getString("from_status")), OrderStatus.valueOf(row.getString("to_status")),
            Sql.instant(row, "occurred_at"), Sql.uuid(row, "actor_id"), UserRole.valueOf(row.getString("actor_role")));

    private final JdbcClient db;

    public JdbcOrderEventLog(JdbcClient db) {
        this.db = db;
    }

    @Override
    public void append(OrderEvent event) {
        db.sql("""
                        insert into order_events (id, order_id, restaurant_id, from_status, to_status, occurred_at,
                            actor_id, actor_role)
                        values (:id, :order, :restaurant, :from, :to, :at, :actor, :role)""")
                .param("id", event.eventId()).param("order", event.orderId()).param("restaurant", event.restaurantId())
                .param("from", event.fromStatus().name()).param("to", event.toStatus().name())
                .param("at", Sql.time(event.occurredAt())).param("actor", event.actorId())
                .param("role", event.actorRole().name())
                .update();
    }

    @Override
    public List<OrderEvent> findAll() {
        return db.sql("select * from order_events order by position").query(ROW).list();
    }

    @Override
    public List<OrderEvent> findByOrderId(UUID orderId) {
        return db.sql("select * from order_events where order_id = :order order by position")
                .param("order", orderId).query(ROW).list();
    }
}
