package net.zithium.deluxecoinflip.screen;

import com.tavernmc.menus.api.Screen;
import com.tavernmc.menus.api.ScreenTexts;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Draws the open coinflips in the Tavern menu style. It knows nothing of the server, so a test can draw the same picture. */
public final class CoinflipDrawing {

    /** One open coinflip, its money already written out ("$25,000"). */
    public record Flip(String id, String player, String bet, String prize, boolean own) {
    }

    /** A line of the player's own numbers. */
    public record Stat(String name, String value, String color) {
    }

    /**
     * @param picked  the id of the open one, or null for the first
     * @param refusal why the player cannot play against the open one, or null
     * @param blocked why the player cannot start one now, or null
     * @param items   whether coinflips for items can be started from here
     */
    public record Model(List<Flip> flips, String picked, int total, int page, int pages, List<Stat> stats, String balance, String tax, String refusal,
                        String blocked, boolean items) {
    }

    public record Clicks(Consumer<Player> back, BiConsumer<Player, String> pick, BiConsumer<Player, String> play, Consumer<Player> takeBack,
                         Consumer<Player> create, Consumer<Player> items, Consumer<Player> refresh, BiConsumer<Player, Integer> page) {
    }

    public static final int PER_PAGE = 7;
    private static final int X = 112, W = 346, CARD = 317, CARD_W = 137;

    private CoinflipDrawing() {
    }

    public static Screen draw(ScreenTexts t, Model m, Clicks clicks) {
        Screen s = new Screen("taverncoinflip", t.text("title"), clicks.back(), t.lines("about")).playerPanel().sideList();
        s.text(14, 93, t.text("yours"), Screen.GRAY);
        int y = 106;
        for (Stat stat : m.stats()) {
            s.text(14, y, stat.name(), Screen.SOFT).right(14, y, 87, stat.value(), stat.color());
            y += 13;
        }

        s.box("list", X, Screen.TOP, W, Screen.INNER_HEIGHT);
        s.text(X + 8, 34, t.text("open"), Screen.WHITE);
        s.right(X + 8, 34, CARD - X - 16, m.total() == 1 ? t.text("count-one") : t.text("count", m.total()), Screen.GRAY);
        s.line(X + 4, 45, CARD - X - 8);
        Flip picked = m.flips().stream().filter(flip -> flip.id().equals(m.picked())).findFirst().orElse(m.flips().isEmpty() ? null : m.flips().get(0));
        for (int i = 0; i < m.flips().size() && i < PER_PAGE; i++) {
            Flip flip = m.flips().get(i);
            boolean on = flip == picked;
            int top = 50 + i * 25, width = CARD - X - 8;
            s.area(on ? "row-active" : "row", X + 4, top, width, 23, on ? List.of() : Screen.tip(flip.player(), List.of(t.text("bets", flip.bet())), t.text("view")),
                on ? null : player -> clicks.pick().accept(player, flip.id()));
            s.head(X + 7, top + 2, flip.player()).text(X + 31, top + 9, flip.player(), on ? Screen.ORANGE : Screen.WHITE);
            s.right(X + 100, top + 9, width - 102, flip.bet(), Screen.YELLOW);
        }
        s.box("detail", CARD, 31, CARD_W, 192);
        if (picked == null) {
            y = 113;
            for (String line : Screen.wrap(t.text("empty"), CARD - X - 28, 3)) {
                s.center(X, y, CARD - X, line, Screen.GRAY);
                y += 9;
            }
        } else {
            details(s, t, m, picked, clicks);
        }

        String create = t.text("create");
        if (m.blocked() == null) {
            s.accent(8, Screen.BAR, 99, create, Screen.tip(create, t.lines("create-lines"), null), clicks.create());
        } else {
            s.denied(8, Screen.BAR, 99, create, m.blocked());
        }
        s.button(m.items() ? 311 : 374, Screen.BAR, m.items() ? 65 : 85, t.text("refresh"), Screen.tip(t.text("refresh"), t.lines("refresh-lines"), null), clicks.refresh());
        if (m.items()) {
            s.button(380, Screen.BAR, 79, t.text("items"), Screen.tip(t.text("items"), t.lines("items-lines"), null), clicks.items());
        }
        return s.pages(m.page() + 1, m.pages(), (player, next) -> clicks.page().accept(player, next - 1));
    }

    private static void details(Screen s, ScreenTexts t, Model m, Flip flip, Clicks clicks) {
        s.head(CARD + 8, 39, flip.player());
        s.text(CARD + 33, 46, flip.own() ? t.text("own") : flip.player(), Screen.YELLOW);
        s.line(CARD + 6, 65, CARD_W - 12);
        int y = 73;
        String[][] facts = {{"bet", flip.bet()}, {"tax", m.tax()}, {"prize", flip.prize()}, {"balance", m.balance()}};
        for (String[] fact : facts) {
            if (fact[1] == null) continue;
            s.text(CARD + 8, y, t.text(fact[0]), Screen.GRAY).right(CARD + 8, y, CARD_W - 16, fact[1], fact[0].equals("prize") ? Screen.GREEN : Screen.WHITE);
            y += 13;
        }
        y += 5;
        for (String line : Screen.wrap(t.text(flip.own() ? "own-note" : "note"), CARD_W - 16, 3)) {
            s.text(CARD + 8, y, line, Screen.SOFT);
            y += 9;
        }
        if (flip.own()) {
            s.button(CARD + 6, 203, CARD_W - 12, t.text("take-back"), Screen.tip(t.text("take-back"), t.lines("take-back-lines"), null), clicks.takeBack());
        } else if (m.refusal() != null) {
            s.denied(CARD + 6, 203, CARD_W - 12, t.text("play"), m.refusal());
        } else {
            s.accent(CARD + 6, 203, CARD_W - 12, t.text("play-for", flip.bet()), Screen.tip(t.text("play"), t.lines("play-lines"), null),
                player -> clicks.play().accept(player, flip.id()));
        }
    }
}
