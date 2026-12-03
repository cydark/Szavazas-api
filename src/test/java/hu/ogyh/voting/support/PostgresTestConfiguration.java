package hu.ogyh.voting.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Egyetlen PostgreSQL konténer az összes teszthez. A konténer a JVM-mel él (a Ryuk állítja le), így a különböző
 * Spring-kontextusok újraindítás nélkül osztoznak rajta; a Flyway a migrációkat csak az első kontextusnál futtatja.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestConfiguration {

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static {
        POSTGRES.start();
    }

    /** A {@code destroyMethod = ""} nélkül a Spring a kontextus lezárásakor leállítaná a megosztott konténert. */
    @Bean(destroyMethod = "")
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return POSTGRES;
    }
}
