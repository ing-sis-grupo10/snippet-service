create table snippet (
    id uuid primary key,
    content_id uuid not null,
    owner_id varchar(255) not null,
    name varchar(255) not null,
    description varchar(1000),
    language varchar(255) not null,
    version varchar(255) not null,
    lint_status varchar(20) not null,
    lint_revision integer not null,
    format_status varchar(20) not null,
    format_revision integer not null,
    created_at timestamp with time zone not null,
    updated_at timestamp with time zone not null
);

create table lint_violation (
    snippet_id uuid not null references snippet (id),
    rule varchar(255) not null,
    message text not null,
    line_number integer not null,
    column_number integer not null
);

create index lint_violation_snippet_id_idx on lint_violation (snippet_id);

create table snippet_test (
    id uuid primary key,
    snippet_id uuid not null references snippet (id),
    name varchar(255) not null,
    inputs jsonb not null,
    expected_outputs jsonb not null,
    last_status varchar(20) not null,
    last_outputs jsonb,
    last_error text,
    last_run_at timestamp with time zone
);

create index snippet_test_snippet_id_idx on snippet_test (snippet_id);
