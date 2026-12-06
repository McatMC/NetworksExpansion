package com.ytdd9527.networksexpansion.core.machines;

import com.balugaq.netex.api.data.SuperRecipe;
import com.balugaq.netex.utils.Scheduling;
import com.ytdd9527.networksexpansion.core.managers.ConfigManager;
import com.ytdd9527.networksexpansion.core.services.LocalizationService;
import io.github.sefiraat.networks.Networks;
import io.github.sefiraat.networks.events.NetworkCraftEvent;
import io.github.sefiraat.networks.managers.SupportedPluginManager;
import io.github.thebusybiscuit.slimefun4.api.items.ItemGroup;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.core.handlers.BlockBreakHandler;
import io.github.thebusybiscuit.slimefun4.core.handlers.BlockPlaceHandler;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.jar.JarFile;
import me.mrCookieSlime.CSCoreLibPlugin.general.Inventory.ChestMenu;
import me.mrCookieSlime.Slimefun.Objects.handlers.BlockTicker;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenuPreset;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.java.JavaPluginLoader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManualCraftTransactionTest {
    @TempDir Path directory;
    private ServerMock server;
    private Slimefun slimefun;
    private TestNetworks networks;
    private TestCrafter crafter;
    private BlockMenu menu;
    private PlayerMock player;

    @BeforeEach
    void setUp() throws Exception {
        server = MockBukkit.mock();
        try (JarFile jar = new JarFile(Path.of(Slimefun.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toFile())) {
            slimefun = new Slimefun(new JavaPluginLoader(server),
                new PluginDescriptionFile(jar.getInputStream(jar.getJarEntry("plugin.yml"))),
                directory.resolve("Slimefun").toFile(), directory.resolve("Slimefun.jar").toFile());
        }
        server.getPluginManager().registerLoadedPlugin(slimefun);
        server.getPluginManager().enablePlugin(slimefun);
        networks = MockBukkit.loadSimple(TestNetworks.class);
        player = server.addPlayer();
        crafter = new TestCrafter();
        crafter.postRegister();
        menu = new BlockMenu(BlockMenuPreset.getPreset(crafter.getId()),
            server.addSimpleWorld("crafts").getBlockAt(0, 64, 0).getLocation());
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void shapedCancellationKeepsEveryIngredientAndEnergy() {
        menu.replaceExistingItem(0, new ItemStack(Material.OAK_PLANKS, 2));
        listen(event -> event.setCancelled(true));
        assertFalse(crafter.shapedCraft(recipe(true, 2, new ItemStack(Material.STICK, 4)), player, menu));
        assertInputAndEnergy(2, 100);
        assertNull(menu.getItemInSlot(18));
    }

    @Test
    void shapelessCancellationKeepsSplitStacks() {
        menu.replaceExistingItem(0, new ItemStack(Material.OAK_PLANKS));
        menu.replaceExistingItem(2, new ItemStack(Material.OAK_PLANKS));
        listen(event -> event.setCancelled(true));
        assertFalse(crafter.shapelessCraft(recipe(false, 2, new ItemStack(Material.STICK, 4)), player, menu));
        assertEquals(1, menu.getItemInSlot(0).getAmount());
        assertEquals(1, menu.getItemInSlot(2).getAmount());
        assertEquals(100, crafter.charge);
    }

    @Test
    void cancellingSecondOutputDoesNotCommitTheFirst() {
        menu.replaceExistingItem(0, new ItemStack(Material.OAK_PLANKS, 2));
        AtomicInteger events = new AtomicInteger();
        listen(event -> { if (events.incrementAndGet() == 2) event.setCancelled(true); });
        SuperRecipe recipe = new SuperRecipe(true, new ItemStack[] {new ItemStack(Material.OAK_PLANKS, 2)},
            new ItemStack[] {new ItemStack(Material.STICK, 4), new ItemStack(Material.BOWL)}, 10);
        assertFalse(crafter.shapedCraft(recipe, player, menu));
        assertEquals(2, events.get());
        assertInputAndEnergy(2, 100);
        assertNull(menu.getItemInSlot(18));
    }

    @Test
    void nullOutputDoesNotConsumeInputs() {
        menu.replaceExistingItem(0, new ItemStack(Material.OAK_PLANKS, 2));
        listen(event -> event.setOutput(null));
        assertFalse(crafter.shapedCraft(recipe(true, 2, new ItemStack(Material.STICK, 4)), player, menu));
        assertInputAndEnergy(2, 100);
    }

    @Test
    void changedOutputIsCapacityCheckedBeforeConsumption() {
        menu.replaceExistingItem(0, new ItemStack(Material.OAK_PLANKS, 2));
        menu.replaceExistingItem(18, new ItemStack(Material.STICK, 60));
        listen(event -> event.setOutput(new ItemStack(Material.STICK, 5)));
        assertFalse(crafter.shapedCraft(recipe(true, 2, new ItemStack(Material.STICK, 4)), player, menu));
        assertInputAndEnergy(2, 100);
        assertEquals(60, menu.getItemInSlot(18).getAmount());
    }

    @Test
    void repeatedShapelessIngredientsCannotReuseOneItem() {
        menu.replaceExistingItem(0, new ItemStack(Material.OAK_PLANKS));
        SuperRecipe recipe = new SuperRecipe(false,
            new ItemStack[] {new ItemStack(Material.OAK_PLANKS), new ItemStack(Material.OAK_PLANKS)},
            new ItemStack(Material.STICK, 4), 10);
        assertFalse(crafter.shapelessCraft(recipe, player, menu));
        assertInputAndEnergy(1, 100);
        assertNull(menu.getItemInSlot(18));
    }

    @Test
    void shapelessSuccessConsumesOnlyPlannedAmountsAndChargesOnce() {
        menu.replaceExistingItem(0, new ItemStack(Material.OAK_PLANKS));
        menu.replaceExistingItem(2, new ItemStack(Material.OAK_PLANKS, 3));
        assertTrue(crafter.shapelessCraft(recipe(false, 2, new ItemStack(Material.STICK, 4)), player, menu));
        assertTrue(menu.getItemInSlot(0) == null || menu.getItemInSlot(0).getAmount() == 0);
        assertEquals(2, menu.getItemInSlot(2).getAmount());
        assertEquals(4, menu.getItemInSlot(18).getAmount());
        assertEquals(90, crafter.charge);
    }

    @Test
    void recipeOutputTemplateIsNotConsumedBySuccessfulCraft() {
        menu.replaceExistingItem(0, new ItemStack(Material.OAK_PLANKS, 4));
        ItemStack output = new ItemStack(Material.STICK, 4);
        SuperRecipe recipe = recipe(true, 2, output);
        assertTrue(crafter.shapedCraft(recipe, player, menu));
        assertTrue(crafter.shapedCraft(recipe, player, menu));
        assertEquals(8, menu.getItemInSlot(18).getAmount());
        assertEquals(4, output.getAmount());
        assertEquals(80, crafter.charge);
    }

    private SuperRecipe recipe(boolean shaped, int input, ItemStack output) {
        return new SuperRecipe(shaped, new ItemStack[] {new ItemStack(Material.OAK_PLANKS, input)}, output, 10);
    }

    private void assertInputAndEnergy(int amount, int energy) {
        assertEquals(amount, menu.getItemInSlot(0).getAmount());
        assertEquals(energy, crafter.charge);
    }

    private void listen(Consumer<NetworkCraftEvent> listener) {
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler public void craft(NetworkCraftEvent event) { listener.accept(event); }
        }, networks);
    }

    public static class TestNetworks extends Networks {
        @Override public void onEnable() {
            try {
                field("instance", this);
                getConfig().set("use-bukkit-item-comparison", true);
                field("configManager", new ConfigManager());
                field("localizationService", new LocalizationService(this) {
                    @Override public String getString(String path) { return path; }
                });
                Scheduling.initialize(this);
                Field supported = SupportedPluginManager.class.getDeclaredField("instance");
                supported.setAccessible(true);
                supported.set(null, null);
                field("supportedPluginManager", new SupportedPluginManager());
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
        }
        @Override public void onDisable() {}
        private void field(String name, Object value) throws ReflectiveOperationException {
            Field field = Networks.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(this, value);
        }
    }

    private final class TestCrafter extends AbstractManualCrafter {
        private int charge = 100;
        TestCrafter() {
            super(new ItemGroup(new NamespacedKey(slimefun, "manual_test"), new ItemStack(Material.CRAFTING_TABLE)),
                new SlimefunItemStack("TEST_MANUAL_TRANSACTION", Material.CRAFTING_TABLE, "Test crafter"),
                RecipeType.ENHANCED_CRAFTING_TABLE, new ItemStack[9]);
        }
        @Override public List<SuperRecipe> getRecipes() { return List.of(); }
        @Override public int[] getInputSlots() { return new int[] {0, 1, 2}; }
        @Override public int[] getOutputSlots() { return new int[] {18}; }
        @Override public int getHandleSlot() { return 17; }
        @Override public boolean isTransportable() { return true; }
        @Override public Map<Integer, ItemStack> getBackgrounds() { return Map.of(26, new ItemStack(Material.GRAY_STAINED_GLASS_PANE)); }
        @Override public Map<Integer, ChestMenu.MenuClickHandler> getMenuClickHandlers() { return null; }
        @Override public BlockPlaceHandler getMachineBlockPlaceHandler() { return null; }
        @Override public BlockBreakHandler getMachineBlockBreakHandler() { return null; }
        @Override public BlockTicker getMachineBlockTicker() { return null; }
        @Override public int getCapacity() { return 100; }
        @Override public int getCharge(Location location) { return charge; }
        @Override public void removeCharge(Location location, int amount) { charge -= amount; }
    }
}
