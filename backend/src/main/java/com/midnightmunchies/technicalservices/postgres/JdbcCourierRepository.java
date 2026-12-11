package com.midnightmunchies.technicalservices.postgres;

import com.midnightmunchies.domain.dlv.Courier;
import com.midnightmunchies.domain.dlv.CourierState;
import com.midnightmunchies.domain.dlv.Location;
import com.midnightmunchies.domain.ord.Order;
import com.midnightmunchies.domain.ord.OrderRepository;
import com.midnightmunchies.technicalservices.CourierRepository;
import com.midnightmunchies.technicalservices.PostgresStorage;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@PostgresStorage
public class JdbcCourierRepository extends CourierRepository {
    private final JdbcClient db;
    private final OrderRepository orders;

    public JdbcCourierRepository(JdbcClient db, OrderRepository orders) {
        this.db = db;
        this.orders = orders;
    }

    @Override
    public void clear() {
        db.sql("delete from couriers").update();
    }

    @Override
    public Optional<Courier> findById(UUID id) {
        return db.sql("select * from couriers where id = :id").param("id", id)
                .query(Row::read).optional().map(this::restore);
    }

    @Override
    public Courier save(Courier courier) {
        db.sql("""
                        insert into couriers (id, latitude, longitude, state, assigned_order_id)
                        values (:id, :latitude, :longitude, :state, :order)
                        on conflict (id) do update set latitude = excluded.latitude, longitude = excluded.longitude,
                            state = excluded.state, assigned_order_id = excluded.assigned_order_id""")
                .param("id", courier.getId())
                .param("latitude", courier.getLocation().latitude())
                .param("longitude", courier.getLocation().longitude())
                .param("state", courier.getState().name())
                .param("order", courier.getAssignedOrder().map(Order::getId).orElse(null))
                .update();
        return courier;
    }

    /** Sorted in Java to keep the same order, and so the same dispatch tie-breaks, as in memory. */
    @Override
    public List<Courier> findAll() {
        return db.sql("select * from couriers").query(Row::read).list().stream()
                .map(this::restore)
                .sorted(Comparator.comparing(Courier::getId))
                .toList();
    }

    /** The held order comes from the order repository, so it is the same instance the services change. */
    private Courier restore(Row row) {
        Order order = row.orderId() == null ? null : orders.findById(row.orderId())
                .orElseThrow(() -> new IllegalStateException("Courier " + row.id() + " holds a missing order"));
        return Courier.restore(row.id(), new Location(row.latitude(), row.longitude()), row.state(), order);
    }

    private record Row(UUID id, double latitude, double longitude, CourierState state, UUID orderId) {
        static Row read(ResultSet row, int index) throws SQLException {
            return new Row(Sql.uuid(row, "id"), row.getDouble("latitude"), row.getDouble("longitude"),
                    CourierState.valueOf(row.getString("state")), Sql.uuid(row, "assigned_order_id"));
        }
    }
}
