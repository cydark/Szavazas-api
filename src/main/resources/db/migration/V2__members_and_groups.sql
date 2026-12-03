-- 2. fázis: képviselők, frakciók és az időben érvényes frakciótagság.

-- az EXCLUDE megkötéshez: az egyenlőség (member_id) és a tartományok átfedése egy gist indexben
create extension if not exists btree_gist;

create table member (
    member_id varchar(50) not null,
    primary key (member_id)
);

create table party_group (
    id bigint generated always as identity,
    name varchar(100) not null,
    primary key (id),
    constraint uk_party_group_name unique (name)
);

-- Egy képviselő egy napon legfeljebb egy frakció tagja (független = nincs sor).
-- valid_from az új frakció első napja, valid_to kizárólagos (NULL = nyitott), ezért a váltás napján az új frakció számít.
create table group_membership (
    id bigint generated always as identity,
    member_id varchar(50) not null,
    group_id bigint not null,
    valid_from date not null,
    valid_to date,
    primary key (id),
    constraint fk_group_membership_member foreign key (member_id) references member,
    constraint fk_group_membership_group foreign key (group_id) references party_group,
    constraint ck_group_membership_interval check (valid_to is null or valid_to > valid_from),
    constraint ex_group_membership_overlap exclude using gist (
        member_id with =,
        daterange(valid_from, valid_to, '[)') with &&
    )
);

-- a képviselő érvényes tagságának kereséséhez egy adott napon
create index idx_group_membership_member_from on group_membership (member_id, valid_from);
-- a frakció tagjainak kereséséhez egy adott napon
create index idx_group_membership_group_from on group_membership (group_id, valid_from);

-- a már rögzített szavazatok képviselői (régi adatbázis) bekerülnek, hogy a külső kulcs felvehető legyen
insert into member (member_id)
select distinct member_id from vote;

alter table vote add constraint fk_vote_member foreign key (member_id) references member;

-- egy képviselő szavazatai szavazás szerint; a choice benne van, így a lekérdezés a táblát nem is olvassa (index-only)
create index idx_vote_member_voting on vote (member_id, voting_id) include (choice);
