#!/bin/sh
# Fine-tunes tessdata_best urd on the lines in work/data/gt (see README.md).
#   sh train.sh lists            # line images -> .lstmf, train/eval lists (parallel)
#   sh train.sh training N       # train until N iterations in total (resumes from checkpoints)
#   sh train.sh resume N         # continue the last checkpoint until N iterations in total
#   sh train.sh traineddata      # export checkpoints as .traineddata (best and fast)
set -e
cd "$(dirname "$0")/work/tesstrain"
# Round 1: urd -> urdn on synthetic Nastaliq (work/data/gt).
# Round 2 (ROUND=2): urdn -> urdn2 on real book lines, Naskh and part of round 1 (work/data2/gt).
# Round 3 (ROUND=3): urdr2 -> urdn3 on both real batches (augmented), Naskh and synthetic (work/data3/gt).
# Round 4 (ROUND=4): urdr3 -> urdn4 on round 3 plus the third real batch (work/data4/gt).
case "${ROUND:-1}" in
  2) M=urdn2; START=urdr1; GT=../data2/gt ;;
  3) M=urdn3; START=urdr2; GT=../data3/gt ;;
  4) M=urdn4; START=urdr3; GT=../data4/gt ;;
  *) M=urdn; START=urd; GT=../data/gt ;;
esac
ARGS="MODEL_NAME=$M START_MODEL=$START TESSDATA=../tessdata GROUND_TRUTH_DIR=$GT OUTPUT_DIR=data/$M LANG_TYPE=RTL PSM=13 RATIO_TRAIN=0.97"
case "$1" in
  lists) OMP_THREAD_LIMIT=1 make -j"$(nproc --all)" lists $ARGS ;;   # plain nproc obeys OMP_THREAD_LIMIT
  training) make training $ARGS MAX_ITERATIONS="${2:-10000}" ;;
  resume) lstmtraining --continue_from data/$M/checkpoints/${M}_checkpoint \
      --traineddata data/$M/$M.traineddata --old_traineddata ../tessdata/$START.traineddata \
      --model_output data/$M/checkpoints/$M --learning_rate 0.0001 \
      --train_listfile data/$M/list.train --eval_listfile data/$M/list.eval \
      --max_iterations "${2:-100000}" --target_error_rate 0.01 2>&1 | tee -a data/$M/training.log ;;
  traineddata) make traineddata $ARGS ;;
  *) echo "usage: train.sh lists|training N|resume N|traineddata"; exit 1 ;;
esac
