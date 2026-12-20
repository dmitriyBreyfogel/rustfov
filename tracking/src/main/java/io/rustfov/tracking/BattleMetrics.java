package io.rustfov.tracking;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
class BattleMetrics {
    private final RestClient client;
    private final boolean enabled;

    BattleMetrics(RestClient.Builder builder, @Value("${BATTLEMETRICS_TOKEN:}") String token) {
        enabled = !token.isBlank();
        client = builder.baseUrl("https://api.battlemetrics.com")
                .defaultHeader("Authorization", "Bearer " + token).build();
    }

    List<Candidate> search(String name) {
        var response = get("/players?filter[search]={name}&filter[game]=rust&page[size]=20", name);
        List<Candidate> results = new ArrayList<>();
        for (var player : response.path("data")) {
            results.add(new Candidate(player.path("id").asString(), player.at("/attributes/name").asString()));
        }
        return results;
    }

    Player player(long id) {
        var response = get("/players/{id}?include=server", Long.toString(id));
        if (!Long.toString(id).equals(response.at("/data/id").asString(""))) {
            throw unavailable();
        }
        return parse(response);
    }

    /** Скрытые или неполные данные не подтверждают выход игрока. */
    static Player parse(JsonNode response) {
        List<Server> servers = new ArrayList<>();
        for (var item : response.path("included")) {
            if (!"server".equals(item.path("type").asString(""))
                    || !"rust".equals(item.at("/relationships/game/data/id").asString(""))) {
                continue;
            }
            var meta = item.path("meta");
            var online = meta.path("online");
            servers.add(new Server(item.path("id").asString(), item.at("/attributes/name").asString(),
                    online.isBoolean() ? online.asBoolean() : null,
                    meta.path("timePlayed").isNumber() ? meta.path("timePlayed").asLong() : null,
                    meta.path("lastSeen").asString(null)));
        }
        servers.sort(Comparator.comparing(Server::lastSeen, Comparator.nullsLast(Comparator.reverseOrder())));
        return new Player(response.at("/data/id").asString(), response.at("/data/attributes/name").asString(),
                servers, Instant.now());
    }

    private JsonNode get(String path, String value) {
        if (!enabled) {
            throw unavailable();
        }
        try {
            JsonNode response = client.get().uri(path, value).retrieve().body(JsonNode.class);
            if (response == null || !response.has("data")) {
                throw unavailable();
            }
            return response;
        } catch (RestClientException ignored) {
            throw unavailable();
        }
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    }

    record Candidate(String id, String name) {}
    record Server(String id, String name, Boolean online, Long seconds, String lastSeen) {}

    record Player(String id, String name, List<Server> servers, Instant observedAt) {
        Boolean presence() {
            if (servers.stream().anyMatch(server -> Boolean.TRUE.equals(server.online()))) {
                return true;
            }
            if (servers.isEmpty() || servers.stream().anyMatch(server -> server.online() == null)) {
                return null;
            }
            return false;
        }
    }
}
