package civbots.core;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/** Ready-made animations plus the player's own saved ones. */
public final class Moves {
    public static final List<String> BUILT_IN = List.of("wave", "nod", "no", "sneakhello", "jump", "spin", "dance", "look", "punch", "bow", "strafe", "parkour");
    private static final String EXT = ".civmove";

    private Moves() {}

    public static boolean validName(String name) {
        return name.matches("[a-z0-9_-]{1,24}");
    }

    private interface Maker { Move.Frame at(int tick); }

    private static Move make(int ticks, Maker m) {
        List<Move.Frame> list = new ArrayList<>();
        for (int t = 0; t < ticks; t++) list.add(m.at(t));
        return new Move(list);
    }

    private static Move.Frame f(double fw, double right, double up, double yaw, double pitch, boolean sneak, boolean swing) {
        return new Move.Frame(fw, right, up, (float) yaw, (float) pitch, sneak, swing);
    }

    /** Height of a normal jump, t ticks after take-off. */
    static double jumpHeight(int t) {
        double y = 0, v = 0.42;
        for (int i = 0; i < t; i++) {
            y += v;
            v = (v - 0.08) * 0.98;
            if (y <= 0) return 0;
        }
        return y;
    }

    private static Move builtIn(String name) {
        return switch (name) {
            case "wave" -> make(48, t -> f(0, 0, 0, 0, -10, false, t % 8 == 0));
            case "nod" -> make(40, t -> f(0, 0, 0, 0, 25 * Math.sin(t * Math.PI / 5), false, false));
            case "no" -> make(40, t -> f(0, 0, 0, 35 * Math.sin(t * Math.PI / 5), 0, false, false));
            case "sneakhello" -> make(36, t -> f(0, 0, 0, 0, 0, (t / 4) % 2 == 0 && t < 32, false));
            case "jump" -> make(48, t -> f(0, 0, jumpHeight(t % 16), 0, -20, false, t % 16 == 4));
            case "spin" -> make(41, t -> f(0, 0, 0, t * 18, 0, false, false));
            case "dance" -> make(96, t -> f(0, Math.sin(t * Math.PI / 12), jumpHeight(t % 24), t < 48 ? 30 * Math.sin(t * Math.PI / 6) : (t - 47) * 7.5, 0, (t / 6) % 2 == 1, t % 12 == 0));
            case "look" -> make(80, t -> f(0, 0, 0, 80 * Math.sin(t * Math.PI / 40), 15 * Math.sin(t * Math.PI / 20), false, false));
            case "punch" -> make(40, t -> f(0, 0, 0, 0, 0, false, t % 6 == 0));
            case "bow" -> make(30, t -> f(0, 0, 0, 0, t < 25 ? Math.min(60, t * 8) : 0, t > 3 && t < 25, false));
            case "strafe" -> make(61, t -> f(0, 1.5 * Math.sin(t * Math.PI / 15), 0, 0, 0, false, t % 7 == 0));
            // sprint-jumping forward
            case "parkour" -> make(49, t -> f(t * 0.28, 0, jumpHeight(t % 12), 0, 0, false, false));
            default -> null;
        };
    }

    /** Returns null when there is no move with this name. */
    public static Move load(Path folder, String name) throws IOException {
        Move made = builtIn(name);
        if (made != null) return made;
        if (!validName(name)) return null;
        Path file = folder.resolve(name + EXT);
        if (!Files.isRegularFile(file) || Files.size(file) > 1_000_000) return null;
        return Move.parse(Files.readString(file));
    }

    public static void save(Path folder, String name, Move move) throws IOException {
        if (!validName(name) || BUILT_IN.contains(name)) throw new IOException("Use a new name: a-z, 0-9, _ or -");
        Files.createDirectories(folder);
        Files.writeString(folder.resolve(name + EXT), move.export());
    }

    public static List<String> names(Path folder) {
        List<String> all = new ArrayList<>(BUILT_IN);
        if (Files.isDirectory(folder)) {
            try (Stream<Path> files = Files.list(folder)) {
                files.map(p -> p.getFileName().toString())
                        .filter(n -> n.endsWith(EXT))
                        .map(n -> n.substring(0, n.length() - EXT.length()))
                        .filter(n -> validName(n) && !BUILT_IN.contains(n))
                        .sorted().forEach(all::add);
            } catch (IOException ignored) {
                // the ready-made moves still work
            }
        }
        return all;
    }
}
