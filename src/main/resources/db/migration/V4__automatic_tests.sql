-- Igual que el lint y el formato: la revisión permite descartar resultados viejos, y sent_at dice cuándo
-- se envió a la cola (vacío = falta enviarlo).
alter table snippet_test add column run_revision integer not null default 0;
alter table snippet_test add column sent_at timestamp with time zone;

-- Se consultan todo el tiempo y casi siempre son pocos.
create index snippet_test_pending_idx on snippet_test (id) where last_status = 'PENDING';
