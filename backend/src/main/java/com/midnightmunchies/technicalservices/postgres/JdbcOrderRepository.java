package com.midnightmunchies.technicalservices.postgres;

import com.midnightmunchies.domain.ord.Order;
import com.midnightmunchies.domain.ord.OrderLine;
import com.midnightmunchies.domain.ord.OrderRepository;
import com.midnightmunchies.domain.ord.OrderStatus;
import com.midnightmunchies.technicalservices.PostgresStorage;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Orders and their lines.
 * <p>
 * The services were written for shared objects: a courier holds the very order instance the
 * order list returns, and a state change made through one is seen through the other. Within a
 * transaction this repository therefore hands out a single instance per order (an identity map),
 * which keeps that behaviour exactly as it was in memory.
 */
@Repository
@PostgresStorage
public class JdbcOrderRepository implements OrderRepository {
    private static final String COLUMNS =
            "o.id, o.customer_id, o.restaurant_id, o.status, o.created_at, o.accepted_at, o.rejection_reason";
    private static final String OLDEST_FIRST = " order by o.created_at, o.id";

    private final JdbcClient db;

    public JdbcOrderRepository(JdbcClient db) {
        this.db = db;
    }

    @Override
    public Optional<Order> findById(UUID id) {
        Objects.requireNonNull(id, "id must not be null");
        Order known = identities().get(id);
        if (known != null) return Optional.of(known);
        return query("o.id = :id", Map.of("id", id), "").stream().findFirst();
    }

    @Override
    public Order save(Order order) {
        Objects.requireNonNull(order, "order must not be null");
        db.sql("""
                        insert into orders (id, customer_id, restaurant_id, status, created_at, accepted_at, rejection_reason)
                        values (:id, :customer, :restaurant, :status, :created, :accepted, :reason)
                        on conflict (id) do update set status = excluded.status, accepted_at = excluded.accepted_at,
                            rejection_reason = excluded.rejection_reason""")
                .param("id", order.getId())
                .param("customer", order.getCustomerId())
                .param("restaurant", order.getRestaurantId())
                .param("status", order.getStatus().name())
                .param("created", Sql.time(order.getCreatedAt()))
                .param("accepted", Sql.time(order.getAcceptedAt()))
                .param("reason", order.getRejectionReason())
                .update();
        // Lines never change after placement, so repeated saves leave them alone.
        List<OrderLine> lines = order.getOrderLines();
        for (int number = 0; number < lines.size(); number++) {
            OrderLine line = lines.get(number);
            db.sql("""
                            insert into order_lines (order_id, line_number, menu_item_id, menu_item_name, quantity, unit_price)
                            values (:order, :number, :item, :name, :quantity, :price)
                            on conflict do nothing""")
                    .param("order", order.getId()).param("number", number)
                    .param("item", line.getMenuItemId()).param("name", line.getMenuItemName())
                    .param("quantity", line.getQuantity()).param("price", line.getUnitPrice())
                    .update();
        }
        identities().put(order.getId(), order);
        return order;
    }

    @Override
    public List<Order> findAll() {
        return query("true", Map.of(), OLDEST_FIRST);
    }

    @Override
    public List<Order> findByRestaurantId(UUID restaurantId) {
        return query("o.restaurant_id = :restaurant", Map.of("restaurant", restaurantId), OLDEST_FIRST);
    }

    @Override
    public List<Order> findByCustomerId(UUID customerId) {
        return query("o.customer_id = :customer", Map.of("customer", customerId), OLDEST_FIRST);
    }

    /** Filtered in Java so that orders changed earlier in this transaction are judged by their current state. */
    @Override
    public List<Order> findPreparationQueue(UUID restaurantId) {
        return findByRestaurantId(restaurantId).stream()
                .filter(order -> order.getStatus() == OrderStatus.ACCEPTED && order.getAcceptedAt() != null)
                .sorted(Comparator.comparing(Order::getAcceptedAt).thenComparing(Order::getId))
                .toList();
    }

    private List<Order> query(String condition, Map<String, ?> params, String ordering) {
        Map<UUID, List<OrderLine>> lines = new HashMap<>();
        db.sql("select l.* from order_lines l join orders o on o.id = l.order_id where " + condition
                        + " order by l.order_id, l.line_number")
                .params(params)
                .query(row -> {
                    String name = row.getString("menu_item_name");
                    UUID item = Sql.uuid(row, "menu_item_id");
                    int quantity = row.getInt("quantity");
                    lines.computeIfAbsent(Sql.uuid(row, "order_id"), id -> new ArrayList<>()).add(name == null
                            ? new OrderLine(item, quantity, row.getBigDecimal("unit_price"))
                            : new OrderLine(item, name, quantity, row.getBigDecimal("unit_price")));
                });
        Map<UUID, Order> known = identities();
        return db.sql("select " + COLUMNS + " from orders o where " + condition + ordering)
                .params(params)
                .query((row, index) -> {
                    UUID id = Sql.uuid(row, "id");
                    Order existing = known.get(id);
                    if (existing != null) return existing;
                    OrderStatus status = OrderStatus.valueOf(row.getString("status"));
                    Instant created = Sql.instant(row, "created_at");
                    Instant accepted = Sql.instant(row, "accepted_at");
                    // Defensive only: an accepted order joins the preparation queue in the same transaction.
                    if (status == OrderStatus.ACCEPTED && accepted == null) accepted = created;
                    Order order = Order.restore(id, Sql.uuid(row, "customer_id"), Sql.uuid(row, "restaurant_id"),
                            lines.getOrDefault(id, List.of()), created, status, accepted,
                            row.getString("rejection_reason"));
                    known.put(id, order);
                    return order;
                })
                .list();
    }

    /** The orders already handed out in the current transaction; a throwaway map outside one. */
    @SuppressWarnings("unchecked")
    private Map<UUID, Order> identities() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return new HashMap<>();
        }
        Map<UUID, Order> map = (Map<UUID, Order>) TransactionSynchronizationManager.getResource(this);
        if (map == null) {
            Map<UUID, Order> created = new HashMap<>();
            TransactionSynchronizationManager.bindResource(this, created);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    TransactionSynchronizationManager.unbindResourceIfPossible(JdbcOrderRepository.this);
                }
            });
            map = created;
        }
        return map;
    }
}
