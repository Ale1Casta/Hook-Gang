-- Hook Gang 0.10 · foto profilo. Si esegue una volta: SQL Editor → New query → incolla → Run.
-- (Già compreso in schema.sql per i progetti nuovi.)
-- Archivio privato "avatar", percorso {profilo_id}/{nome}.jpg: lo vedono solo i compagni di gruppo,
-- ognuno carica e cancella solo la propria foto.

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('avatar', 'avatar', false, 524288, array['image/jpeg'])
on conflict (id) do update
    set public = false, file_size_limit = excluded.file_size_limit, allowed_mime_types = excluded.allowed_mime_types;

drop policy if exists avatar_lettura on storage.objects;
create policy avatar_lettura on storage.objects for select to authenticated
    using (bucket_id = 'avatar'
           and ((storage.foldername(name))[1] = auth.uid()::text
                or public.stesso_gruppo(((storage.foldername(name))[1])::uuid)));
drop policy if exists avatar_caricamento on storage.objects;
create policy avatar_caricamento on storage.objects for insert to authenticated
    with check (bucket_id = 'avatar' and (storage.foldername(name))[1] = auth.uid()::text);
drop policy if exists avatar_sostituzione on storage.objects;
create policy avatar_sostituzione on storage.objects for update to authenticated
    using (bucket_id = 'avatar' and (storage.foldername(name))[1] = auth.uid()::text);
drop policy if exists avatar_eliminazione on storage.objects;
create policy avatar_eliminazione on storage.objects for delete to authenticated
    using (bucket_id = 'avatar' and (storage.foldername(name))[1] = auth.uid()::text);
