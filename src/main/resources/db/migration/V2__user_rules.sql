-- Las reglas que cambió cada usuario. Una fila por lenguaje y tipo, porque siempre se leen y se
-- reemplazan todas juntas. Sin fila, valen las del catálogo del lenguaje.
create table user_rules (
    user_id varchar(255) not null,
    language varchar(255) not null,
    kind varchar(20) not null,
    rules jsonb not null,
    primary key (user_id, language, kind)
);
