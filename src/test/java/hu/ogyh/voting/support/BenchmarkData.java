package hu.ogyh.voting.support;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/**
 * Betölti a {@code benchmark/generate-data.sql} mérési adatot. Ugyanaz a szkript fut kézzel is (psql), ezért a
 * paraméterek {@code :név} alakú helyőrzők, amelyeket itt szövegesen helyettesítünk.
 */
public final class BenchmarkData {

    private static final String SCRIPT = "benchmark/generate-data.sql";

    private BenchmarkData() {}

    /** A paraméterek jelentését a szkript fejléce írja le. */
    public record Scale(int members, int groups, int votings, int independents, int switchers) {

        /** Kicsi, gyors adat a paritástesztekhez. */
        public static Scale small() {
            return new Scale(30, 4, 120, 2, 3);
        }
    }

    public static void load(JdbcTemplate jdbc, Scale scale) {
        String script = read().replaceAll("(?<!:):members\\b", Integer.toString(scale.members()))
                .replaceAll("(?<!:):groups\\b", Integer.toString(scale.groups()))
                .replaceAll("(?<!:):votings\\b", Integer.toString(scale.votings()))
                .replaceAll("(?<!:):independents\\b", Integer.toString(scale.independents()))
                .replaceAll("(?<!:):switchers\\b", Integer.toString(scale.switchers()));
        // a tranzakcióhoz kötött kapcsolaton fut, így a teszt végén a visszagörgetés mindent töröl
        jdbc.execute((java.sql.Connection connection) -> {
            ScriptUtils.executeSqlScript(connection, new ByteArrayResource(script.getBytes(StandardCharsets.UTF_8)));
            return null;
        });
    }

    private static String read() {
        try {
            return new String(new ClassPathResource(SCRIPT).getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException("A mérési adatgenerátor nem olvasható: " + SCRIPT, exception);
        }
    }
}
