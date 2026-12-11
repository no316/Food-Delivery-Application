package com.midnightmunchies.application.reg;

import com.midnightmunchies.domain.geo.MontrealServiceArea;
import com.midnightmunchies.domain.reg.UserAccount;
import com.midnightmunchies.domain.reg.UserRepository;
import com.midnightmunchies.domain.reg.UserRole;
import com.midnightmunchies.technicalservices.InMemoryUserRepository;
import com.midnightmunchies.domain.ord.Restaurant;
import com.midnightmunchies.domain.ord.RestaurantStatus;
import com.midnightmunchies.domain.ord.RestaurantRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AuthService {
    private static final String DEMO_PASSWORD = "password";

    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();
    private final UserRepository users;
    private final List<UserAccount> initialUsers;
    private final RestaurantRepository restaurants;

    public AuthService(RestaurantRepository restaurants) {
        this(restaurants, new InMemoryUserRepository());
    }

    @Autowired
    public AuthService(RestaurantRepository restaurants, UserRepository users) {
        this.restaurants = restaurants;
        this.users = users;
        // Fixed IDs keep the demo accounts' identities, orders and restaurant ownership across restarts.
        initialUsers = List.of(
                demoAccount("30000000-0000-0000-0000-000000000002", "customer@example.com", UserRole.CUSTOMER),
                demoAccount("30000000-0000-0000-0000-000000000001", "restaurant@example.com", UserRole.RESTAURANT_STAFF),
                demoAccount("5c1e9a40-7d3b-4f0e-9a55-2b6f0c8d1e73", "courier@example.com", UserRole.COURIER),
                demoAccount("30000000-0000-0000-0000-000000000004", "operator@example.com", UserRole.PLATFORM_OPERATOR));
        initialUsers.forEach(users::insert);
    }

    synchronized Set<String> restoreInitialAccounts() {
        Set<String> ids = initialUsers.stream().map(UserAccount::id).collect(Collectors.toUnmodifiableSet());
        users.deleteAllExcept(ids);
        initialUsers.forEach(users::insert);
        return ids;
    }

    public UserAccount authenticate(String username, String password) {
        return users.findByUsername(normalize(username))
                .filter(account -> password != null && passwords.matches(password, account.passwordHash()))
                .orElse(null);
    }

    private UserAccount demoAccount(String id, String username, UserRole role) {
        return new UserAccount(id, username, passwords.encode(DEMO_PASSWORD), role);
    }

    public UserAccount register(String username, String password, UserRole role,
                                String restaurantName, String restaurantLogo, String menu) {
        String name = restaurantName == null ? normalize(username) + "'s restaurant" : restaurantName.trim();
        if (role == UserRole.RESTAURANT_STAFF && name.isBlank()) {
            throw new IllegalArgumentException("Restaurant name is required");
        }
        UserAccount account = register(username, password, role);
        try {
            if (role == UserRole.RESTAURANT_STAFF) {
                UUID ownerId = UUID.fromString(account.id());
                MontrealServiceArea.Place position = MontrealServiceArea.placeFor(ownerId);
                restaurants.save(new Restaurant(ownerId, ownerId, name, RestaurantStatus.OPEN,
                        position.latitude(), position.longitude(), restaurantLogo, menu));
            }
            return account;
        } catch (RuntimeException exception) {
            users.delete(account);
            throw exception;
        }
    }

    public UserAccount register(String username, String password, UserRole role) {
        String normalizedUsername = normalize(username);
        if (normalizedUsername.isBlank() || password == null || password.isBlank() || role == null) {
            throw new IllegalArgumentException("Username, password, and role are required");
        }
        UserAccount account = new UserAccount(
                UUID.randomUUID().toString(),
                normalizedUsername,
                passwords.encode(password),
                role
        );
        if (!users.insert(account)) {
            throw new IllegalStateException("An account with that username already exists");
        }
        return account;
    }

    private String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase();
    }
}
