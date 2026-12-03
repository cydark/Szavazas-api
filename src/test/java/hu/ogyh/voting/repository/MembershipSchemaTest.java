package hu.ogyh.voting.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import hu.ogyh.voting.support.WithPostgres;
import java.sql.Savepoint;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

@DataJpaTest
@WithPostgres
@DisplayName("Séma: a frakciótagság és a képviselő-törzsadat megkötései")
class MembershipSchemaTest {

    @Autowired
    private JdbcTemplate jdbc;

    private long groupA;
    private long groupB;

    @BeforeEach
    void createGroups() {
        groupA = insertGroup("Teszt A");
        groupB = insertGroup("Teszt B");
    }

    @Test
    @DisplayName("Az átfedő tagság elutasított: egy képviselő egy napon egy frakcióban lehet")
    void rejectsOverlappingMembership() {
        insertMembership("K1", groupA, "2024-01-01", "2024-06-01");

        assertRejected("ex_group_membership_overlap", () -> insertMembership("K1", groupB, "2024-05-31", null));
    }

    @Test
    @DisplayName(
            "A váltás napján az új frakció számít: a valid_to kizárólagos, így az érintkező tagságok megengedettek")
    void allowsBackToBackMemberships() {
        insertMembership("K1", groupA, "2024-01-01", "2024-06-01");

        assertThatCode(() -> insertMembership("K1", groupB, "2024-06-01", null)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Más képviselők tagsága nem ütközik, és a nyitott (valid_to nélküli) tagság is átfedést ad")
    void checksOverlapPerMember() {
        insertMembership("K1", groupA, "2024-01-01", null);

        assertThatCode(() -> insertMembership("K2", groupA, "2024-01-01", null)).doesNotThrowAnyException();
        assertRejected("ex_group_membership_overlap", () -> insertMembership("K1", groupB, "2030-01-01", null));
    }

    @Test
    @DisplayName("A fordított vagy üres intervallum elutasított")
    void rejectsEmptyOrReversedInterval() {
        assertRejected(
                "ck_group_membership_interval", () -> insertMembership("K1", groupA, "2024-06-01", "2024-06-01"));
        assertRejected(
                "ck_group_membership_interval", () -> insertMembership("K1", groupA, "2024-06-01", "2024-01-01"));
    }

    @Test
    @DisplayName("Ismeretlen képviselő nem lehet tag, és nem szavazhat (külső kulcs)")
    void rejectsUnknownMember() {
        assertRejected("fk_group_membership_member", () -> insertMembership("Ismeretlen", groupA, "2024-01-01", null));

        jdbc.update(
                "insert into voting (id, public_id, voted_time, subject, type, procedure, president_id, result, member_count)"
                        + " values (1, 'AB0001', now(), 'Tárgy', 'j', 'n', 'K1', 'F', 1)");
        assertRejected(
                "fk_vote_member",
                () -> jdbc.update(
                        "insert into vote (id, voting_id, member_id, choice) values (1, 1, 'Ismeretlen', 'i')"));
    }

    @Test
    @DisplayName("A frakció neve egyedi")
    void groupNameIsUnique() {
        assertThat(jdbc.queryForObject("select count(*) from party_group where name = 'Teszt A'", Long.class))
                .isOne();
        assertRejected("uk_party_group_name", () -> insertGroup("Teszt A"));
    }

    /** A sikertelen utasítás megszakítja a PostgreSQL tranzakciót, ezért savepoint mögött fut: a teszt folytatható. */
    private void assertRejected(String constraint, Runnable statement) {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            Savepoint savepoint = connection.setSavepoint();
            assertThatThrownBy(statement::run)
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining(constraint);
            connection.rollback(savepoint);
            return null;
        });
    }

    private long insertGroup(String name) {
        return jdbc.queryForObject("insert into party_group (name) values (?) returning id", Long.class, name);
    }

    private void insertMembership(String memberId, long groupId, String from, String to) {
        jdbc.update(
                "insert into group_membership (member_id, group_id, valid_from, valid_to)"
                        + " values (?, ?, ?::date, ?::date)",
                memberId,
                groupId,
                from,
                to);
    }
}
