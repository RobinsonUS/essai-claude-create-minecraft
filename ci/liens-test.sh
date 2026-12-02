#!/usr/bin/env bash
# Essai des liaisons redstone dans un sous-niveau : <nbt> "<x y z du recepteur>" "<couleur1 couleur2 de la frequence>" <x y z boite>
set -uo pipefail
NBT=$(realpath "$1"); R="$2"; F1="$3"; F2="$4"; BOX="$5"; NEO=21.1.267
rm -rf srv && mkdir -p srv/mods && cd srv
curl -sSfL -o installer.jar "https://maven.neoforged.net/releases/net/neoforged/neoforge/$NEO/neoforge-$NEO-installer.jar"
java -jar installer.jar --installServer . > install.log 2>&1
python3 ../ci/avion_mods.py mods || exit 1
echo "eula=true" > eula.txt
printf 'online-mode=false\nlevel-type=minecraft\\:flat\nspawn-protection=0\nspawn-monsters=false\nspawn-animals=false\nmax-tick-time=-1\n' > server.properties
mkdir -p world/generated/minecraft/structures && cp "$NBT" world/generated/minecraft/structures/m.nbt
mkfifo console; exec 3<>console
./run.sh nogui <console >out.log 2>&1 &
PID=$!
for i in $(seq 1 300); do grep -q "Done (" out.log && break; sleep 2; done
c() { echo "$1" >&3; sleep "${2:-1}"; }
c "forceload add -200 -200 64 64" 5
c "place template minecraft:m 0 -60 0" 3
c "sable assemble area $BOX" 5
c "sable forceload add @e" 2
P() { echo "$(($1+20481033)) $(($2+128)) $(($3+20481033))"; }
set -- $R
c "say AVANT"; c "data get block $(P $1 $2 $3)" 0.5
c "execute if block $(P $1 $2 $3) create:redstone_link[powered=true] run say RECEPTEUR allume" 0.3
c "execute if block $(P $1 $2 $3) create:redstone_link[powered=false] run say RECEPTEUR eteint" 0.3
c "setblock 2 -60 -7 create:redstone_link[facing=up,receiver=false]{FrequencyFirst:{id:\"$F1\",count:1},FrequencyLast:{id:\"$F2\",count:1}}" 1
c "setblock 2 -60 -8 minecraft:redstone_block" 2
c "say APRES"; c "data get block $(P $1 $2 $3)" 0.5
c "execute if block $(P $1 $2 $3) create:redstone_link[powered=true] run say RECEPTEUR allume" 0.3
c "execute if block $(P $1 $2 $3) create:redstone_link[powered=false] run say RECEPTEUR eteint" 0.3
c "say FIN"; c "stop" 5; wait $PID || true
sed -n '/AVANT/,/FIN/p' out.log | cut -c1-400
