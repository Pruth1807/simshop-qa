package com.simshop;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Turns the postgresql://user:password@host/db address that hosting providers give out into Spring settings. */
final class DatabaseUrl {
    private DatabaseUrl() {
    }

    static Map<String, String> toSpringProperties(String url) {
        URI uri = URI.create(url.strip());
        String[] login = uri.getRawUserInfo() == null ? new String[0] : uri.getRawUserInfo().split(":", 2);
        if (login.length != 2 || uri.getHost() == null) {
            // The address holds a password, so it is never repeated in the message.
            throw new IllegalArgumentException("DATABASE_URL must look like postgresql://user:password@host/database");
        }
        // Migrations take a session lock, which Neon's pooled address does not support. Its direct address does.
        String host = uri.getHost().replace("-pooler.", ".");
        String port = uri.getPort() == -1 ? "" : ":" + uri.getPort();
        String query = uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery()
                .replace("channel_binding=", "channelBinding=");
        return Map.of(
                "spring.datasource.url", "jdbc:postgresql://" + host + port + uri.getRawPath() + query,
                "spring.datasource.username", decode(login[0]),
                "spring.datasource.password", decode(login[1]));
    }

    private static String decode(String value) {
        // URLDecoder reads + as a space, which is wrong for this part of an address.
        return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
    }
}
