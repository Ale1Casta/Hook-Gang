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

-- Il curatore: l'account con questa email (deve aver già scelto il nome nell'app).
insert into public.curatori_catalogo (profilo_id)
select u.id from auth.users u join public.profili p on p.id = u.id
where lower(u.email) = lower('LA-TUA-EMAIL@esempio.it')
on conflict do nothing;

-- Controllo: deve comparire una riga con il tuo nome.
select p.nome from public.curatori_catalogo c join public.profili p on p.id = c.profilo_id;
