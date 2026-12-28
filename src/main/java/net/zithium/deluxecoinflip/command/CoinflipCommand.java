/*
 * DeluxeCoinflip Plugin
 * Copyright (c) Zithium Studios. All rights reserved.
 */

package net.zithium.deluxecoinflip.command;

import co.aikar.commands.BaseCommand;
import co.aikar.commands.annotation.*;
import net.zithium.deluxecoinflip.DeluxeCoinflipPlugin;
import net.zithium.deluxecoinflip.api.events.CoinflipCreatedEvent;
import net.zithium.deluxecoinflip.config.ConfigType;
import net.zithium.deluxecoinflip.config.Messages;
import net.zithium.deluxecoinflip.economy.EconomyManager;
import net.zithium.deluxecoinflip.economy.provider.EconomyProvider;
import net.zithium.deluxecoinflip.game.CoinflipGame;
import net.zithium.deluxecoinflip.game.GameManager;
import net.zithium.deluxecoinflip.hook.EcoTrackerHook;
import net.zithium.deluxecoinflip.hook.TableCoinflipHook;
import net.zithium.deluxecoinflip.utility.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@CommandAlias("coinflip|cf")
@Description("Main command for using DeluxeCoinflip")
public class CoinflipCommand extends BaseCommand {

    private final DeluxeCoinflipPlugin plugin;
    private final EconomyManager economyManager;
    private final GameManager gameManager;

    public CoinflipCommand(final DeluxeCoinflipPlugin plugin) {
        this.plugin = plugin;
        this.economyManager = plugin.getEconomyManager();
        this.gameManager = plugin.getGameManager();
    }

    @Default
    @CommandCompletion("@players")
    public void defaultCommand(final CommandSender sender, @Optional final String target) {
        if (target != null) {
            // /cf <online player> starts an item coinflip table challenge (TavernItemCoinflip).
            // Anything else, or TavernItemCoinflip missing, answers exactly as before.
            Player online = target.indexOf(' ') >= 0 ? null : Bukkit.getPlayerExact(target);
            if (online != null && sender instanceof Player player && player.canSee(online)
                    && TableCoinflipHook.available() && TableCoinflipHook.challenge(player, target)) {
                return;
            }
            help(getCurrentCommandIssuer(), new String[]{target});
            return;
        }

        if (!(sender instanceof Player)) {
            sender.sendMessage("Console cannot open the coinflip GUI, use /coinflip help");
            return;
        }

        plugin.getInventoryManager().getGamesGUI().openInventory((Player) sender);
    }

    @Subcommand("reload")
    @CommandPermission("coinflip.reload")
    public void reloadSubCommand(final CommandSender sender) {
        plugin.reload();
        Messages.RELOAD.send(sender);
    }

    @Subcommand("help")
    public void helpSubCommand(final CommandSender sender) {
        Messages.HELP_DEFAULT.send(sender, "{PROVIDERS}", economyManager.getEconomyProviders().values().stream().map(p -> p.getDisplayName().toLowerCase()).collect(Collectors.joining(", ")));
        if (sender.hasPermission("coinflip.admin")) Messages.HELP_ADMIN.send(sender);
    }

    @Subcommand("accept")
    @CommandCompletion("@players")
    public void acceptSubCommand(final CommandSender sender, @Optional final String from) {
        if (!(sender instanceof Player player) || !TableCoinflipHook.available() || !TableCoinflipHook.accept(player, from)) {
            help(getCurrentCommandIssuer(), from == null ? new String[]{"accept"} : new String[]{"accept", from});
        }
    }

    @Subcommand("deny")
    @CommandCompletion("@players")
    public void denySubCommand(final CommandSender sender, @Optional final String from) {
        if (!(sender instanceof Player player) || !TableCoinflipHook.available() || !TableCoinflipHook.deny(player, from)) {
            help(getCurrentCommandIssuer(), from == null ? new String[]{"deny"} : new String[]{"deny", from});
        }
    }

