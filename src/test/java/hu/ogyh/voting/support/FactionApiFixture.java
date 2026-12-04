package hu.ogyh.voting.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Kis, kézzel követhető példa az API-tesztekhez: az „API A” frakció Kepviselo1-3, az „API B” Kepviselo4-5
 * (2024-01-01-től); a szavazásokat a valódi mentő végponton át rögzíti.
 *
 * <pre>
 * szavazás  típus  Kepviselo1 2 3 | 4 5      eredmény
 * 1         e      i  i  n  | i n    A igen (Kepviselo3 eltér), B döntetlen: nincs vektor
 * 2         m      n  n  n  | n n    A nem, B nem: senki nem tér el
 * 3         j      mindenki igen    jelenléti: kimarad
 * </pre>
 */
public final class FactionApiFixture {

    private static final Pattern ID = Pattern.compile("\"szavazasId\"\\s*:\\s*\"([A-Z]{2}\\d{4})\"");

    /** A fixture szavazásainak azonosítói (1., 2. és 3. szavazás). */
    public record Ids(String first, String second, String third) {}

    private FactionApiFixture() {}

    public static Ids load(MockMvc mockMvc, JdbcTemplate jdbc) throws Exception {
        long groupA = jdbc.queryForObject("insert into party_group (name) values ('API A') returning id", Long.class);
        long groupB = jdbc.queryForObject("insert into party_group (name) values ('API B') returning id", Long.class);
        for (int i = 1; i <= 5; i++) {
            jdbc.update(
                    "insert into group_membership (member_id, group_id, valid_from) values (?, ?, date '2024-01-01')",
                    "Kepviselo" + i,
                    i <= 3 ? groupA : groupB);
        }
        return new Ids(
                save(mockMvc, "2024-02-01T10:00:00Z", "e", "Fixture 1", "i", "i", "n", "i", "n"),
                save(mockMvc, "2024-02-02T10:00:00Z", "m", "Fixture 2", "n", "n", "n", "n", "n"),
                save(mockMvc, "2024-02-03T10:00:00Z", "j", "Fixture 3", "i", "i", "i", "i", "i"));
    }

    private static String save(MockMvc mockMvc, String time, String type, String subject, String... choices)
            throws Exception {
        StringBuilder votes = new StringBuilder();
        for (int i = 0; i < choices.length; i++) {
            votes.append(i == 0 ? "" : ",")
                    .append("{\"kepviselo\":\"Kepviselo")
                    .append(i + 1)
                    .append("\",\"szavazat\":\"")
                    .append(choices[i])
                    .append("\"}");
        }
        String body =
                """
                {"idopont":"%s","targy":"%s","tipus":"%s","eljaras":"n","elnok":"Kepviselo1","szavazatok":[%s]}"""
                        .formatted(time, subject, type, votes);
        String response = mockMvc.perform(post("/szavazasok/szavazas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        Matcher matcher = ID.matcher(response);
        if (!matcher.find()) {
            throw new IllegalStateException("Nincs szavazasId a válaszban: " + response);
        }
        return matcher.group(1);
    }
}
