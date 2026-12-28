package com.simshop.qa.support;

/** Where the app under test runs. The defaults match compose.yaml. */
public final class Config {
    public static final String BASE_URL = env("BASE_URL", "http://localhost:8080");
    public static final String DB_URL = env("DB_URL", "jdbc:postgresql://localhost:5432/simshop");
    public static final String DB_USER = env("DB_USER", "simshop");
    public static final String DB_PASSWORD = env("DB_PASSWORD", "simshop");
    public static final String ADMIN_EMAIL = env("ADMIN_EMAIL", "admin@simshop.test");
    public static final String ADMIN_PASSWORD = env("ADMIN_PASSWORD", "local-admin-password");
    /** Extra browser flags, such as --no-sandbox inside a container. */
    public static final String CHROME_ARGS = env("CHROME_ARGS", "");
    public static final boolean HEADLESS = Boolean.parseBoolean(env("HEADLESS", "true"));

    private Config() {
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
