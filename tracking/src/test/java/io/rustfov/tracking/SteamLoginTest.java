package io.rustfov.tracking;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

class SteamLoginTest {
    @Test
    void rejectsForgedAndReplayedCallbacks() {
        var login = new SteamLogin("http://localhost:5173", RestClient.builder());
        var session = new MockHttpSession();
        var request = new MockHttpServletRequest();
        login.login(session);
        assertThrows(ResponseStatusException.class, () -> login.callback(request, session));
        assertNull(session.getAttribute("callback"));
        assertThrows(ResponseStatusException.class, () -> login.callback(request, session));
        assertNull(login.account(session).id());
    }
}
