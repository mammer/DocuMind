create table app_user (
    id            bigserial primary key,
    email         varchar(254) not null unique,
    password_hash varchar(100) not null,
    created_at    timestamptz  not null default now()
);

-- Knowledge bases created before this stage have no owner and nobody could ever reach them
-- through the secured API, so they are removed rather than assigned to an arbitrary user.
alter table knowledge_base add column owner_id bigint references app_user (id) on delete cascade;
delete from knowledge_base where owner_id is null;
alter table knowledge_base alter column owner_id set not null;
create index idx_knowledge_base_owner on knowledge_base (owner_id);
