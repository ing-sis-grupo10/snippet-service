-- La última versión que informó cada lenguaje. Si cambia, se vuelven a validar sus snippets (#17).
create table language_version (
    language varchar(255) primary key,
    implementation_version varchar(255) not null,
    announced_at timestamp with time zone not null,
    -- false = falta volver a validar los snippets con esta versión.
    revalidated boolean not null
);
