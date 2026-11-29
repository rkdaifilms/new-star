-- Keep server-side monetization feature access aligned with the combined 60-day gate.
-- Both 1,000 eligible long-video watch hours AND 300,000 eligible Shorts views
-- are required, alongside 5,000 followers, age verification and verified contact.

DO $$
DECLARE
  v_def text;
  v_old text := 'v_video_eligible := v_followers>=5000 and (v_long or v_short);';
  v_new text := 'v_video_eligible := v_followers>=5000 and v_long and v_short;';
BEGIN
  SELECT pg_get_functiondef('public.get_creator_feature_access()'::regprocedure)
    INTO v_def;

  IF position(v_old in v_def) > 0 THEN
    EXECUTE replace(v_def, v_old, v_new);
  ELSIF position(v_new in v_def) = 0 THEN
    RAISE EXCEPTION 'Unexpected creator feature-access eligibility definition';
  END IF;
END $$;
