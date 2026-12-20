package io.rustfov.tracking;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.stream.Collectors;

@Service
class SteamPresence {
    private final RestClient client;

    SteamPresence(RestClient.Builder builder, @Value("${STEAM_API_KEY:}") String key) {
        client = builder.baseUrl("https://api.steampowered.com").defaultHeader("x-webapi-key", key).build();
    }

    /** Steam сообщает лишь о запуске Rust. Подключение к серверу из этого не следует. */
    Map<Long, Player> lookup(List<Long> ids) {
        String joined = ids.stream().map(Object::toString).collect(Collectors.joining(","));
        Map<Long, Player> result = new HashMap<>();
        var response = client.get().uri("/ISteamUser/GetPlayerSummaries/v2/?steamids={ids}", joined)
                .retrieve().body(JsonNode.class);
        if (response != null) {
            for (var entry : response.at("/response/players")) {
                String id = entry.path("steamid").asString("");
                if (id.matches("7656119[0-9]{10}") && entry.path("communityvisibilitystate").asInt(0) == 3) {
                    result.put(Long.parseLong(id), new Player(entry.path("personaname").asString(id),
                            "252490".equals(entry.path("gameid").asString(""))));
                }
            }
        }
        return result;
    }

    /** Перед фиксацией завершения проверяем, что библиотека по-прежнему открыта. */
    boolean visible(long id) {
        try {
            var response = client.get()
                    .uri("/IPlayerService/GetOwnedGames/v1/?steamid={id}&appids_filter[0]=252490", id)
                    .retrieve().body(JsonNode.class);
            return response != null && response.at("/response/games/0/appid").asInt(0) == 252490;
        } catch (RestClientException ignored) {
            return false;
        }
    }

    record Player(String name, Boolean presence) {}
}
