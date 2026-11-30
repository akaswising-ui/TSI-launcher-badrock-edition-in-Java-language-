package com.tsi.bedrock.sdk;

import org.junit.Test;
import static org.junit.Assert.*;

public class ItemStackSystemsTest {
    @Test public void serializesDurabilityEnchantmentsAndComponents() {
        ItemStackSystems.ItemStack stack=new ItemStackSystems.ItemStack("tsi:diamond_pickaxe",1);
        stack.setEnchantment(ItemStackSystems.Enchantment.UNBREAKING,3);
        stack.setEnchantment(ItemStackSystems.Enchantment.EFFICIENCY,5);
        stack.setComponent("custom_name","Surveyor");
        stack.damageBy(4);
        ItemStackSystems.ItemStack restored=ItemStackSystems.ItemStack.fromRecord(stack.toRecord());
        assertEquals(stack.getDamage(),restored.getDamage());
        assertEquals(3,restored.getEnchantmentLevel(ItemStackSystems.Enchantment.UNBREAKING));
        assertEquals("Surveyor",restored.getComponents().get("custom_name"));
    }
    @Test public void equipmentEnforcesArmorSlotsAndReportsArmorPoints() {
        ItemStackSystems.EquipmentInventory equipment=new ItemStackSystems.EquipmentInventory();
        equipment.equip(new ItemStackSystems.ItemStack("tsi:iron_helmet",1));
        equipment.equip(new ItemStackSystems.ItemStack("tsi:diamond_chestplate",1));
        assertEquals(10,equipment.getArmorPoints());
        assertNotNull(equipment.getArmor(ItemCatalog.ArmorSlot.HEAD));
    }
    @Test public void armorBreakageClearsOnlyBrokenPiece() {
        ItemStackSystems.EquipmentInventory equipment=new ItemStackSystems.EquipmentInventory();
        equipment.equip(new ItemStackSystems.ItemStack("tsi:leather_boots",1));
        assertEquals(1,equipment.damageArmor(65).size());
        assertNull(equipment.getArmor(ItemCatalog.ArmorSlot.FEET));
    }
    @Test public void equipmentRoundTripsAllSlots() {
        ItemStackSystems.EquipmentInventory equipment=new ItemStackSystems.EquipmentInventory();
        equipment.equip(new ItemStackSystems.ItemStack("tsi:iron_helmet",1));
        equipment.setOffhand(new ItemStackSystems.ItemStack("tsi:shield",1));
        ItemStackSystems.EquipmentInventory restored=new ItemStackSystems.EquipmentInventory();
        restored.restore(equipment.toRecords());
        assertNotNull(restored.getArmor(ItemCatalog.ArmorSlot.HEAD));
        assertNotNull(restored.getOffhand());
    }
}