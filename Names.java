package civbots.core;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** The list of Minecraft usernames the bots borrow their name and skin from. */
public final class Names {
    private static final String DEFAULT = """
            # One Minecraft username per line. Bots take the name and the skin of these accounts.
            # Add your friends here (ask them first!). Lines starting with # are ignored.
            Notch
            jeb_
            Dinnerbone
            Grumm
            Searge
            """;

    private Names() {}

    public static boolean valid(String name) {
        return name.matches("[A-Za-z0-9_]{3,16}");
    }

    public static List<String> load(Path folder) {
        List<String> names = new ArrayList<>();
        try {
            Path file = folder.resolve("players.txt");
            if (!Files.exists(file)) {
                Files.createDirectories(folder);
                Files.writeString(file, DEFAULT);
            }
            for (String line : Files.readAllLines(file)) {
                String n = line.strip();
                if (!n.startsWith("#") && valid(n) && !names.contains(n)) names.add(n);
            }
        } catch (IOException ignored) {
            // the bots just get made-up names
        }
        return names;
    }
}
