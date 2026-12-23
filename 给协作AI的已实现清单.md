# 可复用基础功能清单（给协作 AI 看）

> 这份清单列的是**已经搭好、后续开发可以直接拿来用、不用重做**的基础功能和机制。
> 重点是「复用」：下面每一项都是底座，不是一次性内容。要加新东西时，在这些底座上扩展，不要另起炉灶。
> 核对依据：仓库 `src/main/java`、`src/main/resources` 的实际内容。

---

## 一、砂轮堆叠合成（最典型的可复用基础）

**已经具备的能力**（不用再做）：
- 砂轮两个输入槽可以放**堆叠物品**。原版砂轮每槽只能放 1 个，这条限制已绕过。
- 输入槽可以放骨头、燧石这类原版不接受的非修复 / 非附魔物品。
- 配方通过事件注册，输出可任意指定。

**底座构成**：
- `mixin/GrindstoneSlotMixin.java`：注入 `GrindstoneMenu$2` / `GrindstoneMenu$3` 的 `mayPlace`，放行骨头和燧石进入输入槽。
- `GrindstoneEvents.java`：用 Forge 官方事件 `GrindstoneEvent.OnPlaceItem` 检测两槽物品与数量，调用 `setOutput` 设置产物，顺序无关。

**怎么复用**：以后加任何砂轮配方，只要在 `GrindstoneEvents.onGrindstonePlace` 里加一条 `matches(...)` 判断 + `event.setOutput(...)` 即可。**不要去改输入槽的 Mixin，也不要重新造一套砂轮堆叠机制。**

**已用这个底座做的配方**：`骨头 ×2 + 燧石 ×1` → `活髓之柄 ×1`。

---

## 二、良田机制套件（可复用到任何作物）

**已经具备的能力**（不用再做）：
- 良田 `rich_soil` 继承原版农田，水分 0~7 分三档贴图：0~3 干、4~6 湿、7 良。
- 任何继承 `CropBlock` 的作物，**只要种在良田上就自动享受生长加成**，不用为新作物单独写逻辑。
- 良田上破坏成熟作物自动额外掉落一份（产量翻倍），对新作物同样生效。
- 干旱且无作物时，良田退化成普通湿农田（不是泥土，这是刻意设定，别改）。

**底座构成**：
- `mixin/CropBlockMixin.java`：注入 `getGrowthSpeed`，良田水分 7 时正下方 +4、周围每格 +1；湿档 +3 / 周围 +0.75；干档 +1 / 周围 +0.25。
- `ModEvents.onBreakCrop`：在 `BlockEvent.BreakEvent` 里判断下方是良田且作物成熟，额外掉一份。
- `RichSoilBlock.randomTick`：干旱退化逻辑。

**怎么复用**：新作物直接继承 `CropBlock`，挂到良田上即可，不需要重复写生长或产量逻辑。

---

## 三、掉落机制（可复用的模式）

**已经具备的能力**（不用再做）：
- 一套"挖坏工具 / 收割作物时，把材料掉在被挖方块位置并和方块掉落物一起出现"的稳定模式。

**底座构成**：
- `BlockEvent.BreakEvent` + `Block.popResource`（不是右键事件，也不是注入 `ItemStack` 私有方法）。
- 现成例子：`ModEvents.onWoodenPickaxeBreak` —— 主手原版木镐、这一下会把镐挖坏时，50% 概率掉落摧枯朽木。

**怎么复用**：以后要做"某工具损坏时掉材料"或"破坏某方块时额外掉落"，照这个模式加监听即可。注意踩过的坑：曾尝试注入 `ItemStack.applyDamage` 私有方法，打包后失效，已删除，别再走那条路。

---

## 四、创造栏与命名规范（可复用的约定）

- 三个创造栏已建好：`end_reverie_tab`「新末」（图标重实木）、`end_reverie_forge_tab`「新末神匠」（图标使徒之剑）、`end_reverie_nature_tab`「新末自然」（图标蓝宝石矿石，放各种矿石与刷怪蛋）。
- **约定：新材料默认放进「新末神匠」栏，矿物与刷怪蛋放「新末自然」栏**，注册时同步加进 `displayItems`；分栏细则见 `开发辅助手册.md`。
- 中文名、英文名要同时写进 `lang/zh_cn.json` 和 `lang/en_us.json`，否则显示成注册名。

---

## 五、工程技术方案（已经定好，别换）

这些是已经解决过的问题，改代码前先读，避免重做或踩坑：

1. **物品模型双文件**：1.21.11 必须同时写 `assets/<modid>/items/*.json` 和 `models/item/*.json`，只写后者会粉黑。每个物品都要两套。
2. **Mixin 用手工 refmap，不用插件**：`build.gradle` 里**没有** MixinGradle 插件（与 Gradle 9.5 不兼容）。用的是 `end_reverie.mixins.json` + `end_reverie.refmap.json` 手工维护。不要擅自加 MixinGradle 插件。
3. **配方 ingredient 新格式**：1.21.11 配方 key 用字符串简写，如 `"X": "minecraft:crafting_table"`，不要写成老式 `{"item": "..."}`。
4. **贴图透明背景**：物品贴图用 RGBA 透明，别存成 RGB 黑底（摧枯朽木踩过这个坑）。
5. **贴图风格**：参考形状 = 在原版基础上改一点，不是照搬。贴图先大概画，再由 Kscienfer 调整或直接采用。
6. **界面不要用中点「·」做分隔**。

---

## 六、环境与构建（跨设备协作）

- 构建命令（**JDK 路径是 Kscienfer 本机的，其他设备要改成自己的 JDK 21 / JDK 8 路径**）：
  ```bash
  JAVA_TOOL_OPTIONS='-Dorg.gradle.java.installations.paths=D:/JDK/jdk-21,D:/JDK/jdk8u514-b01' \
  JAVA_HOME='D:\JDK\jdk-21' \
  ./gradlew build --no-daemon --no-configuration-cache
  ```
- 产出 jar：`build/libs/end_reverie-0.2.1-alpha.jar`。
- 验证：构建成功后服务器跑到出现 `Done`，且日志无 `InvalidInjection` / `MixinApplyError` 即为通过。`timeout FAILURE`、netty / OS 检测异常是无关项。
- 详细环境说明见 `开发辅助手册.md`。

---

## 附：用上面底座已经做出来的东西（背景参考，不是清单重点）

重实木（9 工作台压 1、硬度 4、难燃耐烧、燃料 600 tick）、良田、使徒之剑（+100 伤害、下界合金耐久、不可破盾格挡）、摧枯朽木、影化粉、黑曜之泪、活髓之柄。注册名与中文名对照见 `lang/zh_cn.json`。

架构决定：主体是**一个模组持续更新**，未来扩展做 DLC，不拆成多个配套模组；章节内容用标签 / 开关控制，不要按章节拆 modid。
