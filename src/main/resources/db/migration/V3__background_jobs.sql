-- Cuándo se envió a la cola el trabajo de la revisión actual. Vacío = falta enviarlo.
alter table snippet add column lint_sent_at timestamp with time zone;
alter table snippet add column format_sent_at timestamp with time zone;

-- El archivo con el código formateado en asset-service. Vacío hasta que se formatea por primera vez.
alter table snippet add column formatted_content_id uuid;

-- Un error de sintaxis no corresponde a ninguna regla. Aparece si una versión nueva del lenguaje deja
-- de aceptar un snippet que ya estaba guardado.
alter table lint_violation alter column rule drop not null;

-- Cambiar una regla busca los snippets de un usuario en un lenguaje.
create index snippet_owner_id_language_idx on snippet (owner_id, language);

-- Se consultan todo el tiempo y casi siempre son pocos.
create index snippet_lint_pending_idx on snippet (id) where lint_status = 'PENDING';
create index snippet_format_pending_idx on snippet (id) where format_status = 'PENDING';
