package hu.ogyh.voting.support;

import static org.assertj.core.api.Assertions.assertThat;

import hu.ogyh.voting.support.BenchmarkData.Scale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;

@DataJpaTest
@WithPostgres
@DisplayName("Mérési adatgenerátor: a generált adat megfelel a feladat szabályainak")
class BenchmarkDataTest {

    private static final Scale SCALE = Scale.small();

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void load() {
        BenchmarkData.load(jdbc, SCALE);
    }

    @Test
    @DisplayName("A szavazások és a képviselők száma a paraméterek szerinti, a típusok vegyesek")
    void createsRequestedVolumes() {
        assertThat(count("select count(*) from voting where subject like 'Generált szavazás %'"))
                .isEqualTo(SCALE.votings());
        assertThat(count("select count(*) from member where member_id like 'G____'"))
                .isEqualTo(SCALE.members());
        assertThat(count("select count(distinct type) from voting")).isEqualTo(3);
    }

    @Test
    @DisplayName("Nincs 1 fős frakció: minden frakció legalább 2 tagú minden szavazás napján")
    void noSingleMemberGroups() {
        long tooSmall = count(
                """
                select count(*) from (
                    select v.id, gm.group_id
                    from voting v
                    join group_membership gm on gm.period @> v.voted_day
                    where v.subject like 'Generált szavazás %'
                    group by v.id, gm.group_id
                    having count(*) < 2) x
                """);

        assertThat(tooSmall).isZero();
    }

    @Test
    @DisplayName("A frakció nélküliek nem kapnak tagságot, a váltóknak pontosan két egymást követő tagsága van")
    void independentsAndSwitchers() {
        assertThat(count("select count(*) from member m where m.member_id like 'G____'"
                        + " and not exists (select 1 from group_membership gm where gm.member_id = m.member_id)"))
                .isEqualTo(SCALE.independents());
        assertThat(count("select count(*) from (select member_id from group_membership"
                        + " where member_id like 'G____' group by member_id having count(*) = 2) x"))
                .isPositive()
                .isLessThanOrEqualTo(SCALE.switchers());
        assertThat(count("select count(*) from group_membership where member_id like 'G____' and valid_to is not null"))
                .isEqualTo(count("select count(*) from (select member_id from group_membership"
                        + " where member_id like 'G____' group by member_id having count(*) = 2) x"));
    }

    @Test
    @DisplayName("Az elnök mindig szavaz, a létszám a szavazók száma, és a részvétel ~95%")
    void votersAndMemberCount() {
        assertThat(count("select count(*) from voting v where v.subject like 'Generált szavazás %'"
                        + " and not exists (select 1 from vote where voting_id = v.id and member_id = v.president_id)"))
                .isZero();
        assertThat(count("select count(*) from voting v where v.subject like 'Generált szavazás %'"
                        + " and v.member_count <> (select count(*) from vote where voting_id = v.id)"))
                .isZero();
        double average = jdbc.queryForObject(
                "select avg(member_count) from voting where subject like 'Generált szavazás %'", Double.class);
        assertThat(average).isBetween(SCALE.members() * 0.90, (double) SCALE.members());
    }

    @Test
    @DisplayName("A jelenléti szavazáson mindenki igen, a többin van igen, nem és tartózkodás is")
    void choicesFollowTheVotingType() {
        assertThat(count("select count(*) from vote vt join voting v on v.id = vt.voting_id"
                        + " where v.type = 'j' and vt.choice <> 'i'"))
                .isZero();
        assertThat(count("select count(distinct vt.choice) from vote vt join voting v on v.id = vt.voting_id"
                        + " where v.type <> 'j'"))
                .isEqualTo(3);
    }

    @Test
    @DisplayName("A frakciók többnyire együtt szavaznak (a tagok ~90%-a követi a frakció irányát)")
    void groupsMostlyVoteTogether() {
        // a frakciók többségi iránya és a tagok szavazata: az egyezés aránya jóval 50% felett van
        double agreement = jdbc.queryForObject(
                """
                with per_group as (
                    select vt.voting_id, gm.group_id,
                           sum(case when vt.choice = 'i' then 1 else 0 end) as yes,
                           sum(case when vt.choice = 'n' then 1 else 0 end) as no
                    from vote vt
                    join voting v on v.id = vt.voting_id and v.type <> 'j'
                    join group_membership gm on gm.member_id = vt.member_id and gm.period @> v.voted_day
                    group by vt.voting_id, gm.group_id
                    having sum(case when vt.choice = 'i' then 1 else 0 end)
                         <> sum(case when vt.choice = 'n' then 1 else 0 end)
                )
                select avg(greatest(yes, no)::double precision / (yes + no)) from per_group
                """,
                Double.class);

        assertThat(agreement).isBetween(0.80, 0.98);
    }

    private long count(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }
}
