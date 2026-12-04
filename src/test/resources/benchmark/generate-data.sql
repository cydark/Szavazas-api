-- Mérési és paritásteszt-adat generátor (determinisztikus: ugyanazokkal a paraméterekkel mindig ugyanazt az adatot adja).
--
-- Paraméterek (psql-ben -v kapcsolóval, a Java-tesztekben a BenchmarkData tölti ki):
--   :members       képviselők száma                      (pl. 200)
--   :groups        frakciók száma, legalább 2            (pl. 7)
--   :votings       szavazások száma 4 évre elosztva      (pl. 2400)
--   :independents  frakció nélküli képviselők száma      (pl. 3)
--   :switchers     frakciót váltó képviselők (kb.)       (pl. 10)
--
-- Kézi futtatás (üres vagy demó adatbázison, a séma után):
--   psql -h localhost -U voting -d voting -v members=200 -v groups=7 -v votings=2400 -v independents=3 -v switchers=10 \
--        -f src/test/resources/benchmark/generate-data.sql
--   (a méretek: 2400 szavazás ~480 ezer szavazat; ~24000 -> ~4,8 M; ~158000 -> ~31 M)
--
-- Szabályok: minden frakció legalább 2 tagú (nincs 1 fős frakció); a képviselők ~95%-a vesz részt egy szavazáson
-- (G0001, az elnök mindig); a frakció szavazásonként egy "irányt" követ, a tagok ~10%-a ellenszavaz, ~5% tartózkodik;
-- a frakció nélküliek véletlenszerűen szavaznak; a jelenléti (j) szavazáson mindenki igennel jelzi jelenlétét.
-- Az azonosítók nagy értékről indulnak (1 000 000 000), így nem ütköznek a Hibernate szekvenciáival.
--
-- Az állapot egy segédfüggvényen át determinisztikus: benchmark_rnd(szöveg) -> [0, 1).

create or replace function benchmark_rnd(seed text) returns double precision
    language sql immutable parallel safe
    as $$ select (('x' || substr(md5(seed), 1, 7))::bit(28)::int)::double precision / 268435456.0 $$;

insert into member (member_id)
select 'G' || lpad(idx::text, 4, '0') from generate_series(1, :members) idx
on conflict do nothing;

insert into party_group (name)
select 'Gen frakció ' || g from generate_series(1, :groups) g
on conflict (name) do nothing;

-- Tagságok: a képviselők egyenetlen méretű frakciókba kerülnek; a váltók a periódus közepén a következő frakcióba mennek.
-- A frakció nélküliek (utolsó :independents képviselő) nem kapnak tagságot.
insert into group_membership (member_id, group_id, valid_from, valid_to)
select s.member_id, g.id, s.valid_from, s.valid_to
from (
    with m as (
        select idx,
               'G' || lpad(idx::text, 4, '0') as member_id,
               1 + floor(:groups * power((idx - 1)::double precision / (:members - :independents), 1.4))::int as grp,
               (:switchers > 0
                   and mod(idx, greatest((:members - :independents) / greatest(:switchers, 1), 2)) = 0) as switcher,
               date '2022-01-03' + (300 + floor(benchmark_rnd('switch' || idx) * 860))::int as switch_day
        from generate_series(1, :members - :independents) idx
    )
    select member_id, grp, date '2021-12-01' as valid_from, case when switcher then switch_day end as valid_to
    from m
    union all
    select member_id, grp % :groups + 1, switch_day, null::date
    from m
    where switcher
) s
join (
    select id, row_number() over (order by id) as n from party_group where name like 'Gen frakció %'
) g on g.n = s.grp;

-- Szavazások: 4 évre egyenletesen elosztva, másodperc pontossággal (az időpont egyedi).
insert into voting (id, public_id, voted_time, subject, type, procedure, president_id, result, member_count)
select 1000000000 + i,
       chr(65 + (i / 10000) / 26 % 26) || chr(65 + (i / 10000) % 26) || lpad((i % 10000)::text, 4, '0'),
       timestamptz '2022-01-03 09:00:00+01'
           + floor((i - 1) * (1460 * 86400.0 / :votings))::bigint * interval '1 second',
       'Generált szavazás ' || i,
       case when mod(i, 20) in (0, 10) then 'j' when mod(i, 20) < 10 then 'e' else 'm' end,
       case when mod(i, 17) = 0 then 's' else 'n' end,
       'G0001',
       'F',
       0
from generate_series(1, :votings) i;

-- Szavazatok: az akkori frakciót a tagság tartományából kapja (period @> voted_day).
insert into vote (id, voting_id, member_id, choice)
select 1000000000 + (v.id - 1000000000 - 1) * :members + x.idx,
       v.id,
       x.member_id,
       case
           when v.type = 'j' then 'i'
           when benchmark_rnd('abs' || v.id || x.member_id) < 0.05 then 't'
           when (benchmark_rnd('line' || v.id || coalesce(gm.group_id::text, x.member_id)) < 0.5)
                    = (benchmark_rnd('dev' || v.id || x.member_id) >= 0.1) then 'i'
           else 'n'
       end
from voting v
cross join (
    select idx, 'G' || lpad(idx::text, 4, '0') as member_id from generate_series(1, :members) idx
) x
left join group_membership gm on gm.member_id = x.member_id and gm.period @> v.voted_day
where v.subject like 'Generált szavazás %'
  and (x.idx = 1 or benchmark_rnd('att' || v.id || x.member_id) < 0.95);

-- A jelenléti létszám a szavazók száma (ahogy az alkalmazás is rögzíti).
update voting v
set member_count = c.n
from (select voting_id, count(*) as n from vote group by voting_id) c
where c.voting_id = v.id
  and v.subject like 'Generált szavazás %';

analyze member;
analyze party_group;
analyze group_membership;
analyze voting;
analyze vote;

drop function benchmark_rnd(text);
