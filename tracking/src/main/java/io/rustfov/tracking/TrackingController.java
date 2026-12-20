package io.rustfov.tracking;

import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@EnableScheduling
@RequestMapping("/api/v1")
class TrackingController {
    private final WatchStore store;
    private final BattleMetrics metrics;

    TrackingController(WatchStore store, BattleMetrics metrics) {
        this.store = store;
        this.metrics = metrics;
    }

    @GetMapping("/players")
    List<BattleMetrics.Candidate> search(@RequestParam String name) {
        if (name.isBlank() || name.length() > 64) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        return metrics.search(name.trim());
    }

    @GetMapping("/players/{id}")
    BattleMetrics.Player player(@PathVariable long id) {
        return metrics.player(id);
    }

    @GetMapping("/watches")
    List<WatchStore.Watch> watches(HttpSession session) {
        return store.list(owner(session));
    }

    @PutMapping("/watches/{id}")
    void subscribe(HttpSession session, @PathVariable long id) {
        String user = owner(session);
        if (id <= 0 || metrics.player(id).presence() == null) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY);
        }
        store.subscribe(user, id);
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
        for (long id : store.players()) {
            try {
                store.record(id, metrics.player(id));
            } catch (ResponseStatusException ignored) {
                // Недоступность источника не меняет последний подтверждённый статус.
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
