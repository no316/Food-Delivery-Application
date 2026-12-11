package com.midnightmunchies.technicalservices.postgres;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/**
 * Accepts either a JDBC URL or the postgres:// connection string that hosts such as Supabase,
 * Neon and Render show, and separates the credentials from it.
 */
record DatabaseSettings(String jdbcUrl, String username, String password) {

    static DatabaseSettings from(String url, String username, String password) {
        String value = url.strip();
        if (value.startsWith("jdbc:")) {
            return new DatabaseSettings(value, blankToNull(username), blankToNull(password));
        }
        if (!value.startsWith("postgres://") && !value.startsWith("postgresql://")) {
            throw new IllegalArgumentException(
                    "DATABASE_URL must start with jdbc:postgresql://, postgres:// or postgresql://");
        }
        URI uri = URI.create(value);
        String user = blankToNull(username);
        String secret = blankToNull(password);
        if (uri.getRawUserInfo() != null) {
            String[] parts = uri.getRawUserInfo().split(":", 2);
            if (user == null) user = decode(parts[0]);
            if (secret == null && parts.length > 1) secret = decode(parts[1]);
        }
        String port = uri.getPort() == -1 ? "" : ":" + uri.getPort();
        String query = uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery();
        return new DatabaseSettings("jdbc:postgresql://" + uri.getHost() + port + uri.getRawPath() + query, user, secret);
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
