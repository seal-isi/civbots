package civbots;

import civbots.core.Move;
import civbots.core.PathFinder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** The "brain" of one villager-player. */
public final class Bot {
    public enum Job { FIGHTER, GUARD, LUMBERJACK, MINER, FARMER, BUILDER, EXPLORER }
    private enum Task { IDLE, WALK, WORK, CHAT, SLEEP, PLAY, FOLLOW, BUILD, FIGHT, RAID }

    private static final Random RANDOM = new Random();

    public final String name;
    public UUID id;
    public Job job;
    public String team = "none";
    public String gear = "iron";
    public int respawnTimer;
    public final String skin;
    public final String dimension;
    public BlockPos home;
    public Vec3 lastPos;
    public int missingTicks;

    private Task task = Task.IDLE;
    private Task after = Task.IDLE;
    private int timer = 20;
    private double fall;
    private List<PathFinder.Pos> path = new ArrayList<>();
    private BlockPos lookAt;
    private boolean sprint;
    private int stuck;
    private UUID followId;
    private Move playing;
    private int frame;
    private Vec3 origin;
    private float originYaw;
    private int greetCooldown;
    private int buildIndex;
    private UUID targetId;
    private String raidTeam;
    private int raidTimer;
    private int attackCooldown;
    private int eatCooldown;
    private int repath;
    private int lastHurtTime;
    private double pushX;
    private double pushZ;
    private BlockPos buildSite;

    public Bot(String name, UUID id, Job job, String skin, String dimension, BlockPos home, Vec3 pos) {
        this.name = name;
        this.id = id;
        this.job = job;
        this.skin = skin;
        this.dimension = dimension;
        this.home = home;
        this.lastPos = pos;
    }

    public void follow(ServerPlayer player) {
        followId = player.getUUID();
        task = Task.FOLLOW;
        path.clear();
    }

    public void free() {
        followId = null;
        targetId = null;
        raidTeam = null;
        playing = null;
        task = Task.IDLE;
        timer = 10;
        path.clear();
    }

    public boolean fights() {
        return job == Job.FIGHTER || job == Job.GUARD;
    }

    public boolean busyFighting() {
        return task == Task.FIGHT;
    }

    public void attack(LivingEntity target) {
        targetId = target.getUUID();
        task = Task.FIGHT;
        playing = null;
        repath = 0;
        path.clear();
    }

    public void raid(String enemy) {
        free();
        raidTeam = enemy;
        raidTimer = 20 * 180;
        task = Task.RAID;
    }

    /** Called after death, so the new body starts with a clear head. */
    public void reset() {
        free();
        fall = 0;
        pushX = 0;
        pushZ = 0;
        lastHurtTime = 0;
    }

    public void play(LivingEntity body, Move move) {
        playing = move;
        frame = 0;
        origin = body.position();
        originYaw = body.getYRot();
        task = Task.PLAY;
        path.clear();
    }

    public void tick(BotManager manager, ServerLevel level, LivingEntity body) {
        lastPos = body.position();
        if (greetCooldown > 0) greetCooldown--;
        if (attackCooldown > 0) attackCooldown--;
        if (eatCooldown > 0) eatCooldown--;
        if (raidTimer > 0 && --raidTimer == 0) raidTeam = null;
        reactToHits(manager, level, body);
        knockback(body);
        if (fights() && task != Task.FIGHT && task != Task.FOLLOW && level.getGameTime() % 10 == 0) {
            LivingEntity enemy = manager.findEnemy(this, level, body);
            if (enemy != null) attack(enemy);
        }
        if (task != Task.SLEEP && task != Task.PLAY) body.setPose(Pose.STANDING);

        switch (task) {
            case FIGHT -> tickFight(manager, level, body);
            case RAID -> tickRaid(manager, level, body);
            case PLAY -> tickPlay(body);
            case WALK -> tickWalk(level, body);
            case FOLLOW -> tickFollow(level, body);
            case WORK -> tickWork(level, body);
            case BUILD -> tickBuild(manager, level, body);
            case CHAT -> {
                gravity(level, body, 0, 0);
                if (lookAt != null) face(body, Vec3.atCenterOf(lookAt));
                if (--timer <= 0) task = Task.IDLE;
            }
            case SLEEP -> {
                gravity(level, body, 0, 0);
                body.setPose(Pose.SLEEPING);
                if (!level.isDarkOutside()) {
                    task = Task.IDLE;
                    timer = RANDOM.nextInt(60);
                }
            }
            case IDLE -> {
                gravity(level, body, 0, 0);
                if (greet(manager, level, body)) return;
                if (RANDOM.nextInt(40) == 0) turn(body, body.getYRot() + RANDOM.nextInt(121) - 60, RANDOM.nextInt(31) - 10);
                if (--timer <= 0) decide(manager, level, body);
            }
        }
    }

