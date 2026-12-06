package civbots.client;

import civbots.CivBots;
import civbots.core.Move;
import civbots.core.Moves;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.util.List;

/** The menu opened with the B key: four tabs, big buttons, no typing needed. */
public final class BotMenuScreen extends Screen {
    private static final String[] TABS = {"Spawn", "Control", "War", "Moves"};
    private static final String[] TYPES = {"random", "fighter", "guard", "lumberjack", "miner", "farmer", "builder", "explorer"};
    private static final String[] TEAMS = {"none", "red", "blue", "green"};
    private static final ChatFormatting[] COLOURS = {ChatFormatting.WHITE, ChatFormatting.RED, ChatFormatting.BLUE, ChatFormatting.GREEN};
    private static final String[] GEAR = {"none", "iron", "diamond", "netherite"};
    private static final int PER_PAGE = 6;
    private static final int W = 300;

    private static int tab = 0;
    private static int count = 5;
    private static int type = 1;
    private static int team = 1;
    private static int enemy = 2;
    private static int gear = 2;
    private static String name = "mymove";
    private static String selected = "wave";
    private static int page;
    // what the settings were last time this menu changed them
    private static boolean chat = true, build = false, pvp = false, drama = true, respawn = true;
    private String status = "";
    private EditBox countBox;

    public BotMenuScreen() {
        super(Component.literal("Civ Bots"));
    }

