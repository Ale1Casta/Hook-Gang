-- Hook Gang · backup privato (Fase 8).
--
-- Da qui in poi sul server finisce tutto il diario, anche quello che non si condivide:
-- luogo, note, coordinate, meteo, tecnica, esca, foto e spot. Così si recupera tutto
-- cambiando telefono e la web app vede le stesse cose dell'app Android.
--
-- La privacy verso il gruppo resta quella di prima, garantita dal server:
--   - la tabella "catture" si legge solo per le proprie righe;
--   - le catture del gruppo si leggono dalla vista "catture_visibili", che agli altri
--     mostra coordinate, meteo, tecnica ed esca solo con "Condividi posizione",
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
    case when c.profilo_id = auth.uid() or c.posizione_condivisa then c.tecnica end as tecnica,
    case when c.profilo_id = auth.uid() or c.posizione_condivisa then c.esca end as esca,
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
