package io.rustfov.profiles;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;

@Component
class SteamCommunity {
    private final RestClient client;

    SteamCommunity(RestClient.Builder builder) {
        client = builder.baseUrl("https://steamcommunity.com/profiles/{id}").build();
    }

    Identity identity(String id) {
        Element profile = read("/?xml=1", id);
        if (!id.equals(value(profile, "steamID64"))) {
            throw new IllegalStateException("Steam не подтвердил профиль");
        }
        return new Identity(id, value(profile, "steamID"), value(profile, "avatarFull"));
    }

    Progress progress(String id) {
        try {
            Element stats = read("/stats/252490/?xml=1", id);
            if (!id.equals(value(stats, "steamID64"))) {
                return null;
            }
            NodeList entries = stats.getElementsByTagName("achievement");
            List<String> unlocked = new ArrayList<>();
            for (int i = 0; i < entries.getLength(); i++) {
                Element entry = (Element) entries.item(i);
                if ("1".equals(entry.getAttribute("closed"))) {
                    unlocked.add(value(entry, "name"));
                }
            }
            return new Progress(value(stats, "hoursPlayed"), unlocked, entries.getLength());
        } catch (RestClientException | IllegalStateException ignored) {
            return null;
        }
    }

    private Element read(String path, String id) {
        return parse(client.get().uri(path, id).retrieve().body(byte[].class));
    }

    static Element parse(byte[] xml) {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            return factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml)).getDocumentElement();
        } catch (Exception exception) {
            throw new IllegalStateException("Некорректный ответ Steam", exception);
        }
    }

    private String value(Element root, String tag) {
        var node = root.getElementsByTagName(tag).item(0);
        return node == null ? null : node.getTextContent();
    }

    record Identity(String id, String name, String avatar) {}
    record Progress(String hours, List<String> unlocked, int total) {}
}
