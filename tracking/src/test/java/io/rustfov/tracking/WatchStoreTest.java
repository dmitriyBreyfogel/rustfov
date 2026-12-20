package io.rustfov.tracking;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "RUSTFOV_TEST_DATABASE", matches = "true")
@Transactional
class WatchStoreTest {
    @Autowired
    private WatchStore store;

    @Test
    void publishesOnlyTransitionsForCurrentSubscribers() {
        String first = "76561190000000001";
        String second = "76561190000000002";
        store.subscribe(first, 42);
        store.subscribe(first, 42);
        store.subscribe(second, 42);
        assertEquals(1, store.list(first).size());
        store.record(42, player("false"));
        assertTrue(store.inbox(first).isEmpty());
        store.record(42, player("true"));
        store.record(42, player("true"));
        store.record(42, player("null"));
        assertEquals(1, store.inbox(first).size());
        assertTrue(store.list(first).getFirst().online());
        store.markSeen(first, Long.MAX_VALUE);
        assertTrue(store.inbox(first).getFirst().seen());
        assertFalse(store.inbox(second).getFirst().seen());
        store.unsubscribe(second, 42);
        store.record(42, player("false"));
        assertEquals(2, store.inbox(first).size());
        assertEquals(1, store.inbox(second).size());
        assertFalse(store.inbox(first).getFirst().online());
    }

    private BattleMetrics.Player player(String online) {
        return BattleMetrics.parse(new ObjectMapper().readTree("""
                {"data":{"id":"42","attributes":{"name":"test"}},"included":[
                  {"id":"1","type":"server","attributes":{"name":"EU"},
                   "relationships":{"game":{"data":{"id":"rust"}}},"meta":{"online":%s}}]}
                """.formatted(online)));
    }
}
