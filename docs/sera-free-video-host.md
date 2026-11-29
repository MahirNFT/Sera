# Sera free-plan video processor
No new hosting subscription. Keep the existing Cloudflare Worker for web/API traffic and the existing private Supabase video buckets. The trusted computer initiates outbound HTTPS connections to Supabase; no public port, domain change, inbound firewall exception or Cloudflare Tunnel is needed.

## Before connecting to any live database
1. Wait for this candidate's CI and database regression checks to pass. Use an isolated staging database and test account first.
2. On an existing trusted Linux computer or Windows PC with Docker Engine / compatible Docker Desktop, clone the private Sera repository and check out this candidate. Install Docker only if its terms and system requirements are suitable.
3. Test the encoder without any credentials or network:
   ```sh
   docker build -f Dockerfile.video-worker -t sera-video-worker .
   docker run --rm --network none --entrypoint node sera-video-worker scripts/check-sera-video-worker.mjs
   ```
4. Create a private environment file **outside the repository** using a local editor. Restrict OS access to the operator. The following are names and placeholders, not real credentials:
   ```dotenv
   SUPABASE_URL=<staging project URL>
   SUPABASE_SERVICE_ROLE_KEY=<staging server-side service-role credential>
   SERA_VIDEO_INGEST_HEARTBEAT=false
   ```
   Never paste credentials into chat, commit them, put them in the Android app, or send them to the browser. Do not use production credentials for the initial acceptance test.
5. Linux shell: `export SERA_VIDEO_ENV_FILE=/absolute/private/path/sera-video.env`.
   Windows PowerShell: `$env:SERA_VIDEO_ENV_FILE = 'C:\private\sera-video.env'`.
6. Start the isolated staging worker: `docker compose -f compose.video-worker.yaml up -d --build`.
   Inspect locally: `docker compose -f compose.video-worker.yaml logs --tail=40`.
   Stop: `docker compose -f compose.video-worker.yaml down`.
7. After the staged SQL has been tested and installed in staging, enable the heartbeat **in the staging environment only**, then recreate the container. Verify storage round trip, ownership, quotas, encoder output and moderation. The database enable flag must remain false until an authorized acceptance test explicitly opens it in staging.

## Constraints
One job per batch; 2 CPU / 1.5 GiB memory limits; bounded temporary storage and logs; no economy copy by default. A low-memory or slow host may need adjusted limits or may fail acceptance. The computer must remain running and connected, with sleep disabled while serving. Power, bandwidth and Supabase/Cloudflare quotas still apply. The deployment does not guarantee free production scale.
No public publishing gate is opened by this configuration. No paid plan or new infrastructure is created.
