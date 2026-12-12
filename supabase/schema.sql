-- Hook Gang · schema del database condiviso su Supabase (Fase 6: gruppo e classifica).
--
-- Si esegue una volta sola: Supabase → SQL Editor → New query → incolla tutto → Run.
-- Si può rieseguire senza danni: crea solo quello che manca e aggiorna funzioni e regole.
--
-- Cosa arriva qui dal telefono: solo le catture, e di ognuna solo quello che si sceglie di condividere.
-- Le coordinate arrivano solo con "Condividi posizione", la foto solo con "Condividi foto".

-- ---------------------------------------------------------------------------------------------
-- Tabelle
-- ---------------------------------------------------------------------------------------------

-- Una riga per persona, con lo stesso id dell'utente di Supabase Auth.
create table if not exists public.profili (
    id          uuid primary key references auth.users (id) on delete cascade,
    nome        text not null check (char_length(trim(nome)) between 1 and 40),
    avatar_path text,
    creato      timestamptz not null default now()
);

create table if not exists public.gruppi (
    id            uuid primary key default gen_random_uuid(),
    nome          text not null check (char_length(trim(nome)) between 1 and 60),
    codice_invito text not null unique,
    creato_da     uuid references public.profili (id) on delete set null,
    creato        timestamptz not null default now()
);

create table if not exists public.membri_gruppo (
    gruppo_id  uuid not null references public.gruppi (id) on delete cascade,
    profilo_id uuid not null references public.profili (id) on delete cascade,
    ruolo      text not null default 'membro' check (ruolo in ('admin', 'membro')),
    entrato    timestamptz not null default now(),
    primary key (gruppo_id, profilo_id)
);

-- L'id è lo stesso uuid della cattura sul telefono: rimandarla la aggiorna, non la duplica.
create table if not exists public.catture (
    id                  uuid primary key,
    profilo_id          uuid not null default auth.uid() references public.profili (id) on delete cascade,
    gruppo_id           uuid references public.gruppi (id) on delete set null,
    specie_id           text,          -- id della specie in catalogo/specie.json
    specie_libera       text,          -- "specie da schedare", scritta a mano
    numero              integer not null,  -- 0 = uscita senza catture (senza specie)
    rilasciati          integer not null default 0 check (rilasciati >= 0),
    lunghezza_cm        real,
    data_ora            timestamptz not null,
    tecnica             text,
    esca                text,
    foto_path           text,
    foto_condivisa      boolean not null default false,
    lat                 double precision,
    lon                 double precision,
    posizione_condivisa boolean not null default false,
    meteo               jsonb,
    creata              timestamptz not null default now(),
    modificata          timestamptz not null default now(),
    -- La privacy è garantita anche dal server: senza consenso questi campi restano vuoti.
    check (posizione_condivisa or (lat is null and lon is null and meteo is null)),
    check (foto_condivisa or foto_path is null)
);

-- Numero da 0 (uscita senza catture) a 999; la specie serve solo se si è preso qualcosa.
-- I vecchi controlli (numero da 1, specie sempre) si tolgono così anche sui database già creati.
do $$
declare r record;
begin
    for r in
        select conname from pg_constraint
        where conrelid = 'public.catture'::regclass and contype = 'c'
          and (pg_get_constraintdef(oid) like '%numero >= 1%'
               or pg_get_constraintdef(oid) like '%specie_libera IS NOT NULL%')
    loop
        execute format('alter table public.catture drop constraint %I', r.conname);
    end loop;
end $$;
alter table public.catture drop constraint if exists catture_numero_valido;
alter table public.catture add constraint catture_numero_valido check (numero between 0 and 999);
alter table public.catture drop constraint if exists catture_specie_o_uscita_vuota;
alter table public.catture add constraint catture_specie_o_uscita_vuota
    check (numero = 0 or specie_id is not null or specie_libera is not null);

create index if not exists catture_gruppo_data on public.catture (gruppo_id, data_ora desc);
create index if not exists catture_profilo on public.catture (profilo_id);
create index if not exists membri_profilo on public.membri_gruppo (profilo_id);

-- ---------------------------------------------------------------------------------------------
-- Funzioni di appoggio per le regole (security definer: leggono membri_gruppo senza ricorsione)
-- ---------------------------------------------------------------------------------------------

create or replace function public.sono_membro(gruppo uuid)
returns boolean language sql stable security definer set search_path = '' as $$
    select exists (
        select 1 from public.membri_gruppo m
        where m.gruppo_id = gruppo and m.profilo_id = auth.uid()
    );
$$;

-- Vero se l'utente corrente e "altro" sono nello stesso gruppo (per vedere nome e avatar).
create or replace function public.stesso_gruppo(altro uuid)
returns boolean language sql stable security definer set search_path = '' as $$
    select exists (
        select 1 from public.membri_gruppo io
        join public.membri_gruppo lui on lui.gruppo_id = io.gruppo_id
        where io.profilo_id = auth.uid() and lui.profilo_id = altro
    );
$$;

-- Codice di invito di 6 caratteri, senza lettere che si confondono (0/O, 1/I/L).
create or replace function public.nuovo_codice_invito()
returns text language sql volatile set search_path = '' as $$
    select string_agg(substr('ABCDEFGHJKMNPQRSTUVWXYZ23456789', 1 + floor(random() * 31)::int, 1), '')
    from generate_series(1, 6);
