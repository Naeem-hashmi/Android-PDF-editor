#!/bin/sh
# Fine-tunes tessdata_best urd on the lines in work/data/gt (see README.md).
#   sh train.sh lists            # line images -> .lstmf, train/eval lists (parallel)
#   sh train.sh training N       # train until N iterations in total (resumes from checkpoints)
#   sh train.sh traineddata      # export checkpoints as .traineddata (best and fast)
set -e
cd "$(dirname "$0")/work/tesstrain"
ARGS="MODEL_NAME=urdn START_MODEL=urd TESSDATA=../tessdata GROUND_TRUTH_DIR=../data/gt OUTPUT_DIR=data/urdn LANG_TYPE=RTL PSM=13 RATIO_TRAIN=0.97"
case "$1" in
  lists) OMP_THREAD_LIMIT=1 make -j"$(nproc)" lists $ARGS ;;
  training) make training $ARGS MAX_ITERATIONS="${2:-10000}" ;;
  traineddata) make traineddata $ARGS ;;
  *) echo "usage: train.sh lists|training N|traineddata"; exit 1 ;;
esac
