-- Align the secure video-gift transaction with the combined creator monetization gate.
-- Preserve all commission rows as draft; this migration does not activate transactions or payouts.

DO $$
DECLARE
  v_def text;
  v_old text := 'AND (v_watch_seconds >= 3600000 OR v_short_views >= 300000)';
  v_new text := 'AND v_watch_seconds >= 3600000 AND v_short_views >= 300000';
BEGIN
  SELECT pg_get_functiondef('public.send_creator_gift_secure(uuid,text,text,integer,uuid)'::regprocedure)
    INTO v_def;
  IF position(v_old in v_def) > 0 THEN
    EXECUTE replace(v_def, v_old, v_new);
  ELSIF position(v_new in v_def) = 0 THEN
    RAISE EXCEPTION 'Unexpected secure video gift eligibility expression';
  END IF;
END $$;

-- basis_points is the platform share. The intended Ads proposal is 55% creator / 45% platform.
UPDATE private.commission_rules
SET basis_points = 4500, status = 'draft', updated_at = now()
WHERE rule_code = 'ads';

-- Keep the planned 20% platform affiliate commission as a draft only.
UPDATE private.commission_rules
SET basis_points = 2000, status = 'draft', updated_at = now()
WHERE rule_code = 'affiliate';
