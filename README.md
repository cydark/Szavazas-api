# Voting API

Az Országgyűlés szavazásait rögzítő és kiértékelő REST backend (Java 21, Spring Boot 4.1, PostgreSQL).
A kérések és válaszok JSON formátumúak, a mezőnevek magyarok, a hibák `application/problem+json`
formájúak.

## Előfeltételek

- Java 21 (a Gradle wrapper a többit letölti)
- Docker: a PostgreSQL-hez, a konténeres futtatáshoz és a tesztekhez (Testcontainers)

## Megjegyzés a feladatleíráshoz: az `eljaras` kötelező

A feladatleírás a mentési kérés és a napi lista sémájában nem sorolja az `eljaras` mezőt a kötelezők
közé, az 5.2 kimutatás válaszsémájában viszont kötelező. Az alkalmazás kötelezőként kezeli, mert:

- eljárás nélkül egy szavazás nem sorolható sem normál, sem különleges eljárásba, így az 5.2
  kimutatás nem lenne egyértelmű;
- alapértéket a leírás nem ad meg, egy feltételezett érték pedig csendben torzíthatná a kimutatást.

Hiányzó `eljaras` esetén a válasz `400 Validációs hiba`.

## Futtatás helyben

```bash
docker compose up -d postgres   # PostgreSQL a localhost:5432 címen
./gradlew bootRun
```

Az alkalmazás a `http://localhost:8080` címen indul. Induláskor a Flyway létrehozza a sémát
(`src/main/resources/db/migration`), a Hibernate csak ellenőrzi (`ddl-auto: validate`). Másik porton:
`./gradlew bootRun --args='--server.port=8081'`; foglalt 5432-es portnál:
`POSTGRES_PORT=5433 docker compose up -d postgres` és
`SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5433/voting ./gradlew bootRun`.

## Futtatás konténerben

```bash
docker compose up -d --build
```

A `docker` profil a compose `postgres` szolgáltatásához csatlakozik; az adatok a `voting-db-data`
volume-on maradnak meg újraindítás után. Az alkalmazás megvárja, amíg a PostgreSQL egészséges.
Csak az image építése: `./gradlew dockerBuild` (`voting-api:latest`).

| Környezeti változó | Alapérték | Leírás |
|---|---|---|
| `VOTING_API_PORT` | `8080` | a kifelé publikált port, pl. `VOTING_API_PORT=8081 docker compose up -d` |
| `POSTGRES_PORT` | `5432` | a PostgreSQL kifelé publikált portja (helyi futtatáshoz) |
| `POSTGRES_PASSWORD` | `voting` | az adatbázis jelszava (a PostgreSQL és az alkalmazás is ezt használja) |
| `VOTING_TOTALMEMBERS` | `200` | az Országgyűlés teljes létszáma (minősített többség) |

Leállítás: `docker compose down` (a `-v` kapcsoló az adatokat tároló volume-ot is törli).

## Build és tesztek

```bash
./gradlew build          # fordítás, tesztek, formázás-ellenőrzés
./gradlew spotlessApply  # kódformázás
```

A tesztek valódi PostgreSQL-en futnak: a Testcontainers egyetlen `postgres:17-alpine` konténert
indít az összes teszthez, ezért futó Docker kell hozzájuk.

## Végpontok

Minden végpont a `/szavazasok` alatt van.

| Metódus és útvonal | Leírás |
|---|---|
| `POST /szavazas` | szavazás mentése a szavazatokkal |
| `GET /szavazat?szavazas={id}&kepviselo={kepviselo}` | egy képviselő szavazata |
| `GET /eredmeny?szavazas={id}` | egy szavazás eredménye |
| `GET /napi-szavazasok?nap=2023-12-13` | egy (budapesti) nap szavazásai |
| `GET /kepviselo-reszvetel-atlag?tol=2023-12-01&ig=2023-12-31` | átlagos részvétel |
| `GET /kulonleges-eljarasok-szama?tol=2023-12-01&ig=2023-12-31` | különleges eljárások száma |
| `GET /kepviselo-frakcio-elteresek?kepviselo=Kepviselo3&tol=2024-01-01&ig=2024-12-31` | egy képviselő mikor szavazott másként, mint a frakciója többsége |
| `GET /kepviselok-szavazasai?tol=2024-01-01&ig=2024-12-31[&kepviselo=Kepviselo3]` | képviselőnként hányszor szavazott a frakciója ellen (képviselő nélkül mindenkire) |

