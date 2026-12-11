package com.midnightmunchies.technicalservices;

import com.midnightmunchies.domain.reg.UserAccount;
import com.midnightmunchies.domain.reg.UserRepository;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Repository
@InMemoryStorage
public class InMemoryUserRepository implements UserRepository {
    private final Map<String, UserAccount> users = new ConcurrentHashMap<>();

    @Override
    public Optional<UserAccount> findByUsername(String username) {
        return Optional.ofNullable(users.get(username));
    }

    @Override
    public boolean insert(UserAccount account) {
        return users.putIfAbsent(account.username(), account) == null;
    }

    @Override
    public void delete(UserAccount account) {
        users.remove(account.username(), account);
    }

    @Override
    public void deleteAllExcept(Set<String> ids) {
        users.values().removeIf(account -> !ids.contains(account.id()));
    }
}
