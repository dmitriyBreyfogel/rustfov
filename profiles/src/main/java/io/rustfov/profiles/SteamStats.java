package io.rustfov.profiles;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

import java.util.Map;
import java.util.TreeMap;

@Component
class SteamStats {
    private final RestClient client;
    private final String key;

    SteamStats(RestClient.Builder builder, @Value("${STEAM_API_KEY:}") String key) {
        this.client = builder.baseUrl("https://api.steampowered.com")
                .defaultHeader("x-webapi-key", key).build();
        this.key = key;
    }

    /** Отсутствующие показатели не подменяем нулями. */
    Map<String, Double> counters(String id) {
        if (key.isBlank()) {
            return Map.of();
        }
        try {
            JsonNode response = client.get()
                    .uri("/ISteamUserStats/GetUserStatsForGame/v2/?appid=252490&steamid={id}", id)
                    .retrieve().body(JsonNode.class);
            if (response == null) {
                return Map.of();
            }
            Map<String, Double> result = new TreeMap<>();
            for (JsonNode stat : response.path("playerstats").path("stats")) {
                if (stat.path("value").isNumber()) {
                    result.put(stat.path("name").asString(), stat.path("value").asDouble());
                }
            }
            return result;
        } catch (RestClientException ignored) {
            return Map.of();
        }
    }
}