    @Subcommand("delete|remove|cancel")
    public void deleteSubCommand(final CommandSender sender) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("Only players can remove a coinflip game");
            return;
        }

        Player player = (Player) sender;
        UUID uuid = player.getUniqueId();
        if (gameManager.getCoinflipGames().containsKey(uuid)) {
            final CoinflipGame game = gameManager.getCoinflipGames().get(uuid);

            plugin.getPayoutManager().pay(player, game.getAmount(), game.getProvider(), EcoTrackerHook.REFUND);
            gameManager.removeCoinflipGame(uuid);
            Messages.DELETED_GAME.send(player);

        } else {
            Messages.GAME_NOT_FOUND.send(player);
        }
    }

    @Subcommand("create|new")
    //@WrongUsage("&c/coinflip create <amount> [economy]")
    @CommandCompletion("* @providers")
    public void createSubCommand(final Player player, String amountInput, @Optional String currencyProvider) {
        final long amount;
        try {
            amount = Long.parseLong(amountInput.replace(",", ""));
        } catch (Exception ex) {
            Messages.INVALID_AMOUNT.send(player, "{INPUT}", amountInput);
            return;
        }

        if (gameManager.getCoinflipGames().containsKey(player.getUniqueId())) {
            Messages.GAME_ACTIVE.send(player);
            return;
        }

        final FileConfiguration config = plugin.getConfigHandler(ConfigType.CONFIG).getConfig();

        if (amount > config.getLong("settings.maximum-bet")) {
            Messages.CREATE_MAXIMUM_AMOUNT.send(player, "{MAX_BET}", TextUtil.numberFormat(config.getLong("settings.maximum-bet")));
            return;
        }

        if (amount < config.getLong("settings.minimum-bet")) {
            Messages.CREATE_MINIMUM_AMOUNT.send(player, "{MIN_BET}", TextUtil.numberFormat(config.getLong("settings.minimum-bet")));
            return;
        }

        final List<EconomyProvider> providers = new ArrayList<>(economyManager.getEconomyProviders().values());
        if (providers.isEmpty()) {
            player.sendMessage(TextUtil.color("&cThere are no economy providers found or not enabled in the configuration. Please contact an administrator."));
            return;
        }

        EconomyProvider provider = null;
        if (currencyProvider == null) {
            if (providers.size() == 1) {
                provider = providers.get(0);
            } else {
                String defaultProvider = config.getString("settings.providers.default_provider");
                if (defaultProvider != null && !defaultProvider.isEmpty()) {
                    provider = economyManager.getEconomyProviders().get(defaultProvider);
                }
            }
        } else {
            provider = getProviderByName(currencyProvider);
        }

        if (provider == null) {
            Messages.INVALID_CURRENCY.send(player, "{CURRENCY_TYPES}", economyManager.getEconomyProviders().values().stream().map(p -> p.getDisplayName().toLowerCase()).collect(Collectors.joining(", ")));
            return;
        }

        if (amount <= provider.getBalance(player)) {
            if (!TableCoinflipHook.checkMoneyStake(player, amount)) return;

            CoinflipGame coinflipGame = new CoinflipGame(player.getUniqueId(), provider.getIdentifier().toUpperCase(), amount);

            final CoinflipCreatedEvent event = new CoinflipCreatedEvent(player, coinflipGame);
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled()) return;

            provider.withdraw(player, amount, EcoTrackerHook.STAKE);
            gameManager.addCoinflipGame(player.getUniqueId(), coinflipGame);

            if (config.getBoolean("settings.broadcast-coinflip-creation")) {
                Messages.COINFLIP_CREATED_BROADCAST.broadcast("{PLAYER}", player.getName(), "{CURRENCY}", provider.getDisplayName(), "{AMOUNT}", TextUtil.numberFormat(amount));
            }

            Messages.CREATED_GAME.send(player, "{CURRENCY}", provider.getDisplayName(), "{AMOUNT}", TextUtil.numberFormat(amount));
        } else {
            Messages.INSUFFICIENT_FUNDS.send(player);
        }
    }

    private EconomyProvider getProviderByName(String name) {
        for (EconomyProvider provider : economyManager.getEconomyProviders().values()) {
            if (name.equalsIgnoreCase(provider.getDisplayName())) return provider;
        }
        return null;
    }
}