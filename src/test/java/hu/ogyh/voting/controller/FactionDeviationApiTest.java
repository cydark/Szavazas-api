package hu.ogyh.voting.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import hu.ogyh.voting.support.FactionApiFixture;
import hu.ogyh.voting.support.FactionApiFixture.Ids;
import hu.ogyh.voting.support.WithPostgres;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@DisplayName("API: frakciója ellen szavazott kimutatások")
@SpringBootTest
@WithPostgres
@AutoConfigureMockMvc
@Transactional
class FactionDeviationApiTest {

    private static final String BASE = "/szavazasok";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private Ids ids;

    @BeforeEach
    void loadFixture() throws Exception {
        ids = FactionApiFixture.load(mockMvc, jdbc);
    }

    @Test
    @DisplayName("Egy képviselő eltérései: mikor, melyik frakció, milyen vektor, mit szavazott, és az összesítők")
    void memberDeviations() throws Exception {
        mockMvc.perform(get(BASE + "/kepviselo-frakcio-elteresek")
                        .param("kepviselo", "Kepviselo3")
                        .param("tol", "2024-01-01")
                        .param("ig", "2024-12-31"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.kepviselo").value("Kepviselo3"))
                .andExpect(jsonPath("$.osszehasonlitottSzavazasok").value(2))
                .andExpect(jsonPath("$.elteresekSzama").value(1))
                .andExpect(jsonPath("$.elteresek.length()").value(1))
                .andExpect(jsonPath("$.elteresek[0].idopont").value("2024-02-01T10:00:00Z"))
                .andExpect(jsonPath("$.elteresek[0].szavazasId").value(ids.first()))
                .andExpect(jsonPath("$.elteresek[0].targy").value("Fixture 1"))
                .andExpect(jsonPath("$.elteresek[0].frakcio").value("API A"))
                .andExpect(jsonPath("$.elteresek[0].frakcioVektor").value("i"))
                .andExpect(jsonPath("$.elteresek[0].kepviseloSzavazat").value("n"));
    }

    @Test
    @DisplayName("Eltérés nélkül is van összesítő, és az eltérések listája üres")
    void memberWithoutDeviations() throws Exception {
        mockMvc.perform(get(BASE + "/kepviselo-frakcio-elteresek")
                        .param("kepviselo", "Kepviselo1")
                        .param("tol", "2024-01-01")
                        .param("ig", "2024-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.osszehasonlitottSzavazasok").value(2))
                .andExpect(jsonPath("$.elteresekSzama").value(0))
                .andExpect(jsonPath("$.elteresek.length()").value(0));
    }

    @Test
    @DisplayName("A döntetlen frakciószavazás nem számít: Kepviselo4-nek csak a 2. szavazása hasonlítható össze")
    void tieDoesNotCount() throws Exception {
        mockMvc.perform(get(BASE + "/kepviselo-frakcio-elteresek")
                        .param("kepviselo", "Kepviselo4")
                        .param("tol", "2024-01-01")
                        .param("ig", "2024-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.osszehasonlitottSzavazasok").value(1))
                .andExpect(jsonPath("$.elteresekSzama").value(0));
    }

    @Test
    @DisplayName("Az időszak szűr: a február 1-jei szavazás kívül esik a február 2-án kezdődő időszakon")
    void periodFilters() throws Exception {
        mockMvc.perform(get(BASE + "/kepviselo-frakcio-elteresek")
                        .param("kepviselo", "Kepviselo3")
                        .param("tol", "2024-02-02")
                        .param("ig", "2024-02-28"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.osszehasonlitottSzavazasok").value(1))
                .andExpect(jsonPath("$.elteresekSzama").value(0));
    }

    @Test
    @DisplayName("Hibás kérések: ismeretlen képviselő 404, fordított időszak és hiányzó vagy hibás paraméter 400")
    void errors() throws Exception {
        mockMvc.perform(get(BASE + "/kepviselo-frakcio-elteresek")
                        .param("kepviselo", "Ismeretlen")
                        .param("tol", "2024-01-01")
                        .param("ig", "2024-12-31"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Nem található"))
                .andExpect(jsonPath("$.detail").value("Nem található képviselő ezzel az azonosítóval: Ismeretlen"));
        mockMvc.perform(get(BASE + "/kepviselo-frakcio-elteresek")
                        .param("kepviselo", "Kepviselo1")
                        .param("tol", "2024-02-01")
                        .param("ig", "2024-01-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Érvénytelen kérés"))
                .andExpect(jsonPath("$.detail")
                        .value("Az időszak vége (ig=2024-01-01) nem lehet korábbi a kezdeténél (tol=2024-02-01)"));
        mockMvc.perform(get(BASE + "/kepviselo-frakcio-elteresek")
                        .param("tol", "2024-01-01")
                        .param("ig", "2024-12-31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Hiányzik a(z) kepviselo paraméter"));
        mockMvc.perform(get(BASE + "/kepviselo-frakcio-elteresek")
                        .param("kepviselo", "Kepviselo1")
                        .param("tol", "tegnap")
                        .param("ig", "2024-12-31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Érvénytelen paraméter"));
    }

    @Test
    @DisplayName("Összes képviselő: képviselő szerint rendezve, aránnyal; a nincs-vektor szavazások kimaradnak")
    void allMembers() throws Exception {
        mockMvc.perform(get(BASE + "/kepviselok-szavazasai")
                        .param("tol", "2024-01-01")
                        .param("ig", "2024-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kepviselok.length()").value(5))
                .andExpect(jsonPath("$.kepviselok[0].kepviselo").value("Kepviselo1"))
                .andExpect(jsonPath("$.kepviselok[0].frakciojaEllenSzavazott").value(0))
                .andExpect(jsonPath("$.kepviselok[2].kepviselo").value("Kepviselo3"))
                .andExpect(
                        jsonPath("$.kepviselok[2].osszehasonlitottSzavazasok").value(2))
                .andExpect(jsonPath("$.kepviselok[2].frakciojaEllenSzavazott").value(1))
                .andExpect(jsonPath("$.kepviselok[2].arany").value(0.5))
                .andExpect(jsonPath("$.kepviselok[3].kepviselo").value("Kepviselo4"))
                .andExpect(
                        jsonPath("$.kepviselok[3].osszehasonlitottSzavazasok").value(1));
    }

    @Test
    @DisplayName(
            "A képviselő paraméter egyetlen képviselőre szűkít; ismeretlen képviselő 404; üres időszakban üres lista")
    void singleMemberFilter() throws Exception {
        mockMvc.perform(get(BASE + "/kepviselok-szavazasai")
                        .param("tol", "2024-01-01")
                        .param("ig", "2024-12-31")
                        .param("kepviselo", "Kepviselo3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kepviselok.length()").value(1))
                .andExpect(jsonPath("$.kepviselok[0].frakciojaEllenSzavazott").value(1));
        mockMvc.perform(get(BASE + "/kepviselok-szavazasai")
                        .param("tol", "2024-01-01")
                        .param("ig", "2024-12-31")
                        .param("kepviselo", "Ismeretlen"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(BASE + "/kepviselok-szavazasai")
                        .param("tol", "2030-01-01")
                        .param("ig", "2030-12-31"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"kepviselok\": []}"));
    }

    @Test
    @DisplayName("A diagnosztikai végpont alapból nincs bekapcsolva (404)")
    void diagnosticsDisabledByDefault() throws Exception {
        mockMvc.perform(get(BASE + "/diagnosztika/frakcio-elteres")
                        .param("valtozat", "v3")
                        .param("tol", "2024-01-01")
                        .param("ig", "2024-12-31"))
                .andExpect(status().isNotFound());
    }
}
