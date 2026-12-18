package cn.autoforged.module_shop_showcase.network;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import cn.autoforged.module_shop_showcase.data.ShowcasePatch;
import java.util.Map;

public record ShowcaseSyncPayload(long revision, Map<String, ShowcasePatch> entryPatches,
                                  Map<String, ShowcasePatch> blueprintPatches, boolean first, boolean last) implements CustomPacketPayload {
    public static final Type<ShowcaseSyncPayload> TYPE = ShowcaseNetwork.type("sync");
    @Override public Type<ShowcaseSyncPayload> type() { return TYPE; }
}
