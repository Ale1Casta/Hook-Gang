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
