package com.matebank.service;

import static org.junit.jupiter.api.Assertions.*;

import java.net.http.HttpTimeoutException;
import java.util.Collections;

import org.junit.jupiter.api.Test;
import com.matebank.integration.UnsplashClient;

class PhotoServiceTest {
    private static final String PHOTO = """
            {"id":"abc","urls":{"regular":"https://images.unsplash.com/photo-abc?ixid=keep"},
             "links":{"html":"https://unsplash.com/photos/abc"},"alt_description":null,
             "user":{"name":"陈 <摄影师>","links":{"html":"http://unsplash.com/@chen"}}}
            """;

    @Test
    void mapsFieldsAndPreservesQueryAndPreviewUrl() throws Exception {
        var service = new PhotoService(new UnsplashClient() {
            @Override
            public SearchResponse search(String key, String query, int page) {
                assertEquals("test-key", key);
                assertEquals("海岸 & forest", query);
                assertEquals(2, page);
                return new SearchResponse(200, body(3, 13));
            }
        }, () -> "test-key");
        var page = service.search("海岸 & forest", 2);
        assertEquals(12, page.items().size());
        assertTrue(page.hasMore());
        assertEquals(3, page.nextPage());
        assertEquals(new PhotoService.Photo("abc", "https://images.unsplash.com/photo-abc?ixid=keep",
                "https://unsplash.com/photos/abc", "Unsplash 图片", "陈 <摄影师>",
                "https://unsplash.com/@chen"), page.items().get(0));
    }

    @Test
    void returnsNullNextPageOnLastPageAndEmptyResults() throws Exception {
        var last = withResponse(200, body(2, 1)).search("nature", 2);
        assertFalse(last.hasMore());
        assertNull(last.nextPage());
        var empty = withResponse(200, body(8, 0)).search("nature", 1);
        assertTrue(empty.items().isEmpty());
        assertFalse(empty.hasMore());
        assertNull(empty.nextPage());
    }

    @Test
    void missingKeyStopsBeforeUpstream() {
        var service = new PhotoService(new UnsplashClient() {
            @Override
            public SearchResponse search(String key, String query, int page) {
                throw new AssertionError("Unexpected upstream call");
            }
        }, () -> " ");
        assertError(service, 503, "MODULE_UNAVAILABLE");
    }

    @Test
    void mapsAuthenticationAndRateLimitFailures() {
        assertError(withResponse(401, "{}"), 502, "UPSTREAM_ERROR");
        assertError(withResponse(403, "{}"), 502, "UPSTREAM_ERROR");
        assertError(withResponse(429, "{}"), 503, "UPSTREAM_RATE_LIMIT");
        assertError(withResponse(500, "{}"), 502, "UPSTREAM_ERROR");
    }

    @Test
    void mapsMalformedJsonAndUnexpectedUrls() {
        assertError(withResponse(200, "{broken"), 502, "UPSTREAM_ERROR");
        assertError(withResponse(200, "{\"total_pages\":1,\"results\":{}}"), 502, "UPSTREAM_ERROR");
        assertError(withResponse(200, body(1, 1).replace("https://unsplash.com", "https://example.org")),
                502, "UPSTREAM_ERROR");
    }

    @Test
    void mapsTimeout() {
        var service = new PhotoService(new UnsplashClient() {
            @Override
            public SearchResponse search(String key, String query, int page) throws HttpTimeoutException {
                throw new HttpTimeoutException("test timeout");
            }
        }, () -> "test-key");
        assertError(service, 504, "UPSTREAM_TIMEOUT");
    }

    private static PhotoService withResponse(int status, String body) {
        return new PhotoService(new UnsplashClient() {
            @Override
            public SearchResponse search(String key, String query, int page) {
                return new SearchResponse(status, body);
            }
        }, () -> "test-key");
    }

    private static String body(int pages, int count) {
        return "{\"total_pages\":" + pages + ",\"results\":["
                + String.join(",", Collections.nCopies(count, PHOTO)) + "]}";
    }

    private static void assertError(PhotoService service, int status, String code) {
        var error = assertThrows(PhotoService.PhotoException.class, () -> service.search("nature", 1));
        assertEquals(status, error.status());
        assertEquals(code, error.code());
    }
}
