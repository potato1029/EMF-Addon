package ir.realsmp.emfaddon;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class EMFAddonPlugin extends JavaPlugin implements Listener, TabCompleter {
    private NamespacedKey actionKey;
    private NamespacedKey idKey;
    private final Map<UUID, String> weightPrompts = new ConcurrentHashMap<>();
    private final Map<UUID, Inventory> openMenus = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        actionKey = new NamespacedKey(this, "menu_action");
        idKey = new NamespacedKey(this, "catch_id");
        Bukkit.getPluginManager().registerEvents(this, this);
        if (getCommand("fish") != null) getCommand("fish").setTabCompleter(this);
        getLogger().info("Enabled. Waiting for EvenMoreFish 2.6.0 integration.");
        try {
            ensureManagedDirectory();
            for (String id : customIds()) writeManagedRarity(id);
            reloadEmfRarities();
        } catch (Exception ex) {
            getLogger().severe("Could not initialise EMF rarity integration: " + ex.getMessage());
            ex.printStackTrace();
        }
    }

    @Override
    public void onDisable() {
        weightPrompts.clear();
        openMenus.clear();
    }

    private String msg(String path) {
        return color(getConfig().getString("messages.prefix", "") + getConfig().getString(path, ""));
    }

    private String color(String input) {
        return org.bukkit.ChatColor.translateAlternateColorCodes('&',
                input.replaceAll("<gradient:[^>]+>", "").replace("</gradient>", "")
                     .replace("<bold>", "").replace("</bold>", "")
                     .replace("<aqua>", "").replace("</aqua>", "")
                     .replace("<green>", "").replace("</green>", "")
                     .replace("<yellow>", "").replace("</yellow>", "")
                     .replace("<red>", "").replace("</red>", "")
                     .replace("<white>", "").replace("</white>", "")
                     .replace("<gray>", "").replace("</gray>", "")
                     .replace("<dark_gray>", "").replace("</dark_gray>", ""));
    }

    private boolean admin(CommandSender sender) {
        if (sender.hasPermission("emfaddon.admin")) return true;
        sender.sendMessage(msg("messages.no-permission"));
        return false;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("fish")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("This command can only be used in-game.");
                return true;
            }
            if (args.length != 1) {
                player.sendMessage(color("&eUsage: /fish <sell|journal>"));
                return true;
            }
            if (args[0].equalsIgnoreCase("sell")) {
                Bukkit.dispatchCommand(player, "emf shop");
            } else if (args[0].equalsIgnoreCase("journal")) {
                Bukkit.dispatchCommand(player, "emf journal");
            } else {
                player.sendMessage(color("&eUsage: /fish <sell|journal>"));
            }
            return true;
        }

        if (command.getName().equalsIgnoreCase("fishingadmin")) {
            if (!admin(sender)) return true;
            if (!(sender instanceof Player player)) {
                sender.sendMessage("This command can only be used in-game.");
                return true;
            }
            openAdmin(player);
            return true;
        }
        return false;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!command.getName().equalsIgnoreCase("fish")) return Collections.emptyList();
        if (args.length == 1) {
            String typed = args[0].toLowerCase(Locale.ROOT);
            return List.of("sell", "journal").stream()
                    .filter(option -> option.startsWith(typed))
                    .toList();
        }
        return Collections.emptyList();
    }

    private void openAdmin(Player player) {
        AdminHolder holder = new AdminHolder();
        Inventory inv = Bukkit.createInventory(holder, 54, color("&0EMF Addon &8| &bCustom Catches"));
        holder.inventory = inv;
        ItemStack filler = item(Material.GRAY_STAINED_GLASS_PANE, "&r", List.of());
        for (int i = 0; i < 54; i++) inv.setItem(i, filler);

        inv.setItem(49, button(Material.EMERALD, "&a&lADD HELD ITEM",
                List.of("&7Adds a copy of your main-hand item.", "&7All item metadata is preserved.", "", "&eClick to add."), "add", null));
        inv.setItem(45, button(Material.PAPER, "&b&lINFO",
                List.of("&7Left-click a catch: edit weight", "&7Right-click: enable / disable", "&7Shift + right-click: remove", "", "&8Weight is relative in EMF."), "info", null));
        inv.setItem(53, button(Material.BARRIER, "&c&lCLOSE", List.of("&7Close this menu."), "close", null));

        List<String> ids = customIds();
        int slot = 0;
        for (String id : ids) {
            if (slot >= 45) break;
            ConfigurationSection sec = getConfig().getConfigurationSection("custom-items." + id);
            if (sec == null) continue;
            ItemStack stack = sec.getItemStack("item");
            if (stack == null || stack.getType().isAir()) continue;
            ItemStack display = stack.clone();
            ItemMeta meta = display.getItemMeta();
            if (meta != null) {
                List<String> lore = new ArrayList<>();
                lore.add(color("&8ID: &7" + id));
                lore.add(color("&8Weight: &b" + sec.getDouble("weight", 1.0)));
                lore.add(color(sec.getBoolean("enabled", true) ? "&aEnabled" : "&cDisabled"));
                lore.add(color("&eLeft: edit weight"));
                lore.add(color("&eRight: toggle"));
                lore.add(color("&cShift-right: remove"));
                meta.setLore(lore);
                meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, id);
                display.setItemMeta(meta);
            }
            inv.setItem(slot++, display);
        }
        openMenus.put(player.getUniqueId(), inv);
        player.openInventory(inv);
    }

    private ItemStack button(Material material, String name, List<String> lore, String action, String id) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(color(name));
        meta.setLore(lore.stream().map(this::color).toList());
        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, action);
        if (id != null) meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, id);
        stack.setItemMeta(meta);
        return stack;
    }

    private ItemStack item(Material material, String name, List<String> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(color(name));
        meta.setLore(lore);
        stack.setItemMeta(meta);
        return stack;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof AdminHolder)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() != top) return;
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType().isAir() || !clicked.hasItemMeta()) return;
        ItemMeta meta = clicked.getItemMeta();
        String action = meta.getPersistentDataContainer().get(actionKey, PersistentDataType.STRING);
        if ("close".equals(action)) {
            player.closeInventory();
            return;
        }
        if ("add".equals(action)) {
            addHeldItem(player);
            openAdmin(player);
            return;
        }
        String id = meta.getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
        if (id == null || !getConfig().isConfigurationSection("custom-items." + id)) return;

        if (event.isShiftClick() && event.isRightClick()) {
            getConfig().set("custom-items." + id, null);
            saveConfig();
            deleteManagedRarity(id);
            reloadEmfRarities();
            player.sendMessage(msg("messages.removed"));
            openAdmin(player);
        } else if (event.isRightClick()) {
            boolean enabled = !getConfig().getBoolean("custom-items." + id + ".enabled", true);
            getConfig().set("custom-items." + id + ".enabled", enabled);
            saveConfig();
            try {
                writeManagedRarity(id);
                reloadEmfRarities();
                player.sendMessage(msg(enabled ? "messages.enabled" : "messages.disabled"));
            } catch (Exception ex) {
                player.sendMessage(color("&cCould not update EMF rarity. Check console."));
                getLogger().severe("Could not toggle custom catch " + id + ": " + ex.getMessage());
            }
            openAdmin(player);
        } else if (event.isLeftClick()) {
            weightPrompts.put(player.getUniqueId(), id);
            player.closeInventory();
            player.sendMessage(msg("messages.prompt-weight"));
        }
    }

    private void addHeldItem(Player player) {
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held.getType().isAir()) {
            player.sendMessage(msg("messages.item-required"));
            return;
        }
        String id = "custom_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        getConfig().set("custom-items." + id + ".item", held.clone());
        getConfig().set("custom-items." + id + ".name", held.hasItemMeta() && held.getItemMeta().hasDisplayName()
                ? held.getItemMeta().getDisplayName() : held.getType().name());
        getConfig().set("custom-items." + id + ".weight", getConfig().getDouble("settings.fish-weight", 1.0));
        getConfig().set("custom-items." + id + ".enabled", true);
        saveConfig();
        try {
            writeManagedRarity(id);
            reloadEmfRarities();
            player.sendMessage(msg("messages.added").replace("{name}", getConfig().getString("custom-items." + id + ".name", id)));
        } catch (Exception ex) {
            getLogger().severe("Failed to add custom item " + id + ": " + ex.getMessage());
            player.sendMessage(color("&cCould not register item with EvenMoreFish. Check console."));
        }
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        String id = weightPrompts.remove(player.getUniqueId());
        if (id == null) return;
        event.setCancelled(true);
        String input = event.getMessage().trim();
        if (input.equalsIgnoreCase("cancel")) {
            player.sendMessage(color("&7Weight edit cancelled."));
            return;
        }
        double weight;
        try {
            weight = Double.parseDouble(input);
            if (!Double.isFinite(weight) || weight <= 0) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            player.sendMessage(msg("messages.invalid-weight"));
            weightPrompts.put(player.getUniqueId(), id);
            return;
        }
        Bukkit.getScheduler().runTask(this, () -> {
            if (!getConfig().isConfigurationSection("custom-items." + id)) return;
            getConfig().set("custom-items." + id + ".weight", weight);
            saveConfig();
            try {
                writeManagedRarity(id);
                reloadEmfRarities();
                player.sendMessage(msg("messages.saved"));
            } catch (Exception ex) {
                player.sendMessage(color("&cSave failed. Check console."));
                getLogger().severe("Weight update failed: " + ex.getMessage());
            }
            openAdmin(player);
        });
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof AdminHolder) {
            openMenus.remove(event.getPlayer().getUniqueId());
        }
    }

    private List<String> customIds() {
        ConfigurationSection section = getConfig().getConfigurationSection("custom-items");
        if (section == null) return new ArrayList<>();
        return new ArrayList<>(section.getKeys(false));
    }

    private File managedDirectory() {
        return new File(Bukkit.getPluginManager().getPlugin("EvenMoreFish").getDataFolder(), "rarities");
    }

    private void ensureManagedDirectory() throws IOException {
        File dir = managedDirectory();
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("Cannot create " + dir);
    }

    private void writeManagedRarity(String id) throws Exception {
        ConfigurationSection sec = getConfig().getConfigurationSection("custom-items." + id);
        if (sec == null) return;
        File dir = managedDirectory();
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("Cannot create rarity directory");
        File file = new File(dir, "emfaddon_" + id + ".yml");
        if (!sec.getBoolean("enabled", true)) {
            if (file.exists() && !file.delete()) throw new IOException("Cannot disable rarity file " + file);
            return;
        }
        ItemStack stack = sec.getItemStack("item");
        if (stack == null || stack.getType().isAir()) throw new IllegalStateException("Stored item is missing");
        String rawNbt = serializeWithEmf(stack);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("id", "emfaddon_" + id);
        yaml.set("disabled", false);
        yaml.set("format", getConfig().getString("settings.format", "<aqua>{name}"));
        yaml.set("weight", sec.getDouble("weight", 1.0));
        yaml.set("catch-type", getConfig().getString("settings.catch-type", "BOTH"));
        yaml.set("journal", getConfig().getBoolean("settings.journal", true));
        yaml.set("set-worth", getConfig().getDouble("settings.set-worth", 0.0));
        yaml.set("worth-multiplier", getConfig().getDouble("settings.worth-multiplier", 1.0));
        String fishId = "EMFAddonCatch";
        yaml.set("fish." + fishId + ".item.raw-nbt", rawNbt);
        yaml.set("fish." + fishId + ".catch-type", getConfig().getString("settings.catch-type", "BOTH"));
        yaml.set("fish." + fishId + ".journal", getConfig().getBoolean("settings.journal", true));
        yaml.set("fish." + fishId + ".track-in-database", getConfig().getBoolean("settings.track-in-database", true));
        yaml.set("fish." + fishId + ".set-worth", getConfig().getDouble("settings.set-worth", 0.0));
        yaml.set("fish." + fishId + ".weight", 1.0);
        yaml.save(file);
    }

    private String serializeWithEmf(ItemStack stack) throws Exception {
        Class<?> pluginClass = Class.forName("com.oheers.fish.EvenMoreFish");
        Object emf = pluginClass.getMethod("getInstance").invoke(null);
        Method providerGetter = Arrays.stream(pluginClass.getMethods())
                .filter(m -> m.getName().toLowerCase(Locale.ROOT).contains("versionprovider")
                        || m.getName().toLowerCase(Locale.ROOT).contains("version_provider"))
                .filter(m -> m.getParameterCount() == 0).findFirst()
                .orElseThrow(() -> new NoSuchMethodException("EvenMoreFish version provider getter"));
        Object provider = providerGetter.invoke(emf);
        Method serializer = provider.getClass().getMethod("serializeItemStack", ItemStack.class);
        return (String) serializer.invoke(provider, stack);
    }

    private void deleteManagedRarity(String id) {
        File file = new File(managedDirectory(), "emfaddon_" + id + ".yml");
        if (file.exists() && !file.delete()) getLogger().warning("Could not delete " + file);
    }

    private void reloadEmfRarities() {
        try {
            Class<?> managerClass = Class.forName("com.oheers.fish.fishing.items.FishManager");
            Object manager = managerClass.getMethod("getInstance").invoke(null);
            managerClass.getMethod("reload").invoke(manager);
            getLogger().info("EvenMoreFish rarity manager reloaded.");
        } catch (Exception ex) {
            throw new IllegalStateException("Could not reload EvenMoreFish FishManager", ex);
        }
    }

    private static final class AdminHolder implements InventoryHolder {
        private Inventory inventory;
        @Override public Inventory getInventory() { return inventory; }
    }
}
