#!/usr/bin/env bash
# Recompila plugin/libs/bukkit-api-1.7.10-crucible.jar a partir do código-fonte do Crucible.
# O Crucible publica a API como módulo "bukkit" no próprio repositório; o jar só é usado para compilar
# (compileOnly). Em produção as classes vêm do servidor.
#
# Uso: tools/build-bukkit-api.sh [pasta-com-o-clone-do-crucible]
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="${1:-$ROOT/build/crucible}"
WORK="$ROOT/build/bukkit-api"
JAVAC="${JAVAC:-javac}"

if [ ! -d "$SRC/bukkit/src/main/java" ]; then
  git clone --depth 1 https://github.com/CrucibleMC/Crucible "$SRC"
fi

rm -rf "$WORK" && mkdir -p "$WORK/deps" "$WORK/classes"
M=https://repo1.maven.org/maven2
for a in \
  org/yaml/snakeyaml/1.9/snakeyaml-1.9.jar \
  com/googlecode/json-simple/json-simple/1.1/json-simple-1.1.jar \
  org/avaje/ebean/2.7.3/ebean-2.7.3.jar \
  javax/persistence/persistence-api/1.0/persistence-api-1.0.jar \
  com/google/guava/guava/10.0.1/guava-10.0.1.jar \
  commons-lang/commons-lang/2.6/commons-lang-2.6.jar \
  org/apache/commons/commons-lang3/3.3.2/commons-lang3-3.3.2.jar \
  org/jetbrains/annotations/13.0/annotations-13.0.jar; do
  curl -fsSL --retry 5 --retry-delay 5 -o "$WORK/deps/$(basename "$a")" "$M/$a"
done

# BoundingBox/RayTraceResult/PreCreatureSpawnEvent dependem de classes que o módulo não traz e não são
# usadas pela API do 1.7.10.
find "$SRC/bukkit/src/main/java" -name '*.java' | grep -vE 'BoundingBox|RayTraceResult|PreCreatureSpawnEvent' > "$WORK/sources.txt"
"$JAVAC" -nowarn -encoding UTF-8 -source 1.6 -target 1.6 \
  -cp "$(ls "$WORK"/deps/*.jar | tr '\n' ':')" -d "$WORK/classes" @"$WORK/sources.txt"
(cd "$WORK/classes" && jar cf "$ROOT/plugin/libs/bukkit-api-1.7.10-crucible.jar" .)
echo "OK: plugin/libs/bukkit-api-1.7.10-crucible.jar"
