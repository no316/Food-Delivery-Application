package com.midnightmunchies.technicalservices.postgres;

import com.midnightmunchies.domain.reg.UserAccount;
import com.midnightmunchies.domain.reg.UserRepository;
import com.midnightmunchies.domain.reg.UserRole;
import com.midnightmunchies.technicalservices.PostgresStorage;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
@PostgresStorage
public class JdbcUserRepository implements UserRepository {
    private final JdbcClient db;

    public JdbcUserRepository(JdbcClient db) {
        this.db = db;
    }

    @Override
    public Optional<UserAccount> findByUsername(String username) {
        return db.sql("select id, username, password_hash, role from users where username = :username")
                .param("username", username)
                .query((row, index) -> new UserAccount(row.getString("id"), row.getString("username"),
                        row.getString("password_hash"), UserRole.valueOf(row.getString("role"))))
                .optional();
    }

    @Override
    public boolean insert(UserAccount account) {
        return db.sql("""
                        insert into users (id, username, password_hash, role)
                        values (:id, :username, :hash, :role)
                        on conflict do nothing""")
                .param("id", UUID.fromString(account.id()))
                .param("username", account.username())
                .param("hash", account.passwordHash())
                .param("role", account.role().name())
                .update() == 1;
    }

    @Override
    public void delete(UserAccount account) {
        db.sql("delete from users where id = :id").param("id", UUID.fromString(account.id())).update();
    }

    @Override
    public void deleteAllExcept(Set<String> ids) {
        db.sql("delete from users where id::text not in (:ids)").param("ids", ids).update();
    }
}
