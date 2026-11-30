package com.tsi.bedrock.sdk;

import org.junit.Test;
import java.util.Collections;
import static org.junit.Assert.*;

public class BlockEntitySystemsTest {
    @Test public void containerSlotsRoundTripStackMetadata() throws Exception {
        BlockEntitySystems.Store store=new BlockEntitySystems.Store();
        BlockEntitySystems.BlockEntity chest=store.createContainer("tsi:chest",-4,63,9);
        ItemStackSystems.ItemStack stack=new ItemStackSystems.ItemStack("tsi:iron_pickaxe",1);
        stack.damageBy(10);
        stack.setEnchantment(ItemStackSystems.Enchantment.UNBREAKING,2);
        chest.setSlot(0,stack);
        BlockEntitySystems.Store restored=new BlockEntitySystems.Store();
        restored.restoreRecords(store.exportRecords(),StationRecipeSystem.standard());
        ItemStackSystems.ItemStack item=restored.get(-4,63,9).getSlot(0);
        assertEquals(10,item.getDamage());
        assertEquals(2,item.getEnchantmentLevel(ItemStackSystems.Enchantment.UNBREAKING));
    }
    @Test public void stationInputFuelProgressAndOutputArePersistent() throws Exception {
        StationRecipeSystem recipes=StationRecipeSystem.standard();
        BlockEntitySystems.Store store=new BlockEntitySystems.Store();
        BlockEntitySystems.StationBlockEntity furnace=store.createStation(
                StationRecipeSystem.Station.FURNACE,2,64,2);
        StationRecipeSystem.Recipe recipe=recipes.getRecipes(StationRecipeSystem.Station.FURNACE)
                .get(0);
        int inputSlot=0;
        for(java.util.Map.Entry<String,Integer> ingredient:recipe.getIngredients().entrySet()) {
            assertTrue(inputSlot<6);
            furnace.setSlot(inputSlot++,new ItemStackSystems.ItemStack(
                    ingredient.getKey(),ingredient.getValue()));
        }
        furnace.setSlot(6,new ItemStackSystems.ItemStack("tsi:coal",1));
        assertTrue(furnace.start(recipe));
        for(int i=0;i<Math.min(3,recipe.getCookTicks());i++) furnace.tick();
        BlockEntitySystems.Store restored=new BlockEntitySystems.Store();
        restored.restoreRecords(store.exportRecords(),recipes);
        BlockEntitySystems.BlockEntity entity=restored.get(2,64,2);
        assertTrue(entity instanceof BlockEntitySystems.StationBlockEntity);
        BlockEntitySystems.StationBlockEntity station=(BlockEntitySystems.StationBlockEntity)entity;
        assertEquals(furnace.getProgressTicks(),station.getProgressTicks());
        assertEquals(furnace.getActiveRecipeId(),station.getActiveRecipeId());
    }
    @Test public void outputExtractionPreservesRequestedAmount() {
        BlockEntitySystems.BlockEntity chest=new BlockEntitySystems.BlockEntity("tsi:chest",0,64,0);
        chest.setSlot(0,new ItemStackSystems.ItemStack("tsi:torch",4));
        ItemStackSystems.ItemStack result=chest.extract(0,2);
        assertEquals(2,result.getCount());
        assertEquals(2,chest.getSlot(0).getCount());
    }
}