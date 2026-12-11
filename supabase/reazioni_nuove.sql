-- Hook Gang · pallino rosso anche per le reazioni nuove.
--
-- Si esegue una volta sola: Supabase → SQL Editor → New query → incolla tutto → Run.
-- Si può rieseguire senza danni. Va eseguito PRIMA di usare l'app 0.30 e la nuova web app.
-- (Già compreso in schema.sql per i progetti nuovi.)
--
-- Le reazioni sulle proprie catture accendono il pallino come i commenti. Per capire se una
-- reazione è nuova serve sapere quando è stata messa: cambiandola (da 🔥 a 😂) la data si aggiorna.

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
