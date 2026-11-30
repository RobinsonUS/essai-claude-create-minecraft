#!/usr/bin/env bash
# Test physique d'un avion Create Aeronautics sur un vrai serveur (Create 6.0.10, Aeronautics 1.3.3, Sable 2.0.6).
# Usage : avion-test.sh <fichier.nbt>
set -uo pipefail
NBT=$(realpath "$1"); PULL="${2:-}"; AT="${3:-6}"; NEO=21.1.267
rm -rf srv && mkdir -p srv/mods && cd srv
curl -sSfL -o installer.jar "https://maven.neoforged.net/releases/net/neoforged/neoforge/$NEO/neoforge-$NEO-installer.jar"
java -jar installer.jar --installServer . > install.log 2>&1
python3 ../ci/avion_mods.py mods || exit 1
echo "eula=true" > eula.txt
printf 'online-mode=false\nlevel-type=minecraft\\:flat\nspawn-protection=0\nspawn-monsters=false\nspawn-animals=false\nmax-tick-time=-1\n' > server.properties
mkdir -p world/generated/minecraft/structures && cp "$NBT" world/generated/minecraft/structures/avion.nbt
mkfifo console; exec 3<>console
./run.sh nogui <console >out.log 2>&1 &
PID=$!
for i in $(seq 1 300); do grep -q "Done (" out.log && break; kill -0 $PID 2>/dev/null || { tail -80 out.log; exit 1; }; sleep 2; done
grep -q "Done (" out.log || { tail -80 out.log; exit 1; }
c() { echo "$1" >&3; sleep "${2:-1}"; }
mark() { c "say ===== $1 =====" 0.5; }
c "gamerule doDaylightCycle false"; c "gamerule doMobSpawning false"
c "forceload add -200 -64 64 64" 5
# piste : sol plat a y=-61 ; l'avion est pose avec ses roues a y=-60
c "place template minecraft:avion 0 -60 0" 3
mark "POSE"
c "sable assemble area -1 -60 -1 18 -50 14" 5
mark "ASSEMBLE"
c "sable forceload add @e" 1
c "sable info @e" 2
# moteur : la torche (x=3) coupe l'embrayage ; on la retire pour simuler "Espace maintenu"
# (la torche est dans le plot du sous-niveau maintenant, on passe par la touche : emetteur au sol)
c "setblock 6 -60 -6 create:redstone_link[facing=up,receiver=false]{FrequencyFirst:{id:\"minecraft:light_blue_dye\",count:1},FrequencyLast:{id:\"minecraft:light_blue_dye\",count:1}}" 1
c "setblock 6 -60 -7 minecraft:redstone_block" 1
mark "MOTEUR"
# touches de profondeur (machine a ecrire) : W = voile symetrique + laine violette, S = voile symetrique + laine bleu clair
case "$PULL" in
  W) F1=simulated:white_symmetric_sail; F2=purple_wool;; S) F1=simulated:white_symmetric_sail; F2=light_blue_wool;;
  A) F1=create:white_sail; F2=red_wool;; D) F1=create:white_sail; F2=lime_wool;; *) F2="";;
esac
if [ -n "$F2" ]; then
  c "setblock 8 -60 -6 create:redstone_link[facing=up,receiver=false]{FrequencyFirst:{id:\"$F1\",count:1},FrequencyLast:{id:\"minecraft:$F2\",count:1}}" 0.2
fi
for t in $(seq 1 40); do
  mark "T$t"
  [ -n "$F2" ] && [ "$t" = "$AT" ] && c "setblock 8 -60 -7 minecraft:redstone_block" 0.1 && mark "MANCHE_$PULL"
  [ -n "$F2" ] && [ "$t" = "$((AT+1))" ] && c "setblock 8 -60 -7 minecraft:air" 0.1 && mark "LACHE"
  c "sable info @e" 1
done
mark "FIN"
c "stop" 5
wait $PID || true
python3 ../ci/avion_report.py out.log
echo "----- BRUT -----"
grep -E "=====|Found|Position|Orientation|Velocity|Mass|Assembled|Couldn|Exception" out.log | sed "s/^.*\]: //" | head -150
