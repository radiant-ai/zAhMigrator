package fun.milkyway.zAhMigrator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public final class ZAhMigrator extends JavaPlugin {

    private Gson gson;

    @Override
    public void onEnable() {
        this.gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        Objects.requireNonNull(getCommand("zahm"), "Command 'zahm' not defined in plugin.yml").setTabCompleter(this);
        getDataFolder().mkdirs();
        getLogger().info("zAhMigrator enabled");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("zahm.admin")) {
            sender.sendMessage("You lack permission: zahm.admin");
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage("Usage: /zahm <prepare|load>");
            return true;
        }

        var sub = args[0].toLowerCase(Locale.ROOT);
        var pluginsDir = getDataFolder().getParentFile();
        var legacyItemsFile = new File(pluginsDir, "zAuctionHouseV3/items.json");
        var migrationFile = new File(getDataFolder(), "migration.json");

        try {
            switch (sub) {
                case "prepare" -> {
                    var count = prepareMigration(legacyItemsFile, migrationFile);
                    sender.sendMessage("Prepared migration for " + count + " item(s). Output: " + migrationFile.getAbsolutePath());
                }
                case "load" -> {
                    var count = loadMigration(migrationFile, legacyItemsFile);
                    sender.sendMessage("Loaded migration for " + count + " item(s). Wrote: " + legacyItemsFile.getAbsolutePath());
                }
                default -> sender.sendMessage("Unknown subcommand. Use: prepare | load");
            }
        } catch (Exception e) {
            sender.sendMessage("Error: " + e.getMessage());
            getLogger().severe("Migration error");
            e.printStackTrace();
        }

        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            var list = new ArrayList<String>();
            list.add("prepare");
            list.add("load");
            return list;
        }
        return List.of();
    }

    private int prepareMigration(File legacyItemsFile, File migrationFile) throws IOException {
        if (!legacyItemsFile.isFile()) {
            throw new IOException("Legacy items file not found: " + legacyItemsFile.getAbsolutePath());
        }

        var raw = Files.readString(legacyItemsFile.toPath(), StandardCharsets.UTF_8);
        var rootElement = JsonParser.parseString(raw);
        if (!rootElement.isJsonObject()) {
            throw new IOException("Invalid legacy JSON: root is not an object");
        }
        var rootObj = rootElement.getAsJsonObject();
        var processed = 0;

        var modernItemsArray = migrateLegacySectionToModern(rootObj, "items");
        processed += modernItemsArray.size();
        var modernExpiredArray = migrateLegacySectionToModern(rootObj, "expiredItems");
        processed += modernExpiredArray.size();
        var modernBuyingArray = migrateLegacySectionToModern(rootObj, "buyingItems");
        processed += modernBuyingArray.size();
        var modernTransactionsArray = migrateLegacySectionToModern(rootObj, "transactions");
        processed += modernTransactionsArray.size();

        var outRoot = new JsonObject();
        outRoot.addProperty("format", "zahm-migration");
        outRoot.addProperty("formatVersion", 1);
        outRoot.addProperty("source", "zAuctionHouseV3");
        outRoot.addProperty("generatedAt", Instant.now().toEpochMilli());
        outRoot.add("items", modernItemsArray);
        outRoot.add("expiredItems", modernExpiredArray);
        outRoot.add("buyingItems", modernBuyingArray);
        outRoot.add("transactions", modernTransactionsArray);

        Files.createDirectories(migrationFile.getParentFile().toPath());
        Files.writeString(migrationFile.toPath(), gson.toJson(outRoot), StandardCharsets.UTF_8);
        return processed;
    }

    private int loadMigration(File migrationFile, File legacyItemsFile) throws IOException {
        if (!migrationFile.isFile()) {
            throw new IOException("Migration file not found: " + migrationFile.getAbsolutePath());
        }

        var raw = Files.readString(migrationFile.toPath(), StandardCharsets.UTF_8);
        var rootElement = JsonParser.parseString(raw);
        if (!rootElement.isJsonObject()) {
            throw new IOException("Invalid migration JSON: root is not an object");
        }
        var rootObj = rootElement.getAsJsonObject();
        var itemsElement = rootObj.get("items");
        if (itemsElement == null || !itemsElement.isJsonArray()) {
            throw new IOException("Invalid migration JSON: 'items' is missing or not an array");
        }
        var processed = 0;

        var itemsArray = itemsElement.getAsJsonArray();
        var legacyItemsAsStrings = migrateModernSectionToLegacy(itemsArray);
        processed += legacyItemsAsStrings.size();

        var legacyExpiredAsStrings = new JsonArray();
        var legacyBuyingAsStrings = new JsonArray();
        var legacyTransactionsAsStrings = new JsonArray();

        var expiredEl = rootObj.get("expiredItems");
        if (expiredEl != null && expiredEl.isJsonArray()) {
            legacyExpiredAsStrings = migrateModernSectionToLegacy(expiredEl.getAsJsonArray());
            processed += legacyExpiredAsStrings.size();
        }
        var buyingEl = rootObj.get("buyingItems");
        if (buyingEl != null && buyingEl.isJsonArray()) {
            legacyBuyingAsStrings = migrateModernSectionToLegacy(buyingEl.getAsJsonArray());
            processed += legacyBuyingAsStrings.size();
        }
        var transactionsEl = rootObj.get("transactions");
        if (transactionsEl != null && transactionsEl.isJsonArray()) {
            legacyTransactionsAsStrings = migrateModernSectionToLegacy(transactionsEl.getAsJsonArray());
            processed += legacyTransactionsAsStrings.size();
        }

        var outRoot = new JsonObject();
        outRoot.add("items", legacyItemsAsStrings);
        outRoot.add("expiredItems", legacyExpiredAsStrings);
        outRoot.add("buyingItems", legacyBuyingAsStrings);
        outRoot.add("transactions", legacyTransactionsAsStrings);

        Files.createDirectories(legacyItemsFile.getParentFile().toPath());
        Files.writeString(legacyItemsFile.toPath(), gson.toJson(outRoot), StandardCharsets.UTF_8);
        return processed;
    }

    private JsonArray migrateLegacySectionToModern(JsonObject legacyRoot, String sectionKey) {
        var out = new JsonArray();
        var section = legacyRoot.get(sectionKey);
        if (section == null || !section.isJsonArray()) return out;
        var arr = section.getAsJsonArray();
        var encoder = Base64.getEncoder();

        for (JsonElement element : arr) {
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                getLogger().warning("Skipping non-string element in legacy section '" + sectionKey + "'");
                continue;
            }
            var asString = element.getAsString();
            JsonElement parsed;
            try {
                parsed = JsonParser.parseString(asString);
            } catch (Exception e) {
                getLogger().warning("Skipping malformed JSON string in '" + sectionKey + "': " + e.getMessage());
                continue;
            }
            if (!parsed.isJsonObject()) {
                getLogger().warning("Skipping non-object JSON string in '" + sectionKey + "'");
                continue;
            }
            var obj = parsed.getAsJsonObject();
            var legacyEncoded = obj.get("item");
            if (legacyEncoded == null || !legacyEncoded.isJsonPrimitive()) {
                getLogger().warning("Section '" + sectionKey + "' object missing 'item'");
                continue;
            }
            var legacyBase64 = legacyEncoded.getAsString();
            var itemStack = Base64ItemStack.decode(legacyBase64);
            if (itemStack == null) {
                getLogger().warning("Failed to decode legacy item in '" + sectionKey + "'");
                continue;
            }
            var modernBytes = itemStack.serializeAsBytes();
            var modernBase64 = encoder.encodeToString(modernBytes);

            var migrated = new JsonObject();
            for (var entry : obj.entrySet()) {
                if (!entry.getKey().equals("item")) migrated.add(entry.getKey(), entry.getValue());
            }
            migrated.addProperty("item", modernBase64);
            out.add(migrated);
        }
        return out;
    }

    private JsonArray migrateModernSectionToLegacy(JsonArray modernArray) {
        var out = new JsonArray();
        for (JsonElement element : modernArray) {
            if (!element.isJsonObject()) {
                getLogger().warning("Skipping non-object element in migration array");
                continue;
            }
            var itemObj = element.getAsJsonObject();
            var modernEncoded = itemObj.get("item");
            if (modernEncoded == null || !modernEncoded.isJsonPrimitive()) {
                getLogger().warning("Object missing 'item' field; skipping");
                continue;
            }
            var modernBase64 = modernEncoded.getAsString();
            ItemStack itemStack;
            try {
                var bytes = Base64.getDecoder().decode(modernBase64);
                itemStack = ItemStack.deserializeBytes(bytes);
            } catch (Exception e) {
                getLogger().warning("Failed to deserialize modern item; skipping: " + e.getMessage());
                continue;
            }

            var legacyBase64 = Base64ItemStack.encode(itemStack);
            if (legacyBase64 == null) {
                getLogger().warning("Failed to encode legacy item; skipping");
                continue;
            }

            var legacyObj = new JsonObject();
            for (var entry : itemObj.entrySet()) {
                if (!entry.getKey().equals("item")) legacyObj.add(entry.getKey(), entry.getValue());
            }
            legacyObj.addProperty("item", legacyBase64);
            out.add(gson.toJson(legacyObj));
        }
        return out;
    }
}
