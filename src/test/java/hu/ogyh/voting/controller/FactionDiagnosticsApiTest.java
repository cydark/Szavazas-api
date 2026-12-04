package hu.ogyh.voting.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import hu.ogyh.voting.support.FactionApiFixture;
import hu.ogyh.voting.support.WithPostgres;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@DisplayName("API: a mérési (diagnosztikai) végpont bekapcsolva")
@SpringBootTest(properties = "voting.benchmark-endpoints=true")
@WithPostgres
@AutoConfigureMockMvc
@Transactional
class FactionDiagnosticsApiTest {

    private static final String PATH = "/szavazasok/diagnosztika/frakcio-elteres";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void loadFixture() throws Exception {
        FactionApiFixture.load(mockMvc, jdbc);
    }

    @Test
    @DisplayName("Mind a négy változat ugyanazt az eredményt adja Kepviselo3-ra, a futási idővel együtt")
    void everyVariantReturnsTheSameResult() throws Exception {
        for (String variant : new String[] {"v0", "v1", "v2", "v3"}) {
            mockMvc.perform(get(PATH)
                            .param("valtozat", variant)
                            .param("kepviselo", "Kepviselo3")
                            .param("tol", "2024-01-01")
                            .param("ig", "2024-12-31"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.valtozat").value(variant))
                    .andExpect(jsonPath("$.idoMs").isNumber())
                    .andExpect(jsonPath("$.kepviselok.length()").value(1))
                    .andExpect(jsonPath("$.kepviselok[0].kepviselo").value("Kepviselo3"))
                    .andExpect(jsonPath("$.kepviselok[0].osszehasonlitottSzavazasok")
                            .value(2))
                    .andExpect(
                            jsonPath("$.kepviselok[0].frakciojaEllenSzavazott").value(1));
        }
    }

    @Test
    @DisplayName("A v3 képviselő nélkül az összes képviselőt adja")
    void v3WithoutMemberReturnsEveryone() throws Exception {
        mockMvc.perform(get(PATH)
                        .param("valtozat", "v3")
                        .param("tol", "2024-01-01")
                        .param("ig", "2024-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kepviselok.length()").value(5));
    }

    @Test
    @DisplayName("A v0-v2 képviselő nélkül, és az ismeretlen változat 400; az ismeretlen képviselő 404")
    void errors() throws Exception {
        mockMvc.perform(get(PATH)
                        .param("valtozat", "v0")
                        .param("tol", "2024-01-01")
                        .param("ig", "2024-12-31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("A(z) v0 változathoz kötelező a kepviselo paraméter"));
        mockMvc.perform(get(PATH)
                        .param("valtozat", "v9")
                        .param("kepviselo", "Kepviselo1")
                        .param("tol", "2024-01-01")
                        .param("ig", "2024-12-31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Ismeretlen változat: v9 (v0, v1, v2 vagy v3)"));
        mockMvc.perform(get(PATH)
                        .param("valtozat", "v2")
                        .param("kepviselo", "Ismeretlen")
                        .param("tol", "2024-01-01")
                        .param("ig", "2024-12-31"))
                .andExpect(status().isNotFound());
    }
}
