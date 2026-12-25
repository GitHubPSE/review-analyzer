#!/usr/bin/env bash
# 매일 BACKUP_TIME(TZ 기준, 기본 Asia/Seoul)에 pg_dump로 백업하고 BACKUP_RETENTION_DAYS일보다 오래된 파일을 지운다.
# 인자로 "now"를 주면 한 번만 백업하고 끝난다: docker compose ... run --rm backup now
# 접속 정보는 PGHOST, PGDATABASE, PGUSER, PGPASSWORD 환경변수로 받는다.
set -euo pipefail
# DB 전체가 든 파일이라 주인만 읽게 한다(새 파일 0600, 새 폴더 0700)
umask 077

BACKUP_DIR=/backups
BACKUP_TIME="${BACKUP_TIME:-06:30}"
BACKUP_RETENTION_DAYS="${BACKUP_RETENTION_DAYS:-14}"

log() { echo "[backup] $(date '+%Y-%m-%d %H:%M:%S %Z') $*"; }

if [[ ! "$BACKUP_TIME" =~ ^([01][0-9]|2[0-3]):[0-5][0-9]$ ]]; then
  log "BACKUP_TIME 형식 오류: '$BACKUP_TIME' (HH:MM)"; exit 1
fi
if [[ ! "$BACKUP_RETENTION_DAYS" =~ ^[1-9][0-9]*$ ]]; then
  log "BACKUP_RETENTION_DAYS는 1 이상의 정수여야 함: '$BACKUP_RETENTION_DAYS'"; exit 1
fi

run_backup() {
  local file tmp
  file="$BACKUP_DIR/${PGDATABASE}-$(date +%Y%m%d-%H%M%S).dump"
  tmp="$file.tmp"
  # 임시 파일에 쓰고 성공했을 때만 이름을 바꾼다. 중간에 끊기면 .dump 파일이 남지 않는다.
  if pg_dump --format=custom --file="$tmp"; then
    # run_backup || true 로 부르면 set -e 가 꺼지므로 실패를 직접 본다
    if ! mv "$tmp" "$file"; then
      log "실패: 임시 파일 이름을 바꾸지 못함"
      return 1
    fi
    log "완료: $(basename "$file") ($(du -h "$file" | cut -f1))"
  else
    rm -f "$tmp"
    log "실패: pg_dump 오류"
    return 1
  fi
  find "$BACKUP_DIR" -maxdepth 1 -name "${PGDATABASE}-*.dump" -mtime +"$BACKUP_RETENTION_DAYS" -print -delete \
    | while read -r old; do log "보관 기간 지남, 삭제: $(basename "$old")"; done
}

seconds_until_next() {
  local now target
  now=$(date +%s)
  target=$(date -d "today $BACKUP_TIME" +%s)
  if (( target <= now )); then
    target=$(date -d "tomorrow $BACKUP_TIME" +%s)
  fi
  echo $(( target - now ))
}

mkdir -p "$BACKUP_DIR"
# 다른 컨테이너(수동·정기)가 지금 쓰고 있을 수 있어, 하루 넘게 남은 임시 파일만 지운다
find "$BACKUP_DIR" -maxdepth 1 -name "*.tmp" -mmin +1440 -delete

if [[ "${1:-}" == "now" ]]; then
  run_backup
  exit $?
fi

trap 'log "종료"; exit 0' TERM INT
log "시작: 매일 $BACKUP_TIME 백업, ${BACKUP_RETENTION_DAYS}일 보관"
while true; do
  wait_seconds=$(seconds_until_next)
  log "다음 백업까지 ${wait_seconds}초"
  sleep "$wait_seconds" &
  wait $!
  run_backup || true
done
