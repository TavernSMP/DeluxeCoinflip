/*
 * DeluxeCoinflip Plugin
 * Copyright (c) 2021 - 2022 Lewis D (ItsLewizzz). All rights reserved.
 */

package net.zithium.deluxecoinflip.economy.provider;

import net.zithium.deluxecoinflip.hook.EcoTrackerHook;
import org.bukkit.OfflinePlayer;

public abstract class EconomyProvider {

    private final String identifier;
    private String name;

    public EconomyProvider(String identifier) {
        this.identifier = identifier;
        this.name = identifier;
    }

    public abstract void onEnable();

    public abstract double getBalance(OfflinePlayer player);

    /** @return whether the economy took the money */
    public abstract boolean withdraw(OfflinePlayer player, double amount);

    /** @return whether the economy paid the money */
    public abstract boolean deposit(OfflinePlayer player, double amount);

    /** The name TavernEcoTracker has for this currency, or null when it does not follow it. */
    public String getTrackerCurrency() {
        return null;
    }

    /** Takes money and tells the tracker what for. */
    public boolean withdraw(OfflinePlayer player, double amount, String label) {
        EcoTrackerHook.record(player.getUniqueId(), getTrackerCurrency(), -amount, label);
        boolean done = withdraw(player, amount);
        if (!done) {
            EcoTrackerHook.clearLabel(player.getUniqueId(), getTrackerCurrency());
        }
        return done;
    }

    /** Pays money and tells the tracker what for. */
    public boolean deposit(OfflinePlayer player, double amount, String label) {
        EcoTrackerHook.record(player.getUniqueId(), getTrackerCurrency(), amount, label);
        boolean done = deposit(player, amount);
        if (!done) {
            EcoTrackerHook.clearLabel(player.getUniqueId(), getTrackerCurrency());
        }
        return done;
    }

    public String getIdentifier() {
        return identifier;
    }

    public void setCurrencyDisplayName(String name) {
        this.name = name;
    }

    public String getDisplayName() {
        return name;
    }
}
