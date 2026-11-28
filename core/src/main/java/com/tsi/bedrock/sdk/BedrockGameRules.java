package com.tsi.bedrock.sdk;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Typed world rules modelled on the public Minecraft Bedrock gamerule catalogue.
 * The rules are TSI Voxel settings; this class does not implement Minecraft code.
 */
public final class BedrockGameRules {
    public enum PlayerWaypoints { EVERYONE, OFF }

    private static final Map<String, Boolean> BOOLEAN_DEFAULTS;
    private static final Map<String, Integer> INTEGER_DEFAULTS;
    private final Map<String, Boolean> booleanValues = new LinkedHashMap<>();
    private final Map<String, Integer> integerValues = new LinkedHashMap<>();
    private PlayerWaypoints playerWaypoints = PlayerWaypoints.EVERYONE;

    static {
        Map<String, Boolean> booleans = new LinkedHashMap<>();
        booleans.put("commandblockoutput", true);
        booleans.put("dodaylightcycle", true);
        booleans.put("doentitydrops", true);
        booleans.put("dofiretick", true);
        booleans.put("recipesunlock", true);
        booleans.put("dolimitedcrafting", false);
        booleans.put("domobloot", true);
        booleans.put("domobspawning", true);
        booleans.put("dotiledrops", true);
        booleans.put("doweathercycle", true);
        booleans.put("drowningdamage", true);
        booleans.put("falldamage", true);
        booleans.put("firedamage", true);
        booleans.put("keepinventory", false);
        booleans.put("mobgriefing", true);
        booleans.put("pvp", true);
        booleans.put("showcoordinates", false);
        booleans.put("showdaysplayed", true);
        booleans.put("naturalregeneration", true);
        booleans.put("tntexplodes", true);
        booleans.put("sendcommandfeedback", true);
        booleans.put("doinsomnia", true);
        booleans.put("commandblocksenabled", true);
        booleans.put("doimmediaterespawn", false);
        booleans.put("showdeathmessages", true);
        booleans.put("showtags", true);
        booleans.put("freezedamage", true);
        booleans.put("respawnblocksexplode", true);
        booleans.put("showbordereffect", true);
        booleans.put("showrecipemessages", true);
        booleans.put("projectilescanbreakblocks", true);
        booleans.put("tntexplosiondropdecay", true);
        BOOLEAN_DEFAULTS = Collections.unmodifiableMap(booleans);

        Map<String, Integer> integers = new LinkedHashMap<>();
        integers.put("maxcommandchainlength", 65536);
        integers.put("randomtickspeed", 1);
        integers.put("functioncommandlimit", 10000);
        integers.put("spawnradius", 5);
        integers.put("playerssleepingpercentage", 100);
        INTEGER_DEFAULTS = Collections.unmodifiableMap(integers);
    }

    public BedrockGameRules() {
        booleanValues.putAll(BOOLEAN_DEFAULTS);
        integerValues.putAll(INTEGER_DEFAULTS);
    }

    public static BedrockGameRules standard() { return new BedrockGameRules(); }

    public Map<String, Boolean> copyBooleanValues() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(booleanValues));
    }

    public Map<String, Integer> copyIntegerValues() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(integerValues));
    }

    public String getPlayerWaypoints() { return playerWaypoints.name().toLowerCase(java.util.Locale.ROOT); }

    public boolean hasBooleanRule(String name) {
        return name != null && BOOLEAN_DEFAULTS.containsKey(normalize(name));
    }

    public boolean hasIntegerRule(String name) {
        return name != null && INTEGER_DEFAULTS.containsKey(normalize(name));
    }

    public boolean getBoolean(String name) {
        String key = normalize(name);
        Boolean value = booleanValues.get(key);
        if (value == null) throw new IllegalArgumentException("Unknown Bedrock boolean gamerule: " + name);
        return value;
    }

    public int getInteger(String name) {
        String key = normalize(name);
        Integer value = integerValues.get(key);
        if (value == null) throw new IllegalArgumentException("Unknown Bedrock integer gamerule: " + name);
        return value;
    }

    public void setBoolean(String name, boolean value) {
        String key = normalize(name);
        if (!BOOLEAN_DEFAULTS.containsKey(key)) {
            throw new IllegalArgumentException("Unknown Bedrock boolean gamerule: " + name);
        }
        booleanValues.put(key, value);
    }

    public void setInteger(String name, int value) {
        String key = normalize(name);
        if (!INTEGER_DEFAULTS.containsKey(key)) {
            throw new IllegalArgumentException("Unknown Bedrock integer gamerule: " + name);
        }
        int maximum;
        switch (key) {
            case "randomtickspeed": maximum = 4096; break;
            case "functioncommandlimit": maximum = 10000; break;
            case "spawnradius": maximum = 128; break;
            case "playerssleepingpercentage": maximum = 100; break;
            case "maxcommandchainlength": maximum = 1000000; break;
            default: maximum = Integer.MAX_VALUE;
        }
        if (value < 0 || value > maximum) {
            throw new IllegalArgumentException("Value for " + key + " must be between 0 and " + maximum + ".");
        }
        integerValues.put(key, value);
    }

    public void setPlayerWaypoints(String value) {
        if (value == null) throw new IllegalArgumentException("Player waypoint rule is required.");
        String normalized = value.trim().toUpperCase(java.util.Locale.ROOT);
        try {
            playerWaypoints = PlayerWaypoints.valueOf(normalized);
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException("playerwaypoints must be 'everyone' or 'off'.", error);
        }
    }

    public void restore(Map<String, Boolean> booleans, Map<String, Integer> integers,
                        String waypoints) {
        BedrockGameRules candidate = standard();
        if (booleans != null) {
            for (Map.Entry<String, Boolean> entry : booleans.entrySet()) {
                if (entry.getValue() == null || !candidate.hasBooleanRule(entry.getKey())) {
                    throw new IllegalArgumentException("Saved world contains an unknown boolean gamerule.");
                }
                candidate.setBoolean(entry.getKey(), entry.getValue());
            }
        }
        if (integers != null) {
            for (Map.Entry<String, Integer> entry : integers.entrySet()) {
                if (entry.getValue() == null || !candidate.hasIntegerRule(entry.getKey())) {
                    throw new IllegalArgumentException("Saved world contains an unknown integer gamerule.");
                }
                candidate.setInteger(entry.getKey(), entry.getValue());
            }
        }
        if (waypoints != null) candidate.setPlayerWaypoints(waypoints);
        booleanValues.clear();
        booleanValues.putAll(candidate.booleanValues);
        integerValues.clear();
        integerValues.putAll(candidate.integerValues);
        playerWaypoints = candidate.playerWaypoints;
    }

    private static String normalize(String name) {
        if (name == null) throw new IllegalArgumentException("Gamerule name is required.");
        return name.trim().toLowerCase(java.util.Locale.ROOT).replace("minecraft:", "");
    }
}
