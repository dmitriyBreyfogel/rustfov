package io.rustfov.tracking;

import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@EnableScheduling
@RequestMapping("/api/v1")
class TrackingController {
    private final WatchStore store;
    private final SteamPresence steam;

    TrackingController(WatchStore store, SteamPresence steam) {
        this.store = store;
        this.steam = steam;
    }

    @GetMapping("/watches")
    List<WatchStore.Watch> watches(HttpSession session) {
        return store.list(owner(session));
    }

    @PutMapping("/watches/{id}")
    void subscribe(HttpSession session, @PathVariable long id) {
        String user = owner(session);
        if (!Long.toString(id).matches("7656119[0-9]{10}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        try {
            var player = steam.lookup(List.of(id)).get(id);
            if (player == null || (!player.presence() && !steam.visible(id))) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT);
            }
            store.subscribe(user, id);
            store.record(id, player);
        } catch (RestClientException ignored) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        }
    }

    @DeleteMapping("/watches/{id}")
    void unsubscribe(HttpSession session, @PathVariable long id) {
        store.unsubscribe(owner(session), id);
    }

    @GetMapping("/notifications")
    List<WatchStore.Notice> inbox(HttpSession session) {
        return store.inbox(owner(session));
    }

    @PostMapping("/notifications/seen")
    void seen(HttpSession session, @RequestParam long through) {
        store.markSeen(owner(session), through);
    }

    @Scheduled(fixedDelayString = "${POLL_INTERVAL:PT2M}")
    void poll() {
        var ids = store.players();
        for (int i = 0; i < ids.size(); i += 100) {
            var batch = ids.subList(i, Math.min(i + 100, ids.size()));
            try {
                var players = steam.lookup(batch);
                for (long id : batch) {
                    var player = players.get(id);
                    if (player != null && (player.presence() || !store.wasPlaying(id) || steam.visible(id))) {
                        store.record(id, player);
                    } else {
                        store.unavailable(id);
                    }
                }
            } catch (RestClientException ignored) {
                // Не создаём уведомлений при сетевой ошибке.
                batch.forEach(store::unavailable);
            }
        }
    }

    private String owner(HttpSession session) {
        if (session.getAttribute("user") instanceof String id) {
            return id;
        }
        throw SteamLogin.unauthorized();
    }
}
