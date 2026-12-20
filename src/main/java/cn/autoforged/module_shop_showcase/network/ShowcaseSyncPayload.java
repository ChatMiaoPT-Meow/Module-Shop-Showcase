package cn.autoforged.module_shop_showcase.network;

import cn.autoforged.module_shop_showcase.data.ShowcasePatch;
import java.util.Map;

public record ShowcaseSyncPayload(long revision, Map<String, ShowcasePatch> entryPatches,
                                  Map<String, ShowcasePatch> blueprintPatches, boolean first, boolean last) {}
