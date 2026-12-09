package com.household.manager.tesla.navigation;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PhotonGeocodingClientTest {

    private final ObjectMapper mapper = new JsonMapper();

    @Test
    void parsesAddressesPoisAndCitiesAndDropsBrokenOrDuplicateFeatures() throws Exception {
        String json = """
                {"type":"FeatureCollection","features":[
                  {"geometry":{"type":"Point","coordinates":[8.7361,50.1872]},
                   "properties":{"osm_key":"place","street":"Frankfurter Straße","housenumber":"5",
                     "postcode":"61118","city":"Bad Vilbel","country":"Deutschland"}},
                  {"geometry":{"type":"Point","coordinates":[8.7400,50.1800]},
                   "properties":{"name":"ALDI SÜD","street":"Friedberger Straße","housenumber":"12",
                     "postcode":"61118","city":"Bad Vilbel","country":"Deutschland"}},
                  {"geometry":{"type":"Point","coordinates":[8.7389,50.1781]},
                   "properties":{"name":"Bad Vilbel","postcode":"61118","country":"Deutschland"}},
                  {"geometry":{"type":"Point","coordinates":[8.7361,50.1872]},
                   "properties":{"street":"Frankfurter Straße","housenumber":"5",
                     "postcode":"61118","city":"Bad Vilbel","country":"Deutschland"}},
                  {"geometry":{"type":"Point","coordinates":[]},"properties":{"name":"Ohne Ort"}},
                  {"geometry":{"type":"Point","coordinates":[2.35,48.85]},
                   "properties":{"name":"Paris","country":"Frankreich"}}
                ]}""";

        List<AddressSuggestion> result = PhotonGeocodingClient.parse(mapper.readTree(json));

        assertThat(result).extracting(AddressSuggestion::label).containsExactly(
                "Frankfurter Straße 5, 61118 Bad Vilbel",
                "ALDI SÜD, Friedberger Straße 12, 61118 Bad Vilbel",
                "Bad Vilbel, 61118",
                "Paris, Frankreich");
        assertThat(result.get(0).latitude()).isEqualTo(50.1872);
        assertThat(result.get(0).longitude()).isEqualTo(8.7361);
    }

    @Test
    void buildsUriWithEncodedQueryAndOptionalBias() {
        PhotonGeocodingClient client = new PhotonGeocodingClient(mapper, "https://photon.test/api/", 1000);

        assertThat(client.buildUri("Hauptstraße 1", 50.1, 8.7).toString())
                .isEqualTo("https://photon.test/api/?q=Hauptstra%C3%9Fe+1&lang=de&limit=6&lat=50.1000&lon=8.7000");
        assertThat(client.buildUri("Berlin", null, null).toString())
                .isEqualTo("https://photon.test/api/?q=Berlin&lang=de&limit=6");
    }

    @Test
    void reverseUriSitsNextToTheSearchEndpoint() {
        PhotonGeocodingClient client = new PhotonGeocodingClient(mapper, "https://photon.test/api/", 1000);

        assertThat(client.buildReverseUri(50.18721, 8.73612).toString())
                .isEqualTo("https://photon.test/reverse?lat=50.18721&lon=8.73612&lang=de&limit=1");
    }
}
