package hu.ogyh.voting.repository;

import static org.assertj.core.api.Assertions.assertThat;

import hu.ogyh.voting.support.BenchmarkData;
import hu.ogyh.voting.support.BenchmarkData.Scale;
import hu.ogyh.voting.support.WithPostgres;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@DataJpaTest
@WithPostgres
@Import(FactionDeviationRepository.class)
@DisplayName("Frakciója ellen szavazott: a négy változat azonos eredményt ad")
class FactionDeviationRepositoryTest {

    private static final LocalDate FIRST = LocalDate.parse("2024-01-01");
    private static final LocalDate LAST = LocalDate.parse("2024-05-31");

    @Autowired
    private FactionDeviationRepository repository;

    @Autowired
    private JdbcTemplate jdbc;

    @Nested
    @DisplayName("Kézzel kiszámolt példa a szabályok minden esetével")
    class Fixture {

        /**
         * A frakció A: K1-K5 (K3 2024-03-01-től a B-be megy); B: K6-K8; K9 független.
         *
         * <pre>
         * szavazás  nap(bp)     típus  A                      B                 megjegyzés
         * 1         02-01       e      K1 i, K2 i, K3 i, K4 n, K5 t      K6 i, K7 n, K8 n    A igen (K4 eltér), B nem (K6 eltér)
         * 2         02-02       m      K1 i, K2 i, K3 n, K4 n, K5 t      K6 n, K7 n, K8 n    A döntetlen: nincs vektor
         * 3         02-03       j      mindenki igen                                          jelenléti: kimarad
         * 4         02-04       e      K1 i, K2 i                        K6 n                B: csak 1 érdemi szavazat: nincs vektor
         * 5         03-01 (UTC 02-29 23:30)  e   K1 i, K2 n, K4 i, K5 i   K3 n, K6 n, K7 i, K8 n  K3 már a B tagja (a budapesti nap számít)
         * 6         03-02       m      K1 n, K2 n                        K3 i, K6 i, K7 i, K8 n   B igen (K8 eltér)
         * 7         06-01       e      K1 n, K2 n, K4 i                  (az időszakon kívül)     A nem (K4 eltér)
         * </pre>
         */
        private void load() {
            long groupA = group("Fixture A");
            long groupB = group("Fixture B");
            for (int i : new int[] {1, 2, 4, 5}) {
                membership("K" + i, groupA, "2024-01-01", null);
            }
            membership("K3", groupA, "2024-01-01", "2024-03-01");
            membership("K3", groupB, "2024-03-01", null);
            for (int i : new int[] {6, 7, 8}) {
                membership("K" + i, groupB, "2024-01-01", null);
            }

            voting(
                    1,
                    "e",
                    "2024-02-01T10:00:00Z",
                    "K1:i",
                    "K2:i",
                    "K3:i",
                    "K4:n",
                    "K5:t",
                    "K6:i",
                    "K7:n",
                    "K8:n",
                    "K9:i");
            voting(2, "m", "2024-02-02T10:00:00Z", "K1:i", "K2:i", "K3:n", "K4:n", "K5:t", "K6:n", "K7:n", "K8:n");
            voting(3, "j", "2024-02-03T10:00:00Z", "K1:i", "K2:i", "K3:i", "K4:i", "K6:i", "K7:i", "K8:i");
            voting(4, "e", "2024-02-04T10:00:00Z", "K1:i", "K2:i", "K6:n");
            voting(5, "e", "2024-02-29T23:30:00Z", "K1:i", "K2:n", "K3:n", "K4:i", "K5:i", "K6:n", "K7:i", "K8:n");
            voting(6, "m", "2024-03-02T10:00:00Z", "K1:n", "K2:n", "K3:i", "K6:i", "K7:i", "K8:n");
            voting(7, "e", "2024-06-01T10:00:00Z", "K1:n", "K2:n", "K4:i");
        }

        private final Map<String, MemberFactionStats> expectedInPeriod = Map.of(
                "K1", new MemberFactionStats("K1", 4, 0),
                "K2", new MemberFactionStats("K2", 4, 1),
                "K3", new MemberFactionStats("K3", 3, 0),
                "K4", new MemberFactionStats("K4", 2, 1),
                "K5", new MemberFactionStats("K5", 1, 0),
                "K6", new MemberFactionStats("K6", 4, 1),
                "K7", new MemberFactionStats("K7", 4, 1),
                "K8", new MemberFactionStats("K8", 4, 1));

        @Test
        @DisplayName("V3 (összes képviselő): a várt számok, a független (K9) nem szerepel")
        void allMembers() {
            load();

            assertThat(repository.findAll(FIRST, LAST)).containsExactlyElementsOf(sorted(expectedInPeriod));
        }

        @Test
        @DisplayName("V0, V1, V2: képviselőnként ugyanaz, mint a várt szám")
        void everyVariantMatchesExpectedPerMember() {
            load();

            for (MemberFactionStats expected : expectedInPeriod.values()) {
                String member = expected.memberId();
                assertThat(repository.findByOriginalQuery(member, FIRST, LAST))
                        .as("V0 %s", member)
                        .containsExactly(expected);
                assertThat(repository.findByIntermediateQuery(member, FIRST, LAST))
                        .as("V1 %s", member)
                        .containsExactly(expected);
                assertThat(repository.findOne(member, FIRST, LAST))
                        .as("V2 %s", member)
                        .containsExactly(expected);
            }
        }

