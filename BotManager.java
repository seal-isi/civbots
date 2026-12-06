package civbots;

import civbots.core.Move;
import civbots.core.Moves;
import civbots.core.Names;
import civbots.core.Wars;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Keeps track of every bot and every recording. */
public final class BotManager {
    public static final int MAX_BOTS = 60;
    private static final String[] NAMES = {"Pip", "Mossy", "Bramble", "Juno", "Tavi", "Rook", "Nettle", "Biscuit", "Orin", "Fennel",
            "Dusty", "Kestrel", "Pebble", "Sorrel", "Wren", "Cobb", "Marlow", "Quill", "Ember", "Hazel"};
    private static final String[] SKINS = {"steve", "alex", "ari", "efe", "kai", "makena", "noor", "sunny", "zuri"};
    private static final Random RANDOM = new Random();

    private static final class Recording {
        String name;
        Vec3 start;
        float yaw;
        boolean wasSwinging;
        final List<Move.Frame> frames = new ArrayList<>();
    }

    public final MinecraftServer server;
    public final List<Bot> bots = new ArrayList<>();
    private final Map<UUID, Recording> recordings = new HashMap<>();
    public boolean building = false;
    public boolean chat = true;
    public boolean pvp = false;
    public boolean drama = true;
    public boolean respawn = true;
    public final Wars wars = new Wars();
    private final Map<UUID, String> playerTeams = new HashMap<>();
    private int dramaTimer = 20 * 120;

    public BotManager(MinecraftServer server) {
        this.server = server;
        load();
    }

