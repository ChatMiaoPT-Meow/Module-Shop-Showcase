# Module-Shop: Showcase 1.1.0 (Forge 1.20.1)

适用于 Minecraft 1.20.1、Forge 47.4.9 和 Module-Shop 2.1.0（API 1.9.0+）。客户端安装 AtomLib 0.4.0 后启用编辑菜单和 Skia 浮窗。未加载 AtomLib 时只注册展示提供者。附属不添加页面。

## 使用

解锁管理员权限后，右键已揭示的商品。编辑默认只影响该条目，切换到同款蓝图时会重新加载蓝图内容。重命名与介绍留空、链接全部删除均表示显式清空该字段。恢复默认展示会移除所选作用域的整条覆写。批量清空仅移除单条覆写，蓝图继续生效。

介绍支持换行与 § 颜色。原版输入框过滤 §，可以输入 &a 等颜色代码，保存时自动转换。展示图确认前只在本地预览。预览限制 32 MiB 和 6400 万像素，上传检查由主体媒体 API 执行。单次批量最多 512 条，仍需满足请求大小限制。

在商品上停留 300 毫秒后移入详情窗，滚轮翻阅介绍，点击图片进入灯箱。按 Shift 查看原版提示，按 Esc 逐层退出。外链只接受 HTTPS，打开前由 Minecraft 二次确认。

## 整合包预设

可选文件 `config/module_shop_showcase/defaults.json` 使用与模板扩展 `module_shop_showcase` 相同的结构。每次启动首次读取世界数据时按键补缺，已有键整条保留。若移除了某条覆写，而预设仍含该键，下次启动会再次补入。模板导入则替换整个绑定表。请使用主体 API 编码的实际条目键和蓝图键。

```json
{
  "entryPatches": {
    "mall|example": {
      "displayName": {"state": "SET", "value": "旅行套装"},
      "mediaId": {"state": "INHERIT"},
      "description": {"state": "SET", "value": "§a适合远行\\n含备用工具"},
      "links": {"state": "SET", "value": [{"label": "使用说明", "url": "https://example.org/guide"}]}
    }
  },
  "blueprintPatches": {
    "example:variant": {
      "description": {"state": "CLEAR"}
    }
  }
}
```

省略字段等同 INHERIT。SET 必须提供 value。CLEAR 不带 value。mediaId 使用主体媒体库中已有文件的 64 位小写 SHA-256，媒体统一保存在 `config/module_shop/media/`。世界数据保存在主世界的 `data/module_shop_showcase.dat`。

## 构建

使用 Java 17，在仓库根目录运行 `./gradlew test build`。编译依赖 `libs/atomlib-1.20.1-forge-0.4.0.jar` 与 `module_shop-2.1.0-api.jar`（可通过 `-Pmodule_shop_api_jar=<路径>` 或 `-Pmodule_shop_root=<主仓目录>` 指定）。游戏内联调需要主体运行时。模板入口由主体鉴权，附属的玩家修改和影响数查询另行要求解锁管理员权限。同步表供客户端按揭示状态解析，不能用于对修改过的客户端保密。
