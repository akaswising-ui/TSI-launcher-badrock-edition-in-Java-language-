package com.tsi.bedrock.sdk;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import static org.junit.Assert.*;

public class CraftingSystemTest {
    private static Map<Character,CraftingSystem.Ingredient> key(char c,CraftingSystem.Ingredient i) {
        Map<Character,CraftingSystem.Ingredient> result=new LinkedHashMap<>();
        result.put(c,i); return result;
    }
    private static Map<Character,CraftingSystem.Ingredient> key2(char a,CraftingSystem.Ingredient ai,
                                                                  char b,CraftingSystem.Ingredient bi) {
        Map<Character,CraftingSystem.Ingredient> result=new LinkedHashMap<>();
        result.put(a,ai);result.put(b,bi);return result;
    }

    @Test public void shapedRecipeRequiresTheCorrectThreeByThreePattern() {
        CraftingSystem system=new CraftingSystem();
        system.registerShaped("tsi:test/pick","tsi:test_pick",1,
                new String[]{"PPP"," S "," S "},
                key2('P',CraftingSystem.Ingredient.item("tsi:planks"),
                        'S',CraftingSystem.Ingredient.item("tsi:stick")),
                Collections.singleton(CraftingSystem.TABLE_STATION),0,"tools");
        CraftingSystem.Grid correct=new CraftingSystem.Grid(3);
        correct.set(0,"tsi:planks",1);correct.set(1,"tsi:planks",1);correct.set(2,"tsi:planks",1);
        correct.set(4,"tsi:stick",1);correct.set(7,"tsi:stick",1);
        assertEquals("tsi:test_pick",system.findMatch(correct,CraftingSystem.TABLE_STATION)
                .getRecipe().getOutputId());

        CraftingSystem.Grid wrong=new CraftingSystem.Grid(3);
        wrong.set(0,"tsi:planks",1);wrong.set(1,"tsi:planks",1);wrong.set(2,"tsi:planks",1);
        wrong.set(3,"tsi:stick",1);wrong.set(6,"tsi:stick",1);
        assertNull(system.findMatch(wrong,CraftingSystem.TABLE_STATION));
    }

    @Test public void shapelessRecipeAcceptsAnyIngredientOrder() {
        CraftingSystem system=new CraftingSystem();
        system.registerShapeless("tsi:test/mix","tsi:test_mix",1,
                Arrays.asList(CraftingSystem.Ingredient.item("tsi:iron_ingot"),
                        CraftingSystem.Ingredient.item("tsi:stick")),
                Collections.singleton(CraftingSystem.TABLE_STATION),0,"test");
        CraftingSystem.Grid grid=new CraftingSystem.Grid(2);
        grid.set(0,"tsi:stick",1);grid.set(3,"tsi:iron_ingot",1);
        assertNotNull(system.findMatch(grid,CraftingSystem.TABLE_STATION));
    }

    @Test public void inventoryCraftingUsesTwoByTwoLimitsAndConsumesAtomically() {
        CraftingSystem system=CraftingSystem.standard();
        SurvivalSystems.Inventory inventory=new SurvivalSystems.Inventory();
        inventory.add("tsi:wood",1);
        assertTrue(system.canCraft(inventory,"tsi:planks",2));
        assertTrue(system.craft(inventory,"tsi:planks",2));
        assertEquals(0,inventory.count("tsi:wood"));
        assertEquals(4,inventory.count("tsi:planks"));
        inventory.add("tsi:planks",3);
        inventory.add("tsi:stick",2);
        assertFalse(system.canCraft(inventory,"tsi:wooden_pickaxe",2));
        assertTrue(system.canCraft(inventory,"tsi:wooden_pickaxe",3));
        assertTrue(system.craft(inventory,"tsi:wooden_pickaxe",3));
        assertEquals(1,inventory.count("tsi:wooden_pickaxe"));
    }

    @Test public void outputCapacityFailureDoesNotConsumeIngredients() {
        CraftingSystem system=CraftingSystem.standard();
        SurvivalSystems.Inventory inventory=new SurvivalSystems.Inventory();
        inventory.add("tsi:wood",1);
        for(int i=0;i<SurvivalSystems.Inventory.SIZE;i++) inventory.setSlot(i,"tsi:stone",64);
        inventory.setSlot(0,"tsi:wood",1);
        int before=inventory.count("tsi:wood");
        assertFalse(system.craft(inventory,"tsi:planks",2));
        assertEquals(before,inventory.count("tsi:wood"));
    }

    @Test public void generatedLogTagMatchesPlankRecipe() {
        CraftingSystem system=CraftingSystem.standard();
        SurvivalSystems.Inventory inventory=new SurvivalSystems.Inventory();
        inventory.add("tsi:oak_log",1);
        assertTrue(system.canCraft(inventory,"tsi:planks",2));
    }

    @Test public void bedrockStyleShapedRecipeMatchesAtGridOffset() {
        CraftingSystem system=new CraftingSystem();
        system.registerShaped("tsi:test/offset","tsi:offset_result",1,
                new String[]{"PP","PP"},
                key('P',CraftingSystem.Ingredient.item("tsi:planks")),
                Collections.singleton(CraftingSystem.TABLE_STATION),0,"test");
        CraftingSystem.Grid grid=new CraftingSystem.Grid(3);
        grid.set(4,"tsi:planks",1);grid.set(5,"tsi:planks",1);
        grid.set(7,"tsi:planks",1);grid.set(8,"tsi:planks",1);
        assertNotNull(system.findMatch(grid,CraftingSystem.TABLE_STATION));
    }
}