$$;

-- ---------------------------------------------------------------------------------------------
-- Operazioni sul gruppo (chiamate dall'app con rpc)
-- ---------------------------------------------------------------------------------------------

-- Crea un gruppo e ne fa admin chi lo crea.
create or replace function public.crea_gruppo(nome text)
returns public.gruppi language plpgsql security definer set search_path = '' as $$
declare
    g public.gruppi;
    codice text;
begin
    if auth.uid() is null then raise exception 'Accesso richiesto'; end if;
    if not exists (select 1 from public.profili where id = auth.uid()) then
        raise exception 'Prima scegli il tuo nome';
    end if;
    loop
        codice := public.nuovo_codice_invito();
        exit when not exists (select 1 from public.gruppi where codice_invito = codice);
    end loop;
    insert into public.gruppi (nome, codice_invito, creato_da)
    values (trim(crea_gruppo.nome), codice, auth.uid())
    returning * into g;
    insert into public.membri_gruppo (gruppo_id, profilo_id, ruolo) values (g.id, auth.uid(), 'admin');
    return g;
end;
$$;

-- Entra in un gruppo con il codice di invito (maiuscole o minuscole, spazi ignorati).
create or replace function public.entra_nel_gruppo(codice text)
returns public.gruppi language plpgsql security definer set search_path = '' as $$
declare
    g public.gruppi;
begin
    if auth.uid() is null then raise exception 'Accesso richiesto'; end if;
    if not exists (select 1 from public.profili where id = auth.uid()) then
        raise exception 'Prima scegli il tuo nome';
    end if;
    select * into g from public.gruppi
    where codice_invito = upper(replace(entra_nel_gruppo.codice, ' ', ''));
    if g.id is null then raise exception 'Codice di invito non valido'; end if;
    insert into public.membri_gruppo (gruppo_id, profilo_id) values (g.id, auth.uid())
    on conflict do nothing;
    return g;
end;
$$;

-- Tiene aggiornato "modificata" a ogni modifica di una cattura.
create or replace function public.aggiorna_modificata()
returns trigger language plpgsql set search_path = '' as $$
begin
    new.modificata := now();
    return new;
end;
$$;

drop trigger if exists catture_modificata on public.catture;
create trigger catture_modificata before update on public.catture
for each row execute function public.aggiorna_modificata();

-- ---------------------------------------------------------------------------------------------
-- Regole di accesso per riga (RLS)
-- ---------------------------------------------------------------------------------------------

alter table public.profili       enable row level security;
alter table public.gruppi        enable row level security;
alter table public.membri_gruppo enable row level security;
alter table public.catture       enable row level security;

-- Profili: ognuno vede il proprio e quelli dei compagni di gruppo, modifica solo il proprio.
drop policy if exists profili_lettura on public.profili;
create policy profili_lettura on public.profili for select to authenticated
    using (id = auth.uid() or public.stesso_gruppo(id));
drop policy if exists profili_inserimento on public.profili;
create policy profili_inserimento on public.profili for insert to authenticated
    with check (id = auth.uid());
drop policy if exists profili_modifica on public.profili;
create policy profili_modifica on public.profili for update to authenticated
    using (id = auth.uid()) with check (id = auth.uid());

-- Gruppi: visibili ai membri; si creano e si entra solo con le funzioni sopra.
drop policy if exists gruppi_lettura on public.gruppi;
create policy gruppi_lettura on public.gruppi for select to authenticated
    using (public.sono_membro(id));
drop policy if exists gruppi_modifica on public.gruppi;
create policy gruppi_modifica on public.gruppi for update to authenticated
    using (exists (select 1 from public.membri_gruppo m
                   where m.gruppo_id = id and m.profilo_id = auth.uid() and m.ruolo = 'admin'));

-- Membri: ognuno vede i membri dei propri gruppi e può uscire da un gruppo.
drop policy if exists membri_lettura on public.membri_gruppo;
create policy membri_lettura on public.membri_gruppo for select to authenticated
    using (public.sono_membro(gruppo_id));
drop policy if exists membri_uscita on public.membri_gruppo;
create policy membri_uscita on public.membri_gruppo for delete to authenticated
    using (profilo_id = auth.uid());

-- Catture: si leggono le proprie e quelle del proprio gruppo, si scrivono solo le proprie.
drop policy if exists catture_lettura on public.catture;
create policy catture_lettura on public.catture for select to authenticated
    using (profilo_id = auth.uid() or (gruppo_id is not null and public.sono_membro(gruppo_id)));
drop policy if exists catture_inserimento on public.catture;
create policy catture_inserimento on public.catture for insert to authenticated
    with check (profilo_id = auth.uid() and (gruppo_id is null or public.sono_membro(gruppo_id)));
drop policy if exists catture_modifica on public.catture;
create policy catture_modifica on public.catture for update to authenticated
    using (profilo_id = auth.uid())
    with check (profilo_id = auth.uid() and (gruppo_id is null or public.sono_membro(gruppo_id)));
drop policy if exists catture_eliminazione on public.catture;
create policy catture_eliminazione on public.catture for delete to authenticated
    using (profilo_id = auth.uid());

-- ---------------------------------------------------------------------------------------------
-- Classifica: somma del numero di pesci (rilasciati compresi) per persona e periodo.
-- Le uscite senza catture (numero 0) non contano come catture.
-- security_invoker: la vista rispetta le regole sopra, quindi ognuno vede solo il suo gruppo.
-- I periodi seguono l'ora italiana.
-- ---------------------------------------------------------------------------------------------

create or replace view public.classifica_gruppo with (security_invoker = true) as
with membri as (
    select m.gruppo_id, p.id as profilo_id, p.nome, p.avatar_path
    from public.membri_gruppo m
    join public.profili p on p.id = m.profilo_id
),
periodi (periodo, inizio) as (
    values
        ('mese',   date_trunc('month', now() at time zone 'Europe/Rome') at time zone 'Europe/Rome'),
        ('anno',   date_trunc('year',  now() at time zone 'Europe/Rome') at time zone 'Europe/Rome'),
        ('sempre', '-infinity'::timestamptz)
)
select
    m.gruppo_id,
    m.profilo_id,
    m.nome,
    m.avatar_path,
    per.periodo,
    coalesce(sum(c.numero), 0)::integer as totale,
    (count(c.id) filter (where c.numero > 0))::integer as uscite,
    max(c.data_ora) filter (where c.numero > 0) as ultima_cattura
from membri m
cross join periodi per
left join public.catture c
    on c.profilo_id = m.profilo_id
   and c.gruppo_id = m.gruppo_id
   and c.data_ora >= per.inizio
group by m.gruppo_id, m.profilo_id, m.nome, m.avatar_path, per.periodo;

grant select on public.classifica_gruppo to authenticated;

-- ---------------------------------------------------------------------------------------------
-- Foto: archivio privato "foto", percorso {gruppo_id}/{profilo_id}/{cattura_id}.jpg.
-- Le vede solo il gruppo; ognuno carica e cancella solo le proprie.
-- ---------------------------------------------------------------------------------------------

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('foto', 'foto', false, 1048576, array['image/jpeg'])
on conflict (id) do update
    set public = false, file_size_limit = excluded.file_size_limit, allowed_mime_types = excluded.allowed_mime_types;

drop policy if exists foto_lettura on storage.objects;
create policy foto_lettura on storage.objects for select to authenticated
    using (bucket_id = 'foto' and public.sono_membro(((storage.foldername(name))[1])::uuid));
drop policy if exists foto_caricamento on storage.objects;
create policy foto_caricamento on storage.objects for insert to authenticated
    with check (bucket_id = 'foto'
                and (storage.foldername(name))[2] = auth.uid()::text
                and public.sono_membro(((storage.foldername(name))[1])::uuid));
drop policy if exists foto_sostituzione on storage.objects;
create policy foto_sostituzione on storage.objects for update to authenticated
    using (bucket_id = 'foto' and (storage.foldername(name))[2] = auth.uid()::text);
drop policy if exists foto_eliminazione on storage.objects;
create policy foto_eliminazione on storage.objects for delete to authenticated
    using (bucket_id = 'foto' and (storage.foldername(name))[2] = auth.uid()::text);

-- ---------------------------------------------------------------------------------------------
-- Foto profilo: archivio privato "avatar", percorso {profilo_id}/{nome}.jpg.
-- La vedono solo i compagni di gruppo; ognuno carica e cancella solo la propria.
-- ---------------------------------------------------------------------------------------------

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('avatar', 'avatar', false, 524288, array['image/jpeg'])
on conflict (id) do update
    set public = false, file_size_limit = excluded.file_size_limit, allowed_mime_types = excluded.allowed_mime_types;

drop policy if exists avatar_lettura on storage.objects;
create policy avatar_lettura on storage.objects for select to authenticated
    using (bucket_id = 'avatar'
           and ((storage.foldername(name))[1] = auth.uid()::text
                or public.stesso_gruppo(((storage.foldername(name))[1])::uuid)));
drop policy if exists avatar_caricamento on storage.objects;
create policy avatar_caricamento on storage.objects for insert to authenticated
    with check (bucket_id = 'avatar' and (storage.foldername(name))[1] = auth.uid()::text);
drop policy if exists avatar_sostituzione on storage.objects;
create policy avatar_sostituzione on storage.objects for update to authenticated
    using (bucket_id = 'avatar' and (storage.foldername(name))[1] = auth.uid()::text);
drop policy if exists avatar_eliminazione on storage.objects;
create policy avatar_eliminazione on storage.objects for delete to authenticated
    using (bucket_id = 'avatar' and (storage.foldername(name))[1] = auth.uid()::text);

-- Permessi espliciti: i progetti Supabase nuovi non li danno più da soli alle tabelle create in SQL.
-- Cosa può fare ognuno lo decidono comunque le regole RLS qui sopra.
grant usage on schema public to authenticated;
grant select, insert, update on public.profili to authenticated;
grant select, update on public.gruppi to authenticated;
grant select, delete on public.membri_gruppo to authenticated;
grant select, insert, update, delete on public.catture to authenticated;
grant execute on function public.sono_membro(uuid), public.stesso_gruppo(uuid) to authenticated;

-- Chi non ha fatto l'accesso non vede niente.
revoke all on public.profili, public.gruppi, public.membri_gruppo, public.catture from anon;
revoke all on public.classifica_gruppo from anon;
revoke execute on function public.crea_gruppo(text), public.entra_nel_gruppo(text) from anon, public;
grant execute on function public.crea_gruppo(text), public.entra_nel_gruppo(text) to authenticated;

-- Il "battito": la GitHub Action lo chiama ogni 3 giorni perché il piano gratuito
-- mette in pausa i progetti senza attività per una settimana.
create or replace function public.battito()
returns timestamptz language sql stable set search_path = '' as $$ select now(); $$;
grant usage on schema public to anon;
grant execute on function public.battito() to anon;

-- ============ Backup privato (da backup_privato.sql: sostituisce lettura catture, classifica e foto) ============

-- Hook Gang · backup privato (Fase 8).
--
-- Da qui in poi sul server finisce tutto il diario, anche quello che non si condivide:
-- luogo, note, coordinate, meteo, tecnica, esca, foto e spot. Così si recupera tutto
-- cambiando telefono e la web app vede le stesse cose dell'app Android.
--
-- La privacy verso il gruppo resta quella di prima, garantita dal server:
--   - la tabella "catture" si legge solo per le proprie righe;
--   - le catture del gruppo si leggono dalla vista "catture_visibili", che agli altri
--     mostra sempre tecnica ed esca, coordinate e meteo solo con "Condividi posizione",
--     la foto solo con "Condividi foto", e luogo, note e precisione mai;
--   - gli spot li vede solo chi li ha salvati;
--   - le foto non condivise le scarica solo il proprietario.
--
-- Si esegue una volta sola: Supabase → SQL Editor → New query → incolla tutto → Run.
-- Si può rieseguire senza danni. Va eseguito PRIMA di usare l'app 0.14.

-- ---------------------------------------------------------------------------------------------
-- Catture: i campi che prima restavano sul telefono
-- ---------------------------------------------------------------------------------------------

alter table public.catture add column if not exists luogo text;
alter table public.catture add column if not exists note text;
alter table public.catture add column if not exists precisione_m real;

-- Via i controlli "senza consenso niente coordinate/foto": ora la privacy la fa la vista.
do $$
declare r record;
begin
    for r in
        select conname from pg_constraint
        where conrelid = 'public.catture'::regclass and contype = 'c'
          and (pg_get_constraintdef(oid) like '%posizione_condivisa OR%'
               or pg_get_constraintdef(oid) like '%foto_condivisa OR%')
    loop
        execute format('alter table public.catture drop constraint %I', r.conname);
    end loop;
end $$;

-- "modificata" la decide il telefono: serve a capire quale versione è la più recente
-- quando la stessa cattura cambia sull'app e sulla web app.
drop trigger if exists catture_modificata on public.catture;

-- Lettura diretta: solo le proprie catture (complete). Quelle del gruppo passano dalla vista.
drop policy if exists catture_lettura on public.catture;
create policy catture_lettura on public.catture for select to authenticated
    using (profilo_id = auth.uid());

-- La vista delle catture visibili: le proprie complete, quelle del gruppo con i soli campi condivisi.
-- Gira con i diritti del proprietario (non di chi legge), quindi filtra da sola le righe.
drop view if exists public.catture_visibili;
create view public.catture_visibili with (security_invoker = false) as
select
    c.id,
    c.profilo_id,
    c.gruppo_id,
    c.specie_id,
    c.specie_libera,
    c.numero,
    c.rilasciati,
    c.lunghezza_cm,
    c.data_ora,
    c.creata,
    c.modificata,
    c.posizione_condivisa,
    c.foto_condivisa,
    case when c.profilo_id = auth.uid() or c.posizione_condivisa then c.lat end as lat,
    case when c.profilo_id = auth.uid() or c.posizione_condivisa then c.lon end as lon,
    case when c.profilo_id = auth.uid() or c.posizione_condivisa then c.meteo end as meteo,
    c.tecnica,
    c.esca,
    case when c.profilo_id = auth.uid() or c.foto_condivisa then c.foto_path end as foto_path,
    case when c.profilo_id = auth.uid() then c.luogo end as luogo,
    case when c.profilo_id = auth.uid() then c.note end as note,
    case when c.profilo_id = auth.uid() then c.precisione_m end as precisione_m
from public.catture c
where c.profilo_id = auth.uid()
   or (c.gruppo_id is not null and public.sono_membro(c.gruppo_id));

revoke all on public.catture_visibili from anon, public;
grant select on public.catture_visibili to authenticated;

-- ---------------------------------------------------------------------------------------------
-- Classifica: legge tutte le catture del gruppo, quindi gira anche lei con i diritti del
-- proprietario e mostra solo i gruppi di chi legge.
-- ---------------------------------------------------------------------------------------------

drop view if exists public.classifica_gruppo;
create view public.classifica_gruppo with (security_invoker = false) as
with membri as (
    select m.gruppo_id, p.id as profilo_id, p.nome, p.avatar_path
    from public.membri_gruppo m
    join public.profili p on p.id = m.profilo_id
    where public.sono_membro(m.gruppo_id)
),
periodi (periodo, inizio) as (
    values
        ('mese',   date_trunc('month', now() at time zone 'Europe/Rome') at time zone 'Europe/Rome'),
        ('anno',   date_trunc('year',  now() at time zone 'Europe/Rome') at time zone 'Europe/Rome'),
        ('sempre', '-infinity'::timestamptz)
)
select
    m.gruppo_id,
    m.profilo_id,
    m.nome,
    m.avatar_path,
    per.periodo,
    coalesce(sum(c.numero), 0)::integer as totale,
    (count(c.id) filter (where c.numero > 0))::integer as uscite,
    max(c.data_ora) filter (where c.numero > 0) as ultima_cattura
from membri m
cross join periodi per
left join public.catture c
    on c.profilo_id = m.profilo_id
   and c.gruppo_id = m.gruppo_id
   and c.data_ora >= per.inizio
group by m.gruppo_id, m.profilo_id, m.nome, m.avatar_path, per.periodo;

revoke all on public.classifica_gruppo from anon, public;
grant select on public.classifica_gruppo to authenticated;

-- ---------------------------------------------------------------------------------------------
-- Spot: i posti salvati, visibili solo a chi li ha creati
-- ---------------------------------------------------------------------------------------------

create table if not exists public.spot (
    id         uuid primary key,
    profilo_id uuid not null default auth.uid() references public.profili (id) on delete cascade,
    nome       text not null check (char_length(trim(nome)) between 1 and 80),
    lat        double precision not null,
    lon        double precision not null,
    creato     timestamptz not null default now(),
    modificato timestamptz not null default now()
);
create index if not exists spot_profilo on public.spot (profilo_id);

alter table public.spot enable row level security;
drop policy if exists spot_proprietario on public.spot;
create policy spot_proprietario on public.spot for all to authenticated
    using (profilo_id = auth.uid()) with check (profilo_id = auth.uid());

grant select, insert, update, delete on public.spot to authenticated;
revoke all on public.spot from anon;

-- ---------------------------------------------------------------------------------------------
-- Foto: ora si caricano anche quelle non condivise. Il proprietario vede sempre le sue,
-- il gruppo solo quelle della cattura con "Condividi foto".
-- ---------------------------------------------------------------------------------------------

create or replace function public.foto_visibile(percorso text)
returns boolean language sql stable security definer set search_path = '' as $$
    select (storage.foldername(percorso))[2] = auth.uid()::text
        or exists (
            select 1 from public.catture c
            where c.foto_path = percorso and c.foto_condivisa
              and c.gruppo_id is not null and public.sono_membro(c.gruppo_id)
        );
$$;
grant execute on function public.foto_visibile(text) to authenticated;

drop policy if exists foto_lettura on storage.objects;
create policy foto_lettura on storage.objects for select to authenticated
    using (bucket_id = 'foto' and public.foto_visibile(name));

-- ============ Curatori del catalogo (da curatore_catalogo.sql; l'email si aggiunge con quello script) ============

-- Hook Gang · chi cura il catalogo delle specie.
--
-- Solo i curatori vedono nel Catalogo l'elenco delle specie da schedare e il tasto
-- "Manda per il catalogo". Il curatore si indica con l'email del suo account: l'email
-- resta qui nell'editor SQL e non finisce nel codice dell'app (che è pubblico).
--
-- Si esegue una volta sola: Supabase → SQL Editor → New query → incolla tutto →
-- sostituisci l'email nell'ultima istruzione → Run. Si può rieseguire senza danni,
-- anche per aggiungere un altro curatore.

create table if not exists public.curatori_catalogo (
    profilo_id uuid primary key references public.profili (id) on delete cascade
);

alter table public.curatori_catalogo enable row level security;

-- Ognuno può sapere solo se è curatore lui.
drop policy if exists curatori_lettura on public.curatori_catalogo;
create policy curatori_lettura on public.curatori_catalogo for select to authenticated
    using (profilo_id = auth.uid());

grant select on public.curatori_catalogo to authenticated;
revoke all on public.curatori_catalogo from anon;

-- ============ Collegamento delle catture da schedare (da collega_da_schedare.sql) ============

-- Hook Gang · chi cura il catalogo collega alle schede nuove le catture "da schedare" del gruppo.
--
-- Ognuno può modificare solo le proprie catture: senza questa funzione una cattura da schedare si collega
-- alla scheda nuova solo quando il suo autore apre l'app. Con questa, quando chi cura il catalogo apre
-- "specie da schedare", le voci che il catalogo riconosce si collegano subito per tutto il gruppo.
-- La funzione cambia solo la specie, e solo di catture ancora senza specie, nei gruppi del curatore.
--
-- Si esegue una volta sola, dopo curatore_catalogo.sql: Supabase → SQL Editor → New query → incolla tutto → Run.

create or replace function public.collega_da_schedare(collegamenti jsonb)
returns integer language plpgsql security definer set search_path = '' as $$
declare
    n integer;
begin
    if not exists (select 1 from public.curatori_catalogo where profilo_id = auth.uid()) then
        raise exception 'Solo chi cura il catalogo può collegare le catture';
    end if;
    update public.catture c
       set specie_id = x.specie_id,
           specie_libera = null,
           modificata = now()
      from jsonb_to_recordset(collegamenti) as x(id uuid, specie_id text)
     where c.id = x.id
       and c.specie_id is null
       and c.numero > 0
       and x.specie_id is not null
       and c.gruppo_id is not null
       and public.sono_membro(c.gruppo_id);
    get diagnostics n = row_count;
    return n;
end;
$$;

revoke all on function public.collega_da_schedare(jsonb) from public, anon;
grant execute on function public.collega_da_schedare(jsonb) to authenticated;

-- ============ Peso delle catture (da peso.sql) ============
-- Hook Gang · peso delle catture.
--
-- Aggiunge alla cattura il peso in kg (facoltativo, con i decimali). Come la misura, il gruppo lo vede sempre.
--
-- Si esegue una volta sola, dopo collega_da_schedare.sql: Supabase → SQL Editor → New query → incolla tutto → Run.
-- Si può rieseguire senza danni. Va eseguito PRIMA di usare l'app 0.18.

alter table public.catture add column if not exists peso_kg real check (peso_kg is null or peso_kg > 0);

-- Stessa vista di prima, con il peso in fondo (una vista si può allargare solo aggiungendo colonne in coda).
create or replace view public.catture_visibili with (security_invoker = false) as
select
    c.id,
    c.profilo_id,
    c.gruppo_id,
    c.specie_id,
    c.specie_libera,
    c.numero,
    c.rilasciati,
    c.lunghezza_cm,
    c.data_ora,
    c.creata,
    c.modificata,
    c.posizione_condivisa,
    c.foto_condivisa,
    case when c.profilo_id = auth.uid() or c.posizione_condivisa then c.lat end as lat,
    case when c.profilo_id = auth.uid() or c.posizione_condivisa then c.lon end as lon,
    case when c.profilo_id = auth.uid() or c.posizione_condivisa then c.meteo end as meteo,
    c.tecnica,
    c.esca,
    case when c.profilo_id = auth.uid() or c.foto_condivisa then c.foto_path end as foto_path,
    case when c.profilo_id = auth.uid() then c.luogo end as luogo,
    case when c.profilo_id = auth.uid() then c.note end as note,
    case when c.profilo_id = auth.uid() then c.precisione_m end as precisione_m,
    c.peso_kg
from public.catture c
where c.profilo_id = auth.uid()
   or (c.gruppo_id is not null and public.sono_membro(c.gruppo_id));

revoke all on public.catture_visibili from anon, public;
grant select on public.catture_visibili to authenticated;

-- ---------------------------------------------------------------------------------------------
-- Commenti e reazioni (anche in commenti.sql per i database già creati)
-- ---------------------------------------------------------------------------------------------

-- Vero se l'utente corrente vede la cattura (sua, o di un gruppo di cui fa parte).
create or replace function public.vedo_cattura(cattura uuid)
returns boolean language sql stable security definer set search_path = '' as $$
    select exists (
        select 1 from public.catture c
        where c.id = cattura
          and (c.profilo_id = auth.uid() or (c.gruppo_id is not null and public.sono_membro(c.gruppo_id)))
    );
$$;

-- Vero se la cattura è dell'utente corrente.
create or replace function public.mia_cattura(cattura uuid)
returns boolean language sql stable security definer set search_path = '' as $$
    select exists (select 1 from public.catture c where c.id = cattura and c.profilo_id = auth.uid());
$$;

create table if not exists public.commenti (
    id         uuid primary key default gen_random_uuid(),
    cattura_id uuid not null references public.catture (id) on delete cascade,
    profilo_id uuid not null default auth.uid() references public.profili (id) on delete cascade,
    testo      text not null check (char_length(trim(testo)) between 1 and 500),
    creato     timestamptz not null default now()
);
create index if not exists commenti_cattura on public.commenti (cattura_id, creato);

alter table public.commenti enable row level security;

drop policy if exists commenti_lettura on public.commenti;
create policy commenti_lettura on public.commenti for select to authenticated
    using (public.vedo_cattura(cattura_id));
drop policy if exists commenti_inserimento on public.commenti;
create policy commenti_inserimento on public.commenti for insert to authenticated
    with check (profilo_id = auth.uid() and public.vedo_cattura(cattura_id));
drop policy if exists commenti_eliminazione on public.commenti;
create policy commenti_eliminazione on public.commenti for delete to authenticated
    using (profilo_id = auth.uid() or public.mia_cattura(cattura_id));

revoke all on public.commenti from anon, public;
grant select, insert, delete on public.commenti to authenticated;

create table if not exists public.reazioni (
    cattura_id uuid not null references public.catture (id) on delete cascade,
    profilo_id uuid not null default auth.uid() references public.profili (id) on delete cascade,
    emoji      text not null check (emoji in ('🔥', '👏', '😍', '😂', '😮', '🎣')),
    creata     timestamptz not null default now(),
    primary key (cattura_id, profilo_id)
);

alter table public.reazioni enable row level security;

drop policy if exists reazioni_lettura on public.reazioni;
create policy reazioni_lettura on public.reazioni for select to authenticated
    using (public.vedo_cattura(cattura_id));
drop policy if exists reazioni_inserimento on public.reazioni;
create policy reazioni_inserimento on public.reazioni for insert to authenticated
    with check (profilo_id = auth.uid() and public.vedo_cattura(cattura_id));
drop policy if exists reazioni_modifica on public.reazioni;
create policy reazioni_modifica on public.reazioni for update to authenticated
    using (profilo_id = auth.uid()) with check (profilo_id = auth.uid() and public.vedo_cattura(cattura_id));
drop policy if exists reazioni_eliminazione on public.reazioni;
create policy reazioni_eliminazione on public.reazioni for delete to authenticated
    using (profilo_id = auth.uid());

revoke all on public.reazioni from anon, public;
grant select, insert, update, delete on public.reazioni to authenticated;

-- Cambiando la reazione la data si aggiorna: serve al pallino delle reazioni nuove.
create or replace function public.reazione_cambiata()
returns trigger language plpgsql set search_path = '' as $$
begin
    if new.emoji is distinct from old.emoji then
        new.creata := now();
    end if;
    return new;
end;
$$;

drop trigger if exists reazioni_cambiata on public.reazioni;
create trigger reazioni_cambiata before update on public.reazioni
    for each row execute function public.reazione_cambiata();

-- ---------------------------------------------------------------------------------------------
-- Uscite di pesca, "Sono a pesca" (anche in uscite.sql per i database già creati)
-- ---------------------------------------------------------------------------------------------

create table if not exists public.uscite (
    id         uuid primary key,
    profilo_id uuid not null default auth.uid() references public.profili (id) on delete cascade,
    inizio     timestamptz not null,
    fine       timestamptz,
    luogo      text check (luogo is null or char_length(luogo) <= 200),
    lat        double precision,
    lon        double precision,
    tecnica    text check (tecnica is null or char_length(tecnica) <= 100),
    esca       text check (esca is null or char_length(esca) <= 100),
    -- La decide il telefono: dice quale versione è la più recente tra app e web app.
    modificata timestamptz not null default now(),
    constraint uscite_fine_dopo_inizio check (fine is null or fine >= inizio)
);
create index if not exists uscite_profilo on public.uscite (profilo_id, inizio desc);

alter table public.uscite enable row level security;

drop policy if exists uscite_lettura on public.uscite;
create policy uscite_lettura on public.uscite for select to authenticated
    using (profilo_id = auth.uid());
drop policy if exists uscite_inserimento on public.uscite;
create policy uscite_inserimento on public.uscite for insert to authenticated
    with check (profilo_id = auth.uid());
drop policy if exists uscite_modifica on public.uscite;
create policy uscite_modifica on public.uscite for update to authenticated
    using (profilo_id = auth.uid()) with check (profilo_id = auth.uid());
drop policy if exists uscite_eliminazione on public.uscite;
create policy uscite_eliminazione on public.uscite for delete to authenticated
    using (profilo_id = auth.uid());

revoke all on public.uscite from anon, public;
grant select, insert, update, delete on public.uscite to authenticated;

-- ---------------------------------------------------------------------------------------------
-- Novità senza riscaricare tutto e catture nuove del gruppo (anche in novita.sql per i database già creati)
-- ---------------------------------------------------------------------------------------------

alter table public.catture add column if not exists arrivata timestamptz;
alter table public.catture add column if not exists aggiornata timestamptz;

-- Le catture che ci sono già: arrivate quando sono state create, aggiornate adesso.
update public.catture set arrivata = coalesce(creata, now()) where arrivata is null;
update public.catture set aggiornata = now() where aggiornata is null;

alter table public.catture alter column arrivata set default now();
alter table public.catture alter column arrivata set not null;
alter table public.catture alter column aggiornata set default now();
alter table public.catture alter column aggiornata set not null;

create index if not exists catture_gruppo_aggiornata on public.catture (gruppo_id, aggiornata);

-- Li decide sempre il server: quello che manda il telefono non conta.
create or replace function public.cattura_ricevuta()
returns trigger language plpgsql set search_path = '' as $$
begin
    if tg_op = 'INSERT' then
        new.arrivata := now();
    else
        new.arrivata := old.arrivata;
    end if;
    new.aggiornata := now();
    return new;
end;
$$;

drop trigger if exists catture_ricevuta on public.catture;
create trigger catture_ricevuta before insert or update on public.catture
    for each row execute function public.cattura_ricevuta();

-- Stessa vista di prima (peso.sql), con i due orari in fondo.
create or replace view public.catture_visibili with (security_invoker = false) as
select
    c.id,
    c.profilo_id,
    c.gruppo_id,
    c.specie_id,
    c.specie_libera,
    c.numero,
    c.rilasciati,
    c.lunghezza_cm,
    c.data_ora,
    c.creata,
    c.modificata,
    c.posizione_condivisa,
    c.foto_condivisa,
    case when c.profilo_id = auth.uid() or c.posizione_condivisa then c.lat end as lat,
    case when c.profilo_id = auth.uid() or c.posizione_condivisa then c.lon end as lon,
    case when c.profilo_id = auth.uid() or c.posizione_condivisa then c.meteo end as meteo,
    c.tecnica,
    c.esca,
    case when c.profilo_id = auth.uid() or c.foto_condivisa then c.foto_path end as foto_path,
    case when c.profilo_id = auth.uid() then c.luogo end as luogo,
    case when c.profilo_id = auth.uid() then c.note end as note,
    case when c.profilo_id = auth.uid() then c.precisione_m end as precisione_m,
    c.peso_kg,
    c.arrivata,
    c.aggiornata
from public.catture c
where c.profilo_id = auth.uid()
   or (c.gruppo_id is not null and public.sono_membro(c.gruppo_id));

revoke all on public.catture_visibili from anon, public;
grant select on public.catture_visibili to authenticated;

-- ---------------------------------------------------------------------------------------------
-- 2. Cosa è stato cancellato
-- ---------------------------------------------------------------------------------------------

-- [chiave]: l'id della cattura o del commento; per una reazione "cattura/persona".
-- Una cattura che passa a un altro gruppo conta come cancellata per il gruppo di prima.
create table if not exists public.cancellate (
    tabella    text not null check (tabella in ('catture', 'commenti', 'reazioni')),
    chiave     text not null,
    gruppo_id  uuid not null,
    cattura_id uuid not null,
    quando     timestamptz not null default now()
);
create index if not exists cancellate_gruppo on public.cancellate (gruppo_id, quando);
create index if not exists cancellate_quando on public.cancellate (quando);

alter table public.cancellate enable row level security;

-- Si legge solo quello dei propri gruppi; lo scrivono soltanto le funzioni qui sotto.
drop policy if exists cancellate_lettura on public.cancellate;
create policy cancellate_lettura on public.cancellate for select to authenticated
    using (public.sono_membro(gruppo_id));

revoke all on public.cancellate from anon, public;
grant select on public.cancellate to authenticated;

-- Chi non apre l'app da più di 30 giorni riscarica tutto: le annotazioni più vecchie di 60 non servono.
create or replace function public.pulisci_cancellate()
returns void language sql security definer set search_path = '' as $$
    delete from public.cancellate where quando < now() - interval '60 days';
$$;
revoke all on function public.pulisci_cancellate() from anon, public, authenticated;

create or replace function public.cattura_cancellata()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    if tg_op = 'UPDATE' and new.gruppo_id is not distinct from old.gruppo_id then
        return null;
    end if;
    if old.gruppo_id is not null then
        insert into public.cancellate (tabella, chiave, gruppo_id, cattura_id)
        values ('catture', old.id::text, old.gruppo_id, old.id);
        perform public.pulisci_cancellate();
    end if;
    return null;
end;
$$;

drop trigger if exists catture_cancellata on public.catture;
create trigger catture_cancellata after delete or update of gruppo_id on public.catture
    for each row execute function public.cattura_cancellata();

-- Commenti e reazioni: se la cattura non c'è più (cancellata insieme a loro) basta l'annotazione della cattura.
create or replace function public.commento_cancellato()
returns trigger language plpgsql security definer set search_path = '' as $$
declare
    g uuid;
begin
    select c.gruppo_id into g from public.catture c where c.id = old.cattura_id;
    if g is not null then
        insert into public.cancellate (tabella, chiave, gruppo_id, cattura_id)
        values ('commenti', old.id::text, g, old.cattura_id);
    end if;
    return null;
end;
$$;

drop trigger if exists commenti_cancellato on public.commenti;
create trigger commenti_cancellato after delete on public.commenti
    for each row execute function public.commento_cancellato();

create or replace function public.reazione_cancellata()
returns trigger language plpgsql security definer set search_path = '' as $$
declare
    g uuid;
begin
    select c.gruppo_id into g from public.catture c where c.id = old.cattura_id;
    if g is not null then
        insert into public.cancellate (tabella, chiave, gruppo_id, cattura_id)
        values ('reazioni', old.cattura_id::text || '/' || old.profilo_id::text, g, old.cattura_id);
    end if;
    return null;
end;
$$;

drop trigger if exists reazioni_cancellata on public.reazioni;
create trigger reazioni_cancellata after delete on public.reazioni
    for each row execute function public.reazione_cancellata();

-- ---------------------------------------------------------------------------------------------
-- 3. Reazioni e commenti dopo un certo momento: indici per la ricerca
-- ---------------------------------------------------------------------------------------------

create index if not exists reazioni_creata on public.reazioni (creata);
create index if not exists commenti_creato on public.commenti (creato);

-- ---------------------------------------------------------------------------------------------
-- Catture già viste, uguali su app e web app (anche in letture.sql per i database già creati)
-- ---------------------------------------------------------------------------------------------

create table if not exists public.letture (
    profilo_id uuid not null default auth.uid() references public.profili (id) on delete cascade,
    cattura_id uuid not null references public.catture (id) on delete cascade,
    aperta     timestamptz,
    aggiornata timestamptz not null default now(),
    primary key (profilo_id, cattura_id)
);
create index if not exists letture_aggiornata on public.letture (profilo_id, aggiornata);

-- Gli orari li decide il server, come quelli di commenti e reazioni: con l'ora del telefono un
-- orologio avanti di qualche minuto farebbe sembrare letti commenti che non lo sono.
create or replace function public.lettura_ricevuta()
returns trigger language plpgsql set search_path = '' as $$
begin
    if tg_op = 'INSERT' then
        if new.aperta is not null then
            new.aperta := now();
        end if;
    elsif new.aperta is distinct from old.aperta then
        new.aperta := case when new.aperta is null then old.aperta else now() end;
    end if;
    new.aggiornata := now();
    return new;
end;
$$;

drop trigger if exists letture_ricevuta on public.letture;
create trigger letture_ricevuta before insert or update on public.letture
    for each row execute function public.lettura_ricevuta();

alter table public.letture enable row level security;

drop policy if exists letture_lettura on public.letture;
create policy letture_lettura on public.letture for select to authenticated
    using (profilo_id = auth.uid());
drop policy if exists letture_inserimento on public.letture;
create policy letture_inserimento on public.letture for insert to authenticated
    with check (profilo_id = auth.uid() and public.vedo_cattura(cattura_id));
drop policy if exists letture_modifica on public.letture;
create policy letture_modifica on public.letture for update to authenticated
    using (profilo_id = auth.uid()) with check (profilo_id = auth.uid());

revoke all on public.letture from anon, public;
grant select, insert, update on public.letture to authenticated;
