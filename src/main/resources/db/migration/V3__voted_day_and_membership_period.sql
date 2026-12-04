-- A frakcióvektor-lekérdezések joinja: "a képviselő frakciója a szavazás napján".
-- Mindkét oldal tárolt, indexelhető oszlop lesz, így a join nem igényel soronkénti kifejezés-kiértékelést vagy korrelált subselectet.

-- A szavazás budapesti napja (ugyanaz a zóna, mint a TimeRange.ZONE). A kifejezés immutable, ezért generált oszlop lehet.
-- Az oszlop hozzáadása átírja a táblát (rövid ACCESS EXCLUSIVE zár); a voting tábla kicsi (~2 400 sor).
alter table voting
    add column voted_day date generated always as ((voted_time at time zone 'Europe/Budapest')::date) stored;

create index idx_voting_voted_day on voting (voted_day);

-- A tagság tartománya: [valid_from, valid_to), a valid_to kizárólagos, NULL = nyitott.
-- A valid_from / valid_to marad az írásra és az importra, a lekérdezések a period @> voted_day feltételt használják.
alter table group_membership
    add column period daterange generated always as (daterange(valid_from, valid_to, '[)')) stored;

-- Az átfedés-tilalom a tárolt oszlopra kerül, így ugyanaz a gist index szolgálja a kizárást és a "period @> nap" keresést.
-- Átfedő tagságnál az időszak-join duplikálná a szavazatokat, ezért ez a megkötés a lekérdezések helyességének is feltétele.
alter table group_membership drop constraint ex_group_membership_overlap;
alter table group_membership
    add constraint ex_group_membership_overlap exclude using gist (member_id with =, period with &&);
