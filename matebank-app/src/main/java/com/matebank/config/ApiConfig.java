package com.matebank.config;

public final class ApiConfig {
    private ApiConfig() {
    }

    public static String unsplashAccessKey() {
        return System.getenv("UNSPLASH_ACCESS_KEY");
    }
}
