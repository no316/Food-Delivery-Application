package com.midnightmunchies.technicalservices.postgres;

import com.midnightmunchies.application.UnitOfWork;
import com.midnightmunchies.technicalservices.PostgresStorage;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;

/** Connects to PostgreSQL when DATABASE_URL is set, and brings the schema up to date before anything uses it. */
@Configuration
@PostgresStorage
@EnableAspectJAutoProxy
public class PostgresConfiguration {

    /** Keeping the tables out of "public" also keeps them out of Supabase's automatic public API. */
    static final String SCHEMA = "munchies";

    @Bean(destroyMethod = "close")
    public DataSource dataSource(@Value("${database.url}") String url,
                                 @Value("${database.user:}") String username,
                                 @Value("${database.password:}") String password,
                                 @Value("${database.pool-size:10}") int poolSize) {
        DatabaseSettings settings = DatabaseSettings.from(url, username, password);
        HikariConfig config = new HikariConfig();
        config.setPoolName("midnight-munchies");
        config.setJdbcUrl(settings.jdbcUrl());
        config.setUsername(settings.username());
        config.setPassword(settings.password());
        config.setSchema(SCHEMA);
        config.setMaximumPoolSize(poolSize);
        config.setConnectionTimeout(10_000);
        HikariDataSource dataSource = new HikariDataSource(config);
        Flyway.configure()
                .dataSource(dataSource)
                .schemas(SCHEMA)
                .createSchemas(true)
                .locations("classpath:db/migration")
                .load()
                .migrate();
        return dataSource;
    }

    @Bean
    public JdbcClient jdbcClient(DataSource dataSource) {
        return JdbcClient.create(dataSource);
    }

    @Bean
    public PlatformTransactionManager transactionManager(DataSource dataSource) {
        return new DataSourceTransactionManager(dataSource);
    }

    @Bean
    public UnitOfWork unitOfWork(PlatformTransactionManager transactions, JdbcClient db) {
        return new TransactionalUnitOfWork(transactions, db);
    }

    @Bean
    public RequestTransactions requestTransactions(UnitOfWork work) {
        return new RequestTransactions(work);
    }
}
