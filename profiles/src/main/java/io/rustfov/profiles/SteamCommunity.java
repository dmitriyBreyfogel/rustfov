package io.rustfov.profiles;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

@Component
class SteamCommunity {
    private final RestClient client;

    SteamCommunity(RestClient.Builder builder, @Value("${STEAM_API_KEY:}") String key) {
        client = builder.baseUrl("https://api.steampowered.com")
                .defaultHeader("x-webapi-key", key).build();
    }

    Identity identity(String id) {
        JsonNode profile = get("/ISteamUser/GetPlayerSummaries/v2/?steamids={id}", id).at("/response/players/0");
        if (!id.equals(profile.path("steamid").asString(""))) {
            throw new IllegalStateException("Steam не подтвердил профиль");
        }
        boolean visible = profile.path("communityvisibilitystate").asInt(0) == 3;
        return new Identity(id, profile.path("personaname").asString("Steam"),
                profile.path("avatarfull").asString(""), visible,
                visible && "252490".equals(profile.path("gameid").asString("")));
    }

    String resolve(String vanity) {
        return get("/ISteamUser/ResolveVanityURL/v1/?vanityurl={id}", vanity)
                .at("/response/steamid").asString("");
    }

    Progress progress(String id) {
        JsonNode games = optional("/IPlayerService/GetOwnedGames/v1/?steamid={id}&appids_filter[0]=252490", id);
        JsonNode rust = games.at("/response/games/0");
        boolean found = rust.path("appid").asInt(0) == 252490;
        var entries = optional("/ISteamUserStats/GetPlayerAchievements/v1/?appid=252490&l=russian&steamid={id}", id)
                .at("/playerstats/achievements");
        List<String> unlocked = new ArrayList<>();
        for (var entry : entries) {
            if (entry.path("achieved").asInt(0) == 1) {
                unlocked.add(entry.path("name").asString(entry.path("apiname").asString("")));
            }
        }
        return new Progress(found ? integer(rust, "playtime_forever") : null,
                found ? integer(rust, "playtime_2weeks") : null, unlocked, entries.size());
    }

    Bans bans(String id) {
        var bans = optional("/ISteamUser/GetPlayerBans/v1/?steamids={id}", id).at("/players/0");
        return new Bans(integer(bans, "NumberOfVACBans"), integer(bans, "NumberOfGameBans"));
    }

    private Integer integer(JsonNode node, String field) {
        return node.path(field).isNumber() ? node.path(field).asInt() : null;
    }

    private JsonNode optional(String path, String id) {
        try {
            return get(path, id);
        } catch (RestClientException | IllegalStateException ignored) {
            return tools.jackson.databind.node.MissingNode.getInstance();
        }
    }

    private JsonNode get(String path, String id) {
        var body = client.get().uri(path, id).retrieve().body(JsonNode.class);
        if (body == null) {
            throw new IllegalStateException("Пустой ответ Steam");
        }
        return body;
    }

    record Identity(String id, String name, String avatar, boolean visible, boolean rust) {}
    record Progress(Integer minutes, Integer recentMinutes, List<String> unlocked, int total) {}
    record Bans(Integer vac, Integer games) {}
}
