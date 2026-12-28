/*
 * DeluxeCoinflip Plugin
 * Copyright (c) Zithium Studios. All rights reserved.
 */

package net.zithium.deluxecoinflip.command;

import co.aikar.commands.BaseCommand;
import co.aikar.commands.annotation.*;
import net.zithium.deluxecoinflip.DeluxeCoinflipPlugin;
import net.zithium.deluxecoinflip.config.Messages;
import net.zithium.deluxecoinflip.economy.EconomyManager;
import net.zithium.deluxecoinflip.economy.provider.EconomyProvider;
import net.zithium.deluxecoinflip.hook.TableCoinflipHook;
import net.zithium.deluxecoinflip.utility.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@CommandAlias("coinflip|cf")
@Description("Main command for using DeluxeCoinflip")
public class CoinflipCommand extends BaseCommand {

    private final DeluxeCoinflipPlugin plugin;
    private final EconomyManager economyManager;

    public CoinflipCommand(final DeluxeCoinflipPlugin plugin) {
        this.plugin = plugin;
        this.economyManager = plugin.getEconomyManager();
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

        plugin.getCoinflipActions().cancel((Player) sender);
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

        final List<EconomyProvider> providers = new ArrayList<>(economyManager.getEconomyProviders().values());
        if (providers.isEmpty()) {
            player.sendMessage(TextUtil.color("&cThere are no economy providers found or not enabled in the configuration. Please contact an administrator."));
            return;
        }

        final EconomyProvider provider = currencyProvider == null ? plugin.getCoinflipActions().defaultProvider() : getProviderByName(currencyProvider);
        if (provider == null) {
            Messages.INVALID_CURRENCY.send(player, "{CURRENCY_TYPES}", economyManager.getEconomyProviders().values().stream().map(p -> p.getDisplayName().toLowerCase()).collect(Collectors.joining(", ")));
            return;
        }

        plugin.getCoinflipActions().create(player, amount, provider);
    }

    private EconomyProvider getProviderByName(String name) {
        for (EconomyProvider provider : economyManager.getEconomyProviders().values()) {
            if (name.equalsIgnoreCase(provider.getDisplayName())) return provider;
        }
        return null;
    }
}