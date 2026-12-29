# Deployment Guide — Proxmox LXC + Tailscale + Automated Backups

This runbook covers deploying the containerized Workout Progression API and PostgreSQL 19 stack on a private Proxmox Linux container (LXC) reachable over your LAN and Tailscale subnet router (ADR-04), with nightly compressed `pg_dump` backups and a verified restore drill.

> **Security Reminder:** Never commit `.env`, passwords, or real private LAN/Tailscale IPs to Git. All placeholders like `<LXC_LAN_IP>` and `<CTID>` below should be filled in locally on your Proxmox host or LXC.

---

## Architecture Notes

- **Privacy First (ADR-04):** The LXC receives a static private LAN IP from your router (no router port forwarding to the public internet). Your phone reaches the mobile-first Gym Web UI at `http://<LXC_LAN_IP>:8080/` (and Swagger UI at `http://<LXC_LAN_IP>:8080/swagger-ui/index.html`) over your existing Tailscale subnet router. PostgreSQL (`db`) remains isolated on the internal `workout-net` Docker bridge with zero host ports exposed.
- **Same-Origin Web UI Bundle (ADR-08):** The multi-stage `Dockerfile` builds `/frontend` in a `node:22-alpine` stage and packages `frontend/dist/` directly into Spring Boot static resources (`BOOT-INF/classes/static/`). One container serves both the UI (`/`) and API (`/api/v1/*`) on port `8080` with zero CORS configuration and zero extra containers.
- **Clean Production Schema (ADR-03):** The production container runs without the `local` Spring profile, so Flyway applies only `V1__init.sql` and starts with empty catalog tables. You bootstrap your real workout days and exercises directly from the Web UI (`+ Day` / `+ Exercise`) or Swagger UI.
- **LXC vs. VM Trade-Off:** Running Docker inside an **unprivileged Proxmox LXC** requires enabling **Nesting** (`nesting=1`) and **keyctl** (`keyctl=1`). It uses less RAM than a full VM, though major Proxmox kernel/AppArmor upgrades occasionally require checking LXC Docker compatibility.

---

## 1. Provision the Proxmox LXC

Create a new CT in the Proxmox web UI using your existing **Debian** (12/13) or **Ubuntu** (24.04 LTS) template:

| Setting | Recommended Value | Notes |
| :--- | :--- | :--- |
| **Unprivileged container** | Checked (`Yes`) | Standard security baseline |
| **Nesting** (in General/Features) | Checked (`Yes`) | Required for Docker inside LXC |
| **Template** | Debian 12/13 or Ubuntu 24.04 | Either works with the steps below |
| **Root Disk** | `16 GiB` | Room for Docker images, Maven cache, and 14 days of backups |
| **CPU Cores** | `2` | Speeds up `docker compose build` |
| **Memory** | `2048 MiB` | Containers cap at `512m` each (`1 GiB` total); extra headroom covers Node 22 + Maven/JDK 25 multi-stage builds |
| **Swap** | `1024 MiB` | Prevents OOM spikes during builds |
| **Network** | `vmbr0`, IPv4 `DHCP` | Reserve a static DHCP lease (`<LXC_LAN_IP>`) for this LXC's MAC address in your router |

### Enable `nesting` and `keyctl` Before First Boot

In Proxmox UI, select the new LXC -> **Options** -> **Features** -> enable **Nesting** and **keyctl** (or run on the Proxmox host shell):

```bash
pct set <CTID> -features nesting=1,keyctl=1
pct start <CTID>
```

Open the LXC console (or SSH in) and confirm your router-assigned LAN IP:

```bash
ip -4 addr show eth0
```

---

## 2. Install Docker Engine, Compose Plugin & Base Tools

Inside the LXC (as `root`, or prefix commands with `sudo`):

