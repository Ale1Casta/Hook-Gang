-- Hook Gang · uscite di pesca ("Sono a pesca").
--
-- Si esegue una volta sola: Supabase → SQL Editor → New query → incolla tutto → Run.
-- Si può rieseguire senza danni. Va eseguito PRIMA di usare l'app 0.29 e la nuova web app.
-- (Già compreso in schema.sql per i progetti nuovi.)
--
-- Un'uscita ha inizio, fine (vuota finché è in corso), posto, tecnica ed esca. Le catture non
-- cambiano: nel diario stanno nel riquadro dell'uscita quelle fatte tra inizio e fine.
-- Le uscite le vede e le modifica solo chi le ha fatte: al gruppo non arriva niente.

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
