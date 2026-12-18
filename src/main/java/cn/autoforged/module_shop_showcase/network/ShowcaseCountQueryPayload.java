package cn.autoforged.module_shop_showcase.network;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ShowcaseCountQueryPayload(long request, String blueprintKey) implements CustomPacketPayload {
    public static final Type<ShowcaseCountQueryPayload> TYPE = ShowcaseNetwork.type("countquery");
    @Override public Type<ShowcaseCountQueryPayload> type() { return TYPE; }
}
