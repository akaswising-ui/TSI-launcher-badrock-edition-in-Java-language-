package com.tsi.bedrock.sdk;

import org.junit.Test;

import static org.junit.Assert.*;

public class BedrockGameRulesTest {
    @Test
    public void standardRulesExposeTheBedrockBooleanAndIntegerCatalogues() {
        BedrockGameRules rules = BedrockGameRules.standard();
        assertEquals(32, rules.copyBooleanValues().size());
        assertEquals(5, rules.copyIntegerValues().size());
        assertTrue(rules.getBoolean("dodaylightcycle"));
        assertTrue(rules.getBoolean("naturalregeneration"));
        assertEquals(1, rules.getInteger("randomtickspeed"));
        assertEquals("everyone", rules.getPlayerWaypoints());
    }

    @Test
    public void ruleNamesAreCaseInsensitiveAndCanIncludeMinecraftNamespace() {
        BedrockGameRules rules = BedrockGameRules.standard();
        rules.setBoolean("MINECRAFT:SHOWCOORDINATES", true);
        rules.setInteger("RandomTickSpeed", 20);
        assertTrue(rules.getBoolean("showcoordinates"));
        assertEquals(20, rules.getInteger("randomtickspeed"));
    }

    @Test
    public void restoreReplacesChangedValuesAndResetsMissingRulesToDefaults() {
        BedrockGameRules rules = BedrockGameRules.standard();
        java.util.Map<String, Boolean> booleans = new java.util.LinkedHashMap<>();
        booleans.put("showcoordinates", true);
        java.util.Map<String, Integer> integers = new java.util.LinkedHashMap<>();
        integers.put("spawnradius", 12);
        rules.restore(booleans, integers, "off");
        assertTrue(rules.getBoolean("showcoordinates"));
        assertTrue(rules.getBoolean("dodaylightcycle"));
        assertEquals(12, rules.getInteger("spawnradius"));
        assertEquals(1, rules.getInteger("randomtickspeed"));
        assertEquals("off", rules.getPlayerWaypoints());
    }

    @Test(expected = IllegalArgumentException.class)
    public void unknownBooleanRuleIsRejected() {
        BedrockGameRules.standard().setBoolean("madeup", true);
    }

    @Test(expected = IllegalArgumentException.class)
    public void randomTickSpeedCannotExceedSafeMaximum() {
        BedrockGameRules.standard().setInteger("randomtickspeed", 4097);
    }

    @Test(expected = IllegalArgumentException.class)
    public void onlySupportedPlayerWaypointValuesAreAccepted() {
        BedrockGameRules.standard().setPlayerWaypoints("admins");
    }
}
