-- Kitchen Sync: the shared foods, meals and kitchen settings. The one source of
-- truth for the database: change this file, not the live database.
--
-- Safe to run again at any time, and safe in a project other apps use: it only
-- creates and changes things named kitchen_*, and never deletes a row.
--
-- Who gets in: only signed-in people listed in kitchen_members. The project's
-- address and publishable key are not enough on their own. See README.md here
-- for adding people. Never put real email addresses in this file: the
-- repository is public.

-- ── Members ──────────────────────────────────────────────────────────────
-- No policies and no grants on purpose: the app can't read or change this list.
CREATE TABLE IF NOT EXISTS public.kitchen_members (
  user_id  uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
  added_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE public.kitchen_members ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.kitchen_members FROM PUBLIC, anon, authenticated;

-- SECURITY DEFINER so it can see the list above. It only ever answers for the caller.
CREATE OR REPLACE FUNCTION public.kitchen_is_member() RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
  SELECT EXISTS (SELECT 1 FROM public.kitchen_members WHERE user_id = (SELECT auth.uid()));
$$;
REVOKE ALL ON FUNCTION public.kitchen_is_member() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.kitchen_is_member() TO authenticated;

-- ── Documents ────────────────────────────────────────────────────────────
-- One row per food and meal, plus one for the settings, as the planner's JSON.
CREATE TABLE IF NOT EXISTS public.kitchen_docs (
  collection text NOT NULL CHECK (collection IN ('foods', 'meals', 'settings')),
  id         text NOT NULL CHECK (length(id) BETWEEN 1 AND 100),
  data       jsonb NOT NULL CHECK (jsonb_typeof(data) = 'object'),
  updated_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (collection, id)
);
ALTER TABLE public.kitchen_docs ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.kitchen_docs FROM PUBLIC, anon, authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.kitchen_docs TO authenticated;

DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE schemaname = 'public'
                 AND tablename = 'kitchen_docs' AND policyname = 'members only') THEN
    CREATE POLICY "members only" ON public.kitchen_docs FOR ALL TO authenticated
      USING ((SELECT public.kitchen_is_member())) WITH CHECK ((SELECT public.kitchen_is_member()));
  END IF;
END $$;

-- ── Reading ──────────────────────────────────────────────────────────────
-- Everything at once, so a phone never mistakes a page of rows, or the empty
-- answer a stranger gets, for "the rest was deleted".
CREATE OR REPLACE FUNCTION public.kitchen_read() RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY INVOKER SET search_path = '' AS $$
BEGIN
  IF NOT public.kitchen_is_member() THEN
    RAISE EXCEPTION 'not a member of this kitchen' USING ERRCODE = '42501';
  END IF;
  RETURN (SELECT coalesce(jsonb_agg(jsonb_build_object('collection', collection, 'id', id, 'data', data)), '[]')
          FROM public.kitchen_docs);
END $$;
REVOKE ALL ON FUNCTION public.kitchen_read() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.kitchen_read() TO authenticated;

-- ── Saving ───────────────────────────────────────────────────────────────
-- Lays patch over base, object by object. Matches PlannerJson.merge in the app.
CREATE OR REPLACE FUNCTION public.kitchen_merge(base jsonb, patch jsonb) RETURNS jsonb
LANGUAGE plpgsql IMMUTABLE SET search_path = '' AS $$
DECLARE
  k text;
  v jsonb;
BEGIN
  FOR k, v IN SELECT * FROM jsonb_each(patch) LOOP
    IF jsonb_typeof(v) = 'object' AND jsonb_typeof(base -> k) = 'object' THEN
      v := public.kitchen_merge(base -> k, v);
    END IF;
    base := base || jsonb_build_object(k, v);
  END LOOP;
  RETURN base;
END $$;

-- Merging happens here, in one statement, so two phones ticking different jobs
-- at the same moment both keep their tick. Runs as the caller, so the policy
-- above still decides. Updating something the other phone deleted does nothing.
CREATE OR REPLACE FUNCTION public.kitchen_write(p_collection text, p_id text, p_op text, p_data jsonb DEFAULT NULL)
RETURNS void LANGUAGE plpgsql SECURITY INVOKER SET search_path = '' AS $$
BEGIN
  IF NOT public.kitchen_is_member() THEN
    RAISE EXCEPTION 'not a member of this kitchen' USING ERRCODE = '42501';
  END IF;
  CASE p_op
    WHEN 'set' THEN
      INSERT INTO public.kitchen_docs AS d (collection, id, data) VALUES (p_collection, p_id, p_data)
      ON CONFLICT (collection, id) DO UPDATE SET data = excluded.data, updated_at = now();
    WHEN 'update' THEN
      UPDATE public.kitchen_docs SET data = public.kitchen_merge(data, p_data), updated_at = now()
      WHERE collection = p_collection AND id = p_id;
    WHEN 'delete' THEN
      DELETE FROM public.kitchen_docs WHERE collection = p_collection AND id = p_id;
    ELSE
      RAISE EXCEPTION 'unknown operation %', p_op;
  END CASE;
END $$;
REVOKE ALL ON FUNCTION public.kitchen_merge(jsonb, jsonb), public.kitchen_write(text, text, text, jsonb) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.kitchen_merge(jsonb, jsonb), public.kitchen_write(text, text, text, jsonb) TO authenticated;

-- ── Live updates ─────────────────────────────────────────────────────────
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_publication WHERE pubname = 'supabase_realtime')
     AND NOT EXISTS (SELECT 1 FROM pg_publication_tables WHERE pubname = 'supabase_realtime'
                     AND schemaname = 'public' AND tablename = 'kitchen_docs') THEN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.kitchen_docs;
  END IF;
END $$;

NOTIFY pgrst, 'reload schema';
