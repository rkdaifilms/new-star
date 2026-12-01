-- Do not allow client self-attestation to create a monetization-policy acceptance.
-- Re-enable writes only after a trusted 18+ verification source and server-side
-- acceptance RPC are implemented and reviewed.
drop policy if exists "Creators insert own monetization policy acceptances"
  on public.creator_monetization_policy_acceptances;
drop policy if exists "Creators update own monetization policy acceptances"
  on public.creator_monetization_policy_acceptances;
revoke insert, update, delete on public.creator_monetization_policy_acceptances from authenticated;
grant select on public.creator_monetization_policy_acceptances to authenticated;