```bash
apt-get update
apt-get install -y ca-certificates curl git cron gzip

install -m 0755 -d /etc/apt/keyrings
. /etc/os-release
curl -fsSL "https://download.docker.com/linux/${ID}/gpg" -o /etc/apt/keyrings/docker.asc
chmod a+r /etc/apt/keyrings/docker.asc

echo \
  "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/${ID} ${VERSION_CODENAME} stable" \
  > /etc/apt/sources.list.d/docker.list

apt-get update
apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
```

Verify Docker, Compose, and cron are active:

```bash
docker --version
docker compose version
systemctl enable --now docker cron
```

---

## 3. Clone Repository & Configure `.env`

```bash
git clone https://github.com/jarinbj/workout-tracker.git /opt/workouttracker
cd /opt/workouttracker
cp .env.example .env
chmod 600 .env
```

Edit `/opt/workouttracker/.env`:

```dotenv
POSTGRES_DB=workout_tracker
POSTGRES_USER=workout_app
POSTGRES_PASSWORD=<STRONG_RANDOM_PASSWORD>

# Bind to your LXC's private LAN IP (or 0.0.0.0 since the LXC is private LAN/Tailscale only)
API_BIND_ADDRESS=<LXC_LAN_IP>
API_PORT=8080
```

> **Tip:** Generate a strong password with `openssl rand -base64 24`. Verify permissions with `ls -l .env` (should show `-rw-------`).

---

## 4. Build, Start & Smoke-Test the Stack

```bash
cd /opt/workouttracker
docker compose up -d --build
docker compose ps
```

Wait until both `db` and `api` report `(healthy)`, then run local checks from inside the LXC:

```bash
# 1. Health check (expect 200 OK with status UP)
curl -i http://<LXC_LAN_IP>:8080/api/v1/health

# 2. Confirm Web UI shell and SPA deep-link fallback serve HTML (expect 200 text/html)
curl -sI http://<LXC_LAN_IP>:8080/
curl -sI http://<LXC_LAN_IP>:8080/history

# 3. Confirm unknown /api/** still returns RFC 7807 JSON 404 (not index.html)
curl -i http://<LXC_LAN_IP>:8080/api/v1/does-not-exist

# 4. Confirm clean empty prod catalog (expect [] on a fresh DB)
curl -s http://<LXC_LAN_IP>:8080/api/v1/workout-days

# 5. Check container memory footprint (should stay well under 512m each)
docker stats --no-stream
```

### Verify Mobile Access Over Tailscale

1. Turn off Wi-Fi on your phone (cellular data only) and enable **Tailscale**.
2. Open `http://<LXC_LAN_IP>:8080/` in your mobile browser and confirm the dark-themed Gym Web UI loads cleanly.
3. Navigate to **History** (`/history`) and **Volume** (`/stats`) and trigger a full browser refresh on each to verify SPA deep-link routing works.
4. Optionally open `http://<LXC_LAN_IP>:8080/swagger-ui/index.html` and confirm API docs remain reachable.
5. Use your mobile browser's **Add to Home Screen** menu to save a clean shortcut (uses `manifest.webmanifest` and the bundled app icons).
6. Confirm the app is **not** reachable when Tailscale is disconnected on cellular.

---

## 5. Bootstrap Your Real Workout Catalog

Because production intentionally excludes local dev seed data (ADR-03), add your real rotation right from the Web UI (`http://<LXC_LAN_IP>:8080/`) or Swagger UI (`http://<LXC_LAN_IP>:8080/swagger-ui/index.html`):

1. Tap **+ Day** in the Web UI (or call `POST /api/v1/workout-days`) to create each workout day (`name`, `rotationOrder`).
2. Tap **+ Exercise** (or call `POST /api/v1/exercises`) to add your machines/exercises and seat/pin `defaultNotes` to each day.
3. Verify the **Today** tab (backed by `GET /api/v1/rotation/next`) displays Day 1 and all assigned exercises cleanly.

---

## 6. Automated Nightly `pg_dump` Backups (`cron` + 14-Day Retention)

`scripts/backup-db.sh` creates atomic, owner-readable (`umask 077`) compressed PostgreSQL dumps outside the Docker volume (`workout_tracker_YYYYMMDD_HHMMSS.sql.gz`), verifies gzip integrity and non-empty SQL content before publishing, and prunes backups older than 14 days **only after** a new backup succeeds.

