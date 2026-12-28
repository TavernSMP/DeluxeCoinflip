package net.zithium.deluxecoinflip.hook;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Tells TavernEcoTracker what a money change was for. Looked up by name at call time, so the plugin runs without it.
 */
public final class EcoTrackerHook {
    public static final String STAKE = "coinflip:stake";
    public static final String PAYOUT = "coinflip:payout";
    public static final String REFUND = "coinflip:refund";
    public static final String MONEY = "money";
    private static final String API = "com.tavernmc.ecotracker.api.EcoTracker";
    private static volatile Method record4;
    private static volatile Method record5;
    private static volatile Method clearLabel;
    private static volatile boolean resolved;

    private EcoTrackerHook() {
    }

    public static void record(UUID uuid, String currency, double amount, String label) {
        record(uuid, currency, amount, label, null);
    }

    public static void record(UUID uuid, String currency, double amount, String label, Map<String, Object> detail) {
        if (uuid != null && currency != null && label != null) {
            try {
                resolve();
                Method five = record5;
                if (five != null && detail != null && !detail.isEmpty()) {
                    five.invoke(null, uuid, currency, amount, label, detail);
                    return;
                }

                Method four = record4;
                if (four != null) {
                    four.invoke(null, uuid, currency, amount, label);
                } else if (five != null) {
                    five.invoke(null, uuid, currency, amount, label, Map.of());
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public static void clearLabel(UUID uuid, String currency) {
        if (uuid != null && currency != null) {
            try {
                resolve();
                Method m = clearLabel;
                if (m != null) {
                    m.invoke(null, uuid, currency);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public static Map<String, Object> detail(Object... keyValuePairs) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (keyValuePairs == null) {
            return out;
        } else {
            for (int i = 0; i + 1 < keyValuePairs.length; i += 2) {
                Object k = keyValuePairs[i];
                Object v = keyValuePairs[i + 1];
                if (k != null && v != null) {
                    out.put(k.toString(), v);
                }
            }

            return out;
        }
    }

    public static boolean hooked() {
        resolve();
        return record4 != null || record5 != null;
    }

    public static boolean supportsDetail() {
        resolve();
        return record5 != null;
    }

    private static void resolve() {
        if (!resolved) {
            try {
                Class<?> c = Class.forName("com.tavernmc.ecotracker.api.EcoTracker");
                Method four = null;
                Method five = null;

                try {
                    four = c.getMethod("record", UUID.class, String.class, double.class, String.class);
                } catch (NoSuchMethodException ignored) {
                }

                try {
                    five = c.getMethod("record", UUID.class, String.class, double.class, String.class, Map.class);
                } catch (NoSuchMethodException ignored) {
                }

                try {
                    clearLabel = c.getMethod("clearLabel", UUID.class, String.class);
                } catch (NoSuchMethodException ignored) {
                }

                record4 = four;
                record5 = five;
                if (four != null || five != null) {
                    resolved = true;
                }
            } catch (Throwable ignored) {
            }
        }
    }
}
