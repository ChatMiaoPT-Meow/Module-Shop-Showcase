package cn.autoforged.module_shop_showcase.data;

import cn.autoforged.module_shop.api.ModuleShopApi;
import cn.autoforged.module_shop.api.catalog.ShopScope;
import cn.autoforged.module_shop.api.identity.*;
import com.google.gson.*;
import com.mojang.logging.LogUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Stream;

public final class ShowcaseSavedData extends SavedData {
    public static final Gson JSON = new Gson();
    private Map<String, ShowcasePatch> entryPatches = Map.of();
    private Map<String, ShowcasePatch> blueprintPatches = Map.of();
    private long revision;
    private boolean defaultsChecked;

    public record Table(Map<String, ShowcasePatch> entryPatches, Map<String, ShowcasePatch> blueprintPatches) {}
    public Table table() { return new Table(entryPatches, blueprintPatches); }
    public long revision() { return revision; }

    public static ShowcaseSavedData get(MinecraftServer server) {
        var data = server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(ShowcaseSavedData::new, ShowcaseSavedData::load), "module_shop_showcase");
        if (!data.defaultsChecked) {
            data.defaultsChecked = true;
            var file = FMLPaths.CONFIGDIR.get().resolve("module_shop_showcase/defaults.json");
            if (Files.isRegularFile(file)) {
                try {
                    data.importJson(JsonParser.parseString(Files.readString(file)).getAsJsonObject(), true, true);
                } catch (IOException | RuntimeException ex) {
                    LogUtils.getLogger().warn("Cannot import showcase defaults", ex);
                }
            }
        }
        return data;
    }

    public static String checkKey(String key, boolean blueprint) {
        if (key == null || key.length() > 1024 || key.codePoints().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Invalid key");
        String encoded = blueprint ? BlueprintKey.parse(key).filter(BlueprintKey::isValid).orElseThrow().encode()
                : EntryKey.parse(key).filter(EntryKey::isValid).orElseThrow().encode();
        if (!encoded.equals(key)) throw new IllegalArgumentException("Noncanonical key");
        return key;
    }

    public void replace(Table table, boolean checkMedia) {
        var entries = Map.copyOf(table.entryPatches());
        var blueprints = Map.copyOf(table.blueprintPatches());
        entries.keySet().forEach(k -> checkKey(k, false));
        blueprints.keySet().forEach(k -> checkKey(k, true));
        if (checkMedia) collect(new Table(entries, blueprints), id -> {
            if (!ModuleShopApi.media().exists(id)) throw new IllegalArgumentException("Missing media");
        });
        revision = Math.incrementExact(revision);
        entryPatches = entries;
        blueprintPatches = blueprints;
        setDirty();
    }

    public JsonObject exportJson() { return JSON.toJsonTree(table()).getAsJsonObject(); }

    public void importJson(JsonObject obj, boolean defaults, boolean checkMedia) {
        if (!(obj.get("entryPatches") instanceof JsonObject || obj.get("blueprintPatches") instanceof JsonObject)
                || obj.has("entryPatches") && !obj.get("entryPatches").isJsonObject()
                || obj.has("blueprintPatches") && !obj.get("blueprintPatches").isJsonObject())
            throw new IllegalArgumentException("Missing patch tables");
        Table raw = JSON.fromJson(obj, Table.class);
        Map<String, ShowcasePatch> entries = new HashMap<>(), blueprints = new HashMap<>();
        if (raw.entryPatches() != null) entries.putAll(raw.entryPatches());
        if (raw.blueprintPatches() != null) blueprints.putAll(raw.blueprintPatches());
        if (defaults) {
            entries.putAll(entryPatches);
            blueprints.putAll(blueprintPatches);
        }
        replace(new Table(entries, blueprints), checkMedia);
    }

    private static void collect(Table table, Consumer<String> out) {
        Stream.concat(table.entryPatches().values().stream(), table.blueprintPatches().values().stream())
                .map(p -> p.mediaId().value()).filter(Objects::nonNull).distinct().forEach(out);
    }

    public void collectReferencedMediaIds(Consumer<String> out) { collect(table(), out); }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putByteArray("table", JSON.toJson(table()).getBytes(StandardCharsets.UTF_8));
        tag.putLong("revision", revision);
        return tag;
    }

    public static ShowcaseSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new ShowcaseSavedData();
        data.importJson(JsonParser.parseString(new String(tag.getByteArray("table"), StandardCharsets.UTF_8))
                .getAsJsonObject(), false, false);
        data.revision = Math.max(0, tag.getLong("revision"));
        data.setDirty(false);
        return data;
    }

    public static int countBlueprintMatches(MinecraftServer server, BlueprintKey key) {
        if (!server.isSameThread() || !key.isValid()) throw new IllegalArgumentException();
        int count = 0;
        for (var scope : List.of(ShopScope.MALL, ShopScope.DAILY_SHOP, ShopScope.DAILY_BUYBACK))
            for (var row : ModuleShopApi.catalog().entries(scope))
                if (BlueprintFingerprintRegistry.extract(row.stack()).filter(key::equals).isPresent()) count++;
        return count;
    }
}
