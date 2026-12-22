package com.household.manager.blink;

import com.household.manager.controller.BlinkController;
import com.household.manager.vision.VisionProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Live video through a real HTTP server standing in for the sidecar. */
class BlinkLiveVideoTest {

    private HttpServer sidecar;
    private BlinkSidecarClient client;
    private final CountDownLatch firstChunkSeen = new CountDownLatch(1);

    @BeforeEach
    void setUp() throws Exception {
        sidecar = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        sidecar.setExecutor(Executors.newCachedThreadPool());
        sidecar.createContext("/cameras/1/live", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write("first".getBytes());
                out.flush();
                try {
                    firstChunkSeen.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
                out.write("second".getBytes());
            }
        });
        respondWith("/cameras/2/live", 409);
        respondWith("/cameras/3/live", 404);
        respondWith("/cameras/4/live", 503);
        sidecar.start();
        VisionProperties properties = new VisionProperties();
        properties.setSidecarBaseUrl("http://127.0.0.1:" + sidecar.getAddress().getPort());
        client = new BlinkSidecarClient(properties, JsonMapper.builder().build());
    }

    private void respondWith(String path, int status) {
        sidecar.createContext(path, exchange -> {
            byte[] body = "{\"detail\":{\"error\":\"besetzt\"}}".getBytes();
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
    }

    @AfterEach
    void tearDown() {
        sidecar.stop(0);
    }

    @Test
    void videoArrivesWhileTheCameraIsStillSending() throws Exception {
        try (InputStream video = client.live("1")) {
            assertThat(new String(video.readNBytes(5))).isEqualTo("first");
            firstChunkSeen.countDown();
            assertThat(new String(video.readAllBytes())).isEqualTo("second");
        }
    }

    @Test
    void controllerCopiesTheVideoUnbuffered() {
        firstChunkSeen.countDown();
        BlinkCameraService cameraService = new BlinkCameraService(client, null, null, null);
        MockHttpServletResponse response = new MockHttpServletResponse();

        new BlinkController(cameraService, null, null).live("1", response);

        assertThat(response.getContentAsByteArray()).isEqualTo("firstsecond".getBytes());
        assertThat(response.getContentType()).isEqualTo("video/mp4");
        assertThat(response.getHeader("X-Accel-Buffering")).isEqualTo("no");
    }

    @Test
    void sidecarErrorsKeepTheirMeaning() {
        assertThatThrownBy(() -> client.live("2")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> client.live("3")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> client.live("4")).isInstanceOf(BlinkException.class)
                .hasMessageContaining("besetzt");
    }

    @Test
    void doorbellStatusOfAnOldSidecarIsUnknown() {
        assertThat(BlinkSidecarClient.parseDoorbellStatus(JsonMapper.builder().build().readTree("{}")).state())
                .isEqualTo("unknown");
    }
}
