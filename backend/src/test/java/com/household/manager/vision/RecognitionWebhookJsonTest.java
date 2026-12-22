package com.household.manager.vision;

import com.household.manager.dto.VisionDtos;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class RecognitionWebhookJsonTest {

    private final JsonMapper mapper = JsonMapper.builderWithJackson2Defaults().build();

    @Test
    void readsTheRecordingTimeInTheFormatOfTheSidecar() {
        var webhook = mapper.readValue("""
                {"persons": [], "unknownFaces": 1,
                 "recordedAt": "2026-12-21T23:14:08+00:00"}""", VisionDtos.RecognitionWebhook.class);

        assertThat(webhook.recordedAt()).isEqualTo(Instant.parse("2026-12-21T23:14:08Z"));
    }
}
