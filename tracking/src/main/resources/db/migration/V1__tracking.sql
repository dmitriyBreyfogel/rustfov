create table watch (
    owner_id varchar(17) not null,
    player_id bigint not null check (player_id > 0),
    primary key (owner_id, player_id)
);

create table presence (
    player_id bigint primary key,
    online boolean not null,
    checked_at timestamptz not null default now()
);

create table notification (
    id bigint generated always as identity primary key,
    owner_id varchar(17) not null,
    player_id bigint not null,
    player_name text not null,
    online boolean not null,
    observed_at timestamptz not null default now(),
    seen boolean not null default false
);

create index notification_inbox on notification (owner_id, id desc);
