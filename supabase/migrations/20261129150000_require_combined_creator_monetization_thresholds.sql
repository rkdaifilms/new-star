-- Align the monetization review gate with New Star's combined performance rule.
-- Existing 18+ age/identity and verified-contact checks remain mandatory.
-- This migration is safe on the already-updated project and on a database with the prior OR rule.

DO $$
DECLARE
  v_def text;
  v_old text := '(v_age_verified AND v_contact_verified AND v_followers>=5000 AND (v_watch_seconds>=3600000 OR v_short_views>=300000))';
  v_new text := '(v_age_verified AND v_contact_verified AND v_followers>=5000 AND v_watch_seconds>=3600000 AND v_short_views>=300000)';
BEGIN
  SELECT pg_get_functiondef('public.get_creator_monetization_progress()'::regprocedure) INTO v_def;
  IF position(v_old in v_def) > 0 THEN
    EXECUTE replace(v_def, v_old, v_new);
  ELSIF position(v_new in v_def) = 0 THEN
    RAISE EXCEPTION 'Unexpected creator monetization eligibility definition';
  END IF;
END $$;

DO $$
DECLARE
  v_def text;
  v_old text := E'  if coalesce((v_progress->>''watch_time_eligible'')::boolean,false) then\n    v_path := ''long_watch_time'';\n  else\n    v_path := ''shorts_views'';\n  end if;';
  v_new text := E'  v_path := ''combined_thresholds'';';
BEGIN
  SELECT pg_get_functiondef('public.apply_for_creator_monetization()'::regprocedure) INTO v_def;
  IF position(v_old in v_def) > 0 THEN
    EXECUTE replace(v_def, v_old, v_new);
  ELSIF position(v_new in v_def) = 0 THEN
    RAISE EXCEPTION 'Unexpected creator monetization application path';
  END IF;
END $$;
