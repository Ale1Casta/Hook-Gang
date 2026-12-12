-- Hook Gang · catture già viste, uguali su app e web app.
--
-- Si esegue una volta sola: Supabase → SQL Editor → New query → incolla tutto → Run.
-- Si può rieseguire senza danni. Serve dall'app 0.33 e dalla web app dello stesso giorno, e va
-- eseguito dopo commenti.sql (usa vedo_cattura). Senza, app e web app funzionano come prima: ognuna
-- ricorda per conto suo quali catture si sono già aperte.
-- (Già compreso in schema.sql per i progetti nuovi.)
--
-- Una riga per ogni cattura del gruppo che si è già vista (mostrata in Classifica › Catture o aperta):
-- spegne il pallino blu delle catture nuove. "aperta" è l'ultima volta che la si è aperta: i commenti
-- e le reazioni fino a quel momento sono letti e il pallino rosso si spegne. Così aprire una cattura
-- sul telefono spegne il pallino anche sulla web app, e viceversa. Ognuno vede solo le proprie righe.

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
