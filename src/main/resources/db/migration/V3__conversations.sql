create table conversation (
    id                bigserial primary key,
    owner_id          bigint       not null references app_user (id) on delete cascade,
    knowledge_base_id bigint       references knowledge_base (id) on delete set null,
    title             varchar(200) not null,
    created_at        timestamptz  not null default now()
);

create table chat_message (
    id              bigserial primary key,
    conversation_id bigint      not null references conversation (id) on delete cascade,
    role            varchar(16) not null check (role in ('USER', 'ASSISTANT')),
    content         text        not null,
    created_at      timestamptz not null default now()
);

create index idx_conversation_owner on conversation (owner_id);
create index idx_chat_message_conversation on chat_message (conversation_id, id);
