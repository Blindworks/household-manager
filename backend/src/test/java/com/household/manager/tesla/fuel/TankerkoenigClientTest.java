package com.household.manager.tesla.fuel;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TankerkoenigClientTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void parsesStationsAndMissingPrices() throws Exception {
        var root = mapper.readTree("""
                {"ok":true,"status":"ok","stations":[
                 {"name":"ARAL","brand":"ARAL","dist":1.2,"price":1.739,"isOpen":true},
                 {"name":"JET","brand":"JET","dist":2.0,"price":false,"isOpen":false},
                 {"name":"Shell","brand":"Shell","dist":2.5,"price":null,"isOpen":true}]}""");
        var stations = TankerkoenigClient.parse(root);
        assertThat(stations).hasSize(3);
        assertThat(stations.get(0).price()).isEqualTo(1.739);
        assertThat(stations.get(0).open()).isTrue();
        assertThat(stations.get(1).price()).isNull();
        assertThat(stations.get(2).price()).isNull();
    }

    @Test
    void rejectsAnErrorAnswer() {
        var root = mapper.readTree("{\"ok\":false,\"message\":\"apikey nicht gefunden\"}");
        assertThatThrownBy(() -> TankerkoenigClient.parse(root))
                .isInstanceOf(IOException.class).hasMessageContaining("apikey");
    }
}
