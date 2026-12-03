-- Bemutató törzsadat a helyi és a konténeres futtatáshoz (a README példái ezekkel a képviselőkkel működnek).
-- A tesztek nem ezt használják, hanem a src/test/resources/db/testdata mappát.

insert into member (member_id)
select 'Kepviselo' || i from generate_series(1, 10) as i
-- a V2 már felvette a korábban szavazott képviselőket (régi adatbázis)
on conflict do nothing;

insert into party_group (name) values ('Frakció A'), ('Frakció B');

-- az 1-5. képviselő a Frakció A tagja; a 6-10. a Frakció B-é; a 5. képviselő 2024-01-01-től frakciót váltott
insert into group_membership (member_id, group_id, valid_from, valid_to)
select 'Kepviselo' || i, (select id from party_group where name = 'Frakció A'), date '2022-01-01',
       case when i = 5 then date '2024-01-01' end
from generate_series(1, 5) as i;

insert into group_membership (member_id, group_id, valid_from, valid_to)
select 'Kepviselo' || i, (select id from party_group where name = 'Frakció B'), date '2022-01-01', null
from generate_series(6, 10) as i;

insert into group_membership (member_id, group_id, valid_from, valid_to)
values ('Kepviselo5', (select id from party_group where name = 'Frakció B'), date '2024-01-01', null);