    public void run(ServerLevel level, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level).withSuppressedOutput(), command);
    }

    public static String dimensionOf(ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    private ServerLevel level(String dimension) {
        for (ServerLevel l : server.getAllLevels()) if (dimensionOf(l).equals(dimension)) return l;
        return null;
    }

    public LivingEntity body(Bot bot) {
        ServerLevel level = level(bot.dimension);
        if (level == null) return null;
        Entity e = level.getEntity(bot.id);
        return e instanceof LivingEntity living ? living : null;
    }

    public Bot byName(String name) {
        for (Bot b : bots) if (b.name.equalsIgnoreCase(name)) return b;
        return null;
    }

    /** Names from config/civbots/players.txt and the players online now. Their skins are loaded by name. */
    private String realName() {
        List<String> pool = new ArrayList<>(Names.load(CivBots.moveFolder().getParent()));
        for (ServerPlayer p : server.getPlayerList().getPlayers()) pool.add(p.getName().getString());
        Collections.shuffle(pool);
        for (String s : pool) if (byName(s) == null && Names.valid(s)) return s;
        return null;
    }

    private String freeName() {
        List<String> shuffled = new ArrayList<>(Arrays.asList(NAMES));
        Collections.shuffle(shuffled);
        for (int n = 1; ; n++) {
            for (String s : shuffled) {
                String name = n == 1 ? s : s + n;
                if (byName(name) == null) return name;
            }
        }
    }

    /** job may be null for a random mix. */
    public int spawn(ServerLevel level, Vec3 at, int count, Bot.Job job, String team) {
        int made = 0;
        BlockPos home = BlockPos.containing(at);
        for (int i = 0; i < count && bots.size() < MAX_BOTS; i++) {
            double angle = i * 2.4, radius = 1.2 + Math.sqrt(i) * 0.8;
            Vec3 pos = at.add(Math.cos(angle) * radius, 0.1, Math.sin(angle) * radius);
            // do not spawn inside a wall
            BlockPos p = BlockPos.containing(pos);
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) pos = at;
            String real = realName();
            Bot bot = new Bot(real != null ? real : freeName(), UUID.randomUUID(), job != null ? job : Bot.Job.values()[RANDOM.nextInt(Bot.Job.values().length)],
                    real != null ? "player:" + real : SKINS[RANDOM.nextInt(SKINS.length)], dimensionOf(level), home, pos);
            bot.team = team;
            if (!summon(level, bot)) break;
            bots.add(bot);
            made++;
        }
        save();
        return made;
    }

    /** Creates the body and remembers its real id. Returns false if it could not be found. */
    private boolean summon(ServerLevel level, Bot bot) {
        String tool = switch (bot.job) {
            case FIGHTER, GUARD -> bot.gear.equals("none") ? "stone_sword" : bot.gear + "_sword";
            case LUMBERJACK -> "iron_axe";
            case MINER -> "iron_pickaxe";
            case FARMER -> "iron_hoe";
            case BUILDER -> "oak_planks";
            case EXPLORER -> "compass";
        };
        StringBuilder equipment = new StringBuilder("mainhand:{id:\"minecraft:" + tool + "\",count:1}");
        if (!bot.gear.equals("none") && bot.fights()) {
            String[][] armour = {{"head", "helmet"}, {"chest", "chestplate"}, {"legs", "leggings"}, {"feet", "boots"}};
            for (String[] a : armour) equipment.append(",").append(a[0]).append(":{id:\"minecraft:").append(bot.gear).append("_").append(a[1]).append("\",count:1}");
        }
        String colour = bot.team.equals("none") ? "white" : bot.team;
        String token = "cb" + Long.toHexString(RANDOM.nextLong() & Long.MAX_VALUE);
        String profile = bot.skin.startsWith("player:")
                ? "profile:\"" + bot.skin.substring(7) + "\","
                : "profile:{texture:\"minecraft:entity/player/wide/" + bot.skin + "\",model:\"wide\"},";
        run(level, String.format(Locale.ROOT,
                "summon minecraft:mannequin %.3f %.3f %.3f {Tags:[\"civbot\",\"%s\"],CustomName:{text:\"%s\",color:\"%s\"},CustomNameVisible:1b,immovable:1b,hide_description:1b,"
                        + "%sequipment:{%s}}",
                bot.lastPos.x, bot.lastPos.y, bot.lastPos.z, token, bot.name, colour, profile, equipment));
        BlockPos at = BlockPos.containing(bot.lastPos);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at).inflate(4), x -> x.getTags().contains(token))) {
            bot.id = e.getUUID();
            return true;
        }
        return false;
    }

    /** Gives a bot a new body after its type, team or gear changed. */
    public void refresh(Bot bot) {
        LivingEntity body = body(bot);
        bot.reset();
        if (body == null) return;
        bot.lastPos = body.position();
        body.discard();
        bot.id = UUID.randomUUID();
        summon(level(bot.dimension), bot);
    }

    public String teamOf(LivingEntity e) {
        if (e instanceof Player) return playerTeams.getOrDefault(e.getUUID(), "none");
        Bot b = byBody(e);
        return b == null ? "none" : b.team;
    }

    private Bot byBody(LivingEntity e) {
        for (Bot b : bots) if (b.id.equals(e.getUUID())) return b;
        return null;
    }

    public void joinTeam(ServerPlayer player, String team) {
        playerTeams.put(player.getUUID(), team);
        save();
    }

    /** Bots never hurt teammates, and never hurt players unless PvP is on. */
    public boolean mayHurt(Bot bot, LivingEntity target) {
        if (!bot.team.equals("none") && bot.team.equals(teamOf(target))) return false;
        if (target instanceof Player p) return pvp && !p.isCreative() && !p.isSpectator();
        return true;
    }

    /** Looks for a monster, or someone from a team we are at war with. */
    public LivingEntity findEnemy(Bot bot, ServerLevel level, LivingEntity body) {
        LivingEntity best = null;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, body.getBoundingBox().inflate(14))) {
            if (e == body || e.isDeadOrDying()) continue;
            boolean hostile = e instanceof Enemy || wars.atWar(bot.team, teamOf(e));
            if (hostile && mayHurt(bot, e) && body.hasLineOfSight(e) && (best == null || e.distanceToSqr(body) < best.distanceToSqr(body))) best = e;
        }
        return best;
    }

    /** Teammates close by come to help. */
    public void callForHelp(Bot victim, ServerLevel level, LivingEntity attacker) {
        if (victim.team.equals("none")) return;
        for (Bot b : bots) {
            if (b != victim && b.fights() && !b.busyFighting() && b.team.equals(victim.team) && b.dimension.equals(victim.dimension)
                    && b.lastPos.distanceTo(victim.lastPos) < 20 && mayHurt(b, attacker)) b.attack(attacker);
        }
    }

    public float damageFor(Bot bot) {
        return switch (bot.gear) {
            case "netherite" -> 7;
            case "diamond" -> 6;
            case "iron" -> 5;
            default -> 4;
        };
    }

    public BlockPos teamHome(String team, String dimension) {
        for (Bot b : bots) if (b.team.equals(team) && b.dimension.equals(dimension)) return b.home;
        return null;
    }

    /** Sends a team to attack another team's village. Returns how many went. */
    public int raid(String attackers, String defenders) {
        if (!Wars.isTeam(attackers) || !Wars.isTeam(defenders) || attackers.equals(defenders)) return 0;
        int n = 0;
        for (Bot b : bots) {
            if (b.team.equals(attackers) && b.fights() && teamHome(defenders, b.dimension) != null) {
                b.raid(defenders);
                n++;
            }
        }
        if (n > 0) {
            wars.declare(attackers, defenders);
            announce("[SMP] Team " + attackers + " is raiding team " + defenders + "!");
            save();
        }
        return n;
    }

    public void announce(String line) {
        server.getPlayerList().broadcastSystemMessage(Component.literal(line), false);
    }

    /** Every few minutes something happens: a war, a raid, a betrayal or a peace deal. */
    private void tickDrama() {
        if (!drama || --dramaTimer > 0) return;
        dramaTimer = 20 * (120 + RANDOM.nextInt(180));
        List<Bot> inTeams = new ArrayList<>(bots);
        inTeams.removeIf(b -> b.team.equals("none"));
        if (inTeams.isEmpty()) return;
        Bot one = inTeams.get(RANDOM.nextInt(inTeams.size()));
        List<Bot> others = new ArrayList<>(inTeams);
        others.removeIf(b -> b.team.equals(one.team));
        if (others.isEmpty()) return;
        String other = others.get(RANDOM.nextInt(others.size())).team;
        int roll = RANDOM.nextInt(10);
        if (roll < 4) {
            if (wars.declare(one.team, other)) {
                say(one, "team " + other + " this is WAR");
                announce("[SMP] " + one.team + " and " + other + " are now at war");
            } else {
                raid(one.team, other);
            }
        } else if (roll < 7) {
            raid(one.team, other);
        } else if (roll < 8) {
            announce("[SMP] " + one.name + " betrayed team " + one.team + " and joined " + other + "!");
            one.team = other;
            refresh(one);
        } else {
            wars.peace();
            announce("[SMP] A peace deal was made... for now");
            for (Bot b : bots) b.free();
        }
        save();
    }

    public void remove(Bot bot) {
        LivingEntity body = body(bot);
        if (body != null) body.discard();
        bots.remove(bot);
        save();
    }

    public int removeAll() {
        int n = bots.size();
        for (Bot b : new ArrayList<>(bots)) remove(b);
        // also clears leftovers that no longer have a brain
        for (ServerLevel l : server.getAllLevels()) run(l, "kill @e[type=minecraft:mannequin,tag=civbot]");
        return n;
    }

    public void say(Bot bot, String line) {
        server.getPlayerList().broadcastSystemMessage(Component.literal("<" + bot.name + "> " + line), false);
    }

    public Bot randomNeighbour(Bot me, double range) {
        List<Bot> close = new ArrayList<>();
        for (Bot b : bots) if (b != me && b.dimension.equals(me.dimension) && b.lastPos.distanceTo(me.lastPos) < range) close.add(b);
        return close.isEmpty() ? null : close.get(RANDOM.nextInt(close.size()));
    }

    public boolean playNamed(Bot bot, LivingEntity body, String name) {
        try {
            Move move = Moves.load(CivBots.moveFolder(), name);
            if (move == null) return false;
            bot.play(body, move);
            return true;
        } catch (IOException | IllegalArgumentException e) {
            return false;
        }
    }

    /** Bots sometimes show off, including with moves you recorded. */
    public void playRandom(Bot bot, LivingEntity body) {
        List<String> names = new ArrayList<>(Moves.names(CivBots.moveFolder()));
        names.remove("parkour");
        playNamed(bot, body, names.get(RANDOM.nextInt(names.size())));
    }

    public void startRecording(ServerPlayer player, String name) {
        Recording r = new Recording();
        r.name = name;
        r.start = player.position();
        r.yaw = player.getYRot();
        recordings.put(player.getUUID(), r);
    }

    /** Returns the saved name, or null if this player was not recording. */
    public String stopRecording(UUID player) throws IOException {
        Recording r = recordings.remove(player);
        if (r == null || r.frames.isEmpty()) return null;
        Moves.save(CivBots.moveFolder(), r.name, new Move(r.frames));
        return r.name;
    }

    private void tickRecordings() {
        for (Map.Entry<UUID, Recording> entry : new ArrayList<>(recordings.entrySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(entry.getKey());
            Recording r = entry.getValue();
            if (p != null) {
                double rad = Math.toRadians(r.yaw);
                Vec3 d = p.position().subtract(r.start);
                double forward = -Math.sin(rad) * d.x + Math.cos(rad) * d.z;
                double right = -Math.cos(rad) * d.x - Math.sin(rad) * d.z;
                boolean swing = p.isSwinging() && !r.wasSwinging;
                r.wasSwinging = p.isSwinging();
                r.frames.add(new Move.Frame(forward, right, d.y, p.getYRot() - r.yaw, p.getXRot(), p.isShiftKeyDown(), swing));
            }
            if (p == null || r.frames.size() >= Move.MAX_FRAMES) {
                try {
                    String saved = stopRecording(entry.getKey());
                    if (p != null && saved != null) p.sendSystemMessage(Component.literal("Recording full, saved as " + saved));
                } catch (IOException e) {
                    CivBots.LOG.warn("Could not save recording", e);
                }
            }
        }
    }

    public void tick() {
        tickRecordings();
        tickDrama();
        for (Bot bot : new ArrayList<>(bots)) {
            ServerLevel level = level(bot.dimension);
            if (level == null) continue;
            if (bot.respawnTimer > 0) {
                if (bot.respawnTimer > 1) bot.respawnTimer--;
                else if (level.isLoaded(bot.home)) {
                    bot.respawnTimer = 0;
                    summon(level, bot);
                    if (chat) say(bot, Chatter.back());
                }
                continue;
            }
            LivingEntity body = body(bot);
            if (body == null) {
                // wait a while in loaded areas before bringing a missing bot back
                if (level.isLoaded(BlockPos.containing(bot.lastPos))) {
                    if (++bot.missingTicks > 200) {
                        summon(level, bot);
                        bot.missingTicks = 0;
                    }
                } else {
                    bot.missingTicks = 0;
                }
                continue;
            }
            bot.missingTicks = 0;
            if (body.isDeadOrDying()) {
                LivingEntity killer = body.getLastHurtByMob();
                Bot winner = killer == null ? null : byBody(killer);
                if (chat) say(bot, Chatter.died());
                if (chat && winner != null) say(winner, Chatter.won(bot.name));
                if (respawn) {
                    bot.reset();
                    bot.id = UUID.randomUUID();
                    bot.lastPos = Vec3.atBottomCenterOf(bot.home);
                    bot.respawnTimer = 200;
                } else {
                    bots.remove(bot);
                }
                save();
                continue;
            }
            bot.tick(this, level, body);
        }
    }

    private Path saveFile() {
        return server.getWorldPath(LevelResource.ROOT).resolve("civbots.txt");
    }

    public void save() {
        List<String> lines = new ArrayList<>();
        lines.add("settings|" + building + "|" + chat + "|" + pvp + "|" + drama + "|" + respawn);
        lines.add("wars|" + wars.save());
        playerTeams.forEach((id, team) -> lines.add("player|" + id + "|" + team));
        for (Bot b : bots) {
            lines.add(String.join("|", b.name, b.id.toString(), b.job.name(), b.skin, b.dimension,
                    b.home.getX() + "," + b.home.getY() + "," + b.home.getZ(), b.lastPos.x + "," + b.lastPos.y + "," + b.lastPos.z,
                    b.team, b.gear, String.valueOf(b.respawnTimer)));
        }
        try {
            Files.write(saveFile(), lines);
        } catch (IOException e) {
            CivBots.LOG.warn("Could not save bots", e);
        }
    }

    private void load() {
        if (!Files.isRegularFile(saveFile())) return;
        try {
            for (String line : Files.readAllLines(saveFile())) {
                String[] p = line.split("\\|");
                if (p[0].equals("settings")) {
                    building = Boolean.parseBoolean(p[1]);
                    chat = Boolean.parseBoolean(p[2]);
                    pvp = Boolean.parseBoolean(p[3]);
                    drama = Boolean.parseBoolean(p[4]);
                    respawn = Boolean.parseBoolean(p[5]);
                    continue;
                }
                if (p[0].equals("wars")) {
                    if (p.length > 1) wars.load(p[1]);
                    continue;
                }
                if (p[0].equals("player")) {
                    playerTeams.put(UUID.fromString(p[1]), p[2]);
                    continue;
                }
                String[] h = p[5].split(","), at = p[6].split(",");
                Bot bot = new Bot(p[0], UUID.fromString(p[1]), Bot.Job.valueOf(p[2]), p[3], p[4],
                        new BlockPos(Integer.parseInt(h[0]), Integer.parseInt(h[1]), Integer.parseInt(h[2])),
                        new Vec3(Double.parseDouble(at[0]), Double.parseDouble(at[1]), Double.parseDouble(at[2])));
                bot.team = p[7];
                bot.gear = p[8];
                bot.respawnTimer = Integer.parseInt(p[9]);
                bots.add(bot);
            }
        } catch (IOException | RuntimeException e) {
            CivBots.LOG.warn("Could not load bots", e);
        }
    }
}
