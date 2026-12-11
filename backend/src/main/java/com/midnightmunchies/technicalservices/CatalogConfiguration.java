package com.midnightmunchies.technicalservices;

import com.midnightmunchies.application.UnitOfWork;
import com.midnightmunchies.domain.ord.MenuItemRepository;
import com.midnightmunchies.domain.ord.RestaurantRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Demo storage used when no database is configured. */
@Configuration
@InMemoryStorage
public class CatalogConfiguration {

    @Bean
    public RestaurantRepository restaurantRepository() {
        return new InMemoryRestaurantRepository();
    }

    @Bean
    public MenuItemRepository menuItemRepository(RestaurantRepository restaurants) {
        MenuItemRepository items = new InMemoryMenuItemRepository();
        new DemoCatalog(restaurants, items);
        return items;
    }

    @Bean
    public UnitOfWork unitOfWork() {
        return UnitOfWork.IMMEDIATE;
    }
}
