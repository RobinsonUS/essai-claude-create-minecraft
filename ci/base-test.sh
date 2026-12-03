#!/usr/bin/env bash
# Banc d'essai de la base volante (Create 6.0.10, Aeronautics 1.3.3, Sable 2.0.6).
# Usage : base-test.sh <fichier.nbt> <gaz 0-15> <scenario: lettres d=perturbation p=propulsion v=virage>
set -uo pipefail
NBT=$(realpath "$1"); GAZ="${2:-5}"; SC="${3:-}"; NEO=21.1.267
rm -rf srv && mkdir -p srv/mods && cd srv
curl -sSfL -o installer.jar "https://maven.neoforged.net/releases/net/neoforged/neoforge/$NEO/neoforge-$NEO-installer.jar"
java -jar installer.jar --installServer . > install.log 2>&1
python3 ../ci/avion_mods.py mods || exit 1
echo "eula=true" > eula.txt
printf 'online-mode=false\nlevel-type=minecraft\\:flat\nspawn-protection=0\nspawn-monsters=false\nspawn-animals=false\nmax-tick-time=-1\n' > server.properties
mkdir -p world/generated/minecraft/structures && cp "$NBT" world/generated/minecraft/structures/base.nbt
mkfifo console; exec 3<>console
./run.sh nogui <console >out.log 2>&1 &
PID=$!
for i in $(seq 1 300); do grep -q "Done (" out.log && break; kill -0 $PID 2>/dev/null || { tail -80 out.log; exit 1; }; sleep 2; done
grep -q "Done (" out.log || { tail -80 out.log; exit 1; }
c() { echo "$1" >&3; sleep "${2:-1}"; }
mark() { c "say ===== $1 =====" 0.5; }
F='FrequencyFirst:{id:"minecraft:feather",count:1}'
tx() { # emetteur au sol pour une couleur, alimente par un bloc de redstone ou un levier analogique
  local x=$1 col=$2 lvl=$3
  if [ "$lvl" -ge 15 ]; then c "setblock $x -60 -8 minecraft:redstone_block" 0.2
  else c "setblock $x -60 -8 create:analog_lever[face=floor,facing=north]{State:$lvl}" 0.2; fi
  c "setblock $x -60 -7 create:redstone_link[facing=up,receiver=false]{$F,FrequencyLast:{id:\"minecraft:${col}_wool\",count:1}}" 0.5
}
diag() { # lit l'etat de quelques blocs dans le sous-niveau (coordonnees du modele, base posee en 0 -60 0)
  for p in "5 1 6 bruleur" "8 2 2 manette" "6 1 6 recepteur_gaz" "8 2 1 emetteur_gaz" "8 16 8 eolienne" "8 2 13 rsc" "8 2 11 embrayage" "4 10 17 helice_o" "12 10 17 helice_e"; do
    set -- $p; c "say DIAG $4"; c "data get block $(P $1 $2 $3)" 0.3
  done
  c "execute if block $(P 8 1 11) minecraft:redstone_wall_torch[lit=false] run say TORCHE_ETEINTE" 0.3
  for p in "8 2 1 emetteur_gaz" "9 2 1 emetteur_moteur" "6 1 6 recepteur_gaz" "10 1 11 recepteur_moteur" "5 1 6 bruleur"; do
    set -- $p; c "execute if block $(P $1 $2 $3) #minecraft:air run say ETAT $4 : air" 0.1
    c "execute if block $(P $1 $2 $3) create:redstone_link[powered=true] run say ETAT $4 : allume" 0.1
    c "execute if block $(P $1 $2 $3) create:redstone_link[powered=false] run say ETAT $4 : eteint" 0.1
    c "execute if block $(P $1 $2 $3) aeronautics:adjustable_burner[powered=true] run say ETAT $4 : allume" 0.1
    c "execute if block $(P $1 $2 $3) aeronautics:adjustable_burner[powered=false] run say ETAT $4 : eteint" 0.1
  done
  c "execute if block $(P 9 2 2) minecraft:lever[powered=true] run say ETAT levier_moteur : allume" 0.1
  c "execute if block $(P 8 2 2) simulated:throttle_lever run say ETAT manette : presente" 0.1
}
# le sous-niveau vit dans le "plotyard" : coordonnees reelles = modele + decalage (premier sous-niveau d'un monde neuf)
P() { echo "$(($1+20481033)) $(($2+128)) $(($3+20481033))"; }
# setblock donne ses donnees au bloc APRES l'avoir pose : on "touche" l'emetteur ensuite pour qu'il relise son levier
pousse() { c "setblock $(P $1 3 1) minecraft:glass" 0.1; c "setblock $(P $1 3 1) minecraft:air" 0.3; }
levier() { c "setblock $(P $1 2 2) minecraft:lever[face=floor,facing=south,powered=$2]" 0.2; pousse $1; }
gaz() { c "setblock $(P 8 2 2) minecraft:air" 0.1; c "setblock $(P 8 2 2) simulated:throttle_lever[face=floor,facing=south]{State:$1}" 0.2; pousse 8; }
c "gamerule doDaylightCycle false"; c "gamerule doMobSpawning false"
c "forceload add -200 -200 64 64" 5
# pose et assemblage dans le meme tick (l'eolienne ne doit pas s'assembler au sol avant)
# comme en jeu : on pose, on attend, puis on assemble (le moteur physique demonte et remonte l'eolienne)
printf "place template minecraft:base 0 -60 0\nsable assemble area ${BOX:--1 -60 -1 18 -41 20}\n" >&3; sleep 5
mark "ASSEMBLE"
c "sable forceload add @e" 1
N=75; [[ "$SC" == *c* ]] && N=110; [[ "$SC" == *l* ]] && N=110
for t in $(seq 1 $N); do
  mark "T$t"
  [ "$t" = 3 ] && [ "$GAZ" != "-" ] && { gaz "$GAZ"; mark "GAZ_$GAZ"; }
  [ "$t" = 1 ] && [[ "$SC" == *w* ]] && { c "fill -12 -60 -45 30 -58 -44 minecraft:stone" 0.5; mark "MUR"; }
  [ "$t" = 1 ] && [[ "$SC" == *m* ]] && { c "fill -12 -60 -45 30 -60 -44 minecraft:stone" 0.5; mark "MARCHE_1"; }
  [ "$t" = 1 ] && [[ "$SC" == *n* ]] && { c "fill -12 -60 ${WALLF:--4} 40 -58 $((${WALLF:--4}+1)) minecraft:stone" 0.5; mark "MUR_PROCHE"; }
  [ "$t" = 1 ] && [[ "$SC" == *b* ]] && { c "fill -12 -60 ${WALLB:-20} 40 -58 $((${WALLB:-20}+1)) minecraft:stone" 0.5; mark "MUR_ARRIERE"; }
  [ "$t" = 1 ] && [[ "$SC" == *r* ]] && { c "fill -12 -60 -12 6 -58 40 minecraft:stone" 0.5; mark "MARCHE_SOUS_MOITIE"; }
  [ "$t" = 3 ] && [[ "$SC" == *i* ]] && { c "sable physics impulse @e linear 0 0 -${IMP:-2000} global" 0.2; mark "POUSSEE_${IMP:-2000}"; }
  [ "$t" = 2 ] && [[ "$SC" == *h* ]] && { c "sable physics translation @e add 0 120 0 global" 0.2; mark "MONTEE_120"; }
  [ "$t" = 30 ] && [[ "$SC" == *d* ]] && { c "sable physics rotation @e add axis 1 0 0 20 global" 0.2; mark "PERTURBATION"; }
  [ "$t" = 30 ] && [[ "$SC" == *g* ]] && { c "sable physics rotation @e add axis 1 0 0 25 global" 0.2; mark "BASCULE_25"; c "execute if block $(P 8 14 12) create:clutch[powered=true] run say COUPE_CIRCUIT OUVERT" 0.3; c "execute if block $(P 8 14 12) create:clutch[powered=false] run say COUPE_CIRCUIT FERME" 0.3; }
  [ "$t" = 40 ] && [[ "$SC" == *g* ]] && { c "sable physics rotation @e add axis 1 0 0 -25 global" 0.2; mark "BASCULE_M25"; c "execute if block $(P 8 14 12) create:clutch[powered=true] run say COUPE_CIRCUIT OUVERT" 0.3; c "execute if block $(P 8 14 12) create:clutch[powered=false] run say COUPE_CIRCUIT FERME" 0.3; }
  { [[ "$SC" == *g* ]] || [[ "$SC" == *l* ]] || [[ "$SC" == *w* ]]; } && { [ "$t" = 4 ] || [ "$t" = 5 ] || [ "$t" = 6 ] || [ "$t" = 8 ] || [ "$t" = 12 ] || [ "$t" = 20 ] || [ "$t" = 33 ] || [ "$t" = 50 ]; } && { c "execute if block $(P 8 14 12) create:clutch[powered=true] run say T$t COUPE_CIRCUIT OUVERT" 0.2; c "execute if block $(P 8 14 12) create:clutch[powered=false] run say T$t COUPE_CIRCUIT FERME" 0.2; }
  if [[ "$SC" == *c* ]]; then  # parcours complet aux commandes du pupitre
    [ "$t" = 25 ] && { levier 9 true; mark "MOTEUR_ON"; }
    [ "$t" = 14 ] && { c "setblock 2 -60 -7 create:redstone_link[facing=up,receiver=false]{$F,FrequencyLast:{id:\"minecraft:lime_wool\",count:1}}" 0.5; c "setblock 2 -60 -8 minecraft:redstone_block" 0.5; mark "SOL_LIME"; }
    [ "$t" = 16 ] && diag
    [ "$t" = 18 ] && { c "setblock 2 -60 -8 minecraft:air" 0.5; mark "SOL_LIME_OFF"; }
    [ "$t" = 45 ] && { levier 6 true; mark "VIRAGE_GAUCHE"; }
    [ "$t" = 52 ] && { levier 6 false; mark "TOUT_DROIT"; }
    [ "$t" = 60 ] && { levier 7 true; mark "MARCHE_ARRIERE"; }
    [ "$t" = 70 ] && { levier 7 false; levier 9 false; mark "MOTEUR_OFF"; }
    [ "$t" = 75 ] && { gaz 2; mark "DESCENTE_GAZ_2"; }
  fi
  { [ "$t" = 10 ] || [ "$t" = 30 ]; } && diag
  if [ -n "${SENSOR:-}" ] && { [ "$t" = 1 ] || [ "$t" = 3 ] || [ "$t" = 6 ] || [ "$t" = 12 ] || [ "$t" = 25 ]; }; then  # SENSOR="x z y_min y_max" (coordonnees du modele)
    set -- $SENSOR
    for yy in $(seq $3 $4); do
      c "execute if block $(P $1 $yy $2) simulated:optical_sensor[powered=true] run say CAPTEUR y=$yy ALLUME" 0.05
      c "execute if block $(P $1 $yy $2) simulated:optical_sensor[powered=false] run say CAPTEUR y=$yy ETEINT" 0.05
      c "execute if block $(P $1 $yy $2) create:clutch[powered=true] run say EMBRAYAGE y=$yy ALIMENTE" 0.05
      c "execute if block $(P $1 $yy $2) create:clutch[powered=false] run say EMBRAYAGE y=$yy LIBRE" 0.05
    done
    c "execute if block $(P 9 0 11) simulated:optical_sensor[powered=true] run say CAPTEUR_BAS ALLUME" 0.05
    c "execute if block $(P 9 0 11) simulated:optical_sensor[powered=false] run say CAPTEUR_BAS ETEINT" 0.05
  fi
  c "sable info @e" 1
done
mark "FIN"
c "stop" 5
wait $PID || true
python3 ../ci/base_report.py out.log
echo "----- TEMOIN -----"; grep -A1 "TEMOIN" out.log | cut -c1-500
echo "----- BRUT T10-T12 -----"; sed -n "/===== T10 =====/,/===== T12 =====/p" out.log | grep -v "Position\|Orientation\|Velocity\|Mass\|Found" | cut -c1-400 | head -150
echo "----- BRUT -----"
grep -E "COUPE_CIRCUIT|CAPTEUR|EMBRAYAGE|EMBR14|ETAT|DIAG|TORCHE|has the following|=====|Found|Position|Orientation|Velocity|Mass|Assembled|Couldn|Exception|overstress|Overstress" out.log | sed "s/^.*\]: //" | grep -v "Found\|Position\|Orientation\|Velocity\|Mass" | head -200
