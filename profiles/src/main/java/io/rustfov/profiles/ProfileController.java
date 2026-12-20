package io.rustfov.profiles;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
class ProfileController {
    private final SteamCommunity community;
    private final SteamStats stats;
    private final Cache<String, Profile> profiles = Caffeine.newBuilder()
            .maximumSize(1000).expireAfterWrite(Duration.ofMinutes(5)).build();
    private final Cache<String, Candidate> directory = Caffeine.newBuilder()
            .maximumSize(5000).expireAfterWrite(Duration.ofHours(24)).build();

    ProfileController(SteamCommunity community, SteamStats stats) {
        this.community = community;
        this.stats = stats;
    }

    /** Steam разрешает персональные URL, произвольные ники ищем среди известных профилей. */
    @GetMapping("/api/v1/steam")
    List<Candidate> search(@RequestParam String name) {
        String query = name.trim().toLowerCase(Locale.ROOT);
        if (query.isBlank() || query.length() > 64) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        Map<String, Candidate> matches = new LinkedHashMap<>();
        directory.asMap().values().stream()
                .filter(item -> item.name().toLowerCase(Locale.ROOT).contains(query))
                .limit(20).forEach(item -> matches.put(item.id(), item));
        if (query.matches("[a-z0-9_-]{2,32}")) {
            try {
                String id = community.resolve(query);
                if (id.matches("7656119[0-9]{10}")) {
                    var identity = profile(id).identity();
                    matches.put(id, new Candidate(id, identity.name()));
                }
            } catch (RestClientException | IllegalStateException ignored) {
                if (matches.isEmpty()) {
                    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
                }
            }
        }
        return List.copyOf(matches.values());
    }

    @GetMapping("/api/v1/steam/{id}")
    Profile profile(@PathVariable String id) {
        if (!id.matches("7656119[0-9]{10}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        try {
            return profiles.get(id, this::load);
        } catch (RestClientException | IllegalStateException ignored) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        }
    }

    private Profile load(String id) {
        var identity = community.identity(id);
        directory.put(id, new Candidate(id, identity.name()));
        return new Profile(identity, identity.visible() ? community.progress(id) : null, community.bans(id),
                identity.visible() ? stats.counters(id) : Map.of(), Instant.now());
    }

    record Candidate(String id, String name) {}
    record Profile(SteamCommunity.Identity identity, SteamCommunity.Progress progress, SteamCommunity.Bans bans,
                   Map<String, Double> counters, Instant observedAt) {}
}
