package io.rustfov.tracking;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

class SteamLoginTest {
    @Test
    void verifiesClaimWithSteamBeforeIssuingSession() {
        var builder = RestClient.builder();
        var provider = MockRestServiceServer.bindTo(builder).build();
        provider.expect(requestTo("https://steamcommunity.com/openid/login"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andRespond(withSuccess("is_valid:true\n", MediaType.TEXT_PLAIN));
        var login = new SteamLogin("http://localhost:5173", builder);
        var session = new MockHttpSession();
        var request = new MockHttpServletRequest();
        request.setSession(session);
        String previousId = session.getId();
        login.login(session);
        String callback = (String) session.getAttribute("callback");
        String id = "76561198000000001";
        String identity = "https://steamcommunity.com/openid/id/" + id;
        request.addParameter("state", callback.split("state=")[1]);
        request.addParameter("openid.ns", "http://specs.openid.net/auth/2.0");
        request.addParameter("openid.mode", "id_res");
        request.addParameter("openid.op_endpoint", "https://steamcommunity.com/openid/login");
        request.addParameter("openid.identity", identity);
        request.addParameter("openid.claimed_id", identity);
        request.addParameter("openid.return_to", callback);
        request.addParameter("openid.signed", "op_endpoint,claimed_id,identity,return_to,response_nonce,assoc_handle");
        login.callback(request, session);
        provider.verify();
        assertNotEquals(previousId, session.getId());
        assertEquals(id, login.account(session).id());
        assertNotNull(login.account(session).csrf());
    }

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
