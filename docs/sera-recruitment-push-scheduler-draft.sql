-- STAGING ONLY. Apply after the recruitment queue and recovery route are verified.
-- Reuse existing Vault secret; never read or embed secret values in source.
select cron.schedule('sera-recruitment-push-recovery','* * * * *',$cron$
 select net.http_get(url:='https://sera.hisabtech.com/api/cron/message-push-recovery',
 headers:=jsonb_build_object('Authorization','Bearer '||(select decrypted_secret from vault.decrypted_secrets where name='sera_message_recovery_secret')),
 timeout_milliseconds:=55000)
 where exists(select 1 from vault.secrets where name='sera_message_recovery_secret')
 and exists(select 1 from public.sera_recruitment_push_jobs where (state='pending' and next_attempt_at<=now()) or (state='leased' and lease_until<=now()));
$cron$);
select cron.schedule('sera-recruitment-push-prune','35 3 * * *',$cron$
 delete from public.sera_recruitment_push_jobs where state in ('accepted','skipped','failed') and created_at<now()-interval '7 days';
$cron$);
