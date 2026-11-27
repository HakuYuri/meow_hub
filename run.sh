#!/bin/bash

# --- 1. 获取脚本所在的绝对路径 ---
APP_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
VENV_PATH="$APP_DIR/venv"

# 可选的本地配置（注册模式、邀请码等），不纳入版本库
if [ -f "$APP_DIR/.env" ]; then
    set -a
    . "$APP_DIR/.env"
    set +a
fi

exec $VENV_PATH/bin/uvicorn main:app \
    --host 0.0.0.0 \
    --port 19988 \
    --timeout-graceful-shutdown 5
