package com.tsi.bedrock.sdk;

import org.junit.Test;
import java.util.LinkedHashMap;
import java.util.Map;
import static org.junit.Assert.*;

public class CraftingGridTest {
    private static Map<Character,String> key(char symbol, String item) {
        Map<Character,String> map=new LinkedHashMap<>();
        map.put(symbol,item);
        return map;
    }

    @Test public void shapedRecipeMatchesAtOffsetAndCrafts() {
        CraftingGrid grid=CraftingGrid.standardTable();
        grid.setItem(0,0,"tsi:planks");
        grid.setItem(1,0,"tsi:planks");
        grid.setItem(2,0,"tsi:planks");
        grid.setItem(1,1,"tsi:stick");
        grid.setItem(1,2,"tsi:stick");
        CraftingGrid.Output out=grid.craft();
        assertNotNull(out);
        assertEquals("tsi:wooden_pickaxe",out.getItemId());
        assertEquals(1,out.getCount());
        assertNull(grid.getItem(1,0));
    }

    @Test public void craftingRejectsWrongShapeEvenWithSameIngredients() {
        CraftingGrid grid=CraftingGrid.standardTable();
        grid.setItem(0,0,"tsi:planks");
        grid.setItem(1,0,"tsi:planks");
        grid.setItem(2,0,"tsi:planks");
        grid.setItem(0,1,"tsi:stick");
        grid.setItem(1,1,"tsi:stick");
        assertNull(grid.findMatch());
    }

    @Test public void recipeCanMatchMirroredPattern() {
        CraftingGrid grid=new CraftingGrid(3);
        grid.register("tsi:test_mirror",new String[]{"AB"},
                pairKey(), "tsi:test_output",1);
        grid.setItem(1,1,"tsi:stone");
        grid.setItem(2,1,"tsi:wood");
        assertNotNull(grid.findMatch());
    }

    @Test public void twoByTwoGridCannotAcceptThreeWideRecipe() {
        CraftingGrid grid=new CraftingGrid(2);
        try {
            grid.register("tsi:too_wide",new String[]{"ABC"},
                    tripleKey(),"tsi:output",1);
            fail("Expected recipe size validation.");
        } catch (IllegalArgumentException expected) { }
    }

    @Test public void noMatchDoesNotConsumeIngredients() {
        CraftingGrid grid=new CraftingGrid(2);
        grid.setItem(0,0,"tsi:wood");
        assertNull(grid.craft());
        assertEquals("tsi:wood",grid.getItem(0,0));
    }

    private static Map<Character,String> pairKey() {
        Map<Character,String> map=new LinkedHashMap<>();
        map.put('A',"tsi:wood");
        map.put('B',"tsi:stone");
        return map;
    }
    private static Map<Character,String> tripleKey() {
        Map<Character,String> map=new LinkedHashMap<>();
        map.put('A',"tsi:a"); map.put('B',"tsi:b"); map.put('C',"tsi:c");
        return map;
    }
}
