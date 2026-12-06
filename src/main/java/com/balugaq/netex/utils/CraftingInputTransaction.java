package com.balugaq.netex.utils;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Collect a complete network recipe, returning every obtained ingredient when a later request fails. */
public final class CraftingInputTransaction {
    private CraftingInputTransaction() {
    }

    public static boolean take(
        @Nullable ItemStack[] templates,
        Function<ItemStack, @Nullable ItemStack> request,
        Consumer<ItemStack> refund) {
        List<ItemStack> obtained = new ArrayList<>();
        for (ItemStack template : templates) {
            if (template == null) continue;
            ItemStack item = request.apply(template);
            if (item == null || item.getType().isAir() || item.getAmount() <= 0) {
                for (ItemStack previous : obtained) refund.accept(previous);
                return false;
            }
            obtained.add(item);
        }
        return true;
    }
}
