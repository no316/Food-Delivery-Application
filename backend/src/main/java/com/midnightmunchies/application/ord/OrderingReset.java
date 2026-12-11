package com.midnightmunchies.application.ord;

/** Restores the seeded restaurants and menus and removes every order. */
public interface OrderingReset {

    /** Internal operation: invoke only while the application coordinator excludes other commands. */
    void resetToInitialState();
}
