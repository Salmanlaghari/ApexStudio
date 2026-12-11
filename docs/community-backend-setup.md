# ApexStudio Community — backend setup (Prince, ~5 minutes, free)

The app already contains the full Community feature. Until this setup is
done it runs in honest on-device mode (ApexStudio starter picks + your
own uploads saved on the phone). After setup, uploads publish to all
users after moderation.

Backend choice: **Supabase free tier** (Postgres + Auth + REST). No
server to maintain, Row Level Security protects the data, and the app
needs no extra SDK.

## Prince's steps

1. Go to https://supabase.com → sign up (free) → **New project**
   (name: `apexstudio-community`, region: closest to Pakistan, e.g.
   Mumbai/Singapore). Set a database password and keep it safe.
2. In the project: **Authentication → Sign In / Providers → Anonymous
   sign-ins → Enable**. (Users get an anonymous account automatically;
   no email/password needed in the app.)
3. **SQL Editor → New query** → paste the whole SQL block below → **Run**.
4. **Project Settings → API**: copy the **Project URL** and the
   **anon public** key. Send both to Muse (the anon key is publishable
   by design — it is safe in the app; never send the `service_role` key).
5. Muse adds them as `SUPABASE_URL` / `SUPABASE_ANON_KEY` build values
   (env / local.properties / CI secrets — never committed), builds a new
   APK, and Community goes live.

## Moderation (Prince)

- New uploads arrive as `PENDING` and are invisible to others.
- Review queue: Supabase **Table Editor → community_items**, filter
  `status = PENDING`. Set `status` to `APPROVED` to publish, or
  `REJECTED` to refuse. `REMOVED` hides an already-live item.
- Reports land in `community_reports` (item id + reason). Check them
  when reviewing; remove repeat offenders' items.
- Rate limit: max 10 uploads/day per user (enforced in app + SQL check
  can be tightened later). Payload cap 256 KB, validated in app.

## SQL

```sql
create table if not exists public.community_items (
  id uuid primary key default gen_random_uuid(),
  title text not null check (char_length(title) between 1 and 60),
  description text not null default '' check (char_length(description) <= 300),
  category text not null check (category in
    ('TEMPLATES','EFFECTS','COLOUR','TEXT','SHAKES','TRANSITIONS','FRAMES')),
  author_id uuid not null default auth.uid(),
  author_name text not null check (char_length(author_name) between 1 and 40),
  payload_json text not null check (octet_length(payload_json) <= 262144),
  like_count int not null default 0,
  download_count int not null default 0,
  created_at_ms bigint not null,
  status text not null default 'PENDING'
    check (status in ('PENDING','APPROVED','REJECTED','REMOVED'))
);

create table if not exists public.community_likes (
  item_id uuid not null references public.community_items(id) on delete cascade,
  user_id uuid not null default auth.uid(),
  primary key (item_id, user_id)
);

create table if not exists public.community_reports (
  id uuid primary key default gen_random_uuid(),
  item_id uuid not null references public.community_items(id) on delete cascade,
  reporter_id uuid not null default auth.uid(),
  reason text not null,
  note text not null default '' check (char_length(note) <= 300),
  created_at_ms bigint not null
);

create table if not exists public.community_blocks (
  user_id uuid not null default auth.uid(),
  blocked_author_id uuid not null,
  primary key (user_id, blocked_author_id)
);

alter table public.community_items enable row level security;
alter table public.community_likes enable row level security;
alter table public.community_reports enable row level security;
alter table public.community_blocks enable row level security;

-- Read: approved items for everyone; authors also see their own.
create policy "read approved or own" on public.community_items
  for select to authenticated
  using (status = 'APPROVED' or author_id = auth.uid());

-- Upload: only as yourself, always starting PENDING (moderation gate).
create policy "upload own pending" on public.community_items
  for insert to authenticated
  with check (author_id = auth.uid() and status = 'PENDING');

-- Delete: only your own uploads. (No update policy: status changes are
-- moderation-only, done by Prince in the dashboard.)
create policy "delete own" on public.community_items
  for delete to authenticated
  using (author_id = auth.uid());

create policy "own likes" on public.community_likes
  for all to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());

create policy "report as yourself" on public.community_reports
  for insert to authenticated
  with check (reporter_id = auth.uid());

create policy "own blocks" on public.community_blocks
  for all to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());

-- Keep like_count in sync.
create or replace function public.community_like_count() returns trigger
language plpgsql security definer as $$
begin
  if tg_op = 'INSERT' then
    update public.community_items set like_count = like_count + 1 where id = new.item_id;
    return new;
  else
    update public.community_items set like_count = greatest(like_count - 1, 0) where id = old.item_id;
    return old;
  end if;
end $$;

drop trigger if exists community_likes_count on public.community_likes;
create trigger community_likes_count
  after insert or delete on public.community_likes
  for each row execute function public.community_like_count();
```