### Manual Test Run First

```bash
chmod +x /opt/workouttracker/scripts/backup-db.sh
BACKUP_DIR=/var/backups/workout-tracker RETENTION_DAYS=14 /opt/workouttracker/scripts/backup-db.sh
ls -lh /var/backups/workout-tracker
```

Confirm a non-empty `workout_tracker_YYYYMMDD_HHMMSS.sql.gz` file exists with `-rw-------` permissions.

### Schedule Nightly via `cron`

Open root's crontab (`crontab -e`) and add:

```cron
# Nightly PostgreSQL backup at 03:00 with 14-day retention
0 3 * * * BACKUP_DIR=/var/backups/workout-tracker RETENTION_DAYS=14 /opt/workouttracker/scripts/backup-db.sh >> /var/log/workout-tracker-backup.log 2>&1
```

Confirm the schedule and log output:

```bash
crontab -l
cat /var/log/workout-tracker-backup.log
```

---

## 7. Restore Drill (Verify Backups End-to-End)

Always prove a backup can be restored before trusting it. Copy a snapshot from Proxmox to your dev PC and restore it into a fresh disposable local PostgreSQL database.

### Copy Snapshot to Your Local Machine

```bash
scp root@<LXC_LAN_IP>:/var/backups/workout-tracker/workout_tracker_YYYYMMDD_HHMMSS.sql.gz .
```

### Option A: Restore into Local PostgreSQL (Git Bash / Linux / macOS)

```bash
createdb -h localhost -U postgres workout_tracker_restore_test
gzip -dc workout_tracker_YYYYMMDD_HHMMSS.sql.gz \
  | psql -h localhost -U postgres -d workout_tracker_restore_test -v ON_ERROR_STOP=1
```

### Option B: Restore into a Disposable Docker PostgreSQL 19 Container (Git Bash / Linux / macOS)

```bash
docker run --rm -d --name pg-restore-test -e POSTGRES_PASSWORD=testpass postgres:19
# Wait ~5 seconds for Postgres to accept connections, then restore:
gzip -dc workout_tracker_YYYYMMDD_HHMMSS.sql.gz \
  | docker exec -i pg-restore-test psql -U postgres -d postgres -v ON_ERROR_STOP=1
```

### Verify Table Row Counts

Run against your restored test database (`workout_tracker_restore_test` or `pg-restore-test`):

```sql
SELECT 'flyway_schema_history' AS table_name, COUNT(*) FROM flyway_schema_history
UNION ALL SELECT 'workout_days', COUNT(*) FROM workout_days
UNION ALL SELECT 'exercises', COUNT(*) FROM exercises
UNION ALL SELECT 'workout_sessions', COUNT(*) FROM workout_sessions
UNION ALL SELECT 'exercise_sets', COUNT(*) FROM exercise_sets;
```

Compare counts against the live Proxmox database, then clean up:

```bash
# Option A cleanup:
dropdb -h localhost -U postgres workout_tracker_restore_test

# Option B cleanup:
docker rm -f pg-restore-test
```

---

## 8. Routine Updates & Troubleshooting

### Deploying Code Updates

```bash
cd /opt/workouttracker
git pull origin main
docker compose up -d --build
docker compose ps
```

The `pgdata` Docker volume is preserved across rebuilds, and Flyway automatically runs any new versioned migrations on startup.

### Common LXC Troubleshooting

- **Docker container fails to start with permission/cgroup/AppArmor errors:** Confirm `nesting=1` and `keyctl=1` are enabled on the LXC (`pct config <CTID> | grep features`) and restart the LXC.
- **API container fails to bind port `8080`:** Confirm `<LXC_LAN_IP>` in `.env` matches `ip -4 addr show eth0` (or set `API_BIND_ADDRESS=0.0.0.0`).
- **Inspect logs:** `docker compose logs -f api` or `docker compose logs -f db`.
