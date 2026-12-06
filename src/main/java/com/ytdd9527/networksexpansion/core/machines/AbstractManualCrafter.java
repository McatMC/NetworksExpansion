package com.ytdd9527.networksexpansion.core.machines;

import com.balugaq.netex.api.data.SuperRecipe;
import com.balugaq.netex.api.enums.FeedbackType;
import com.balugaq.netex.utils.BlockMenuUtil;
import com.balugaq.netex.utils.Lang;
import com.ytdd9527.networksexpansion.core.items.SpecialSlimefunItem;
import com.ytdd9527.networksexpansion.utils.itemstacks.ItemStackUtil;
import io.github.sefiraat.networks.events.NetworkCraftEvent;
import io.github.sefiraat.networks.slimefun.network.AdminDebuggable;
import io.github.sefiraat.networks.utils.StackUtils;
import io.github.thebusybiscuit.slimefun4.api.items.ItemGroup;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.core.attributes.EnergyNetComponent;
import io.github.thebusybiscuit.slimefun4.core.handlers.BlockBreakHandler;
import io.github.thebusybiscuit.slimefun4.core.handlers.BlockPlaceHandler;
import io.github.thebusybiscuit.slimefun4.core.networks.energy.EnergyNetComponentType;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.libraries.dough.protection.Interaction;
import io.github.thebusybiscuit.slimefun4.utils.ChestMenuUtils;
import me.mrCookieSlime.CSCoreLibPlugin.general.Inventory.ChestMenu;
import me.mrCookieSlime.Slimefun.Objects.handlers.BlockTicker;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenuPreset;
import me.mrCookieSlime.Slimefun.api.item_transport.ItemTransportFlow;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@SuppressWarnings("DuplicatedCode")
public abstract class AbstractManualCrafter extends SpecialSlimefunItem implements AdminDebuggable, EnergyNetComponent {
    public AbstractManualCrafter(
        @NotNull ItemGroup itemGroup,
        @NotNull SlimefunItemStack item,
        @NotNull RecipeType recipeType,
        @NotNull ItemStack @NotNull [] recipe) {
        super(itemGroup, item, recipeType, recipe);
    }

    @Override
    public void preRegister() {
        BlockPlaceHandler blockPlaceHandler = getMachineBlockPlaceHandler();
        if (blockPlaceHandler != null) {
            addItemHandler(blockPlaceHandler);
        }

        BlockBreakHandler blockBreakHandler = getMachineBlockBreakHandler();
        if (blockBreakHandler != null) {
            addItemHandler(blockBreakHandler);
        }

        BlockTicker blockTicker = getMachineBlockTicker();
        if (blockTicker != null) {
            addItemHandler(blockTicker);
        }
    }

    @Override
    public void postRegister() {
        new BlockMenuPreset(this.getId(), this.getItemName()) {
            @Override
            public void init() {
                for (Map.Entry<Integer, ItemStack> entry : getBackgrounds().entrySet()) {
                    addItem(entry.getKey(), entry.getValue(), ChestMenuUtils.getEmptyClickHandler());
                }
            }

            @Override
            public boolean canOpen(@NotNull Block block, @NotNull Player player) {
                return player.hasPermission("slimefun.inventory.bypass")
                    || (this.getSlimefunItem().canUse(player, false)
                    && Slimefun.getProtectionManager()
                    .hasPermission(player, block.getLocation(), Interaction.INTERACT_BLOCK));
            }

            @Override
            public int[] getSlotsAccessedByItemTransport(ItemTransportFlow flow) {
                if (isTransportable()) {
                    if (flow == ItemTransportFlow.WITHDRAW) {
                        return getOutputSlots();
                    }
                    return getInputSlots();
                }
                return new int[0];
            }

            @SuppressWarnings("deprecation")
            @Override
            public void newInstance(@NotNull BlockMenu menu, @NotNull Block b) {
                menu.addMenuClickHandler(getHandleSlot(), (p, slot, item, action) -> {
                    craft(p, menu);
                    return false;
                });
                Map<Integer, ChestMenu.MenuClickHandler> menuClickHandlers = getMenuClickHandlers();
                if (menuClickHandlers != null) {
                    for (Map.Entry<Integer, ChestMenu.MenuClickHandler> entry : menuClickHandlers.entrySet()) {
                        menu.addMenuClickHandler(entry.getKey(), entry.getValue());
                    }
                }
            }
        };
    }

    public void craft(@NotNull Player player, @NotNull BlockMenu blockMenu) {
        boolean success = false;
        for (SuperRecipe recipe : getRecipes()) {
            if (getCapacity() < recipe.getConsumeEnergy()) {
                continue;
            }

            if (getCharge(blockMenu.getLocation()) >= recipe.getConsumeEnergy()) {
                if (recipe.getHandler() != null) {
                    success = recipe.getHandler().handle(player, blockMenu);
                } else {
                    if (recipe.isShaped()) {
                        success = shapedCraft(recipe, player, blockMenu);
                    } else {
                        success = shapelessCraft(recipe, player, blockMenu);
                    }
                }
            }
            if (success) {
                break;
            }
        }
    }