A frakcióvektor a frakció tagjainak igen/nem többsége a szavazás (budapesti) napján érvényes tagság szerint. A
tartózkodás nem számít, a képviselő saját szavazata beleszámít, döntetlen vagy 2-nél kevesebb igen+nem szavazat esetén
nincs vektor, a jelenléti (`j`) szavazások kimaradnak. Ismeretlen képviselő `404`, fordított időszak `400`.

A lekérdezés-változatok összehasonlításához van egy mérési végpont is
(`GET /szavazasok/diagnosztika/frakcio-elteres?valtozat=v0|v1|v2|v3&tol=…&ig=…[&kepviselo=…]`), amely alapból
**ki van kapcsolva**: `VOTING_BENCHMARKENDPOINTS=true` (vagy `voting.benchmark-endpoints=true`) kell hozzá. A `v0` és `v1`
szándékosan a lassú, korábbi szerkezet, éles forgalomra nem való.

Példa:

```bash
curl -X POST http://localhost:8080/szavazasok/szavazas \
  -H 'Content-Type: application/json' \
  -d '{
        "idopont": "2023-09-28T11:06:25Z",
        "targy": "Koltsegvetes",
        "tipus": "j",
        "eljaras": "n",
        "elnok": "Kepviselo1",
        "szavazatok": [
          { "kepviselo": "Kepviselo1", "szavazat": "i" },
          { "kepviselo": "Kepviselo2", "szavazat": "n" }
        ]
      }'
# {"szavazasId":"OJ7251"}

curl 'http://localhost:8080/szavazasok/eredmeny?szavazas=OJ7251'
```

## Adatmodell

A sémát a Flyway migrációk hozzák létre (`V1`–`V3`), az
entitásokat a Hibernate induláskor ellenőrzi. A kódolt mezők a feladatleírás egybetűs kódjait tárolják,
ezeket CHECK megkötés védi.

```mermaid
erDiagram
    voting ||--|{ vote : "szavazatai"
    member ||--o{ vote : "leadott"
    member ||--o{ group_membership : "tagságai"
    party_group ||--o{ group_membership : "tagjai"

    member {
        varchar member_id PK "max. 50, az API képviselő-azonosítója"
    }

    party_group {
        bigint id PK
        varchar name UK "max. 100"
    }

    group_membership {
        bigint id PK
        varchar member_id FK
        bigint group_id FK
        date valid_from "az új frakció első napja"
        date valid_to "kizárólagos, NULL = nyitott"
        daterange period "generált: [valid_from, valid_to)"
    }

    voting {
        bigint id PK "voting_seq"
        varchar public_id UK "6 karakter, uk_voting_public_id"
        timestamp voted_time UK "with time zone, uk_voting_voted_time"
        date voted_day "generált: a szavazás budapesti napja"
        varchar subject "max. 500"
        varchar type "j, e, m"
        varchar procedure "n, s, k, e"
        varchar president_id "max. 50"
        varchar result "F, U"
        bigint member_count "a mentéskor rögzített jelenléti létszám"
    }

    vote {
        bigint id PK "vote_seq"
        bigint voting_id FK "fk_vote_voting"
        varchar member_id FK "fk_vote_member"
        varchar choice "i, n, t"
    }
```

- Minden oszlop NOT NULL.
- Egy képviselő szavazásonként egyszer szavazhat: `uk_vote_voting_member (voting_id, member_id)`.
- Index: `idx_voting_type_voted_time (type, voted_time)` – a szavazást megelőző utolsó jelenléti
  szavazás kereséséhez.
- Képviselő csak a `member` törzsadatban szereplő lehet: ismeretlen képviselő szavazata `400 Érvénytelen
  kérés` (az `fk_vote_member` külső kulcs az utolsó védvonal).
- Egy képviselő egy napon legfeljebb egy frakció tagja (`ex_group_membership_overlap`, PostgreSQL
  `EXCLUDE USING gist` a generált `period` oszlopon; ugyanez az index szolgálja a `period @> voted_day` joinokat). A `valid_to` kizárólagos, ezért a váltás napján az új frakció számít; független
  képviselőnek nincs tagsági sora.
- Törzsadat: a `db/demo` migráció a helyi és konténeres futtatáshoz felvesz `Kepviselo1`–`Kepviselo10`
  képviselőt és két frakciót (a README példái ezekkel működnek). A tesztek saját törzsadatot kapnak
  (`src/test/resources/db/testdata`).
- Az egyedi megkötések az alkalmazás ellenőrzései mögötti utolsó védvonal: egyidejű kéréseknél is
  kizárják a duplikált időpontot, azonosítót és szavazatot.
