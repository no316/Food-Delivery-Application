package com.midnightmunchies.technicalservices.postgres;

import com.midnightmunchies.domain.rvw.DeliveryReview;
import com.midnightmunchies.domain.rvw.ReviewTarget;
import com.midnightmunchies.technicalservices.PostgresStorage;
import com.midnightmunchies.technicalservices.ReviewRepository;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@PostgresStorage
public class JdbcReviewRepository extends ReviewRepository {
    private static final RowMapper<DeliveryReview> ROW = (row, index) -> new DeliveryReview(Sql.uuid(row, "order_id"),
            Sql.uuid(row, "customer_id"), Sql.uuid(row, "target_id"), ReviewTarget.valueOf(row.getString("target")),
            row.getInt("rating"), row.getString("body"), Sql.instant(row, "created_at"));

    private final JdbcClient db;

    public JdbcReviewRepository(JdbcClient db) {
        this.db = db;
    }

    @Override
    public DeliveryReview save(DeliveryReview review) {
        int inserted = db.sql("""
                        insert into reviews (order_id, target, target_id, customer_id, rating, body, created_at)
                        values (:order, :target, :targetId, :customer, :rating, :body, :at)
                        on conflict do nothing""")
                .param("order", review.orderId()).param("target", review.target().name())
                .param("targetId", review.targetId()).param("customer", review.customerId())
                .param("rating", review.rating()).param("body", review.text())
                .param("at", Sql.time(review.createdAt()))
                .update();
        if (inserted == 0) {
            throw new IllegalStateException("A review for this order and target has already been submitted");
        }
        return review;
    }

    @Override
    public Optional<DeliveryReview> findByOrderIdAndTarget(UUID orderId, ReviewTarget target) {
        return db.sql("select * from reviews where order_id = :order and target = :target")
                .param("order", orderId).param("target", target.name()).query(ROW).optional();
    }

    @Override
    public List<DeliveryReview> findByTarget(ReviewTarget target, UUID targetId) {
        return db.sql("select * from reviews where target = :target and target_id = :id order by created_at desc, order_id")
                .param("target", target.name()).param("id", targetId).query(ROW).list();
    }

    @Override
    public void clear() {
        db.sql("delete from reviews").update();
    }
}
