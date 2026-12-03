-- Az 1. fázis sémája (korábban a Hibernate hozta létre az entitásokból): szavazás és szavazatai.
-- A kódolt oszlopok a feladatleírás egybetűs kódjait tárolják, ezeket CHECK megkötés védi.

-- az allocationSize (50) miatt a szekvenciák 50-esével lépnek (a Hibernate validate ezt is ellenőrzi)
create sequence voting_seq start with 1 increment by 50;
create sequence vote_seq start with 1 increment by 50;

create table voting (
    id bigint not null,
    public_id varchar(6) not null,
    voted_time timestamp(6) with time zone not null,
    subject varchar(500) not null,
    type varchar(1) not null,
    procedure varchar(1) not null,
    president_id varchar(50) not null,
    result varchar(1) not null,
    -- a mentéskor rögzített jelenléti létszám
    member_count bigint not null,
    primary key (id),
    constraint uk_voting_public_id unique (public_id),
    constraint uk_voting_voted_time unique (voted_time),
    constraint ck_voting_type check (type in ('j', 'e', 'm')),
    constraint ck_voting_procedure check (procedure in ('n', 's', 'k', 'e')),
    constraint ck_voting_result check (result in ('F', 'U'))
);

-- az előző jelenléti szavazás kereséséhez
create index idx_voting_type_voted_time on voting (type, voted_time);

create table vote (
    id bigint not null,
    voting_id bigint not null,
    member_id varchar(50) not null,
    choice varchar(1) not null,
    primary key (id),
    constraint uk_vote_voting_member unique (voting_id, member_id),
    constraint fk_vote_voting foreign key (voting_id) references voting,
    constraint ck_vote_choice check (choice in ('i', 'n', 't'))
);
