-- Hook Gang · scaricare solo le novità, e il pallino delle catture nuove del gruppo.
--
-- Si esegue una volta sola: Supabase → SQL Editor → New query → incolla tutto → Run.
-- Si può rieseguire senza danni. Va eseguito PRIMA di usare l'app 0.31 e la nuova web app
-- (senza, app e web app funzionano come prima: riscaricano tutto ogni volta).
-- (Già compreso in schema.sql per i progetti nuovi.)
--
-- App e web app tengono una copia delle catture del gruppo e chiedono al server solo quello che è
-- cambiato dall'ultima volta. Per questo servono:
--   1. due orari decisi dal server (non dal telefono): quando una cattura è arrivata la prima volta
--      ("arrivata", per il pallino delle catture nuove) e quando è cambiata l'ultima volta ("aggiornata");
--   2. l'elenco di quello che è stato cancellato (catture, commenti, reazioni), altrimenti resterebbe
--      per sempre nelle copie dei telefoni.

-- ---------------------------------------------------------------------------------------------
-- 1. Catture: "arrivata" e "aggiornata"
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