    public boolean shapedCraft(@NotNull SuperRecipe recipe, @NotNull Player player, @NotNull BlockMenu blockMenu) {
        World world = blockMenu.getLocation().getWorld();
        if (world == null) {
            return false;
        }

        for (int i = 0; i < Math.min(recipe.getInput().length, getInputSlots().length); i++) {
            ItemStack wanted = recipe.getInput()[i];
            if (wanted == null || wanted.getType() == Material.AIR) {
                continue;
            }

            ItemStack itemInSlot = blockMenu.getItemInSlot(getInputSlots()[i]);
            if (itemInSlot == null || itemInSlot.getType() == Material.AIR) {
                return false;
            }

            if (!StackUtils.itemsMatch(itemInSlot, wanted, false, true)) {
                return false;
            }
        }

        List<ItemStack> outputs = prepareOutputs(recipe, player, blockMenu, world);
        if (outputs == null) {
            return false;
        }

        for (int i = 0; i < Math.min(recipe.getInput().length, getInputSlots().length); i++) {
            ItemStack wanted = recipe.getInput()[i];
            if (wanted == null || wanted.getType() == Material.AIR) {
                continue;
            }

            BlockMenuUtil.consumeItem(blockMenu, getInputSlots()[i], recipe.getInput()[i].getAmount());
        }

        finishCraft(recipe, outputs, player, blockMenu, world);
        return true;
    }

    public boolean shapelessCraft(@NotNull SuperRecipe recipe, @NotNull Player player, @NotNull BlockMenu blockMenu) {
        World world = blockMenu.getLocation().getWorld();
        if (world == null) {
            return false;
        }
        // Reserve amounts without changing the inventory. Repeated ingredients share this budget.
        int[] consumed = new int[getInputSlots().length];
        for (ItemStack wantedItem : recipe.getInput()) {
            if (wantedItem == null || wantedItem.getType() == Material.AIR) {
                continue;
            }
            int remaining = wantedItem.getAmount();
            for (int i = 0; i < getInputSlots().length && remaining > 0; i++) {
                ItemStack itemInSlot = blockMenu.getItemInSlot(getInputSlots()[i]);
                if (itemInSlot == null || !StackUtils.itemsMatch(itemInSlot, wantedItem)) continue;
                int amount = Math.min(remaining, itemInSlot.getAmount() - consumed[i]);
                consumed[i] += amount;
                remaining -= amount;
            }
            if (remaining > 0) return false;
        }

        List<ItemStack> outputs = prepareOutputs(recipe, player, blockMenu, world);
        if (outputs == null) return false;

        for (int i = 0; i < consumed.length; i++) {
            if (consumed[i] > 0) {
                BlockMenuUtil.consumeItem(blockMenu, getInputSlots()[i], consumed[i]);
            }
        }

        finishCraft(recipe, outputs, player, blockMenu, world);
        return true;
    }

    private @Nullable List<ItemStack> prepareOutputs(
        SuperRecipe recipe, Player player, BlockMenu blockMenu, World world) {
        List<ItemStack> outputs = new ArrayList<>();
        for (ItemStack item : recipe.getOutput()) {
            if (item == null || item.getType().isAir()) continue;
            if (disabledOutput(item, player, blockMenu, world)) return null;

            NetworkCraftEvent event = new NetworkCraftEvent(player, this, recipe.getInput(), item.clone());
            Bukkit.getPluginManager().callEvent(event);
            ItemStack output = event.getOutput();
            if (event.isCancelled() || output == null || output.getType().isAir() || output.getAmount() <= 0) return null;
            if (disabledOutput(output, player, blockMenu, world)) return null;
            outputs.add(ItemStackUtil.getCleanItem(output));
        }
        if (outputs.isEmpty() || !BlockMenuUtil.fits(blockMenu, outputs, getOutputSlots())) {
            sendFeedback(blockMenu.getLocation(), FeedbackType.NO_ENOUGH_SPACE);
            return null;
        }
        return outputs;
    }

    private boolean disabledOutput(ItemStack item, Player player, BlockMenu blockMenu, World world) {
        SlimefunItem sfi = SlimefunItem.getByItem(item);
        if (sfi != null && (sfi.isDisabled() || sfi.isDisabledIn(world))) {
            player.sendMessage(Lang.getString("messages.unsupported-operation.manual_crafter.disabled-output"));
            sendFeedback(blockMenu.getLocation(), FeedbackType.DISABLED_OUTPUT);
            return true;
        }
        return false;
    }

    private void finishCraft(SuperRecipe recipe, List<ItemStack> outputs, Player player, BlockMenu blockMenu, World world) {
        for (ItemStack item : outputs) {
            ItemStack left = BlockMenuUtil.pushItem(blockMenu, item, getOutputSlots());
            if (left != null && !left.getType().isAir()) {
                player.sendMessage(Lang.getString("messages.unsupported-operation.manual_crafter.full-output"));
                sendFeedback(blockMenu.getLocation(), FeedbackType.NO_ENOUGH_SPACE);
                world.dropItem(blockMenu.getLocation(), left);
            }
        }

        if (recipe.getConsumeEnergy() > 0) {
            removeCharge(blockMenu.getLocation(), recipe.getConsumeEnergy());
        }
        player.sendMessage(Lang.getString("messages.completed-operation.manual_crafter.success"));
        sendFeedback(blockMenu.getLocation(), FeedbackType.SUCCESS);
    }

    @Override
    @NotNull
    public EnergyNetComponentType getEnergyComponentType() {
        return EnergyNetComponentType.CONSUMER;
    }

    public abstract List<SuperRecipe> getRecipes();

    public abstract int[] getInputSlots();

    public abstract int[] getOutputSlots();

    public abstract int getHandleSlot();

    public abstract boolean isTransportable();

    public abstract Map<Integer, ItemStack> getBackgrounds();

    @SuppressWarnings("deprecation")
    public abstract @Nullable Map<Integer, ChestMenu.MenuClickHandler> getMenuClickHandlers();

    public abstract BlockPlaceHandler getMachineBlockPlaceHandler();

    public abstract BlockBreakHandler getMachineBlockBreakHandler();

    public abstract @Nullable BlockTicker getMachineBlockTicker();
}
