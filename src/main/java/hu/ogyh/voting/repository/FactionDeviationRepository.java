package hu.ogyh.voting.repository;

import hu.ogyh.voting.domain.enums.VoteType;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * „Frakciója ellen szavazott” kimutatás, négy ekvivalens megvalósítással.
 *
 * <p>Szabály (mindegyik változatnál azonos): csak az {@code e} és {@code m} szavazások számítanak; a frakcióvektor a
 * frakció tagjainak igen/nem többsége a szavazás (budapesti) napján érvényes tagság szerint; a tartózkodás nem számít,
 * a képviselő saját szavazata beleszámít; döntetlen vagy 2-nél kevesebb igen+nem szavazat esetén nincs vektor. Az időszak
 * mindkét napja beleszámít.
 *
 * <p>A V0 és a V1 <b>referencia / diagnosztikai</b> változat (a lassú szerkezetek újraalkotása a méréshez), éles útvonalon
 * a V2 és a V3 használandó.
 */
@Repository
@RequiredArgsConstructor
public class FactionDeviationRepository {

    /**
     * V0, az eredeti (hibás) szerkezet: képviselőnként újraszámol minden érintett szavazásra, és a join feltételében
     * korrelált subselectekkel keresi a szavazók akkori frakcióját.
     */
    private static final String V0_ORIGINAL =
            """
            select mine.member_id, count(*) as compared, count(*) filter (where (mine.choice = 'i') <> (g.yes_count > g.no_count)) as deviations
            from (
                select vt.member_id, vt.choice, v.id as voting_id, v.voted_day,
                       (select gm.group_id from group_membership gm
                         where gm.member_id = vt.member_id and gm.period @> v.voted_day) as my_group
                from vote vt
                join voting v on v.id = vt.voting_id
                where vt.member_id = :member and v.type <> 'j' and v.voted_day between :first and :last
                  and vt.choice in ('i', 'n')
            ) mine
            cross join lateral (
                select count(*) filter (where o.choice = 'i') as yes_count, count(*) filter (where o.choice = 'n') as no_count
                from vote o
                where o.voting_id = mine.voting_id and o.choice in ('i', 'n')
                  and (select gm.group_id from group_membership gm
                        where gm.member_id = o.member_id and gm.period @> mine.voted_day) = mine.my_group
            ) g
            where mine.my_group is not null and g.yes_count <> g.no_count and g.yes_count + g.no_count >= 2
            group by mine.member_id
            """;

    /**
     * V1, a közbenső szerkezet: az összesítés szavazásonként és frakciónként egyszer készül (nincs képviselőnkénti
     * újraszámolás), de a szavazó akkori frakcióját még szavazatonként korrelált subselect keresi.
     */
    private static final String V1_INTERMEDIATE =
            """
            with votes_in as (
                select vt.voting_id, vt.member_id, vt.choice,
                       (select gm.group_id from group_membership gm
                         where gm.member_id = vt.member_id and gm.period @> v.voted_day) as group_id
                from vote vt
                join voting v on v.id = vt.voting_id
                where v.type <> 'j' and v.voted_day between :first and :last and vt.choice in ('i', 'n')
            ), totals as (
                select voting_id, group_id,
                       count(*) filter (where choice = 'i') as yes_count, count(*) filter (where choice = 'n') as no_count
                from votes_in
                where group_id is not null
                group by voting_id, group_id
            )
            select vi.member_id, count(*) as compared, count(*) filter (where (vi.choice = 'i') <> (t.yes_count > t.no_count)) as deviations
            from votes_in vi
            join totals t on t.voting_id = vi.voting_id and t.group_id = vi.group_id
            where t.yes_count <> t.no_count and t.yes_count + t.no_count >= 2 and vi.member_id = :member
            group by vi.member_id
            """;

    /**
     * V2/V3, az új szerkezet: a (szavazás, képviselő, akkori frakció) hármasok egyetlen időszak-joinnal készülnek
     * (period @> voted_day), az összesítés egyszer, a képviselő szűrése csak a végén. Átfedő tagság itt duplikálna, ezért
     * kell az {@code ex_group_membership_overlap} megkötés.
     */
    private static final String TRIPLES =
            """
            with triples as (
                select vt.voting_id, vt.member_id, vt.choice, gm.group_id
                from vote vt
                join voting v on v.id = vt.voting_id
                join group_membership gm on gm.member_id = vt.member_id and gm.period @> v.voted_day
                where v.type <> 'j' and v.voted_day between :first and :last and vt.choice in ('i', 'n')
            ), totals as (
                select voting_id, group_id,
                       count(*) filter (where choice = 'i') as yes_count, count(*) filter (where choice = 'n') as no_count
                from triples
                group by voting_id, group_id
            )
            select tr.member_id, count(*) as compared, count(*) filter (where (tr.choice = 'i') <> (t.yes_count > t.no_count)) as deviations
            from triples tr
            join totals t on t.voting_id = tr.voting_id and t.group_id = tr.group_id
            where t.yes_count <> t.no_count and t.yes_count + t.no_count >= 2
            %s
            group by tr.member_id
            order by tr.member_id
            """;

