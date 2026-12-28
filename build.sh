#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
FRONTEND="$ROOT/frontend"
BACKEND="$ROOT/backend"

echo "[1/4] 安装依赖并构建前端"
(cd "$FRONTEND" && npm install && npm run build)

echo "[2/4] 同步前端产物到后端 static（先清空，避免旧 hash 文件残留）"
rm -rf "${BACKEND:?}/src/main/resources/static"
mkdir -p "$BACKEND/src/main/resources/static"
cp -r "$FRONTEND/dist/." "$BACKEND/src/main/resources/static/"

echo "[3/4] 打包后端（清理 target/classes/static，避免旧 hash 资源累积）"
rm -rf "${BACKEND:?}/target/classes/static"
mvn -f "$BACKEND/pom.xml" -DskipTests package

echo "[4/4] 把 jar 移到构建脚本同级目录，方便直接上传"
JAR_NAME="toolbox-0.1.0.jar"
JAR_SRC="$BACKEND/target/$JAR_NAME"
JAR_DST="$ROOT/$JAR_NAME"
if [ ! -f "$JAR_SRC" ]; then
  echo "未找到构建产物：$JAR_SRC" >&2
  exit 1
fi
# 目标 jar 若正被本地服务占用，Windows 下 mv 会失败，给出明确提示
if ! mv -f "$JAR_SRC" "$JAR_DST"; then
  echo "移动失败：$JAR_DST 可能正被运行中的 Java 进程占用，请先停掉服务再构建" >&2
  exit 1
fi
# Spring Boot repackage 固定把 jar 的 mtime 设为 1980-02-01（可复现构建），
# 这里 touch 一下，让外层文件时间反映真实构建时间，jar 内容不受影响。
touch "$JAR_DST"

echo "构建完成：$JAR_DST"
