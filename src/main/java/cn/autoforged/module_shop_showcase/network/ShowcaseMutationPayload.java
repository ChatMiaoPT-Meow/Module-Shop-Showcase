package cn.autoforged.module_shop_showcase.network;

import java.util.List;

public record ShowcaseMutationPayload(Scope targetScope, String entryKey, String blueprintKey,
                                      Op op, String payloadJson, List<String> batchEntryKeys) {
    public enum Scope { ENTRY, BLUEPRINT }
    public enum Op { SET_NAME, SET_MEDIA, SET_DESC, SET_LINKS, RESET_SCOPE, BATCH_SET_MEDIA, BATCH_CLEAR }
}
