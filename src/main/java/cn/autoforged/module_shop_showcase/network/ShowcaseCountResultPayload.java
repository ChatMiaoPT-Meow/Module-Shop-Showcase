package cn.autoforged.module_shop_showcase.network;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ShowcaseCountResultPayload(long request, int count) implements CustomPacketPayload {
    public static final Type<ShowcaseCountResultPayload> TYPE = ShowcaseNetwork.type("countresult");
    @Override public Type<ShowcaseCountResultPayload> type() { return TYPE; }
}
