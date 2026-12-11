package com.midnightmunchies.technicalservices.postgres;

import com.midnightmunchies.domain.ord.CatalogNames;
import com.midnightmunchies.domain.ord.DuplicateNameException;
import com.midnightmunchies.domain.ord.Restaurant;
import com.midnightmunchies.domain.ord.RestaurantRepository;
import com.midnightmunchies.domain.ord.RestaurantStatus;
import com.midnightmunchies.technicalservices.PostgresStorage;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@PostgresStorage
public class JdbcRestaurantRepository implements RestaurantRepository {
    private static final String COLUMNS = "id, owner_id, name, status, latitude, longitude, logo, menu_file";
    private static final RowMapper<Restaurant> ROW = (row, index) -> new Restaurant(Sql.uuid(row, "id"),
            Sql.uuid(row, "owner_id"), row.getString("name"), RestaurantStatus.valueOf(row.getString("status")),
            row.getDouble("latitude"), row.getDouble("longitude"), row.getString("logo"), row.getString("menu_file"));

    private final JdbcClient db;

    public JdbcRestaurantRepository(JdbcClient db) {
        this.db = db;
    }

    @Override
    public Optional<Restaurant> findById(UUID id) {
        return db.sql("select " + COLUMNS + " from restaurants where id = :id").param("id", id).query(ROW).optional();
    }

    @Override
    public Restaurant save(Restaurant restaurant) {
        boolean taken = db.sql("select exists (select 1 from restaurants where lower(name) = lower(:name) and id <> :id)")
                .param("name", restaurant.getName()).param("id", restaurant.getId())
                .query(Boolean.class).single();
        if (taken) {
            throw new DuplicateNameException(CatalogNames.RESTAURANT_DUPLICATE);
        }
        db.sql("""
                        insert into restaurants (id, owner_id, name, status, latitude, longitude, logo, menu_file)
                        values (:id, :owner, :name, :status, :latitude, :longitude, :logo, :menu)
                        on conflict (id) do update set owner_id = excluded.owner_id, name = excluded.name,
                            status = excluded.status, latitude = excluded.latitude, longitude = excluded.longitude,
                            logo = excluded.logo, menu_file = excluded.menu_file""")
                .param("id", restaurant.getId())
                .param("owner", restaurant.getOwnerId())
                .param("name", restaurant.getName())
                .param("status", restaurant.getStatus().name())
                .param("latitude", restaurant.getLatitude())
                .param("longitude", restaurant.getLongitude())
                .param("logo", restaurant.getLogo())
                .param("menu", restaurant.getMenu())
                .update();
        return restaurant;
    }

    @Override
    public List<Restaurant> findAll() {
        return db.sql("select " + COLUMNS + " from restaurants order by created_at, name").query(ROW).list();
    }
}
