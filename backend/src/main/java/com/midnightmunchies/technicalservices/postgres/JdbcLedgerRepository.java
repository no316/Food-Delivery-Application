package com.midnightmunchies.technicalservices.postgres;

import com.midnightmunchies.domain.ord.Order;
import com.midnightmunchies.domain.ord.OrderRepository;
import com.midnightmunchies.domain.ord.OrderStatus;
import com.midnightmunchies.domain.prc.Charge;
import com.midnightmunchies.domain.prc.LedgerEntry;
import com.midnightmunchies.domain.prc.Refund;
import com.midnightmunchies.technicalservices.LedgerRepository;
import com.midnightmunchies.technicalservices.PostgresStorage;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The billing rules live in LedgerRepository; this class only stores and loads. */
@Repository
@PostgresStorage
public class JdbcLedgerRepository extends LedgerRepository {
    private static final RowMapper<Refund> REFUND = (row, index) -> new Refund(Sql.uuid(row, "id"),
            Sql.uuid(row, "order_id"), row.getBigDecimal("amount"), Sql.instant(row, "refunded_at"),
            Sql.uuid(row, "operator_id"));

    private final JdbcClient db;
    private final OrderRepository orders;

    public JdbcLedgerRepository(JdbcClient db, OrderRepository orders) {
        this.db = db;
        this.orders = orders;
    }

    @Override
    public synchronized void clear() {
        db.sql("delete from ledger_entries").update();
    }

    @Override
    public synchronized List<LedgerEntry> findAll() {
        return entries("true", Map.of());
    }

    @Override
    public synchronized List<Refund> findAllRefunds() {
        return db.sql("select * from refunds order by refunded_at, id").query(REFUND).list();
    }

    @Override
    protected LedgerEntry load(UUID orderId) {
        return entries("e.order_id = :order", Map.of("order", orderId)).stream().findFirst().orElse(null);
    }

    @Override
    protected void store(LedgerEntry entry) {
        Charge charge = entry.charge();
        db.sql("""
                        insert into ledger_entries (order_id, courier_id, status, total_charge, item_subtotal,
                            delivery_fee, service_fee, small_order_surcharge)
                        values (:order, :courier, :status, :total, :subtotal, :delivery, :service, :surcharge)
                        on conflict (order_id) do update set courier_id = excluded.courier_id, status = excluded.status,
                            total_charge = excluded.total_charge, item_subtotal = excluded.item_subtotal,
                            delivery_fee = excluded.delivery_fee, service_fee = excluded.service_fee,
                            small_order_surcharge = excluded.small_order_surcharge""")
                .param("order", entry.orderId())
                .param("courier", entry.courierId())
                .param("status", entry.status().name())
                .param("total", entry.totalCharge())
                .param("subtotal", charge == null ? null : charge.itemSubtotal())
                .param("delivery", charge == null ? null : charge.deliveryFee())
                .param("service", charge == null ? null : charge.serviceFee())
                .param("surcharge", charge == null ? null : charge.smallOrderSurcharge())
                .update();
        // Timestamps only ever grow: a recorded moment is never changed.
        entry.timestamps().forEach((status, at) -> db.sql("""
                        insert into ledger_timestamps (order_id, status, occurred_at) values (:order, :status, :at)
                        on conflict do nothing""")
                .param("order", entry.orderId()).param("status", status.name()).param("at", Sql.time(at))
                .update());
    }

    @Override
    protected Refund loadRefund(UUID orderId) {
        return db.sql("select * from refunds where order_id = :order").param("order", orderId)
                .query(REFUND).optional().orElse(null);
    }

    @Override
    protected boolean refundIdExists(UUID refundId) {
        return db.sql("select exists (select 1 from refunds where id = :id)").param("id", refundId)
                .query(Boolean.class).single();
    }

    @Override
    protected void storeRefund(Refund refund) {
        db.sql("""
                        insert into refunds (id, order_id, amount, refunded_at, operator_id)
                        values (:id, :order, :amount, :at, :operator)""")
                .param("id", refund.refundId()).param("order", refund.orderId()).param("amount", refund.amount())
                .param("at", Sql.time(refund.refundedAt())).param("operator", refund.operatorId())
                .update();
    }

    /** A failed refund rolls back the whole transaction, so nothing needs undoing by hand. */
    @Override
    protected void undo(UUID orderId, LedgerEntry previous, Refund previousRefund) {
    }

    private List<LedgerEntry> entries(String condition, Map<String, ?> params) {
        // The entry is read before its timestamps; timestamps only grow, so the pair is always valid.
        List<Stored> stored = db.sql("""
                        select e.*, o.created_at from ledger_entries e join orders o on o.id = e.order_id
                        where %s order by o.created_at, e.order_id""".formatted(condition))
                .params(params).query(Stored::read).list();
        Map<UUID, Map<OrderStatus, Instant>> times = new HashMap<>();
        db.sql("select t.* from ledger_timestamps t join ledger_entries e on e.order_id = t.order_id where " + condition)
                .params(params)
                .query(row -> {
                    times.computeIfAbsent(Sql.uuid(row, "order_id"), id -> new EnumMap<>(OrderStatus.class))
                            .put(OrderStatus.valueOf(row.getString("status")), Sql.instant(row, "occurred_at"));
                });
        return stored.stream().map(entry -> {
            // Purchased items are the order's own lines, recorded once at placement.
            Order order = orders.findById(entry.orderId()).orElseThrow();
            return new LedgerEntry(entry.orderId(), order.getCustomerId(), order.getRestaurantId(), entry.courierId(),
                    order.getOrderLines(), entry.status(), entry.createdAt(),
                    times.getOrDefault(entry.orderId(), Map.of()), entry.total(), entry.charge());
        }).toList();
    }

    private record Stored(UUID orderId, UUID courierId, OrderStatus status, Instant createdAt, BigDecimal total,
                          Charge charge) {
        static Stored read(ResultSet row, int index) throws SQLException {
            BigDecimal subtotal = row.getBigDecimal("item_subtotal");
            Charge charge = subtotal == null ? null : new Charge(subtotal, row.getBigDecimal("delivery_fee"),
                    row.getBigDecimal("service_fee"), row.getBigDecimal("small_order_surcharge"),
                    row.getBigDecimal("total_charge"));
            return new Stored(Sql.uuid(row, "order_id"), Sql.uuid(row, "courier_id"),
                    OrderStatus.valueOf(row.getString("status")), Sql.instant(row, "created_at"),
                    row.getBigDecimal("total_charge"), charge);
        }
    }
}
