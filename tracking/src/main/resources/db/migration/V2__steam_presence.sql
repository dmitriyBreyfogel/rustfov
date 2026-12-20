alter table presence add column player_name text;
alter table presence add column available boolean not null default false;
