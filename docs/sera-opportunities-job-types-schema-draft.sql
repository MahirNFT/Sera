-- STAGING ONLY; not a migration. Apply only with coordinated server/client rollout.
begin;
alter table public.jobs drop constraint jobs_work_type_check;
alter table public.jobs add constraint jobs_work_type_check
 check (work_type in ('Full-time','Part-time','Contract','Internship','Daily','Freelance','Temporary','Seasonal','Apprenticeship','Volunteer'));
commit;
-- Remote/hybrid is a separate work-location mode, not an employment type.
-- Until structured work_mode and pay_period are added, location and description carry those details.
