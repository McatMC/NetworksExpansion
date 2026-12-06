package com.ytdd9527.networksexpansion.core.machines;

import com.balugaq.netex.utils.CraftingInputTransaction;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CraftingInputTransactionTest {
    @BeforeEach void setUp() { MockBukkit.mock(); }
    @AfterEach void tearDown() { MockBukkit.unmock(); }

    @Test
    void repeatedIngredientShortageReturnsTheFirstWithdrawal() {
        AtomicInteger available = new AtomicInteger(1);
        AtomicInteger returned = new AtomicInteger();
        ItemStack[] templates = {new ItemStack(Material.OAK_PLANKS), new ItemStack(Material.OAK_PLANKS)};
        boolean accepted = CraftingInputTransaction.take(templates, template -> {
            if (available.get() == 0) return null;
            available.decrementAndGet();
            return template.clone();
        }, item -> {
            returned.addAndGet(item.getAmount());
            available.addAndGet(item.getAmount());
        });
        assertFalse(accepted);
        assertEquals(1, returned.get());
        assertEquals(1, available.get());
    }

    @Test
    void unavailableLaterTypeReturnsAllPreviouslyWithdrawnStacks() {
        List<ItemStack> refunded = new ArrayList<>();
        ItemStack[] templates = {new ItemStack(Material.OAK_PLANKS), new ItemStack(Material.COBBLESTONE), new ItemStack(Material.DIAMOND)};
        assertFalse(CraftingInputTransaction.take(templates,
            template -> template.getType() == Material.DIAMOND ? null : template.clone(), refunded::add));
        assertEquals(List.of(Material.OAK_PLANKS, Material.COBBLESTONE), refunded.stream().map(ItemStack::getType).toList());
        assertEquals(2, refunded.stream().mapToInt(ItemStack::getAmount).sum());
    }

    @Test
    void completeRecipeDoesNotRefundAndDoesNotMutateTemplates() {
        AtomicInteger requests = new AtomicInteger();
        List<ItemStack> refunded = new ArrayList<>();
        ItemStack[] templates = {new ItemStack(Material.OAK_PLANKS), null, new ItemStack(Material.OAK_PLANKS)};
        assertTrue(CraftingInputTransaction.take(templates, template -> {
            requests.incrementAndGet();
            return template.clone();
        }, refunded::add));
        assertEquals(2, requests.get());
        assertTrue(refunded.isEmpty());
        assertEquals(1, templates[0].getAmount());
        assertEquals(1, templates[2].getAmount());
    }

    @Test
    void airReplyIsNotAnIngredient() {
        List<ItemStack> refunded = new ArrayList<>();
        AtomicInteger requests = new AtomicInteger();
        ItemStack[] templates = {new ItemStack(Material.OAK_PLANKS), new ItemStack(Material.OAK_PLANKS)};
        assertFalse(CraftingInputTransaction.take(templates,
            template -> requests.incrementAndGet() == 1 ? template.clone() : new ItemStack(Material.AIR), refunded::add));
        assertEquals(1, refunded.size());
        assertEquals(Material.OAK_PLANKS, refunded.getFirst().getType());
    }
}
