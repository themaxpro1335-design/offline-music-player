CREATE OR REPLACE FUNCTION public.trackbox_publish_album(
  p_artist_id uuid,
  p_title text,
  p_cover_path text,
  p_tracks jsonb
)
RETURNS jsonb
LANGUAGE plpgsql
SET search_path TO 'public', 'pg_temp'
AS $function$
DECLARE
  v_album public.albums;
  v_track_count integer;
BEGIN
  IF p_title IS NULL OR length(btrim(p_title)) = 0 OR length(p_title) > 120 THEN
    RAISE EXCEPTION 'Некорректное название альбома';
  END IF;

  IF p_tracks IS NULL OR jsonb_typeof(p_tracks) <> 'array' THEN
    RAISE EXCEPTION 'Список треков альбома должен быть массивом';
  END IF;

  v_track_count := jsonb_array_length(p_tracks);
  IF v_track_count < 1 OR v_track_count > 40 THEN
    RAISE EXCEPTION 'Количество треков должно быть от 1 до 40';
  END IF;

  IF EXISTS (
    SELECT 1
    FROM jsonb_array_elements(p_tracks) AS t(value)
    WHERE nullif(btrim(t.value->>'title'), '') IS NULL
       OR nullif(t.value->>'audioPath', '') IS NULL
       OR split_part(t.value->>'audioPath', '/', 1) <> p_artist_id::text
       OR (
         nullif(t.value->>'coverPath', '') IS NOT NULL
         AND (
           split_part(t.value->>'coverPath', '/', 1) <> p_artist_id::text
           OR t.value->>'coverPath' LIKE '/%'
           OR t.value->>'coverPath' LIKE '%//%'
         )
       )
       OR (
         coalesce((t.value->>'isReupload')::boolean, false)
         AND nullif(btrim(t.value->>'originalAuthor'), '') IS NULL
       )
  ) THEN
    RAISE EXCEPTION 'В альбоме есть трек с некорректными данными или обложкой';
  END IF;

  IF p_cover_path IS NOT NULL AND split_part(p_cover_path, '/', 1) <> p_artist_id::text THEN
    RAISE EXCEPTION 'Некорректный путь обложки альбома';
  END IF;

  INSERT INTO public.albums (artist_id, title, cover_path, is_published)
  VALUES (p_artist_id, btrim(p_title), p_cover_path, true)
  RETURNING * INTO v_album;

  INSERT INTO public.songs (
    artist_id, album_id, title, lyrics, is_reupload, original_author,
    audio_path, cover_path, is_published
  )
  SELECT
    p_artist_id,
    v_album.id,
    left(btrim(t.value->>'title'), 120),
    nullif(left(coalesce(t.value->>'lyrics', ''), 12000), ''),
    coalesce((t.value->>'isReupload')::boolean, false),
    nullif(left(btrim(coalesce(t.value->>'originalAuthor', '')), 120), ''),
    t.value->>'audioPath',
    coalesce(nullif(t.value->>'coverPath', ''), p_cover_path),
    true
  FROM jsonb_array_elements(p_tracks) AS t(value);

  RETURN to_jsonb(v_album);
END;
$function$;
