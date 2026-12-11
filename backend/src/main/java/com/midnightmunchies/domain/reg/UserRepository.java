package com.midnightmunchies.domain.reg;

import java.util.Optional;
import java.util.Set;

public interface UserRepository {

    Optional<UserAccount> findByUsername(String username);

    /** Returns false, changing nothing, when the username is already taken. */
    boolean insert(UserAccount account);

    void delete(UserAccount account);

    /** Removes every account whose ID is not listed. */
    void deleteAllExcept(Set<String> ids);
}
