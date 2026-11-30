-- Track whether a private New Star video received its language-matched voice-over.
ALTER TABLE public.ai_video_jobs
  ADD COLUMN IF NOT EXISTS voiceover_status text NOT NULL DEFAULT 'not_requested';

DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1
    FROM pg_constraint
    WHERE conname = 'ai_video_jobs_voiceover_status_check'
      AND conrelid = 'public.ai_video_jobs'::regclass
  ) THEN
    ALTER TABLE public.ai_video_jobs
      ADD CONSTRAINT ai_video_jobs_voiceover_status_check
      CHECK (voiceover_status IN (
        'queued',
        'attached',
        'failed',
        'not_requested',
        'language_not_configured',
        'worker_unavailable',
        'private_model_unavailable',
        'synthesis_failed',
        'not_reported'
      ));
  END IF;
END
$$;

COMMENT ON COLUMN public.ai_video_jobs.voiceover_status IS
  'Private voice-over generation state; only reports installed New Star Piper voice coverage.';
