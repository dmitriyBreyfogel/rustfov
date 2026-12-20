package io.rustfov.profiles;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

@RestController
class ProfileController {
    private final SteamCommunity community;
    private final SteamStats stats;
    private final Cache<String, Profile> profiles = Caffeine.newBuilder()
            .maximumSize(1000).expireAfterWrite(Duration.ofMinutes(5)).build();

    ProfileController(SteamCommunity community, SteamStats stats) {
        this.community = community;
        this.stats = stats;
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
        return new Profile(community.identity(id), community.progress(id), stats.counters(id), Instant.now());
    }

    record Profile(SteamCommunity.Identity identity, SteamCommunity.Progress progress,
                   Map<String, Double> counters, Instant observedAt) {}
}
