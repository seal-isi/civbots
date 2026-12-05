package civbots.core;

import java.util.*;

/** Which teams are fighting each other. */
public final class Wars {
    public static final List<String> TEAMS = List.of("none", "red", "blue", "green");
    private final Set<String> pairs = new TreeSet<>();

    private static String key(String a, String b) {
        return a.compareTo(b) < 0 ? a + "+" + b : b + "+" + a;
    }

    public static boolean isTeam(String t) {
        return TEAMS.contains(t) && !t.equals("none");
    }

    public boolean declare(String a, String b) {
        return isTeam(a) && isTeam(b) && !a.equals(b) && pairs.add(key(a, b));
    }

    public boolean atWar(String a, String b) {
        return pairs.contains(key(a, b));
    }

    public void peace() {
        pairs.clear();
    }

    public String save() {
        return String.join(",", pairs);
    }

    public void load(String text) {
        pairs.clear();
        for (String p : text.split(",")) {
            String[] t = p.split("\\+");
            if (t.length == 2) declare(t[0], t[1]);
        }
    }

    public String describe() {
        return pairs.isEmpty() ? "no wars" : "at war: " + save().replace("+", " vs ").replace(",", ", ");
    }
}
