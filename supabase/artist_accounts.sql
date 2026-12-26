-- TrackBox artist accounts: password hashes only, no email addresses.
create extension if not exists pgcrypto with schema extensions;

create table if not exists public.artist_accounts (
  id uuid primary key default gen_random_uuid(),
  group_name text not null check (char_length(group_name) between 2 and 80),
  nickname text not null,
  password_hash text not null,
  created_at timestamptz not null default now()
);
create unique index if not exists artist_accounts_nickname_lower_uq
  on public.artist_accounts (lower(nickname));

create table if not exists public.artist_login_limits (
  nickname_key text primary key,
  failed_attempts integer not null default 0,
  locked_until timestamptz
);

alter table public.artist_accounts enable row level security;
alter table public.artist_login_limits enable row level security;
revoke all on public.artist_accounts from anon, authenticated;
revoke all on public.artist_login_limits from anon, authenticated;

create or replace function public.register_artist(
  p_group_name text, p_nickname text, p_password text
) returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  clean_group text := btrim(p_group_name);
  clean_nick text := btrim(p_nickname);
begin
  if clean_group is null or char_length(clean_group) < 2 or char_length(clean_group) > 80
     or clean_nick is null or char_length(clean_nick) < 2 or char_length(clean_nick) > 40
     or p_password is null or char_length(p_password) < 8 or char_length(p_password) > 128 then
    raise exception 'Проверь данные: имя и псевдоним от 2 символов, пароль от 8 до 128.';
  end if;
  insert into public.artist_accounts(group_name, nickname, password_hash)
  values (clean_group, clean_nick, extensions.crypt(p_password, extensions.gen_salt('bf', 12)));
  return jsonb_build_object('group_name', clean_group, 'nickname', clean_nick);
exception when unique_violation then
  raise exception 'Этот псевдоним уже занят. Выбери другой.';
end;
$$;

create or replace function public.login_artist(
  p_group_name text, p_nickname text, p_password text
) returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  clean_nick text := lower(btrim(p_nickname));
  acc public.artist_accounts%rowtype;
  lim public.artist_login_limits%rowtype;
begin
  if clean_nick is null or p_password is null then
    raise exception 'Неверный псевдоним или пароль.';
  end if;

  insert into public.artist_login_limits(nickname_key) values (clean_nick)
  on conflict (nickname_key) do nothing;
  select * into lim from public.artist_login_limits where nickname_key=clean_nick for update;
  if lim.locked_until is not null and lim.locked_until > now() then
    raise exception 'Слишком много попыток. Попробуй позже.';
  end if;

  select * into acc from public.artist_accounts
    where lower(nickname)=clean_nick and group_name=btrim(p_group_name);
  if not found or extensions.crypt(p_password, acc.password_hash) <> acc.password_hash then
    update public.artist_login_limits
      set failed_attempts=failed_attempts+1,
          locked_until=case when failed_attempts+1 >= 6 then now()+interval '15 minutes' else null end
      where nickname_key=clean_nick;
    raise exception 'Неверное имя группы, псевдоним или пароль.';
  end if;

  update public.artist_login_limits set failed_attempts=0, locked_until=null
    where nickname_key=clean_nick;
  return jsonb_build_object('group_name', acc.group_name, 'nickname', acc.nickname);
end;
$$;

revoke all on function public.register_artist(text,text,text) from public;
revoke all on function public.login_artist(text,text,text) from public;
grant execute on function public.register_artist(text,text,text) to anon, authenticated;
grant execute on function public.login_artist(text,text,text) to anon, authenticated;
