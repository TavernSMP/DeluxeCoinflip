package net.zithium.deluxecoinflip.screen;

import com.tavernmc.menus.api.Screen;
import com.tavernmc.menus.api.ScreenTexts;
import com.tavernmc.menus.api.Screens;
import net.zithium.deluxecoinflip.DeluxeCoinflipPlugin;
import net.zithium.deluxecoinflip.config.ConfigType;
import net.zithium.deluxecoinflip.economy.provider.EconomyProvider;
import net.zithium.deluxecoinflip.game.CoinflipActions;
import net.zithium.deluxecoinflip.game.CoinflipGame;
import net.zithium.deluxecoinflip.storage.PlayerData;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** The coinflip menu drawn by TavernMenus. Money only moves through {@link CoinflipActions}, like in the chest menu. */
public final class CoinflipScreens {

    private static final String[] STEPS = {"", "K", "M", "B", "T"};

    private final DeluxeCoinflipPlugin plugin;
    private final Screens screens = new Screens();
    private ScreenTexts texts;

    public CoinflipScreens(DeluxeCoinflipPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        texts = ScreenTexts.load(plugin, "menus/screens.yml");
    }

    /** Whether TavernMenus can draw now. */
    public boolean ready() {
        return Screens.ready();
    }

    public void open(Player player) {
        show(player, null, 0);
    }

    private void show(Player player, String picked, int wanted) {
        List<CoinflipGame> games = plugin.getGameManager().getCoinflipGames().values().stream()
            .filter(game -> game.getOfflinePlayer() != null && game.getOfflinePlayer().getName() != null
                && plugin.getEconomyManager().getEconomyProvider(game.getProvider()) != null)
            .sorted(Comparator.comparingLong(CoinflipGame::getAmount).reversed().thenComparing(CoinflipGame::getPlayerUUID)).toList();
        int pages = Math.max(1, (games.size() + CoinflipDrawing.PER_PAGE - 1) / CoinflipDrawing.PER_PAGE), page = Math.clamp(wanted, 0, pages - 1);
        List<CoinflipGame> shown = games.subList(page * CoinflipDrawing.PER_PAGE, Math.min(games.size(), (page + 1) * CoinflipDrawing.PER_PAGE));
        CoinflipGame open = shown.stream().filter(game -> id(game).equals(picked)).findFirst().orElse(shown.isEmpty() ? null : shown.get(0));

        FileConfiguration config = config();
        double rate = config.getBoolean("settings.tax.enabled") ? config.getDouble("settings.tax.rate") : 0;
        List<CoinflipDrawing.Flip> flips = new ArrayList<>();
        for (CoinflipGame game : shown) {
            long prize = game.getAmount() * 2, tax = (long) (rate * prize / 100.0);
            flips.add(new CoinflipDrawing.Flip(id(game), game.getOfflinePlayer().getName(), money(game.getAmount()), money(prize - tax),
                game.getPlayerUUID().equals(player.getUniqueId())));
        }

        EconomyProvider provider = open == null ? plugin.getCoinflipActions().defaultProvider() : plugin.getEconomyManager().getEconomyProvider(open.getProvider());
        double balance = provider == null ? 0 : provider.getBalance(player);
        String refusal = open != null && balance < open.getAmount() ? texts.text("refuse-funds", money((long) Math.ceil(open.getAmount() - balance))) : null;
        screens.show(player, CoinflipDrawing.draw(texts, new CoinflipDrawing.Model(flips, open == null ? null : id(open), games.size(), page, pages, stats(player),
                money((long) balance), rate > 0 ? NumberFormat.getNumberInstance(Locale.US).format(rate) + "%" : null, refusal, blocked(player), itemsInstalled()),
            new CoinflipDrawing.Clicks(
                who -> screens.leave(who, texts.text("back-command")),
                (who, id) -> show(who, id, page),
                (who, id) -> play(who, id, shown, page),
                who -> {
                    plugin.getCoinflipActions().cancel(who);
                    show(who, null, page);
                },
                who -> askBet(who, null, ""),
                this::askItems,
                who -> show(who, picked, page),
                (who, next) -> show(who, null, next))));
    }

    private void play(Player player, String id, List<CoinflipGame> shown, int page) {
        CoinflipGame seen = shown.stream().filter(game -> id(game).equals(id)).findFirst().orElse(null);
        if (seen == null || plugin.getCoinflipActions().join(player, seen.getPlayerUUID(), seen.getAmount(), () -> screens.close(player))
            != CoinflipActions.Joined.STARTED) {
            show(player, null, page);
        }
    }

    // ── A new one ──

    /** Why the player cannot open a coinflip now, or null. */
    private String blocked(Player player) {
        if (plugin.getGameManager().getCoinflipGames().containsKey(player.getUniqueId())) {
            return texts.text("refuse-own");
        }

        EconomyProvider provider = plugin.getCoinflipActions().defaultProvider();
        long least = config().getLong("settings.minimum-bet");
        return provider == null || provider.getBalance(player) < least ? texts.text("refuse-least", money(least)) : null;
    }

