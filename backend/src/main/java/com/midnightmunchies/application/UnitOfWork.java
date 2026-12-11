package com.midnightmunchies.application;

import java.util.function.Predicate;
import java.util.function.Supplier;

/** Runs a whole command so that either all of its changes are kept or none of them are. */
public interface UnitOfWork {

    /** A consistent view of the data, without changes. */
    <T> T read(Supplier<T> operation);

    /** Keeps the changes unless the operation throws or its result is reported as failed. */
    <T> T write(Supplier<T> operation, Predicate<T> failed);

    default <T> T write(Supplier<T> operation) {
        return write(operation, result -> false);
    }

    /** True when a failed write leaves no partial changes behind. */
    boolean undoesFailedWrites();

    /** In-memory storage: changes apply immediately and cannot be undone. */
    UnitOfWork IMMEDIATE = new UnitOfWork() {
        @Override
        public <T> T read(Supplier<T> operation) {
            return operation.get();
        }

        @Override
        public <T> T write(Supplier<T> operation, Predicate<T> failed) {
            return operation.get();
        }

        @Override
        public boolean undoesFailedWrites() {
            return false;
        }
    };
}
