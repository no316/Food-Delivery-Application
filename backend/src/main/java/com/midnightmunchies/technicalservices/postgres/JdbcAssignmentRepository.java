package com.midnightmunchies.technicalservices.postgres;

import com.midnightmunchies.domain.dlv.Assignment;
import com.midnightmunchies.domain.dlv.AssignmentStatus;
import com.midnightmunchies.technicalservices.AssignmentRepository;
import com.midnightmunchies.technicalservices.PostgresStorage;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@PostgresStorage
public class JdbcAssignmentRepository extends AssignmentRepository {
    private static final String ACTIVE = "status in ('OFFERED', 'ACCEPTED', 'PICKED_UP')";
    private static final RowMapper<Assignment> ROW = (row, index) -> {
        UUID releasedBy = Sql.uuid(row, "released_by");
        return new Assignment(Sql.uuid(row, "id"), Sql.uuid(row, "order_id"), Sql.uuid(row, "courier_id"),
                AssignmentStatus.valueOf(row.getString("status")), Sql.instant(row, "offered_at"),
                Sql.instant(row, "accepted_at"), Sql.instant(row, "picked_up_at"), Sql.instant(row, "delivered_at"),
                Sql.instant(row, "released_at"), releasedBy == null ? null : releasedBy.toString());
    };

    private final JdbcClient db;

    public JdbcAssignmentRepository(JdbcClient db) {
        this.db = db;
    }

    @Override
    public void clear() {
        db.sql("delete from assignments").update();
    }

    @Override
    public Assignment save(Assignment assignment) {
        db.sql("""
                        insert into assignments (id, order_id, courier_id, status, offered_at, accepted_at,
                            picked_up_at, delivered_at, released_at, released_by)
                        values (:id, :order, :courier, :status, :offered, :accepted, :picked, :delivered, :released, :by)
                        on conflict (id) do update set status = excluded.status, accepted_at = excluded.accepted_at,
                            picked_up_at = excluded.picked_up_at, delivered_at = excluded.delivered_at,
                            released_at = excluded.released_at, released_by = excluded.released_by""")
                .param("id", assignment.id())
                .param("order", assignment.orderId())
                .param("courier", assignment.courierId())
                .param("status", assignment.status().name())
                .param("offered", Sql.time(assignment.offeredAt()))
                .param("accepted", Sql.time(assignment.acceptedAt()))
                .param("picked", Sql.time(assignment.pickedUpAt()))
                .param("delivered", Sql.time(assignment.deliveredAt()))
                .param("released", Sql.time(assignment.releasedAt()))
                .param("by", assignment.releasedBy() == null ? null : UUID.fromString(assignment.releasedBy()))
                .update();
        return assignment;
    }

    @Override
    public Optional<Assignment> findById(UUID id) {
        return db.sql("select * from assignments where id = :id").param("id", id).query(ROW).optional();
    }

    @Override
    public List<Assignment> findActive() {
        return db.sql("select * from assignments where " + ACTIVE + " order by offered_at, id").query(ROW).list();
    }

    @Override
    public Optional<Assignment> findActiveByOrderId(UUID orderId) {
        return db.sql("select * from assignments where order_id = :order and " + ACTIVE)
                .param("order", orderId).query(ROW).optional();
    }

    @Override
    public Optional<Assignment> findActiveByCourierId(UUID courierId) {
        return db.sql("select * from assignments where courier_id = :courier and " + ACTIVE)
                .param("courier", courierId).query(ROW).optional();
    }

    @Override
    public Optional<Assignment> findDeliveredByOrderId(UUID orderId) {
        return db.sql("select * from assignments where order_id = :order and status = 'DELIVERED' limit 1")
                .param("order", orderId).query(ROW).optional();
    }

    @Override
    public List<Assignment> findByCourierId(UUID courierId) {
        return db.sql("select * from assignments where courier_id = :courier order by offered_at, id")
                .param("courier", courierId).query(ROW).list();
    }
}
