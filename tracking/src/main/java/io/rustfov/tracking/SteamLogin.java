package io.rustfov.tracking;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@RestController
class SteamLogin {
    private static final String PROVIDER = "https://steamcommunity.com/openid/login";
    private static final String NAMESPACE = "http://specs.openid.net/auth/2.0";
    private static final String SELECT = NAMESPACE + "/identifier_select";
    private final String origin;
    private final RestClient client;

    SteamLogin(@Value("${PUBLIC_ORIGIN:http://localhost:5173}") String origin, RestClient.Builder builder) {
        if (!origin.matches("https://[a-zA-Z0-9.-]+(:[0-9]+)?|http://localhost:[0-9]+")) {
            throw new IllegalArgumentException("Для публичного адреса требуется HTTPS");
        }
        this.origin = origin;
        this.client = builder.build();
    }

    @GetMapping("/api/v1/auth/login")
    ResponseEntity<Void> login(HttpSession session) {
        String callback = origin + "/api/v1/auth/callback?state=" + UUID.randomUUID();
        session.setAttribute("callback", callback);
        session.setAttribute("expires", Instant.now().plusSeconds(600));
        URI redirect = UriComponentsBuilder.fromUriString(PROVIDER)
                .queryParam("openid.ns", NAMESPACE)
                .queryParam("openid.mode", "checkid_setup")
                .queryParam("openid.return_to", callback)
                .queryParam("openid.realm", origin + "/")
                .queryParam("openid.identity", SELECT)
                .queryParam("openid.claimed_id", SELECT)
                .build().encode().toUri();
        return ResponseEntity.status(303).location(redirect).build();
    }

    /** Проверяем одноразовый адрес возврата и подпись непосредственно у Steam. */
    @GetMapping("/api/v1/auth/callback")
    ResponseEntity<Void> callback(HttpServletRequest request, HttpSession session) {
        String callback;
        synchronized (session) {
            callback = (String) session.getAttribute("callback");
            session.removeAttribute("callback");
            if (callback == null || Instant.now().isAfter((Instant) session.getAttribute("expires"))) {
                throw unauthorized();
            }
        }
        var params = new LinkedMultiValueMap<String, String>();
        request.getParameterMap().forEach((name, values) -> {
            if (values.length != 1) {
                throw unauthorized();
            }
            if (name.startsWith("openid.")) {
                params.set(name, values[0]);
            }
        });
        String claimed = params.getFirst("openid.claimed_id");
        String signed = params.getFirst("openid.signed");
        if (!callback.equals(origin + "/api/v1/auth/callback?state=" + request.getParameter("state"))
                || !callback.equals(params.getFirst("openid.return_to"))
                || !NAMESPACE.equals(params.getFirst("openid.ns"))
                || !"id_res".equals(params.getFirst("openid.mode"))
                || !PROVIDER.equals(params.getFirst("openid.op_endpoint"))
                || claimed == null || !claimed.matches("https://steamcommunity\\.com/openid/id/7656119[0-9]{10}")
                || !claimed.equals(params.getFirst("openid.identity"))
                || signed == null || !Arrays.asList(signed.split(",")).containsAll(
                        List.of("op_endpoint", "claimed_id", "identity", "return_to", "response_nonce", "assoc_handle"))) {
            throw unauthorized();
        }
        params.set("openid.mode", "check_authentication");
        try {
            String result = client.post().uri(PROVIDER).body(params).retrieve().body(String.class);
            if (result == null || result.lines().noneMatch("is_valid:true"::equals)) {
                throw unauthorized();
            }
        } catch (RestClientException ignored) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        }
        request.changeSessionId();
        session.setAttribute("user", claimed.substring(claimed.lastIndexOf('/') + 1));
        session.setAttribute("csrf", UUID.randomUUID().toString());
        return ResponseEntity.status(303).location(URI.create(origin)).build();
    }

    @GetMapping("/api/v1/auth/me")
    Account account(HttpSession session) {
        return new Account((String) session.getAttribute("user"), (String) session.getAttribute("csrf"));
    }

    @PostMapping("/api/v1/auth/logout")
    void logout(HttpSession session) {
        session.invalidate();
    }

    static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }

    record Account(String id, String csrf) {}
}