    /** Picks the next thing to do, a bit like a player on a survival server would. */
    private void decide(BotManager manager, ServerLevel level, LivingEntity body) {
        timer = 30 + RANDOM.nextInt(80);
        after = Task.IDLE;
        if (raidTeam != null) {
            task = Task.RAID;
            return;
        }
        sprint = RANDOM.nextInt(4) == 0;
        if (level.isDarkOutside() && !fights()) {
            if (body.blockPosition().closerThan(home, 6)) task = Task.SLEEP;
            else walkTo(level, body, near(home, 4), Task.IDLE);
            return;
        }
        int roll = RANDOM.nextInt(100);
        if (roll < 20) {
            Bot friend = manager.randomNeighbour(this, 24);
            if (friend != null) {
                walkTo(level, body, near(BlockPos.containing(friend.lastPos), 2), Task.CHAT);
                lookAt = BlockPos.containing(friend.lastPos).above();
                if (manager.chat) manager.say(this, Chatter.toFriend(friend.name));
                return;
            }
        }
        if (roll < 30) {
            manager.playRandom(this, body);
            return;
        }
        if (roll < 65) {
            if (job == Job.BUILDER && manager.building) {
                if (buildSite == null) buildSite = near(home, 14);
                walkTo(level, body, buildSite.offset(-1, 0, -1), Task.BUILD);
                return;
            }
            BlockPos target = findWork(level, body.blockPosition());
            if (target != null) {
                walkTo(level, body, target, Task.WORK);
                lookAt = target;
                if (manager.chat && RANDOM.nextInt(3) == 0) manager.say(this, Chatter.work(job));
                return;
            }
        }
        int range = job == Job.EXPLORER || job == Job.FIGHTER ? 28 : job == Job.GUARD ? 10 : 12;
        walkTo(level, body, near(home, range), Task.IDLE);
        if (manager.chat && RANDOM.nextInt(12) == 0) manager.say(this, Chatter.idle());
    }

    private void reactToHits(BotManager manager, ServerLevel level, LivingEntity body) {
        boolean newHit = body.hurtTime > lastHurtTime;
        lastHurtTime = body.hurtTime;
        LivingEntity attacker = body.getLastHurtByMob();
        if (!newHit || attacker == null || attacker == body) return;
        double dx = body.getX() - attacker.getX(), dz = body.getZ() - attacker.getZ();
        double d = Math.max(0.1, Math.hypot(dx, dz));
        pushX = dx / d * 0.35;
        pushZ = dz / d * 0.35;
        if (body.onGround()) fall = 0.3;
        if (!manager.mayHurt(this, attacker)) return;
        manager.callForHelp(this, level, attacker);
        if (fights()) {
            if (task != Task.FIGHT) attack(attacker);
        } else {
            sprint = true;
            walkTo(level, body, body.blockPosition().offset((int) (dx / d * 14), 0, (int) (dz / d * 14)), Task.IDLE);
            if (manager.chat && RANDOM.nextInt(3) == 0) manager.say(this, Chatter.scared());
        }
    }

    private void knockback(LivingEntity body) {
        if (Math.abs(pushX) + Math.abs(pushZ) < 0.02) return;
        body.move(MoverType.SELF, new Vec3(pushX, 0, pushZ));
        pushX *= 0.6;
        pushZ *= 0.6;
    }

