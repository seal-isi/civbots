package civbots;

import civbots.core.Moves;
import civbots.core.Wars;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.LivingEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

public final class CivBots implements ModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("civbots");
    private static BotManager manager;

    private static final List<String> TYPES = List.of("fighter", "guard", "lumberjack", "miner", "farmer", "builder", "explorer");
    private static final List<String> TYPES_OR_RANDOM = List.of("random", "fighter", "guard", "lumberjack", "miner", "farmer", "builder", "explorer");
    private static final List<String> GEAR = List.of("none", "iron", "diamond", "netherite");

    public static Path moveFolder() {
        return FabricLoader.getInstance().getConfigDir().resolve("civbots").resolve("moves");
    }

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> manager = new BotManager(server));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            if (manager != null) manager.save();
            manager = null;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (manager != null) manager.tick();
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> dispatcher.register(commands()));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> commands() {
        return Commands.literal("bots")
                .requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                .then(Commands.literal("spawn")
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, BotManager.MAX_BOTS))
                                .executes(c -> spawn(c, "random", "none"))
                                .then(word("type", TYPES_OR_RANDOM)
                                        .executes(c -> spawn(c, text(c, "type"), "none"))
                                        .then(word("team", Wars.TEAMS)
                                                .executes(c -> spawn(c, text(c, "type"), text(c, "team")))))))
                .then(Commands.literal("type").then(word("who", List.of("all")).then(word("type", TYPES).executes(c -> {
                    Bot.Job job = job(text(c, "type"));
                    return job == null ? fail(c, "Types: " + String.join(", ", TYPES)) : change(c, b -> b.job = job);
                }))))
                .then(Commands.literal("team").then(word("who", List.of("all")).then(word("team", Wars.TEAMS).executes(c -> {
                    String team = text(c, "team");
                    return !Wars.TEAMS.contains(team) ? fail(c, "Teams: " + String.join(", ", Wars.TEAMS)) : change(c, b -> b.team = team);
                }))))
                .then(Commands.literal("gear").then(word("who", List.of("all")).then(word("gear", GEAR).executes(c -> {
                    String gear = text(c, "gear");
                    return !GEAR.contains(gear) ? fail(c, "Gear: " + String.join(", ", GEAR)) : change(c, b -> b.gear = gear);
                }))))
                .then(Commands.literal("join").then(word("team", Wars.TEAMS).executes(c -> {
                    String team = text(c, "team");
                    if (!Wars.TEAMS.contains(team)) return fail(c, "Teams: " + String.join(", ", Wars.TEAMS));
                    manager.joinTeam(c.getSource().getPlayerOrException(), team);
                    return reply(c, "You joined team " + team);
                })))
                .then(Commands.literal("war").then(word("first", Wars.TEAMS).then(word("second", Wars.TEAMS).executes(c -> {
                    if (!manager.wars.declare(text(c, "first"), text(c, "second"))) return fail(c, "Pick two different teams that are not at war yet");
                    manager.announce("[SMP] War: " + text(c, "first") + " vs " + text(c, "second"));
                    manager.save();
                    return 1;
                }))))
                .then(Commands.literal("raid").then(word("attackers", Wars.TEAMS).then(word("defenders", Wars.TEAMS).executes(c -> {
                    int n = manager.raid(text(c, "attackers"), text(c, "defenders"));
                    return n == 0 ? fail(c, "Both teams need bots, and the attackers need fighters or guards") : reply(c, n + " bots are on the way");
                }))))
                .then(Commands.literal("peace").executes(c -> {
                    manager.wars.peace();
                    manager.bots.forEach(Bot::free);
                    manager.save();
                    return reply(c, "Peace!");
                }))
                .then(toggle("pvp", on -> manager.pvp = on))
                .then(toggle("drama", on -> manager.drama = on))
                .then(toggle("respawn", on -> manager.respawn = on))
                .then(Commands.literal("removeall").executes(c -> reply(c, "Removed " + manager.removeAll() + " bots")))
                .then(Commands.literal("remove")
                        .then(Commands.argument("bot", StringArgumentType.word()).executes(c -> {
                            Bot bot = manager.byName(StringArgumentType.getString(c, "bot"));
                            if (bot == null) return fail(c, "No bot with that name");
                            manager.remove(bot);
                            return reply(c, "Removed " + bot.name);
                        })))
                .then(Commands.literal("list").executes(c -> {
                    StringBuilder text = new StringBuilder("Bots (" + manager.wars.describe() + "):");
                    for (Bot b : manager.bots) {
                        text.append("\n ").append(b.name).append(": ").append(b.job.name().toLowerCase(Locale.ROOT))
                                .append(", team ").append(b.team).append(", ").append(b.gear);
                    }
                    return reply(c, text.toString());
                }))
                .then(Commands.literal("follow").executes(c -> {
                    ServerPlayer player = c.getSource().getPlayerOrException();
                    forEach(c, b -> b.follow(player));
                    return reply(c, "The bots are following you");
                }))
                .then(Commands.literal("free").executes(c -> {
                    forEach(c, Bot::free);
                    return reply(c, "The bots went back to their lives");
                }))
                .then(Commands.literal("home")
                        .executes(c -> home(c, null))
                        .then(word("team", Wars.TEAMS).executes(c -> home(c, text(c, "team")))))
                .then(Commands.literal("play")
                        .then(Commands.argument("move", StringArgumentType.word())
                                .executes(c -> play(c, null))
                                .then(Commands.argument("bot", StringArgumentType.word())
                                        .executes(c -> play(c, StringArgumentType.getString(c, "bot"))))))
                .then(Commands.literal("moves").executes(c -> reply(c, "Moves: " + String.join(", ", Moves.names(moveFolder())))))
                .then(Commands.literal("record")
                        .then(Commands.argument("name", StringArgumentType.word()).executes(c -> {
                            String name = StringArgumentType.getString(c, "name");
                            if (!Moves.validName(name) || Moves.BUILT_IN.contains(name)) return fail(c, "Use a new name: a-z, 0-9, _ or -");
                            manager.startRecording(c.getSource().getPlayerOrException(), name);
                            return reply(c, "Recording '" + name + "'. Move around, then use /bots stoprecord");
                        })))
                .then(Commands.literal("stoprecord").executes(c -> {
                    ServerPlayer player = c.getSource().getPlayerOrException();
                    try {
                        String name = manager.stopRecording(player.getUUID());
                        return name == null ? fail(c, "You were not recording") : reply(c, "Saved move '" + name + "'");
                    } catch (IOException e) {
                        return fail(c, "Could not save: " + e.getMessage());
                    }
                }))
                .then(toggle("chat", on -> manager.chat = on))
                .then(toggle("build", on -> manager.building = on));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> toggle(String name, Consumer<Boolean> setting) {
        return Commands.literal(name)
                .then(Commands.literal("on").executes(c -> { setting.accept(true); manager.save(); return reply(c, name + " on"); }))
                .then(Commands.literal("off").executes(c -> { setting.accept(false); manager.save(); return reply(c, name + " off"); }));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> word(String name, List<String> suggestions) {
        return Commands.argument(name, StringArgumentType.word()).suggests((c, builder) -> {
            suggestions.forEach(builder::suggest);
            return builder.buildFuture();
        });
    }

    private static String text(CommandContext<CommandSourceStack> c, String name) {
        return StringArgumentType.getString(c, name).toLowerCase(Locale.ROOT);
    }

    private static Bot.Job job(String name) {
        for (Bot.Job j : Bot.Job.values()) if (j.name().equalsIgnoreCase(name)) return j;
        return null;
    }

    private static int spawn(CommandContext<CommandSourceStack> c, String type, String team) {
        Bot.Job job = job(type);
        if (job == null && !type.equals("random")) return fail(c, "Types: " + String.join(", ", TYPES_OR_RANDOM));
        if (!Wars.TEAMS.contains(team)) return fail(c, "Teams: " + String.join(", ", Wars.TEAMS));
        int n = manager.spawn(c.getSource().getLevel(), c.getSource().getPosition(), IntegerArgumentType.getInteger(c, "count"), job, team);
        return reply(c, "Spawned " + n + " bots (" + manager.bots.size() + "/" + BotManager.MAX_BOTS + ")");
    }

    /** Changes one bot or all of them, then gives them a new body so the change shows. */
    private static int change(CommandContext<CommandSourceStack> c, Consumer<Bot> action) {
        String who = StringArgumentType.getString(c, "who");
        int n = 0;
        for (Bot b : manager.bots) {
            if (!who.equalsIgnoreCase("all") && !b.name.equalsIgnoreCase(who)) continue;
            action.accept(b);
            manager.refresh(b);
            n++;
        }
        manager.save();
        return n == 0 ? fail(c, "No bot found") : reply(c, "Changed " + n + " bots");
    }

    private static int home(CommandContext<CommandSourceStack> c, String team) {
        BlockPos here = BlockPos.containing(c.getSource().getPosition());
        forEach(c, b -> {
            if (team == null || b.team.equals(team)) b.home = here;
        });
        manager.save();
        return reply(c, team == null ? "The village is now here" : "Team " + team + " now lives here");
    }

    private static int play(CommandContext<CommandSourceStack> c, String only) throws CommandSyntaxException {
        String move = StringArgumentType.getString(c, "move");
        int n = 0;
        for (Bot b : manager.bots) {
            LivingEntity body = manager.body(b);
            if (body == null || (only != null && !b.name.equalsIgnoreCase(only))) continue;
            if (!manager.playNamed(b, body, move)) return fail(c, "No working move called " + move);
            n++;
        }
        return n == 0 ? fail(c, "No bot found") : reply(c, n + " bots play " + move);
    }

    private static void forEach(CommandContext<CommandSourceStack> c, Consumer<Bot> action) {
        String dimension = BotManager.dimensionOf(c.getSource().getLevel());
        for (Bot b : manager.bots) if (b.dimension.equals(dimension)) action.accept(b);
    }

    private static int reply(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static int fail(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendFailure(Component.literal(text));
        return 0;
    }
}
