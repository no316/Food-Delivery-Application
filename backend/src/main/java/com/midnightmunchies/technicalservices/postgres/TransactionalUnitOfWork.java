package com.midnightmunchies.technicalservices.postgres;

import com.midnightmunchies.application.UnitOfWork;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Database transactions for whole commands.
 * <p>
 * Writers take a transaction-scoped PostgreSQL advisory lock, so commands run one after another
 * and each sees everything the previous one committed. That keeps the dispatch and preparation
 * rules correct even with several backend instances, at the cost of write throughput a demo
 * never needs. Readers take no lock and see one consistent snapshot.
 */
final class TransactionalUnitOfWork implements UnitOfWork {

    private static final long WRITE_LOCK = 0x4d756e6368696573L;

    private final TransactionTemplate reads;
    private final TransactionTemplate writes;
    private final JdbcClient db;

    TransactionalUnitOfWork(PlatformTransactionManager transactions, JdbcClient db) {
        this.db = db;
        reads = new TransactionTemplate(transactions);
        reads.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        reads.setReadOnly(true);
        writes = new TransactionTemplate(transactions);
        writes.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    @Override
    public <T> T read(Supplier<T> operation) {
        return reads.execute(status -> operation.get());
    }

    @Override
    public <T> T write(Supplier<T> operation, Predicate<T> failed) {
        return writes.execute(status -> {
            if (status.isNewTransaction()) {
                db.sql("select pg_advisory_xact_lock(:key)").param("key", WRITE_LOCK).query().singleValue();
            }
            T result = operation.get();
            if (failed.test(result)) {
                status.setRollbackOnly();
            }
            return result;
        });
    }

    @Override
    public boolean undoesFailedWrites() {
        return true;
    }
}