        @Test
        @DisplayName("A független képviselőnek, és akinek nincs számítható szavazata, nincs sora (mindegyik változat)")
        void membersWithoutComparableVotesHaveNoRow() {
            load();

            assertThat(repository.findByOriginalQuery("K9", FIRST, LAST)).isEmpty();
            assertThat(repository.findByIntermediateQuery("K9", FIRST, LAST)).isEmpty();
            assertThat(repository.findOne("K9", FIRST, LAST)).isEmpty();
        }

        @Test
        @DisplayName("Az időszak mindkét napja beleszámít: a június 1-jei szavazás csak a hosszabb időszakban látszik")
        void periodIsInclusiveOfBothDays() {
            load();

            LocalDate longer = LocalDate.parse("2024-06-01");
            assertThat(repository.findOne("K4", FIRST, longer)).containsExactly(new MemberFactionStats("K4", 3, 2));
            assertThat(repository.findOne("K4", FIRST, LocalDate.parse("2024-05-31")))
                    .containsExactly(new MemberFactionStats("K4", 2, 1));
            // egynapos időszak: csak az 5. szavazás (UTC február 29. 23:30 = budapesti március 1.)
            LocalDate march1 = LocalDate.parse("2024-03-01");
            assertThat(repository.findOne("K3", march1, march1)).containsExactly(new MemberFactionStats("K3", 1, 0));
            assertThat(repository.findOne("K3", LocalDate.parse("2024-02-29"), LocalDate.parse("2024-02-29")))
                    .isEmpty();
        }

        private List<MemberFactionStats> sorted(Map<String, MemberFactionStats> expected) {
            return expected.values().stream()
                    .sorted((a, b) -> a.memberId().compareTo(b.memberId()))
                    .toList();
        }
    }

    @Nested
    @DisplayName("Generált adaton minden változat egyezik")
    class Generated {

        @Test
        @DisplayName("V0 = V1 = V2 = V3 minden képviselőre (frakcióváltók és frakció nélküliek is)")
        void allVariantsAgree() {
            BenchmarkData.load(jdbc, Scale.small());
            LocalDate first = LocalDate.parse("2022-01-01");
            LocalDate last = LocalDate.parse("2026-12-31");

            Map<String, MemberFactionStats> all = repository.findAll(first, last).stream()
                    .collect(Collectors.toMap(MemberFactionStats::memberId, Function.identity()));

            // a frakció nélküliek (utolsó 2 képviselő) nem szerepelnek, mindenki más igen
            assertThat(all).hasSize(Scale.small().members() - Scale.small().independents());
            assertThat(all.values()).allSatisfy(stats -> {
                assertThat(stats.comparedVotes()).isPositive();
                assertThat(stats.deviations()).isBetween(0L, stats.comparedVotes());
            });
            // a generátor ~10%-os ellenszavazást állít be; a döntetlenek és a tartózkodás miatt a mérés közelítő
            long compared = all.values().stream()
                    .mapToLong(MemberFactionStats::comparedVotes)
                    .sum();
            long deviations = all.values().stream()
                    .mapToLong(MemberFactionStats::deviations)
                    .sum();
            assertThat((double) deviations / compared).isBetween(0.05, 0.20);

            IntStream.rangeClosed(1, Scale.small().members())
                    .mapToObj(i -> "G" + String.format("%04d", i))
                    .forEach(member -> {
                        List<MemberFactionStats> expected =
                                all.containsKey(member) ? List.of(all.get(member)) : List.of();
                        assertThat(repository.findByOriginalQuery(member, first, last))
                                .as("V0 %s", member)
                                .isEqualTo(expected);
                        assertThat(repository.findByIntermediateQuery(member, first, last))
                                .as("V1 %s", member)
                                .isEqualTo(expected);
                        assertThat(repository.findOne(member, first, last))
                                .as("V2 %s", member)
                                .isEqualTo(expected);
                    });
        }
    }

    private long group(String name) {
        return jdbc.queryForObject("insert into party_group (name) values (?) returning id", Long.class, name);
    }

    private void membership(String memberId, long groupId, String from, String to) {
        jdbc.update(
                "insert into group_membership (member_id, group_id, valid_from, valid_to)"
                        + " values (?, ?, ?::date, ?::date)",
                memberId,
                groupId,
                from,
                to);
    }

    /** Szavazás a megadott "tag:érték" szavazatokkal; az elnök K1, a létszám a szavazók száma. */
    private void voting(long id, String type, String votedTime, String... votes) {
        jdbc.update(
                "insert into voting (id, public_id, voted_time, subject, type, procedure, president_id, result, member_count)"
                        + " values (?, ?, ?::timestamptz, 'Tárgy', ?, 'n', 'K1', 'F', ?)",
                id,
                "FX000" + id,
                votedTime,
                type,
                votes.length);
        for (int i = 0; i < votes.length; i++) {
            String[] vote = votes[i].split(":");
            jdbc.update(
                    "insert into vote (id, voting_id, member_id, choice) values (?, ?, ?, ?)",
                    id * 100 + i,
                    id,
                    vote[0],
                    vote[1]);
        }
    }
}
