package com.matebank.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class UnsplashClientTest {
    @Test
    void buildsUtf8SearchRequestWithFixedPageSizeAndPrivateHeaders() {
        var request = UnsplashClient.searchRequest("test-key", "海岸 & forest", 2);
        assertEquals("GET", request.method());
        assertEquals("https://api.unsplash.com/search/photos?query=%E6%B5%B7%E5%B2%B8+%26+forest&page=2&per_page=12",
                request.uri().toString());
        assertEquals("Client-ID test-key", request.headers().firstValue("Authorization").orElseThrow());
        assertEquals("v1", request.headers().firstValue("Accept-Version").orElseThrow());
        assertEquals(Duration.ofSeconds(10), request.timeout().orElseThrow());
    }
}
