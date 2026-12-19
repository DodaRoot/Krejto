create table conversations
(
    id                      uuid         not null,
    user_one_id             uuid         not null,
    user_two_id             uuid         not null,
    created_at              timestamp(6) not null,
    user_one_last_read_at   timestamp(6),
    user_two_last_read_at   timestamp(6),
    primary key (id),
    constraint uq_conversations_pair unique (user_one_id, user_two_id),
    constraint chk_conversations_different_users check (user_one_id <> user_two_id)
);

create table messages
(
    id              uuid          not null,
    conversation_id uuid          not null,
    sender_id       uuid          not null,
    content         varchar(2000) not null,
    created_at      timestamp(6)  not null,
    primary key (id)
);

alter table if exists conversations
    add constraint fk_conversations_user_one
        foreign key (user_one_id)
            references users
            on delete cascade;

alter table if exists conversations
    add constraint fk_conversations_user_two
        foreign key (user_two_id)
            references users
            on delete cascade;

alter table if exists messages
    add constraint fk_messages_conversation
        foreign key (conversation_id)
            references conversations
            on delete cascade;

alter table if exists messages
    add constraint fk_messages_sender
        foreign key (sender_id)
            references users
            on delete cascade;

create index idx_conversations_user_two on conversations (user_two_id);

create index idx_messages_conversation_created on messages (conversation_id, created_at);