    /**
     * Egy képviselő eltérései listában és az összesítők: a {@code summary} és a bal oldali join miatt akkor is pontosan
     * egy sor jön, ha nincs eltérés, így a lista és a darabszámok egyetlen lekérdezés pillanatképéből származnak.
     */
    private static final String DEVIATIONS =
            """
            with triples as (
                select vt.voting_id, vt.member_id, vt.choice, gm.group_id
                from vote vt
                join voting v on v.id = vt.voting_id
                join group_membership gm on gm.member_id = vt.member_id and gm.period @> v.voted_day
                where v.type <> 'j' and v.voted_day between :first and :last and vt.choice in ('i', 'n')
            ), totals as (
                select voting_id, group_id,
                       count(*) filter (where choice = 'i') as yes_count, count(*) filter (where choice = 'n') as no_count
                from triples
                group by voting_id, group_id
            ), mine as (
                select tr.voting_id, tr.group_id, tr.choice = 'i' as voted_yes, t.yes_count > t.no_count as vector_yes,
                       (tr.choice = 'i') <> (t.yes_count > t.no_count) as deviates
                from triples tr
                join totals t on t.voting_id = tr.voting_id and t.group_id = tr.group_id
                where t.yes_count <> t.no_count and t.yes_count + t.no_count >= 2 and tr.member_id = :member
            ), summary as (
                select count(*) as compared, count(*) filter (where deviates) as deviation_count from mine
            )
            select s.compared, s.deviation_count, v.voted_time, v.public_id, v.subject, g.name, m.vector_yes, m.voted_yes
            from summary s
            left join mine m on m.deviates
            left join voting v on v.id = m.voting_id
            left join party_group g on g.id = m.group_id
            order by v.voted_time
            """;

    private static final String ONE_MEMBER = "and tr.member_id = :member";

    private final JdbcClient jdbcClient;

    /** V0, az eredeti (hibás, lassú) szerkezet egy képviselőre. */
    public List<MemberFactionStats> findByOriginalQuery(String memberId, LocalDate firstDay, LocalDate lastDay) {
        return query(V0_ORIGINAL, memberId, firstDay, lastDay);
    }

    /** V1, a közbenső szerkezet egy képviselőre. */
    public List<MemberFactionStats> findByIntermediateQuery(String memberId, LocalDate firstDay, LocalDate lastDay) {
        return query(V1_INTERMEDIATE, memberId, firstDay, lastDay);
    }

    /** V2, az új szerkezet egy képviselőre. */
    public List<MemberFactionStats> findOne(String memberId, LocalDate firstDay, LocalDate lastDay) {
        return query(TRIPLES.formatted(ONE_MEMBER), memberId, firstDay, lastDay);
    }

    /** V3, az új szerkezet az összes képviselőre. */
    public List<MemberFactionStats> findAll(LocalDate firstDay, LocalDate lastDay) {
        return query(TRIPLES.formatted(""), null, firstDay, lastDay);
    }

    /** Egy képviselő eltérései időrendben, az összesítőkkel együtt (a V2 szerkezet). */
    public MemberDeviations findDeviations(String memberId, LocalDate firstDay, LocalDate lastDay) {
        List<DeviationRow> rows = jdbcClient
                .sql(DEVIATIONS)
                .param("member", memberId)
                .param("first", firstDay)
                .param("last", lastDay)
                .query((rs, rowNum) -> {
                    OffsetDateTime votedTime = rs.getObject("voted_time", OffsetDateTime.class);
                    FactionDeviation deviation = votedTime == null
                            ? null
                            : new FactionDeviation(
                                    votedTime.toInstant(),
                                    rs.getString("public_id"),
                                    rs.getString("subject"),
                                    rs.getString("name"),
                                    rs.getBoolean("vector_yes") ? VoteType.YES : VoteType.NO,
                                    rs.getBoolean("voted_yes") ? VoteType.YES : VoteType.NO);
                    return new DeviationRow(rs.getLong("compared"), rs.getLong("deviation_count"), deviation);
                })
                .list();
        // az összesítő minden sorban azonos; a lista a nem üres részletekből áll
        DeviationRow first = rows.get(0);
        return new MemberDeviations(
                first.compared(),
                first.deviationCount(),
                rows.stream()
                        .map(DeviationRow::deviation)
                        .filter(Objects::nonNull)
                        .toList());
    }

    private record DeviationRow(long compared, long deviationCount, FactionDeviation deviation) {}

    private List<MemberFactionStats> query(String sql, String memberId, LocalDate firstDay, LocalDate lastDay) {
        JdbcClient.StatementSpec statement =
                jdbcClient.sql(sql).param("first", firstDay).param("last", lastDay);
        if (memberId != null) {
            statement = statement.param("member", memberId);
        }
        return statement
                .query((rs, rowNum) -> new MemberFactionStats(rs.getString(1), rs.getLong(2), rs.getLong(3)))
                .list();
    }
}
