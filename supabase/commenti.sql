-- Hook Gang · commenti e reazioni alle catture del gruppo.
--
-- Si esegue una volta sola: Supabase → SQL Editor → New query → incolla tutto → Run.
-- Si può rieseguire senza danni. Va eseguito PRIMA di usare l'app 0.27 e la nuova web app.
-- (Già compreso in schema.sql per i progetti nuovi.)
--
-- Commenti e reazioni li vede e li scrive solo chi vede la cattura: il suo autore e i compagni di gruppo.
-- Ognuno cancella i propri commenti; l'autore della cattura può cancellare anche quelli degli altri
-- sotto la sua cattura. Una sola reazione a testa per cattura (sceglierne un'altra la sostituisce).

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
