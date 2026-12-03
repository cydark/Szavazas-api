-- A tesztek képviselői: a vote.member_id külső kulcs miatt minden használt azonosítónak léteznie kell.
insert into member (member_id) select 'K' || i from generate_series(1, 300) as i;
insert into member (member_id) select 'Kepviselo' || i from generate_series(1, 50) as i;
