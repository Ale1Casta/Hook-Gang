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
