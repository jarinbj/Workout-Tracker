#!/usr/bin/env bash
set -euo pipefail

# Ensure standard binary paths are available under non-interactive cron runs while preserving existing PATH.
export PATH="/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin${PATH:+:${PATH}}"

# Restrict permissions on newly created backup files and directories (owner-only).
umask 077

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"

BACKUP_DIR="${BACKUP_DIR:-/var/backups/workout-tracker}"
RETENTION_DAYS="${RETENTION_DAYS:-14}"
TIMESTAMP="$(date -u +%Y%m%d_%H%M%S)"
BACKUP_FILE="${BACKUP_DIR}/workout_tracker_${TIMESTAMP}.sql.gz"
TMP_FILE=""

if ! [[ "${RETENTION_DAYS}" =~ ^[0-9]+$ ]] || [[ "${RETENTION_DAYS}" -lt 1 ]]; then
  echo "ERROR: RETENTION_DAYS must be a positive integer (got '${RETENTION_DAYS}')." >&2
  exit 1
fi

mkdir -p "${BACKUP_DIR}"
TMP_FILE="$(mktemp "${BACKUP_DIR}/.workout_tracker_${TIMESTAMP}.XXXXXX.tmp")"

cleanup() {
  if [[ -n "${TMP_FILE}" ]]; then
    rm -f "${TMP_FILE}"
  fi
}
trap cleanup EXIT

cd "${PROJECT_DIR}"

# Run pg_dump inside the db container using its existing POSTGRES_USER/POSTGRES_DB env vars.
# -T disables pseudo-TTY allocation so non-interactive cron runs cleanly.
# --no-owner --no-privileges keeps dumps portable across different PostgreSQL roles on restore.
docker compose exec -T db sh -c 'exec pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" --no-owner --no-privileges' \
  | gzip -c > "${TMP_FILE}"

# Verify the compressed archive is non-empty, passes gzip integrity check, and contains SQL bytes.
if [[ ! -s "${TMP_FILE}" ]] || ! gzip -t "${TMP_FILE}"; then
  echo "ERROR: Backup verification failed; no backup file was published." >&2
  exit 1
fi

UNCOMPRESSED_BYTES="$(gzip -dc "${TMP_FILE}" | wc -c)"
if [[ "${UNCOMPRESSED_BYTES}" -eq 0 ]]; then
  echo "ERROR: Decompressed backup is empty; no backup file was published." >&2
  exit 1
fi

mv "${TMP_FILE}" "${BACKUP_FILE}"
TMP_FILE=""

echo "$(date -u +%Y-%m-%dT%H:%M:%SZ) Backup created: ${BACKUP_FILE}"

# Prune old snapshots ONLY after a new verified backup succeeds.
find "${BACKUP_DIR}" \
  -maxdepth 1 \
  -type f \
  -name 'workout_tracker_*.sql.gz' \
  -mtime +"${RETENTION_DAYS}" \
  -delete
