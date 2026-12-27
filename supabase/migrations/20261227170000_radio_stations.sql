create table if not exists public.radio_stations (
  id uuid primary key default gen_random_uuid(),
  station_uuid text unique,
  name text not null,
  genre text not null,
  stream_url text not null,
  homepage text,
  favicon text,
  country text,
  country_code text,
  language text,
  codec text,
  bitrate integer,
  hls boolean not null default false,
  lastcheckok boolean not null default true,
  votes integer not null default 0,
  clickcount integer not null default 0,
  source text not null default 'radio-browser',
  is_active boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint radio_stations_name_nonempty check (length(trim(name)) > 0),
  constraint radio_stations_genre_nonempty check (length(trim(genre)) > 0),
  constraint radio_stations_https_stream check (stream_url ~ '^https://'),
  constraint radio_stations_bitrate_nonnegative check (bitrate is null or bitrate >= 0),
  constraint radio_stations_votes_nonnegative check (votes >= 0 and clickcount >= 0)
);

create index if not exists radio_stations_active_genre_idx
  on public.radio_stations (genre, votes desc)
  where is_active = true and lastcheckok = true;

alter table public.radio_stations enable row level security;

drop policy if exists "Public can read active verified radio stations" on public.radio_stations;
create policy "Public can read active verified radio stations"
  on public.radio_stations
  for select
  to anon, authenticated
  using (is_active = true and lastcheckok = true);

revoke all on table public.radio_stations from anon, authenticated;
grant select on table public.radio_stations to anon, authenticated;
