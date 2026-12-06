package com.matebank.service;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import com.matebank.integration.UnsplashClient;

class PhotoDownloadTest {
    private static final String TRACKING = "https://api.unsplash.com/photos/abc/download?ixid=original%2Bvalue";
    private static final String FULL = "https://images.unsplash.com/photo?ixid=original";
    private static final String METADATA = """
            {"links":{"download_location":"%s"},"urls":{"full":"%s"}}
            """.formatted(TRACKING, FULL);

    @Test
    void returnsJpegAndPngBytesUsingMatchingAttachmentNames() throws Exception {
        for (String format : List.of("jpg", "png")) {
            String mime = format.equals("jpg") ? "image/jpeg" : "image/png";
            var encoded = new ByteArrayOutputStream();
            assertTrue(ImageIO.write(new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB), format, encoded));
            byte[] bytes = encoded.toByteArray();
            var upstream = new Upstream();
            upstream.image = new UnsplashClient.MediaResponse(200, mime, bytes);
            var file = new PhotoService(upstream, () -> "test-key").download("abc");
            assertEquals("matebank-abc." + format, file.filename());
            assertEquals(mime, file.mime());
            assertArrayEquals(bytes, file.bytes());
            assertEquals(List.of("metadata", "track", "file"), upstream.calls);
        }
    }

    @Test
    void validatesIdAndKeyBeforeCallingUpstream() {
        var upstream = new Upstream();
        var service = new PhotoService(upstream, () -> "");
        assertError(service, "../image", 400, "INVALID_INPUT");
        assertError(service, "abc", 503, "MODULE_UNAVAILABLE");
        assertTrue(upstream.calls.isEmpty());
    }

    @Test
    void mapsUpstreamErrorsAndStopsOnTrackingFailure() {
        var upstream = new Upstream();
        var service = new PhotoService(upstream, () -> "test-key");
        upstream.metadataStatus = 404;
        assertError(service, "abc", 404, "PHOTO_NOT_FOUND");
        upstream.metadataStatus = 401;
        assertError(service, "abc", 502, "UPSTREAM_ERROR");
        upstream.metadataStatus = 403;
        assertError(service, "abc", 502, "UPSTREAM_ERROR");
        upstream.metadataStatus = 200;
        upstream.trackingStatus = 429;
        assertError(service, "abc", 503, "UPSTREAM_RATE_LIMIT");
        assertFalse(upstream.calls.contains("file"));
    }

    @Test
    void rejectsBadMetadataBeforeTrackingAndRejectsWrongImageBytes() {
        var upstream = new Upstream();
        var service = new PhotoService(upstream, () -> "test-key");
        upstream.metadata = METADATA.replace(FULL, "https://outside.invalid/image");
        assertError(service, "abc", 502, "UPSTREAM_ERROR");
        assertEquals(List.of("metadata"), upstream.calls);
        upstream.metadata = METADATA;
        upstream.image = new UnsplashClient.MediaResponse(200, "image/png", new byte[]{1, 2});
        assertError(service, "abc", 502, "UPSTREAM_ERROR");
    }

    @Test
    void mapsTimeoutAndInterruptedMediaTransfer() {
        var upstream = new Upstream();
        var service = new PhotoService(upstream, () -> "test-key");
        upstream.imageFailure = new HttpTimeoutException("simulated image timeout");
        assertError(service, "abc", 504, "UPSTREAM_TIMEOUT");
        upstream.imageFailure = new IOException("simulated truncated transfer");
        assertError(service, "abc", 502, "UPSTREAM_ERROR");
    }

    private static void assertError(PhotoService service, String id, int status, String code) {
        var error = assertThrows(PhotoService.PhotoException.class, () -> service.download(id));
        assertEquals(status, error.status());
        assertEquals(code, error.code());
    }

    private static final class Upstream extends UnsplashClient {
        private final List<String> calls = new ArrayList<>();
        private int metadataStatus = 200;
        private String metadata = METADATA;
        private int trackingStatus = 200;
        private MediaResponse image;
        private IOException imageFailure;

        @Override
        public SearchResponse photo(String accessKey, String id) {
            assertEquals("test-key", accessKey);
            assertEquals("abc", id);
            calls.add("metadata");
            return new SearchResponse(metadataStatus, metadata);
        }

        @Override
        public int trackDownload(String accessKey, URI location) {
            assertEquals("test-key", accessKey);
            assertEquals(TRACKING, location.toString());
            calls.add("track");
            return trackingStatus;
        }

        @Override
        public MediaResponse downloadImage(URI location) throws IOException {
            assertEquals(FULL, location.toString());
            calls.add("file");
            if (imageFailure != null) {
                throw imageFailure;
            }
            return image;
        }
    }
}

