package net.zithium.deluxecoinflip.game;

import net.zithium.deluxecoinflip.DeluxeCoinflipPlugin;
import net.zithium.deluxecoinflip.api.events.CoinflipCreatedEvent;
import net.zithium.deluxecoinflip.config.ConfigType;
import net.zithium.deluxecoinflip.config.Messages;
import net.zithium.deluxecoinflip.economy.EconomyManager;
import net.zithium.deluxecoinflip.economy.provider.EconomyProvider;
import net.zithium.deluxecoinflip.hook.EcoTrackerHook;
import net.zithium.deluxecoinflip.hook.TableCoinflipHook;
import net.zithium.deluxecoinflip.utility.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * What a player can do with the open coinflips: start one, take it back, play against one. The command, the chest menu and
 * the drawn menu all go through here, so the money moves the same way everywhere.
 */
public final class CoinflipActions {

    public enum Joined { STARTED, GONE, OWN, NO_FUNDS, CAPPED }

    private final DeluxeCoinflipPlugin plugin;

    public CoinflipActions(DeluxeCoinflipPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Plays against an open coinflip. The caller closes its menu on {@link Joined#STARTED}: the flip opens its own.
     *
     * @param amount      the bet the player saw: a coinflip that was taken back and opened again for more money is gone
     * @param beforeStart closes the menu the click came from, after the money is taken and before the flip opens
     */
    public Joined join(Player player, UUID creator, long amount, Runnable beforeStart) {
        GameManager games = plugin.getGameManager();
        CoinflipGame game = games.getCoinflipGames().get(creator);
        OfflinePlayer opponent = game == null || game.getAmount() != amount ? null : game.getOfflinePlayer();
        if (opponent == null) {
            Messages.ERROR_GAME_UNAVAILABLE.send(player);
            return Joined.GONE;
        }

        if (player.getUniqueId().equals(creator)) {
            Messages.ERROR_COINFLIP_SELF.send(player);
            return Joined.OWN;
        }

        EconomyProvider provider = plugin.getEconomyManager().getEconomyProvider(game.getProvider());
        if (provider.getBalance(player) < game.getAmount()) {
            Messages.INSUFFICIENT_FUNDS.send(player);
            return Joined.NO_FUNDS;
        }

        if (!TableCoinflipHook.checkMoneyStake(player, game.getAmount())) {
            return Joined.CAPPED;
        }

        if (!provider.withdraw(player, game.getAmount(), EcoTrackerHook.STAKE)) {
            Messages.INSUFFICIENT_FUNDS.send(player);
            return Joined.NO_FUNDS;
        }

        games.removeCoinflipGame(creator);
        beforeStart.run();
        TableCoinflipHook.recordMoneyStake(player.getUniqueId(), game.getAmount());
        TableCoinflipHook.recordMoneyStake(creator, game.getAmount());
        plugin.getInventoryManager().getCoinflipGUI().startGame(player, opponent, game);
        return Joined.STARTED;
    }

    /** Opens a coinflip for an amount. Says in chat why it did not, and answers whether it did. */
    public boolean create(Player player, long amount, EconomyProvider provider) {
        FileConfiguration config = plugin.getConfigHandler(ConfigType.CONFIG).getConfig();
        GameManager games = plugin.getGameManager();
        if (games.getCoinflipGames().containsKey(player.getUniqueId())) {
            Messages.GAME_ACTIVE.send(player);
            return false;
        }

        if (amount > config.getLong("settings.maximum-bet")) {
            Messages.CREATE_MAXIMUM_AMOUNT.send(player, "{MAX_BET}", TextUtil.numberFormat(config.getLong("settings.maximum-bet")));
            return false;
        }

        if (amount < config.getLong("settings.minimum-bet")) {
            Messages.CREATE_MINIMUM_AMOUNT.send(player, "{MIN_BET}", TextUtil.numberFormat(config.getLong("settings.minimum-bet")));
            return false;
        }

        if (amount > provider.getBalance(player)) {
            Messages.INSUFFICIENT_FUNDS.send(player);
            return false;
        }

        if (!TableCoinflipHook.checkMoneyStake(player, amount)) {
            return false;
        }

        CoinflipGame game = new CoinflipGame(player.getUniqueId(), provider.getIdentifier().toUpperCase(), amount);
        CoinflipCreatedEvent event = new CoinflipCreatedEvent(player, game);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            return false;
        }

        if (!provider.withdraw(player, amount, EcoTrackerHook.STAKE)) {
            Messages.INSUFFICIENT_FUNDS.send(player);
            return false;
        }

        games.addCoinflipGame(player.getUniqueId(), game);
        if (config.getBoolean("settings.broadcast-coinflip-creation")) {
            Messages.COINFLIP_CREATED_BROADCAST.broadcast("{PLAYER}", player.getName(), "{CURRENCY}", provider.getDisplayName(), "{AMOUNT}", TextUtil.numberFormat(amount));
        }

        Messages.CREATED_GAME.send(player, "{CURRENCY}", provider.getDisplayName(), "{AMOUNT}", TextUtil.numberFormat(amount));
        return true;
    }

    /** Takes the player's own open coinflip back and returns the bet. */
    public boolean cancel(Player player) {
        UUID uuid = player.getUniqueId();
        CoinflipGame game = plugin.getGameManager().getCoinflipGames().get(uuid);
        if (game == null) {
            Messages.GAME_NOT_FOUND.send(player);
            return false;
        }

        plugin.getPayoutManager().pay(player, game.getAmount(), game.getProvider(), EcoTrackerHook.REFUND);
        plugin.getGameManager().removeCoinflipGame(uuid);
        Messages.DELETED_GAME.send(player);
        return true;
    }

    /** The currency a coinflip uses when the player names none, or null. */
    public EconomyProvider defaultProvider() {
        EconomyManager economy = plugin.getEconomyManager();
        if (economy.getEconomyProviders().size() == 1) {
            return economy.getEconomyProviders().values().iterator().next();
        }

        String name = plugin.getConfigHandler(ConfigType.CONFIG).getConfig().getString("settings.providers.default_provider");
        return name == null || name.isEmpty() ? null : economy.getEconomyProviders().get(name);
    }
}
