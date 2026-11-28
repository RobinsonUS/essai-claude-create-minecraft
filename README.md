# OPAC Factions

Addon **côté serveur** pour [Open Parties and Claims](https://github.com/thexaero/open-parties-and-claims) 0.33.0+, NeoForge 1.21.1.

- Chaque joueur garde ses claims perso, comme avant.
- On peut créer des **factions** et claim des chunks **au nom d'une faction**.
- Un joueur peut être membre de **plusieurs factions** (5 par défaut), en plus de sa party OPAC.
- Tous les membres ont l'accès complet aux chunks de la faction. Les autres joueurs sont bloqués par les protections normales d'OPAC, machines Create comprises.
- Les chunks de faction s'affichent avec le nom et la couleur de la faction (carte Xaero, message en entrant dans le claim).

Les joueurs n'ont rien à installer : le .jar va seulement dans `mods/` du serveur.

## Commandes (`/f` marche aussi)

| Commande | Qui | Effet |
|---|---|---|
| `/faction creer <nom>` | tout le monde | Crée une faction, tu en es le chef |
| `/faction inviter <joueur> [faction]` | chef | Invite un joueur connecté (lien cliquable) |
| `/faction rejoindre <faction>` | invité | Accepte l'invitation |
| `/faction quitter [faction]` | membre | Quitte la faction |
| `/faction exclure <joueur> [faction]` | chef | Exclut un membre |
| `/faction chef <joueur> [faction]` | chef | Donne le rôle de chef |
| `/faction claim [faction] [rayon]` | membre | Claim le chunk où tu es (rayon 1 = 3×3) |
| `/faction unclaim [rayon]` | membre | Unclaim les chunks de tes factions autour de toi |
| `/faction forceload` | membre | Garde le chunk de faction chargé en permanence (bascule) |
| `/faction couleur <couleur ou #RRGGBB> [faction]` | chef | Couleur des claims |
| `/faction dissoudre <faction> confirmer` | chef | Supprime la faction et libère ses chunks |
| `/faction info [faction]`, `/faction liste` | tout le monde | Infos |

`[faction]` est optionnel quand tu n'es que dans une seule faction.

## Config

`world/serverconfig/opacfactions-server.toml` :

- `maxClaimsPerFaction` (200)
- `maxForceloadsPerFaction` (10)
- `maxFactionsPerPlayer` (5)
- `maxClaimRadius` (2)
- `membersCanUnclaim` (true) : sur false, seul le chef peut unclaim et forceload

Les factions sont stockées dans `world/data/opacfactions.json`.

## Comment ça marche

Chaque faction a son propre UUID (jamais un vrai joueur) qui possède ses claims dans OPAC. L'addon utilise l'API officielle d'OPAC (`IChunkAccessOverriderAPI`) pour donner l'accès complet aux membres. Le forceload passe par les tickets NeoForge, donc il marche même quand aucun membre n'est connecté.

## Compiler

Java 21, puis `./gradlew build`. Le .jar sort dans `build/libs/`.
