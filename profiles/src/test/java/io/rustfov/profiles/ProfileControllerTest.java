package io.rustfov.profiles;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProfileControllerTest {
    @Test
    void cachesPartialProfilesAndRejectsInvalidIds() {
        var community = mock(SteamCommunity.class);
        var stats = mock(SteamStats.class);
        var controller = new ProfileController(community, stats);
        String id = "76561199623553578";
        when(stats.counters(id)).thenReturn(Map.of("deaths", 0.0));

        assertThrows(ResponseStatusException.class, () -> controller.profile("../test"));
        var result = controller.profile(id);
        assertNull(result.progress());
        assertEquals(0.0, result.counters().get("deaths"));
        assertSame(result, controller.profile(id));
        verify(community).identity(id);
    }

    @Test
    void rejectsExternalEntities() {
        String xml = "<!DOCTYPE test SYSTEM 'file:///invalid'><test/>";
        assertThrows(IllegalStateException.class, () -> SteamCommunity.parse(xml.getBytes()));
    }
}