    /** Sword fighting: chase, circle, jump for critical hits, and eat when low. */
    private void tickFight(BotManager manager, ServerLevel level, LivingEntity body) {
        Entity found = targetId == null ? null : level.getEntity(targetId);
        if (!(found instanceof LivingEntity target) || target.isDeadOrDying() || target.distanceToSqr(body) > 32 * 32
                || !manager.mayHurt(this, target)) {
            targetId = null;
            path.clear();
            task = raidTeam != null ? Task.RAID : Task.IDLE;
            timer = 20;
            gravity(level, body, 0, 0);
            return;
        }
        if (body.getHealth() < 8 && eatCooldown == 0) {
            eatCooldown = 20 * 30;
            body.setHealth(Math.min(body.getMaxHealth(), body.getHealth() + 8));
            body.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
            if (manager.chat) manager.say(this, Chatter.heal());
        }
        double dx = target.getX() - body.getX(), dz = target.getZ() - body.getZ();
        double flat = Math.max(0.01, Math.hypot(dx, dz));
        if (flat > 3 || Math.abs(target.getY() - body.getY()) > 2) {
            if (--repath <= 0 || path.isEmpty()) {
                repath = 15;
                path = findPath(level, body, target.blockPosition());
                stuck = 0;
            }
            if (path.isEmpty()) gravity(level, body, 0, 0);
            else followPath(level, body, 0.28);
            return;
        }
        path.clear();
        // circle around the target, changing direction now and then
        double side = (level.getGameTime() / 17 + name.hashCode()) % 2 == 0 ? 0.13 : -0.13;
        double forward = flat > 2.4 ? 0.15 : flat < 1.6 ? -0.15 : 0;
        double mx = dx / flat * forward - dz / flat * side;
        double mz = dz / flat * forward + dx / flat * side;
        BlockPos next = BlockPos.containing(body.getX() + mx * 4, body.getY(), body.getZ() + mz * 4);
        PathFinder.Grid g = grid(level);
        if (!g.canStand(next.getX(), next.getY(), next.getZ()) && !g.canStand(next.getX(), next.getY() - 1, next.getZ())) {
            mx = 0;
            mz = 0;
        }
        if (body.onGround() && RANDOM.nextInt(25) == 0) fall = 0.42;
        gravity(level, body, mx, mz);
        face(body, target.getEyePosition());
        if (attackCooldown == 0 && flat <= 3 && body.hasLineOfSight(target)) {
            attackCooldown = 12 + RANDOM.nextInt(8);
            body.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
            float damage = manager.damageFor(this);
            if (!body.onGround() && fall < 0) damage *= 1.5f;
            manager.run(level, "damage " + target.getStringUUID() + " " + damage + " minecraft:mob_attack by " + body.getStringUUID());
        }
    }

    private void tickRaid(BotManager manager, ServerLevel level, LivingEntity body) {
        if (raidTeam == null) {
            task = Task.IDLE;
            return;
        }
        BlockPos goal = manager.teamHome(raidTeam, dimension);
        if (goal == null) {
            raidTeam = null;
            task = Task.IDLE;
            return;
        }
        if (body.blockPosition().closerThan(goal, 8)) goal = near(goal, 6);
        sprint = true;
        walkTo(level, body, goal, Task.RAID);
        if (path.isEmpty()) {
            // no way forward right now, so try again in a second instead of every tick
            task = Task.IDLE;
            timer = 20;
            gravity(level, body, 0, 0);
        }
    }

