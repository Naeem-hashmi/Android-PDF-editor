#!/bin/sh
# Fine-tunes tessdata_best urd on the lines in work/data/gt (see README.md).
#   sh train.sh lists            # line images -> .lstmf, train/eval lists (parallel)
#   sh train.sh training N       # train until N iterations in total (resumes from checkpoints)
#   sh train.sh resume N         # continue the last checkpoint until N iterations in total
#   sh train.sh traineddata      # export checkpoints as .traineddata (best and fast)
set -e
cd "$(dirname "$0")/work/tesstrain"
ARGS="MODEL_NAME=urdn START_MODEL=urd TESSDATA=../tessdata GROUND_TRUTH_DIR=../data/gt OUTPUT_DIR=data/urdn LANG_TYPE=RTL PSM=13 RATIO_TRAIN=0.97"
case "$1" in
  lists) OMP_THREAD_LIMIT=1 make -j"$(nproc)" lists $ARGS ;;
  training) make training $ARGS MAX_ITERATIONS="${2:-10000}" ;;
  resume) lstmtraining --continue_from data/urdn/checkpoints/urdn_checkpoint \
      --traineddata data/urdn/urdn.traineddata --old_traineddata ../tessdata/urd.traineddata \
      --model_output data/urdn/checkpoints/urdn --learning_rate 0.0001 \
      --train_listfile data/urdn/list.train --eval_listfile data/urdn/list.eval \
      --max_iterations "${2:-100000}" --target_error_rate 0.01 2>&1 | tee -a data/urdn/training.log ;;
  traineddata) make traineddata $ARGS ;;
  *) echo "usage: train.sh lists|training N|resume N|traineddata"; exit 1 ;;
esac
