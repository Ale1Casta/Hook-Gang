-- Hook Gang · uscite senza catture (Fase 8).
--
-- Un'uscita in cui non si è preso niente arriva come una cattura con numero 0 e senza specie.
-- Conta nei giorni di pesca del profilo, non in classifica né in bacheca, e il suo meteo
-- servirà all'indice per capire anche quando i pesci non abboccano.
--
-- Si esegue una volta sola: Supabase → SQL Editor → New query → incolla tutto → Run.
-- Si può rieseguire senza danni. Va eseguito PRIMA di usare l'app 0.13: senza, le uscite
-- senza catture restano sul telefono e non arrivano al gruppo.

-- Toglie i vecchi controlli "numero da 1 a 999" e "serve una specie" (Postgres li ha chiamati da solo).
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

-- Classifica: le uscite senza catture non sono catture e non cambiano l'"ultima cattura".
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
revoke all on public.classifica_gruppo from anon;