    private boolean greet(BotManager manager, ServerLevel level, LivingEntity body) {
        if (greetCooldown > 0) return false;
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator() && player.distanceToSqr(body) < 25) {
                greetCooldown = 20 * 90;
                face(body, player.getEyePosition());
                if (manager.chat) manager.say(this, Chatter.hello(player.getName().getString()));
                manager.playNamed(this, body, RANDOM.nextBoolean() ? "wave" : "sneakhello");
                return true;
            }
        }
        return false;
    }

    private BlockPos near(BlockPos centre, int range) {
        return centre.offset(RANDOM.nextInt(range * 2 + 1) - range, 0, RANDOM.nextInt(range * 2 + 1) - range);
    }

    private BlockPos findWork(ServerLevel level, BlockPos from) {
        for (int i = 0; i < 250; i++) {
            BlockPos p = from.offset(RANDOM.nextInt(21) - 10, RANDOM.nextInt(5) - 2, RANDOM.nextInt(21) - 10);
            if (!level.isLoaded(p)) continue;
            BlockState state = level.getBlockState(p);
            boolean match = switch (job) {
                case LUMBERJACK -> state.is(BlockTags.LOGS);
                case MINER -> state.is(BlockTags.BASE_STONE_OVERWORLD);
                case FARMER -> state.is(BlockTags.CROPS);
                default -> false;
            };
            if (match) return p;
        }
        return null;
    }

    private void walkTo(ServerLevel level, LivingEntity body, BlockPos goal, Task then) {
        path = findPath(level, body, goal);
        after = then;
        stuck = 0;
        if (path.isEmpty()) arrive();
        else task = Task.WALK;
    }

    private List<PathFinder.Pos> findPath(ServerLevel level, LivingEntity body, BlockPos goal) {
        BlockPos b = body.blockPosition();
        PathFinder.Pos start = new PathFinder.Pos(b.getX(), b.getY(), b.getZ());
        return new ArrayList<>(PathFinder.find(grid(level), start, new PathFinder.Pos(goal.getX(), goal.getY(), goal.getZ()), 900));
    }

    private void arrive() {
        task = after;
        timer = 60 + RANDOM.nextInt(80);
        buildIndex = 0;
    }

    private void tickWalk(ServerLevel level, LivingEntity body) {
        if (path.isEmpty()) {
            arrive();
            return;
        }
        followPath(level, body, sprint ? 0.28 : 0.215);
    }

    private void followPath(ServerLevel level, LivingEntity body, double speed) {
        PathFinder.Pos next = path.get(0);
        double dx = next.x() + 0.5 - body.getX();
        double dz = next.z() + 0.5 - body.getZ();
        double flat = Math.hypot(dx, dz);
        if (flat < 0.35 && Math.abs(next.y() - body.getY()) < 1.2) {
            path.remove(0);
            stuck = 0;
            gravity(level, body, 0, 0);
            return;
        }
        double s = Math.min(speed, flat);
        if (next.y() > body.getY() + 0.5 && body.onGround()) fall = 0.42;
        if (flat > 0.01) {
            turn(body, (float) Math.toDegrees(Math.atan2(-dx, dz)), 5);
            gravity(level, body, dx / flat * s, dz / flat * s);
        } else {
            gravity(level, body, 0, 0);
        }
        if (++stuck > 60) {
            path.clear();
            after = Task.IDLE;
        }
    }

    private void tickFollow(ServerLevel level, LivingEntity body) {
        ServerPlayer player = null;
        for (ServerPlayer p : level.players()) if (p.getUUID().equals(followId)) player = p;
        if (player == null || player.distanceToSqr(body) < 9) {
            path.clear();
            gravity(level, body, 0, 0);
            if (player != null) face(body, player.getEyePosition());
            return;
        }
        if (--timer <= 0 || path.isEmpty()) {
            walkTo(level, body, player.blockPosition(), Task.FOLLOW);
            task = Task.FOLLOW;
            timer = 20;
        }
        if (path.isEmpty()) gravity(level, body, 0, 0);
        else followPath(level, body, 0.28);
    }

    private void tickWork(ServerLevel level, LivingEntity body) {
        gravity(level, body, 0, 0);
        if (lookAt == null || !body.blockPosition().closerThan(lookAt, 4.5)) {
            task = Task.IDLE;
            return;
        }
        face(body, Vec3.atCenterOf(lookAt));
        if (timer % 6 == 0) body.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
        if (--timer <= 0) task = Task.IDLE;
    }

    /** Builds a little 5x5 hut, one block every few ticks. Only fills empty space. */
    private void tickBuild(BotManager manager, ServerLevel level, LivingEntity body) {
        gravity(level, body, 0, 0);
        if (!manager.building || buildSite == null || !body.blockPosition().closerThan(buildSite, 8)) {
            task = Task.IDLE;
            return;
        }
        if (--timer > 0 && timer % 5 != 0) return;
        List<BlockPos> plan = new ArrayList<>();
        for (int y = 0; y <= 3; y++) {
            for (int x = 0; x < 5; x++) {
                for (int z = 0; z < 5; z++) {
                    boolean wall = x == 0 || x == 4 || z == 0 || z == 4;
                    boolean door = x == 2 && z == 0 && y < 2;
                    if (y == 3 || (wall && !door)) plan.add(buildSite.offset(x, y, z));
                }
            }
        }
        if (buildIndex >= plan.size()) {
            buildSite = null;
            task = Task.IDLE;
            if (manager.chat) manager.say(this, "finished my house!");
            return;
        }
        BlockPos p = plan.get(buildIndex++);
        face(body, Vec3.atCenterOf(p));
        body.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
        if (level.isLoaded(p) && level.getBlockState(p).isAir()) {
            manager.run(level, "setblock " + p.getX() + " " + p.getY() + " " + p.getZ() + " minecraft:oak_planks keep");
        }
        timer = 5;
    }

    private void tickPlay(LivingEntity body) {
        if (playing == null || frame >= playing.frames.size()) {
            body.setPose(Pose.STANDING);
            turn(body, originYaw, 0);
            free();
            return;
        }
        Move.Frame f = playing.frames.get(frame++);
        double rad = Math.toRadians(originYaw);
        double x = origin.x - Math.sin(rad) * f.forward() - Math.cos(rad) * f.right();
        double z = origin.z + Math.cos(rad) * f.forward() - Math.sin(rad) * f.right();
        // move() keeps the bot from going through walls
        body.move(MoverType.SELF, new Vec3(x - body.getX(), origin.y + f.up() - body.getY(), z - body.getZ()));
        turn(body, originYaw + f.yaw(), f.pitch());
        body.setPose(f.sneak() ? Pose.CROUCHING : Pose.STANDING);
        if (f.swing()) body.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
        fall = 0;
    }

    /** Walks by (dx, dz) with the same gravity and jump height as a player. */
    private void gravity(ServerLevel level, LivingEntity body, double dx, double dz) {
        if (body.isInWater()) fall = 0.08;
        else if (body.onGround() && body.horizontalCollision && (dx != 0 || dz != 0)) fall = 0.42;
        body.move(MoverType.SELF, new Vec3(dx, fall == 0 ? -0.08 : fall, dz));
        if (body.onGround() && fall <= 0) fall = 0;
        else fall = Math.max(-1.5, (fall - 0.08) * 0.98);
    }

    private static void turn(LivingEntity body, float yaw, float pitch) {
        body.setYRot(yaw);
        body.setYHeadRot(yaw);
        body.setYBodyRot(yaw);
        body.setXRot(pitch);
    }

    private static void face(LivingEntity body, Vec3 point) {
        Vec3 d = point.subtract(body.getEyePosition());
        turn(body, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
    }

    private static PathFinder.Grid grid(ServerLevel level) {
        return new PathFinder.Grid() {
            public boolean isOpen(int x, int y, int z) {
                BlockPos p = new BlockPos(x, y, z);
                if (!level.isLoaded(p)) return false;
                BlockState s = level.getBlockState(p);
                return s.getCollisionShape(level, p).isEmpty() && !s.getFluidState().is(FluidTags.LAVA);
            }

            public boolean canStand(int x, int y, int z) {
                if (!isOpen(x, y, z) || !isOpen(x, y + 1, z)) return false;
                BlockPos below = new BlockPos(x, y - 1, z);
                if (!level.isLoaded(below)) return false;
                BlockState s = level.getBlockState(below);
                return !s.getFluidState().is(FluidTags.LAVA) && (!s.getCollisionShape(level, below).isEmpty() || !s.getFluidState().isEmpty());
            }
        };
    }
}
