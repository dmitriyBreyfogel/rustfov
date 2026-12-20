package io.rustfov.tracking;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.*;

class SteamMonitoringTest {
    private final WatchStore store = mock(WatchStore.class);
    private final SteamPresence steam = mock(SteamPresence.class);
    private final TrackingController controller = new TrackingController(store, steam);
    private final long id = 76561198000000001L;

    @Test
    void skipsExitWhenLibraryIsHidden() {
        when(store.players()).thenReturn(List.of(id));
        when(store.wasPlaying(id)).thenReturn(true);
        var player = new SteamPresence.Player("Player", false);
        when(steam.lookup(List.of(id))).thenReturn(Map.of(id, player));
        when(steam.visible(id)).thenReturn(false, true);

        controller.poll();
        verify(store).unavailable(id);
        verify(store, never()).record(id, player);
        controller.poll();
        verify(store).record(id, player);
    }

    @Test
    void ignoresNetworkFailures() {
        when(store.players()).thenReturn(List.of(id));
        when(steam.lookup(List.of(id))).thenThrow(new RestClientException("timeout"));
        controller.poll();
        verify(store).unavailable(id);
        verify(store, never()).record(anyLong(), any());
    }

    @Test
    void recordsInitialPresenceForAuthenticatedOwner() {
        var session = new MockHttpSession();
        session.setAttribute("user", "76561198000000002");
        var player = new SteamPresence.Player("Player", true);
        when(steam.lookup(List.of(id))).thenReturn(Map.of(id, player));
        controller.subscribe(session, id);
        verify(store).subscribe("76561198000000002", id);
        verify(store).record(id, player);
    }
}
