create table knowledge_base (
    id          bigserial primary key,
    name        varchar(120) not null,
    description varchar(500),
    created_at  timestamptz  not null default now()
);

create table document (
    id                bigserial primary key,
    knowledge_base_id bigint       not null references knowledge_base (id) on delete cascade,
    title             varchar(200) not null,
    content           text         not null,
    created_at        timestamptz  not null default now()
);

create index idx_document_knowledge_base on document (knowledge_base_id);
