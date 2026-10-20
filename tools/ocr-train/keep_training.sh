#!/bin/sh
# Keeps training until TARGET iterations, resuming from the last checkpoint whenever lstmtraining
# stops early (killed, out of time). Run detached so tool time limits don't stop it:
#   setsid nohup sh keep_training.sh 160000 > work/keep.log 2>&1 &
TARGET="${1:-160000}"
cd "$(dirname "$0")"
while :; do
  DONE=$(grep -o "At iteration [0-9]*/[0-9]*" work/tesstrain/data/urdn/training.log 2>/dev/null | tail -1 | cut -d/ -f2)
  echo "$(date '+%F %T') at ${DONE:-0} of $TARGET"
  [ "${DONE:-0}" -ge "$TARGET" ] && break
  sh train.sh resume "$TARGET" > /dev/null 2>&1 || true
  tail -1 work/tesstrain/data/urdn/training.log | grep -q Finished && break
  sleep 5
done
echo "$(date '+%F %T') finished"
