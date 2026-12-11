package com.midnightmunchies.technicalservices;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/** The database URL alone decides where data is stored. */
final class StorageCondition {

    private StorageCondition() {
    }

    private static boolean databaseConfigured(ConditionContext context) {
        return !context.getEnvironment().getProperty("database.url", "").isBlank();
    }

    static final class Memory implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return !databaseConfigured(context);
        }
    }

    static final class Postgres implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return databaseConfigured(context);
        }
    }
}
