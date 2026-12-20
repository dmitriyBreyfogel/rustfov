package io.rustfov.profiles;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProfileControllerTest {
    private final SteamCommunity community = mock(SteamCommunity.class);
    private final SteamStats stats = mock(SteamStats.class);
    private final ProfileController controller = new ProfileController(community, stats);
    private final String id = "76561199623553578";

    @Test
    void cachesPartialProfilesAndRejectsInvalidIds() {
        when(community.identity(id)).thenReturn(new SteamCommunity.Identity(id, "Игрок", "", true, false));
        when(stats.counters(id)).thenReturn(Map.of("deaths", 0.0));
        assertThrows(ResponseStatusException.class, () -> controller.profile("../test"));
        var result = controller.profile(id);
        assertEquals(0.0, result.counters().get("deaths"));
        assertSame(result, controller.profile(id));
        assertEquals(id, controller.search("игр").getFirst().id());
        verify(community).identity(id);
    }

    @Test
    void skipsPrivateGameData() {
        when(community.identity(id)).thenReturn(new SteamCommunity.Identity(id, "Player", "", false, false));
        assertTrue(controller.profile(id).counters().isEmpty());
        verifyNoInteractions(stats);
        verify(community, never()).progress(id);
    }
}
