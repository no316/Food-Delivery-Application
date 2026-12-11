package com.midnightmunchies.technicalservices.postgres;

import com.midnightmunchies.application.UnitOfWork;
import com.midnightmunchies.application.ord.OrderingReset;
import com.midnightmunchies.domain.ord.MenuItemRepository;
import com.midnightmunchies.domain.ord.RestaurantRepository;
import com.midnightmunchies.technicalservices.DemoCatalog;
import com.midnightmunchies.technicalservices.PostgresStorage;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Seeds the demo restaurants into an empty database, and restores them when an operator resets the demo. */
@Service
@PostgresStorage
public class DemoData implements ApplicationRunner, OrderingReset {
    private final JdbcClient db;
    private final RestaurantRepository restaurants;
    private final MenuItemRepository menu;
    private final UnitOfWork work;

    public DemoData(JdbcClient db, RestaurantRepository restaurants, MenuItemRepository menu, UnitOfWork work) {
        this.db = db;
        this.restaurants = restaurants;
        this.menu = menu;
        this.work = work;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        work.write(() -> {
            if (restaurants.findAll().isEmpty()) {
                new DemoCatalog(restaurants, menu);
            }
            return null;
        });
    }

    /** Deleting orders also deletes their lines, events, queue places, billing and reviews. */
    @Override
    public void resetToInitialState() {
        db.sql("delete from orders").update();
        db.sql("delete from restaurants").update();
        new DemoCatalog(restaurants, menu);
    }
}
