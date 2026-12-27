ALTER TABLE public.songs
  ADD COLUMN IF NOT EXISTS genre text NOT NULL DEFAULT 'Другое';

ALTER TABLE public.albums
  ADD COLUMN IF NOT EXISTS genre text NOT NULL DEFAULT 'Другое';

ALTER TABLE public.songs ALTER COLUMN genre SET DEFAULT 'Другое';
ALTER TABLE public.albums ALTER COLUMN genre SET DEFAULT 'Другое';
