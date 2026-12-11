package com.midnightmunchies.technicalservices.postgres;

import com.midnightmunchies.domain.ord.CatalogNames;
import com.midnightmunchies.domain.ord.DuplicateNameException;
import com.midnightmunchies.domain.ord.MenuItem;
import com.midnightmunchies.domain.ord.MenuItemRepository;
import com.midnightmunchies.domain.ord.MenuItemStatus;
import com.midnightmunchies.technicalservices.PostgresStorage;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@PostgresStorage
public class JdbcMenuItemRepository implements MenuItemRepository {
    private static final String COLUMNS = "id, restaurant_id, name, price, status, image, description";
    private static final RowMapper<MenuItem> ROW = (row, index) -> new MenuItem(Sql.uuid(row, "id"),
            Sql.uuid(row, "restaurant_id"), row.getString("name"), row.getBigDecimal("price"),
            MenuItemStatus.valueOf(row.getString("status")), row.getString("image"),
            Arrays.asList((String[]) row.getArray("description").getArray()));

    private final JdbcClient db;

    public JdbcMenuItemRepository(JdbcClient db) {
        this.db = db;
    }

    @Override
    public Optional<MenuItem> findById(UUID id) {
        return db.sql("select " + COLUMNS + " from menu_items where id = :id").param("id", id).query(ROW).optional();
    }

    @Override
    public MenuItem save(MenuItem item) {
        boolean taken = db.sql("""
                        select exists (select 1 from menu_items
                            where restaurant_id = :restaurant and lower(name) = lower(:name) and id <> :id)""")
                .param("restaurant", item.getRestaurantId()).param("name", item.getName()).param("id", item.getId())
                .query(Boolean.class).single();
        if (taken) {
            throw new DuplicateNameException(CatalogNames.MENU_ITEM_DUPLICATE);
        }
        db.sql("""
                        insert into menu_items (id, restaurant_id, name, price, status, image, description)
                        values (:id, :restaurant, :name, :price, :status, :image, :description)
                        on conflict (id) do update set name = excluded.name, price = excluded.price,
                            status = excluded.status, image = excluded.image, description = excluded.description""")
                .param("id", item.getId())
                .param("restaurant", item.getRestaurantId())
                .param("name", item.getName())
                .param("price", item.getPrice())
                .param("status", item.getStatus().name())
                .param("image", item.getImage())
                .param("description", item.getDescription().toArray(String[]::new))
                .update();
        return item;
    }

    @Override
    public boolean deleteById(UUID id) {
        return db.sql("delete from menu_items where id = :id").param("id", id).update() == 1;
    }

    @Override
    public List<MenuItem> findAll() {
        return db.sql("select " + COLUMNS + " from menu_items order by position").query(ROW).list();
    }

    @Override
    public List<MenuItem> findByRestaurantId(UUID restaurantId) {
        return db.sql("select " + COLUMNS + " from menu_items where restaurant_id = :restaurant order by position")
                .param("restaurant", restaurantId).query(ROW).list();
    }
}
