# Civ Bots (Minecraft Java 26.3, Fabric)

Player-like bots that live in a village: they wander, gather at home, chat, greet you,
"work" with tools, sleep at night, and can build small huts.

## 1. Build the mod (free, nothing to install)
1. Make a free account on github.com and create a new repository.
2. Unzip this folder. In the repository choose "uploading an existing file", drag in everything
   inside the civbots folder, and commit.
3. Check that `.github/workflows/build.yml` is there. Hidden folders are sometimes skipped:
   if so, choose "Add file > Create new file", type that path as the name, and paste the file's text.
4. Open the "Actions" tab and wait for "Build mod" to finish.
5. Green tick: open the run and download "civbots-jar". Unzip it.
   Red cross: copy the error text from the log and send it to whoever is helping you.

(With Java 25 and Gradle 9.7.1 installed you can instead run `gradle build`; the jar is in build/libs.)

## 2. Install
1. Run the Fabric installer from fabricmc.net for Minecraft 26.3.
2. Put `civbots-1.0.0.jar` and the Fabric API jar for 26.3 into the `.minecraft/mods` folder.
3. Start the Fabric profile. In your world, "Allow Commands" must be on.

## 3. Play
Press **B** for the menu, or type:

| Command | What it does |
|---|---|
| /bots spawn 10 | Spawns 10 bots (max 60). Where you stand becomes their village |
| /bots spawn 5 fighter red | Spawns a chosen type on a team |
| /bots list | Names, types, teams and wars |
| /bots follow / free | Follow you / go back to their own lives |
| /bots home | Move the village to where you stand |
| /bots record mymove, /bots stoprecord | Record your own movement (up to 2 minutes) |
| /bots play dance [name] | All bots, or one, do a move |
| /bots moves | List moves |
| /bots chat on/off | Bot chat messages |
| /bots build on/off | Let builder bots place oak planks (off at first; test in a spare world) |
| /bots remove Pip, /bots removeall | Remove bots |
| /bots type Pip fighter (or all) | Change type |
| /bots team Pip blue (or all) | Change team: red, blue, green, none |
| /bots gear all diamond | none, iron, diamond, netherite (armour on fighters and guards) |
| /bots join red | You join a team |
| /bots war red blue, /bots peace | Start or end wars |
| /bots raid red blue | Red fighters attack blue's village |
| /bots home blue | Team blue now lives where you stand |
| /bots pvp on/off | Let bots hurt players (off at first) |
| /bots drama on/off | Random wars, raids, betrayals and peace deals (on at first) |
| /bots respawn on/off | Bots come back 10 seconds after dying (on at first) |

## Bot types
fighter (hunts monsters and enemies, roams), guard (same, stays near home), lumberjack, miner,
farmer, builder, explorer. The last five run away when attacked.

## Try this: a two-team war
1. Stand somewhere flat: `/bots spawn 6 fighter red`, then `/bots spawn 3 builder red`.
2. Walk about 40 blocks: `/bots spawn 6 fighter blue`.
3. `/bots join red`, `/bots pvp on` if you want to be a target for blue, then `/bots raid blue red`.

Ready-made moves: wave, nod, no, sneakhello, jump, spin, dance, look, punch, bow, strafe, parkour.
Bots also use these, and your recordings, on their own.

## Names and skins
Bots take the name and skin of real Minecraft accounts from `.minecraft/config/civbots/players.txt`
(made automatically; starts with a few Mojang developers) plus every player online. Add friends there,
one username per line, but ask them first. When the list runs out, bots get made-up names and default skins.
Skins load by name, so the computer needs internet.

## Share moves
Menu: pick a move and press **Export** to copy its code. A friend copies the code, types a new
name, and presses **Import**. Saved moves are in `.minecraft/config/civbots/moves`.
Import and your own moves work in singleplayer and when you host a LAN world. On a separate
server, put the .civmove files in the server's config folder.

## Limits
- Bots are Minecraft mannequins with a custom brain. They do not really mine, craft or use an inventory, they only fight with swords,
  and their chat is a fixed set of lines (edit Chatter.java to add more).
- They use the built-in default skins.
- Bots far from any player pause until the area is loaded again.
