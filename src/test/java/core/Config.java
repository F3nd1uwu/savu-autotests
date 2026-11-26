package core;

public record Config(String url, String browser, int timeout, boolean headed, int slowMoMs,
                     String username, String password) {
    public static Config load() {
        String username = env("TEST_USER", "");
        String password = env("TEST_PASSWORD", "");
        int slowMoMs = Integer.parseInt(env("SLOW_MO_MS", "0"));
        if (slowMoMs < 0) {
            throw new IllegalArgumentException("SLOW_MO_MS must be non-negative");
        }
        return new Config(env("BASE_URL", "https://savuglass.com"), env("BROWSER", "chromium"),
                Integer.parseInt(env("TIMEOUT_MS", "12000")), Boolean.parseBoolean(env("HEADED", "false")),
                slowMoMs, username, password);
    }

    private static String env(String key, String fallback) {
        return System.getenv().getOrDefault(key, fallback);
    }

    @Override public String toString() {
        return "Config[browser=" + browser + ", timeout=" + timeout + ", headed=" + headed
                + ", slowMoMs=" + slowMoMs + "]";
    }
}
