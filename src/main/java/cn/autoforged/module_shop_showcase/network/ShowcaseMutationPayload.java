package cn.autoforged.module_shop_showcase.network;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import java.util.List;

public record ShowcaseMutationPayload(Scope targetScope, String entryKey, String blueprintKey,
                                      Op op, String payloadJson, List<String> batchEntryKeys) implements CustomPacketPayload {
    public enum Scope { ENTRY, BLUEPRINT }
    public enum Op { SET_NAME, SET_MEDIA, SET_DESC, SET_LINKS, RESET_SCOPE, BATCH_SET_MEDIA, BATCH_CLEAR }
    public static final Type<ShowcaseMutationPayload> TYPE = ShowcaseNetwork.type("mutation");
    @Override public Type<ShowcaseMutationPayload> type() { return TYPE; }
}
