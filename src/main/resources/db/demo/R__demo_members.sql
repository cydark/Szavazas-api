-- Bemutató törzsadat a helyi és a konténeres futtatáshoz (a README példái ezekkel a képviselőkkel működnek).
-- Ismételhető migráció: mindig a verziós migrációk (V1, V2, ...) után fut, és idempotens, ezért nem akadályozza
-- az újabb séma-migrációk bevezetését. A tesztek nem ezt használják, hanem a src/test/resources/db/testdata mappát.

insert into member (member_id)
select 'Kepviselo' || i from generate_series(1, 10) as i
-- a korábban szavazott képviselők már szerepelhetnek (régi adatbázis)
on conflict do nothing;

insert into party_group (name) values ('Frakció A'), ('Frakció B')
on conflict (name) do nothing;

-- Az 1-5. képviselő a Frakció A tagja, a 6-10. a Frakció B-é; az 5. képviselő 2024-01-01-től frakciót váltott.
-- Csak azoknak a képviselőknek vesz fel tagságot, akiknek még nincs (így újrafuttatva nem ütközik az átfedés-tilalommal).
insert into group_membership (member_id, group_id, valid_from, valid_to)
select seed.member_id, (select id from party_group where name = seed.group_name), seed.valid_from, seed.valid_to
from (
    select 'Kepviselo' || i as member_id, 'Frakció A' as group_name, date '2022-01-01' as valid_from,
           case when i = 5 then date '2024-01-01' end as valid_to
    from generate_series(1, 5) as i
    union all
    select 'Kepviselo' || i, 'Frakció B', date '2022-01-01', null
    from generate_series(6, 10) as i
    union all
    select 'Kepviselo5', 'Frakció B', date '2024-01-01', null
) seed
where not exists (select 1 from group_membership gm where gm.member_id = seed.member_id);