    private void askBet(Player player, String wrong, String typed) {
        EconomyProvider provider = plugin.getCoinflipActions().defaultProvider();
        if (provider == null) {
            open(player);
            return;
        }

        long least = config().getLong("settings.minimum-bet"), most = config().getLong("settings.maximum-bet");
        double balance = provider.getBalance(player);
        List<String> lines = new ArrayList<>(texts.lines("forms.bet.lines", money(least), money(most), money((long) balance)));
        if (wrong != null) {
            lines.add("<#FF7A6B>" + wrong);
        }

        screens.ask(player, texts.text("forms.bet.title"), lines, texts.text("forms.bet.label"), typed, 16, 1, texts.text("forms.bet.send"), texts.text("forms.cancel"),
            answer -> {
                long amount = amount(answer);
                String reason = amount < 0 ? texts.text("forms.wrong", Screen.typed(answer)) : amount < least ? texts.text("forms.too-little", money(least))
                    : amount > most ? texts.text("forms.too-much", money(most)) : amount > balance ? texts.text("forms.no-funds", money(amount)) : null;
                if (reason != null) {
                    askBet(player, reason, answer);
                    return;
                }

                boolean opened = plugin.getCoinflipActions().create(player, amount, provider);
                if (opened) show(player, player.getUniqueId().toString(), 0);
                else open(player);
            }, () -> open(player));
    }

    /** "25,000", "$25000", "25k" and "1.5m" as a number, or -1. */
    static long amount(String typed) {
        String text = typed.trim().toLowerCase(Locale.ROOT).replaceAll("[$,_\\s]", "");
        if (!text.matches("[0-9]{1,15}(\\.[0-9]{1,3})?[kmb]?")) {
            return -1;
        }

        char last = text.charAt(text.length() - 1);
        long times = last == 'k' ? 1_000L : last == 'm' ? 1_000_000L : last == 'b' ? 1_000_000_000L : 1L;
        java.math.BigDecimal number = new java.math.BigDecimal(times == 1L ? text : text.substring(0, text.length() - 1)).multiply(java.math.BigDecimal.valueOf(times));
        return number.compareTo(java.math.BigDecimal.valueOf(Long.MAX_VALUE / 4)) > 0 ? Long.MAX_VALUE / 4 : number.longValue();
    }

    // ── Items (TavernItemCoinflip) ──

    private static boolean itemsInstalled() {
        return Bukkit.getPluginManager().isPluginEnabled("TavernItemCoinflip");
    }

    private void askItems(Player player) {
        screens.ask(player, texts.text("forms.items.title"), texts.lines("forms.items.lines"), texts.text("forms.items.label"), "", 17, 1,
            texts.text("forms.items.send"), texts.text("forms.cancel"), name -> {
                if (name.matches("\\.?[A-Za-z0-9_]{1,16}")) {
                    screens.close(player);
                    player.performCommand(texts.text("items-command", name));
                } else {
                    open(player);
                }
            }, () -> open(player));
    }

    // ── Numbers ──

    private List<CoinflipDrawing.Stat> stats(Player player) {
        PlayerData data = plugin.getStorageManager().getPlayer(player.getUniqueId()).orElse(new PlayerData(player.getUniqueId()));
        int games = data.getTotalGames();
        // The stored profit is every pot won, the player's own bets included
        long profit = data.getProfit() - data.getTotalGambled();
        return List.of(
            new CoinflipDrawing.Stat(texts.text("stats.wins"), String.valueOf(data.getWins()), Screen.WHITE),
            new CoinflipDrawing.Stat(texts.text("stats.losses"), String.valueOf(data.getLosses()), Screen.WHITE),
            new CoinflipDrawing.Stat(texts.text("stats.rate"), games == 0 ? "0%" : Math.round(data.getWins() * 100.0 / games) + "%", Screen.WHITE),
            new CoinflipDrawing.Stat(texts.text("stats.profit"), shortMoney(profit), profit > 0 ? Screen.GREEN : profit < 0 ? "#FF7A6B" : Screen.WHITE),
            new CoinflipDrawing.Stat(texts.text("stats.bet"), shortMoney(data.getTotalGambled()), Screen.WHITE));
    }

    private String money(long amount) {
        return texts.text("money", NumberFormat.getNumberInstance(Locale.US).format(amount));
    }

    /** "$1.25M" */
    private String shortMoney(long amount) {
        double left = Math.abs((double) amount);
        int step = 0;
        while (left >= 1000 && step < STEPS.length - 1) {
            left /= 1000;
            step++;
        }

        NumberFormat format = NumberFormat.getNumberInstance(Locale.US);
        format.setMaximumFractionDigits(left >= 100 ? 0 : left >= 10 ? 1 : 2);
        format.setRoundingMode(java.math.RoundingMode.DOWN);
        return texts.text(amount < 0 ? "loss" : "money", format.format(left) + STEPS[step]);
    }

    private FileConfiguration config() {
        return plugin.getConfigHandler(ConfigType.CONFIG).getConfig();
    }

    private static String id(CoinflipGame game) {
        UUID uuid = game.getPlayerUUID();
        return uuid.toString();
    }
}
