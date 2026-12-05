import civbots.core.*;
import java.nio.file.*;
import java.util.*;

public class CoreTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); System.out.println("ok  " + what); }
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("moves");
        for (String n : Moves.BUILT_IN) {
            Move m = Moves.load(dir, n);
            Move back = Move.parse(m.export());
            check(back.frames.size() == m.frames.size(), "export/import " + n);
        }
        Moves.save(dir, "mine", Moves.load(dir, "dance"));
        check(Moves.names(dir).contains("mine") && Moves.load(dir, "mine") != null, "save and list own move");
        check(Moves.load(dir, "../etc") == null, "bad name refused");
        try { Move.parse("hello"); check(false, "junk refused"); } catch (IllegalArgumentException e) { check(true, "junk refused"); }
        Wars w = new Wars();
        check(w.declare("red", "blue") && w.atWar("blue", "red"), "war works both ways");
        check(!w.declare("red", "red") && !w.declare("none", "red"), "invalid wars refused");
        Wars copy = new Wars();
        copy.load(w.save());
        check(copy.atWar("red", "blue") && !copy.atWar("red", "green"), "wars survive saving");
        // flat floor at y=0, a wall at x=3 with a gap at z=5
        PathFinder.Grid g = new PathFinder.Grid() {
            public boolean isOpen(int x, int y, int z) { return y >= 1 && !(x == 3 && z != 5 && y <= 3); }
            public boolean canStand(int x, int y, int z) { return isOpen(x, y, z) && isOpen(x, y + 1, z) && !isOpen(x, y - 1, z); }
        };
        List<PathFinder.Pos> p = PathFinder.find(g, new PathFinder.Pos(0, 1, 0), new PathFinder.Pos(6, 1, 0), 2000);
        check(p.get(p.size() - 1).equals(new PathFinder.Pos(6, 1, 0)), "path reaches goal");
        check(p.contains(new PathFinder.Pos(3, 1, 5)), "path goes through the gap");
    }
}
