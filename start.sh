#!/usr/bin/env bash
# 小工具站启动脚本：放在 toolbox 目录内
# 自动查找同目录或上一级目录的 jar
# 用法：
#   bash start.sh                    # 默认 8080 端口
#   PORT=18080 bash start.sh         # 指定端口

set -e

JAR="toolbox-0.1.0.jar"
PORT="${PORT:-8080}"
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"

# jar 可在脚本同目录，或上一级目录（源码放 source/、jar 放其上一级时）
if [ -f "$SCRIPT_DIR/$JAR" ]; then
  APP_DIR="$SCRIPT_DIR"
elif [ -f "$SCRIPT_DIR/../$JAR" ]; then
  APP_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
else
  echo "未找到 $JAR（已查找 $SCRIPT_DIR 及其上一级）" >&2
  exit 1
fi

# 切到 jar 所在目录，保证 sqlite.path=./data/toolbox.db 落在 jar 同级
cd "$APP_DIR"
echo "启动 $APP_DIR/$JAR | 端口 $PORT | 数据目录 $APP_DIR/data"

# 显式传 --server.port，避免环境变量 SERVER_PORT 干扰
exec java -Xms256m -Xmx512m -XX:+UseSerialGC -jar "$JAR" --server.port="$PORT"
