package civbots.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** A movement: one frame per game tick (20 per second), relative to where it started. */
public final class Move {
    /** forward/right/up are blocks from the start; yaw is relative to the starting direction. */
    public record Frame(double forward, double right, double up, float yaw, float pitch, boolean sneak, boolean swing) {}

    public static final int MAX_FRAMES = 20 * 120;
    private static final int MAX_TEXT = 1_000_000;
    private static final String PREFIX = "CIVMOVE1:";

    public final List<Frame> frames;

    public Move(List<Frame> frames) {
        if (frames.isEmpty() || frames.size() > MAX_FRAMES) throw new IllegalArgumentException("A move needs 1 to " + MAX_FRAMES + " frames");
        this.frames = List.copyOf(frames);
    }

    /** Turns the movement into a one-line code that can be copied and pasted. */
    public String export() {
        StringBuilder text = new StringBuilder();
        for (Frame f : frames) {
            text.append(String.format(Locale.ROOT, "%.3f %.3f %.3f %.1f %.1f %d %d\n",
                    f.forward(), f.right(), f.up(), f.yaw(), f.pitch(), f.sneak() ? 1 : 0, f.swing() ? 1 : 0));
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (GZIPOutputStream zip = new GZIPOutputStream(bytes)) {
                zip.write(text.toString().getBytes(StandardCharsets.UTF_8));
            }
            return PREFIX + Base64.getEncoder().encodeToString(bytes.toByteArray());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Reads a code made by export(). Throws IllegalArgumentException if it is not valid. */
    public static Move parse(String code) {
        String c = code.strip();
        if (!c.startsWith(PREFIX) || c.length() > MAX_TEXT) throw new IllegalArgumentException("Not a Civ Bots move code");
        byte[] packed = Base64.getDecoder().decode(c.substring(PREFIX.length()));
        String text;
        try (GZIPInputStream zip = new GZIPInputStream(new ByteArrayInputStream(packed))) {
            byte[] raw = zip.readNBytes(MAX_TEXT + 1);
            if (raw.length > MAX_TEXT) throw new IllegalArgumentException("Move is too big");
            text = new String(raw, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalArgumentException("Move code is damaged");
        }
        List<Frame> list = new ArrayList<>();
        for (String line : text.split("\n")) {
            if (line.isBlank()) continue;
            String[] p = line.trim().split(" ");
            if (p.length != 7) throw new IllegalArgumentException("Move code is damaged");
            list.add(new Frame(number(p[0]), number(p[1]), number(p[2]), (float) number(p[3]), (float) number(p[4]), p[5].equals("1"), p[6].equals("1")));
        }
        return new Move(list);
    }

    private static double number(String s) {
        double d = Double.parseDouble(s);
        if (!Double.isFinite(d) || Math.abs(d) > 10000) throw new IllegalArgumentException("Bad number in move");
        return d;
    }
}
