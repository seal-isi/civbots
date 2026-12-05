package civbots.client;

import civbots.CivBots;
import civbots.core.Move;
import civbots.core.Moves;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.util.List;

/** The menu opened with the B key. */
public final class BotMenuScreen extends Screen {
    private static final int PER_PAGE = 8;
    private static String count = "5";
    private static String name = "mymove";
    private static String selected = "wave";
    private static int page;
    private static final String[] TYPES = {"random", "fighter", "guard", "lumberjack", "miner", "farmer", "builder", "explorer"};
    private static final String[] TEAMS = {"none", "red", "blue", "green"};
    private static final String[] GEAR = {"none", "iron", "diamond", "netherite"};
    private static int type = 1;
    private static int team = 1;
    private static int enemy = 2;
    private static int gear = 1;
    private static boolean smpPage = true;
    private String status = "";

    public BotMenuScreen() {
        super(Component.literal("Civ Bots"));
    }

    @Override
    protected void init() {
        int left = this.width / 2 - 155, right = this.width / 2 + 5;
        button(this.width / 2 + 75, 4, 80, smpPage ? "Moves >" : "SMP >", () -> {
            smpPage = !smpPage;
            rebuildWidgets();
        });
        if (smpPage) {
            smp(left, right);
            return;
        }

        button(left, 24, 150, "Follow me", () -> command("bots follow"));
        button(left, 48, 150, "Live freely", () -> command("bots free"));
        button(left, 72, 150, "Village here", () -> command("bots home"));
        button(left, 96, 150, "Remove all bots", () -> command("bots removeall"));
        button(left, 120, 73, "Chat on", () -> command("bots chat on"));
        button(left + 77, 120, 73, "Chat off", () -> command("bots chat off"));

        EditBox nameBox = field(left, 148, 150, name, "Move name");
        nameBox.setResponder(v -> name = v);
        button(left, 172, 73, "Record", () -> {
            if (!Moves.validName(name)) {
                status = "Name: a-z, 0-9, _ or -";
                return;
            }
            command("bots record " + name);
            onClose();
        });
        button(left + 77, 172, 73, "Stop + save", () -> command("bots stoprecord"));
        button(left, 196, 73, "Export", this::exportMove);
        button(left + 77, 196, 73, "Import", this::importMove);

        List<String> moves = Moves.names(CivBots.moveFolder());
        int pages = (moves.size() + PER_PAGE - 1) / PER_PAGE;
        page = Math.floorMod(page, pages);
        for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < moves.size(); i++) {
            String move = moves.get(page * PER_PAGE + i);
            button(right, 24 + i * 20, 150, (move.equals(selected) ? "> " + move + " <" : move), () -> {
                selected = move;
                rebuildWidgets();
            });
        }
        button(right, 186, 30, "<", () -> { page--; rebuildWidgets(); });
        button(right + 35, 186, 80, "Play", () -> command("bots play " + selected));
        button(right + 120, 186, 30, ">", () -> { page++; rebuildWidgets(); });
    }

    /** Spawning, types, teams and wars. */
    private void smp(int left, int right) {
        EditBox countBox = field(left, 28, 40, count, "How many");
        countBox.setResponder(v -> count = v);
        button(left + 45, 28, 105, "Spawn bots", () -> {
            if (!count.matches("[0-9]{1,2}")) status = "Type a number from 1 to 60";
            else command("bots spawn " + count + " " + TYPES[type] + " " + TEAMS[team]);
        });
        button(left, 52, 150, "Type: " + TYPES[type], () -> { type = (type + 1) % TYPES.length; rebuildWidgets(); });
        button(left, 76, 150, "Team: " + TEAMS[team], () -> { team = (team + 1) % TEAMS.length; rebuildWidgets(); });
        button(left, 100, 150, "Gear: " + GEAR[gear], () -> { gear = (gear + 1) % GEAR.length; rebuildWidgets(); });
        button(left, 124, 150, "Give gear to all", () -> command("bots gear all " + GEAR[gear]));
        button(left, 148, 150, "Make all this type", () -> {
            if (type == 0) status = "Pick a type first";
            else command("bots type all " + TYPES[type]);
        });
        button(left, 172, 150, "I join this team", () -> command("bots join " + TEAMS[team]));
        button(left, 196, 150, "Team lives here", () -> command("bots home " + TEAMS[team]));

        button(right, 28, 150, "Enemy: " + TEAMS[enemy], () -> { enemy = (enemy + 1) % TEAMS.length; rebuildWidgets(); });
        button(right, 52, 73, "War", () -> command("bots war " + TEAMS[team] + " " + TEAMS[enemy]));
        button(right + 77, 52, 73, "Raid", () -> command("bots raid " + TEAMS[team] + " " + TEAMS[enemy]));
        button(right, 76, 150, "Peace", () -> command("bots peace"));
        toggle(right, 100, "PvP", "pvp");
        toggle(right, 124, "Drama", "drama");
        toggle(right, 148, "Respawn", "respawn");
        toggle(right, 172, "Building", "build");
        button(right, 196, 150, "List bots", () -> command("bots list"));
    }

    private void toggle(int x, int y, String label, String command) {
        button(x, y, 73, label + " on", () -> command("bots " + command + " on"));
        button(x + 77, y, 73, label + " off", () -> command("bots " + command + " off"));
    }

    /** Copies the selected move to the clipboard so it can be sent to a friend. */
    private void exportMove() {
        try {
            Move move = Moves.load(CivBots.moveFolder(), selected);
            if (move == null) {
                status = "Pick a move first";
                return;
            }
            this.minecraft.keyboardHandler.setClipboard(move.export());
            status = "Copied '" + selected + "'";
        } catch (IOException | IllegalArgumentException e) {
            status = "Export failed";
        }
    }

    /** Reads a move code from the clipboard and saves it under the typed name. */
    private void importMove() {
        try {
            Moves.save(CivBots.moveFolder(), name, Move.parse(this.minecraft.keyboardHandler.getClipboard()));
            selected = name;
            status = "Imported '" + name + "'";
            rebuildWidgets();
        } catch (IOException | IllegalArgumentException e) {
            status = e.getMessage();
        }
    }

    private void command(String command) {
        if (this.minecraft.player != null) {
            this.minecraft.player.connection.sendCommand(command);
            status = "Sent /" + command;
        }
    }

    private void button(int x, int y, int w, String label, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(x, y, w, 18).build());
    }

    private EditBox field(int x, int y, int w, String value, String label) {
        EditBox box = new EditBox(this.font, x, y, w, 18, Component.literal(label));
        box.setMaxLength(24);
        box.setValue(value);
        return addRenderableWidget(box);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.text(this.font, "Civ Bots", this.width / 2 - 155, 10, 0xFFFFFFFF, true);
        graphics.text(this.font, smpPage ? "Teams and war" : "Movements", this.width / 2 - 90, 10, 0xFFFFFFFF, true);
        graphics.text(this.font, status == null ? "" : status, this.width / 2 - 155, 220, 0xFFFFFF55, true);
    }

    /** The world must keep running while the menu is open. */
    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