    @Override
    protected void init() {
        int left = this.width / 2 - W / 2;
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            Component label = Component.literal(TABS[i]);
            if (i == tab) label = label.copy().withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD);
            button(left + i * 76, 18, 72, label, () -> { tab = index; rebuildWidgets(); });
        }
        int y = 50;
        switch (tab) {
            case 0 -> spawnTab(left, y);
            case 1 -> controlTab(left, y);
            case 2 -> warTab(left, y);
            default -> movesTab(left, y);
        }
    }

    // ---- tab 1: spawning ----
    private void spawnTab(int left, int y) {
        button(left, y + 12, 30, "-", () -> { count = Math.max(1, readCount() - 1); rebuildWidgets(); });
        countBox = new EditBox(this.font, left + 34, y + 12, 50, 20, Component.literal("How many"));
        countBox.setMaxLength(2);
        countBox.setValue(String.valueOf(count));
        countBox.setResponder(v -> { if (v.matches("[0-9]{1,2}")) count = Integer.parseInt(v); });
        addRenderableWidget(countBox);
        button(left + 88, y + 12, 30, "+", () -> { count = Math.min(60, readCount() + 1); rebuildWidgets(); });
        for (int n : new int[]{5, 10, 20}) {
            button(left + 124 + (n == 5 ? 0 : n == 10 ? 56 : 112), y + 12, 52, n + "", () -> { count = n; rebuildWidgets(); });
        }
        for (int i = 0; i < TYPES.length; i++) {
            int index = i;
            String label = i == type ? "> " + TYPES[i] + " <" : TYPES[i];
            button(left + (i % 4) * 76, y + 54 + (i / 4) * 24, 72, i == type ? Component.literal(label).withStyle(ChatFormatting.YELLOW) : Component.literal(label), () -> { type = index; rebuildWidgets(); });
        }
        for (int i = 0; i < TEAMS.length; i++) {
            int index = i;
            String label = i == team ? "> " + TEAMS[i] + " <" : TEAMS[i];
            button(left + i * 76, y + 120, 72, Component.literal(label).withStyle(COLOURS[i]), () -> { team = index; rebuildWidgets(); });
        }
        button(left, y + 152, W - 4, Component.literal("SPAWN BOTS").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), () ->
                command("bots spawn " + readCount() + " " + TYPES[type] + " " + TEAMS[team]));
    }

    private int readCount() {
        if (countBox != null && countBox.getValue().matches("[0-9]{1,2}")) count = Integer.parseInt(countBox.getValue());
        count = Math.max(1, Math.min(60, count));
        return count;
    }

    // ---- tab 2: day-to-day control ----
    private void controlTab(int left, int y) {
        button(left, y, 148, "Follow me", () -> command("bots follow"));
        button(left + 152, y, 148, "Go live their lives", () -> command("bots free"));
        button(left, y + 24, 148, "Village here", () -> command("bots home"));
        button(left + 152, y + 24, 148, "List bots", () -> command("bots list"));
        toggle(left, y + 56, "Chat", chat, on -> { chat = on; command("bots chat " + (on ? "on" : "off")); });
        toggle(left + 152, y + 56, "Building", build, on -> { build = on; command("bots build " + (on ? "on" : "off")); });
        toggle(left, y + 80, "Respawn", respawn, on -> { respawn = on; command("bots respawn " + (on ? "on" : "off")); });
        toggle(left + 152, y + 80, "Random drama", drama, on -> { drama = on; command("bots drama " + (on ? "on" : "off")); });
        button(left, y + 120, W - 4, Component.literal("Remove all bots").withStyle(ChatFormatting.RED), () -> command("bots removeall"));
    }

    // ---- tab 3: teams and war ----
    private void warTab(int left, int y) {
        button(left, y, 148, Component.literal("My team: " + TEAMS[team]).withStyle(COLOURS[team]), () -> { team = (team + 1) % TEAMS.length; rebuildWidgets(); });
        button(left + 152, y, 148, Component.literal("Enemy: " + TEAMS[enemy]).withStyle(COLOURS[enemy]), () -> { enemy = (enemy + 1) % TEAMS.length; rebuildWidgets(); });
        button(left, y + 28, 98, Component.literal("Declare war").withStyle(ChatFormatting.GOLD), () -> command("bots war " + TEAMS[team] + " " + TEAMS[enemy]));
        button(left + 101, y + 28, 98, Component.literal("RAID!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), () -> command("bots raid " + TEAMS[team] + " " + TEAMS[enemy]));
        button(left + 202, y + 28, 98, Component.literal("Peace").withStyle(ChatFormatting.AQUA), () -> command("bots peace"));
        button(left, y + 60, 148, "I join my team", () -> command("bots join " + TEAMS[team]));
        button(left + 152, y + 60, 148, "My team lives here", () -> command("bots home " + TEAMS[team]));
        toggle(left, y + 92, "PvP vs me", pvp, on -> { pvp = on; command("bots pvp " + (on ? "on" : "off")); });
        button(left + 152, y + 92, 148, "Gear: " + GEAR[gear], () -> { gear = (gear + 1) % GEAR.length; rebuildWidgets(); });
        button(left, y + 124, 148, "Give everyone gear", () -> command("bots gear all " + GEAR[gear]));
        button(left + 152, y + 124, 148, "Everyone becomes: " + TYPES[Math.max(1, type)], () -> command("bots type all " + TYPES[Math.max(1, type)]));
    }

    // ---- tab 4: movements ----
    private void movesTab(int left, int y) {
        List<String> moves = Moves.names(CivBots.moveFolder());
        int pages = Math.max(1, (moves.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.floorMod(page, pages);
        for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < moves.size(); i++) {
            String move = moves.get(page * PER_PAGE + i);
            Component label = Component.literal(move.equals(selected) ? "> " + move + " <" : move);
            if (move.equals(selected)) label = label.copy().withStyle(ChatFormatting.YELLOW);
            button(left + (i % 3) * 100, y + (i / 3) * 24, 96, label, () -> { selected = move; rebuildWidgets(); });
        }
        button(left, y + 52, 40, "<", () -> { page--; rebuildWidgets(); });
        button(left + 44, y + 52, 212, Component.literal("PLAY '" + selected + "'").withStyle(ChatFormatting.GREEN), () -> command("bots play " + selected));
        button(left + 260, y + 52, 40, ">", () -> { page++; rebuildWidgets(); });
        EditBox nameBox = new EditBox(this.font, left, y + 84, 148, 20, Component.literal("Move name"));
        nameBox.setMaxLength(24);
        nameBox.setValue(name);
        nameBox.setResponder(v -> name = v);
        addRenderableWidget(nameBox);
        button(left + 152, y + 84, 72, Component.literal("Record").withStyle(ChatFormatting.RED), () -> {
            if (!Moves.validName(name) || Moves.BUILT_IN.contains(name)) status = "Use a new name: a-z, 0-9, _ or -";
            else { command("bots record " + name); onClose(); }
        });
        button(left + 228, y + 84, 72, "Stop+save", () -> command("bots stoprecord"));
        button(left, y + 112, 148, "Export (copy code)", this::exportMove);
        button(left + 152, y + 112, 148, "Import (paste code)", this::importMove);
    }

    private void exportMove() {
        try {
            Move move = Moves.load(CivBots.moveFolder(), selected);
            if (move == null) { status = "Pick a move first"; return; }
            this.minecraft.keyboardHandler.setClipboard(move.export());
            status = "Copied '" + selected + "' to the clipboard";
        } catch (IOException | IllegalArgumentException e) {
            status = "Export failed";
        }
    }

    private void importMove() {
        try {
            Moves.save(CivBots.moveFolder(), name, Move.parse(this.minecraft.keyboardHandler.getClipboard()));
            selected = name;
            status = "Imported as '" + name + "'";
            rebuildWidgets();
        } catch (IOException | IllegalArgumentException e) {
            status = e.getMessage();
        }
    }

    // ---- helpers ----
    private void command(String command) {
        if (this.minecraft.player != null) {
            this.minecraft.player.connection.sendCommand(command);
            status = "Sent: /" + command;
        }
    }

    private void toggle(int x, int y, String label, boolean on, java.util.function.Consumer<Boolean> action) {
        Component text = Component.literal(label + ": " + (on ? "ON" : "OFF")).withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY);
        button(x, y, 148, text, () -> { action.accept(!on); rebuildWidgets(); });
    }

    /** The label may be plain text or a styled Component. */
    private void button(int x, int y, int w, Object label, Runnable action) {
        Component text = label instanceof Component c ? c : Component.literal(String.valueOf(label));
        addRenderableWidget(Button.builder(text, b -> action.run()).bounds(x, y, w, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        int left = this.width / 2 - W / 2;
        graphics.text(this.font, "Civ Bots", left, 6, 0xFFFFFFFF, true);
        String[] hints = {"How many bots, what kind, which team:", "", "Pick your team and an enemy team:", "Pick a move, then press play:"};
        if (!hints[tab].isEmpty()) graphics.text(this.font, hints[tab], left, 40, 0xFFAAAAAA, true);
        if (tab == 0) {
            graphics.text(this.font, "Type", left, 90, 0xFFAAAAAA, true);
            graphics.text(this.font, "Team", left, 156, 0xFFAAAAAA, true);
        }
        graphics.text(this.font, status == null ? "" : status, left, this.height - 16, 0xFFFFFF55, true);
    }

    /** The world must keep running while the menu is open. */
    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
