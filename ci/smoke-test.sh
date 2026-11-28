#!/usr/bin/env bash
# Lance un serveur NeoForge 21.1.267 avec OPAC 0.33.0 et l'addon, verifie qu'il demarre,
# que l'addon s'enregistre aupres d'OPAC et que /faction repond, puis l'arrete.
set -euo pipefail
NEO=21.1.267
OPAC=neoforge-1.21.1-0.33.0
mkdir -p srv/mods
cd srv
curl -sSfL -o installer.jar "https://maven.neoforged.net/releases/net/neoforged/neoforge/$NEO/neoforge-$NEO-installer.jar"
java -jar installer.jar --installServer . > install.log 2>&1
echo "eula=true" > eula.txt
printf 'online-mode=false\nlevel-type=minecraft\\:flat\nspawn-protection=0\n' > server.properties
cp ../jar/*.jar mods/
URL=$(curl -sSf "https://api.modrinth.com/v2/project/open-parties-and-claims/version" \
  | jq -r --arg v "$OPAC" '.[] | select(.version_number==$v) | .files[] | select(.primary) | .url')
echo "OPAC: $URL"
curl -sSfL -o mods/opac.jar "$URL"
ls -la mods

mkfifo console
exec 3<>console
./run.sh nogui <console >out.log 2>&1 &
PID=$!
for i in $(seq 1 240); do
  if grep -q "Done (" out.log; then break; fi
  if ! kill -0 $PID 2>/dev/null; then echo "Le serveur s'est arrete"; tail -100 out.log; exit 1; fi
  sleep 2
done
grep -q "Done (" out.log || { echo "Pas demarre a temps"; tail -100 out.log; exit 1; }
echo "faction liste" >&3
echo "faction aide" >&3
sleep 5
echo "stop" >&3
wait $PID || true
echo "----- extrait du log -----"
grep -n "OPAC Factions\|\[Faction\]\|opacfactions" out.log || true
grep -q "\[OPAC Factions\] Addon enregistre" out.log || { echo "ECHEC : addon pas enregistre aupres d'OPAC"; exit 1; }
grep -q "Aucune faction" out.log || { echo "ECHEC : /faction liste ne repond pas"; exit 1; }
if grep -n "opacfactions" out.log | grep -qi "exception\|error"; then echo "ECHEC : erreur liee a l'addon"; exit 1; fi
echo "OK : le serveur demarre avec l'addon"
