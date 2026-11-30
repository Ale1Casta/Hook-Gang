-- Correzione per la 0.9: permessi delle tabelle per chi ha fatto l'accesso.
-- (Già compresa in schema.sql; questo file serve solo per il progetto creato prima.)
grant usage on schema public to authenticated;
grant select, insert, update on public.profili to authenticated;
grant select, update on public.gruppi to authenticated;
grant select, delete on public.membri_gruppo to authenticated;
grant select, insert, update, delete on public.catture to authenticated;
grant execute on function public.sono_membro(uuid), public.stesso_gruppo(uuid) to authenticated;
grant select on public.classifica_gruppo to authenticated;
