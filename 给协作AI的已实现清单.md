# 【给协作AI】已实现清单（通用框架与踩坑）

> 本文件只写**已经搭好的通用框架**和**做一类东西时踩过的坑**，不逐条罗列游戏内容。
> 最终实装内容清单见 `更新介绍.md`；协作规则、分栏细则与 FAQ 见 `开发辅助手册.md`。
> 核对依据：仓库 `src/main/java`、`src/main/resources` 的实际内容。

---

## 一、已搭好的通用框架（直接复用，不要另起炉灶）

### 1. 砂轮堆叠合成
- 能力：两输入槽可放堆叠物品；输入槽放行骨头、燧石等非修复/非附魔物品；事件注册配方，输出任意指定。
- 底座：`mixin/GrindstoneSlotMixin.java`（注入 `GrindstoneMenu$2` / `$3` 的 `mayPlace`）+ `GrindstoneEvents.java`（`GrindstoneEvent.OnPlaceItem` 按两槽物品与数量 `setOutput`，顺序无关）。
- 复用方式：在 `GrindstoneEvents.onGrindstonePlace` 里加一条 `matches(...)` + `event.setOutput(...)` 即可，**不要改输入槽 Mixin**。

### 2. 良田作物套件
- 能力：任何继承 `CropBlock` 的作物种在良田上自动获得生长加成，成熟破坏自动额外掉一份；干旱且无作物时退化为普通湿农田（刻意设定，别改）。
- 底座：`mixin/CropBlockMixin.java`（注入 `getGrowthSpeed`）、`ModEvents.onBreakCrop`（`BlockEvent.BreakEvent`）、`RichSoilBlock.randomTick`。
- 复用方式：新作物直接继承 `CropBlock` 挂到良田上，无需重复写生长或产量逻辑。

### 3. 方块破坏 / 物品损坏掉落模式
- 能力：把材料掉在被挖方块位置，与方块掉落物一起出现。
- 底座：`BlockEvent.BreakEvent` + `Block.popResource`。现成例子：`ModEvents.onWoodenPickaxeBreak`（木镐这一下会挖坏时 50% 掉摧枯朽木）。
- 复用方式：照此模式加监听即可。**别再注入 `ItemStack.applyDamage` 私有方法**——打包后失效，旧代码已删除。

### 4. 专用 5×5 工作台框架（新末终端）
- 底座：`terminal/ReverieTerminalRecipe.java`（数据驱动 5×5 有序配方，JSON 放在 `data/end_reverie/recipe/` 且 `"type": "end_reverie:reverie_terminal"`）、`EndReverieTerminalRegisters.java`、`ReverieTerminalMenu.java`（继承 `AbstractCraftingMenu`，`CraftingInput.of(5,5,items)`）、`ReverieTerminalScreen.java`、`ReverieTerminalBlockEntity.java`。
- 机制：菜单先查 `end_reverie:reverie_terminal` 配方类型，再查 `RecipeType.CRAFTING`；动力槽仅接受红石块，无动力时输出清空；动力槽物品写入方块实体 NBT，关界面保留。
- 复用方式：新增终端专用配方直接写 5×5 JSON（空格位用空格，不能用 `.`）；不要把普通配方塞进终端配方表。

### 5. 专用熔炉配方框架（炼狱厨子）
- 底座：`INFERNAL_CHEF_RECIPE_TYPES` / `INFERNAL_CHEF_RECIPE_SERIALIZERS`（`DeferredRegister` 注册）、`InfernalChefSmeltingRecipe`、`InfernalChefBlockEntity`（继承 `AbstractFurnaceBlockEntity`，双配方表查询：厨子专用优先，其次原版熔炼）。
- 复用方式：新专用烧炼配方写 `"type": "end_reverie:infernal_chef_smelting"`，格式同原版熔炼 JSON。

### 6. 其余可复用底座
- **世界生成放置过滤**：`GraniteAreaFilter` + `PLACEMENT_MODIFIER_TYPES`（`end_reverie:granite_area`），通过 `PlacementModifier` 自定义候选点条件，JSON 中直接挂到 `placement` 数组。
- **玩家持久属性 capability**：`AzureEyesCapability`（玩家实体 capability 序列化 + `PlayerEvent.Clone` 复制 + 登录/复活重套固定 ID 属性 modifier），适用于「吃道具获得永久属性且死亡不丢」。
- **双配方事件 / 自定义伤害类型 / 自定义状态效果**：`data/end_reverie/damage_type/*.json`、`VampireEffects.MOB_EFFECTS`，配 `lang` 键即可。
- **自定义结构**：`CainCastleStructure` / `WerewolfDenStructure` + `CainGraveyardRegions`（确定性网格划分墓地连通片，不依赖区块生成顺序或 SavedData）。

### 7. 创造栏与命名约定
- 五个栏：`end_reverie_forge_tab`「新末神匠」（图标使徒之剑，武器/工具/护甲/药水）、`end_reverie_stone_tab`「新末基石」（图标未知合金，材料/药引）、`end_reverie_nature_tab`「新末天然」（图标蓝宝石矿石，矿石/树木/菌类/刷怪蛋）、`end_reverie_module_tab`「新末模块」（图标新末终端，功能方块）、`end_reverie_tab`「新末」（图标重实木，其他）。
- **新增物品记得放好分类**：注册时同步加进对应栏的 `displayItems`，按上面用途归类；拿不准先问，别堆进主栏。
- 中英文名同时写 `lang/zh_cn.json` 和 `lang/en_us.json`，否则显示注册名。界面不要用中点「·」做分隔。

### 8. 自定义流体与末地生态特征框架
- **自定义流体**：`MoFluid`（`ForgeFlowingFluid` 的 `Source`/`Flowing` + `FluidType` 子类 + `LiquidBlock`），注册用 `FLUIDS`（`Registries.FLUID`）、`FLUID_TYPES`（`ForgeRegistries.Keys.FLUID_TYPES`）；`FluidType.Properties.canConvertToSource(false)` 控制流动不生成源，不传 `bucket` 则 `getBucket()` 返回 `Items.AIR`（桶舀不了）。客户端贴图在 `FluidType.initializeClient` 里用 `IClientFluidTypeExtensions` 提供 `Identifier`，方块渲染层设 `ChunkSectionLayer.TRANSLUCENT`。 幕湖用 `LakeSpec`：湖固定水位 `waterY=minH-2`（只采样椭圆岸线外扩 3 格内、外扩椭圆 ee>1.15 的点，`gen.getBaseHeight` 步长 2 取最低，避免外接方框角落把水位压太低），形状为随机朝向的椭圆且长轴 6~17、长宽比 1.5~2.8（偏河），`eAt` 对湖做 `e/(1+0.12·sin(2θ+wobA)+0.07·sin(3θ+wobB))²` 的低频角向起伏让岸线不规则，`contains` 另加逐列 ±0.08 抖动；`depthAt` 在 `1+(maxDepth-1)·sqrt(1-e)` 盆形上加逐列 jitter（±1.3×(0.3+0.7t)）及内部 12% 概率 +1~3 深坑，使盆底凹凸不平；河仍沿当地地表下切、按横向 e 做河心深两岸浅。
- **自定义世界特征**：`EndFungusFeature` 继承 `Feature<NoneFeatureConfiguration>`，覆写 `place(FeaturePlaceContext<...>)`（1.21.11 不是 `generate`/`FeatureContext`）；经 `FEATURES`（`Registries.FEATURE`）+ `configured_feature` + `placed_feature` + `forge:add_features` biome_modifier 注入指定群系。
- **草方块式地表扩展**：`CrimsonFungusStoneBlock.isFungusGround` 走 `end_reverie:crimson_fungus_ground` 标签，未来新群系地表方块加入该标签即可自动接入绯菌蔓延与紫颂果树生长判定。
- **原版结构加建**：`EndCityExpansionPiece`（自定义 `StructurePiece`，注册 `STRUCTURE_PIECE_TYPES` / `Registries.STRUCTURE_PIECE`）+ `EndCityStructureMixin` 在 `generatePieces` RETURN 注入；`postProcess` 按 chunk 多次调用，布局必须由 `origin` + `seed` 确定性生成，不能依赖传入的 `RandomSource`。
- **生物对方块反应**：`FungusEvents` 用 `EntityJoinLevelEvent` 给 `EnderMan` 挂 `Goal`（仅睡菌/幕小概率吸引，已去掉对绯菌的排斥），`PlayerEvent.BreakSpeed` 改特定方块的手持工具倍率，`LivingDeathEvent` 做相邻方块蔓延。末影人搬起方块只认 `BlockTags.ENDERMAN_HOLDABLE`，不给该标签即不能搬起。

---

## 二、踩过的坑（做同类东西前先读）

### 注册与版本（1.21.11 / Forge 61.2.5）
1. **物品模型双文件**：必须同时写 `assets/<modid>/items/*.json` 和 `models/item/*.json`，只写后者会粉黑。
2. **方块/物品 `Properties` 必须 `.setId(...)`**，否则启动报错。
3. **标签目录单数**：`data/<modid>/tags/block/`、`tags/item/`，不是 `blocks/` / `items/`。
4. **`BlockBehaviour.Properties` 没有 `.fireResistant()`**：只有 `Item.Properties` 有，方块要耐火另想办法，别硬调。
5. **注册表冻结**：专用配方类型、序列化器、结构类型/ Piece 类型、放置修饰器类型必须用 `DeferredRegister` 或 `RegisterEvent` 在冻结前注册；静态 `Registry.register` 会撞冻结异常。
6. **有序配方空格位用空格**，不能用未定义符号 `.`（`.` 只在部分终端配方 JSON 里作为留空标记，普通配方会直接报未定义 key）。
7. **1.21.11 手持模型**：`item/generated` 会让第三人称看起来像平贴物品，剑/矛/镐等手持物用 `item/handheld`。
8. **Mixin 用手工 refmap**：`build.gradle` 没有 MixinGradle 插件（与 Gradle 9.5 不兼容），靠 `end_reverie.mixins.json` + `end_reverie.refmap.json` 手工维护，不要擅自加插件。
9. **结构 start 传播范围**：MC 只把结构 start 传播到所在区块 ±8 区块内，大型模板中心须限制在候选 chunk 附近（≤48 格），否则只生成一半或完全不生成。

### 模型、贴图与 GUI
10. **方块模型别复用物品透明贴图**：剑柄模型透明像素的根因就是复用了物品 RGBA 贴图；方块用独立全不透明贴图。
11. **物品贴图用 RGBA 透明背景**，别存成 RGB 黑底（摧枯朽木踩过）。
12. **Slot 坐标是 16×16 物品左上角**，对齐贴图槽位时先量内容区中心：16×16 物品左上角 = 内容区中心 − 8；例如内容区 `169..192 × 50..73`（中心 180.5, 61.5）对应 slot `(173, 54)`。
13. **别在客户端伪造同步槽位物品**：动力槽曾用客户端假物品显示红石块，导致取出瞬间背包闪过填满红石块；改为服务端同步真实槽位（`ClientboundContainerSetSlotPacket`）。

### 配方、事件与交互
14. **`ResultSlot.this.container` 指向输出容器，不是合成网格**：终端材料不消耗的根因就在这里；必须直接引用 `ReverieTerminalMenu.this.craftSlots`，且用同一个 `findRecipe` 结果扣料（终端专用按 `recipe.requiredCount(gx,gy)`，普通配方保留容器返还）。
15. **弓式蓄力 `releaseUsing` 第 4 参数是「剩余使用 tick」**，不是已蓄力；须用 `getUseDuration(stack, entity) - timeCharged` 换算已蓄力，同时覆写 `getUseDuration` 和 `getUseAnimation`。
16. **火球/弹射物命中别递归调 `onHit(result)`**：`onHitEntity` 里调它会 `StackOverflowError`，直接 `discard()`。
17. **链锁破坏要防递归**：以被挖方块为中心额外 `destroyBlock` 时，用 `ThreadLocal<Boolean>` 屏蔽自身监听器重入。
18. **银特质状态用数据组件存绝对到期 tick**：每次读取与当前游戏时间比较，移出主手即停、移回即续，无需状态机。
19. **1.21.11 特征覆写的是 `place(FeaturePlaceContext<FC>)`**，不是 `generate(FeatureContext<FC>)`；`FeatureContext` 类已不存在。
20. **1.21.11 没有 `SwordItem` 类**：判断是否为剑用 `stack.is(ItemTags.SWORDS)`。
21. **`PlayerEvent.BreakSpeed.BUS` 在 `EndReverie.java` 里须写全限定名**（该文件未 import `PlayerEvent`），否则被当成包路径报「程序包不存在」。
22. **`PlayerInteractEvent.RightClickBlock` 没有 `setCanceled`**：用 `setUseBlock(Result.DENY)` / `setUseItem(Result.DENY)`，或在 `CancellableEventBus` 的 Predicate listener 里返回 `true`；`Goal.setFlags` 要 `EnumSet.of(Goal.Flag.MOVE)`。
23. **`placed_feature` 没有 `minecraft:chance` 修饰器**：概率过滤用 `minecraft:rarity_filter`（`chance` 表示 1/N），写错会导致整个世界数据包加载失败、进不了存档。
24. **1.21.11 物品模型是两段式**：`assets/<modid>/items/<name>.json` 必须写 `{"model":{"type":"minecraft:model","model":"<modid>:item/<name>"}}`，实际模型放 `models/item/<name>.json`；直接写旧版 `{"parent":...}` 会报 `Couldn't parse item model`。
25. **1.21.11 API 变动**：`CompoundTag.getInt/getString/getLong` 返回 `Optional`，要 `.orElse(...)`；没有 `Blocks.CHISELED_PURPUR_BLOCK`；`ChunkStatus` 在 `net.minecraft.world.level.chunk.status`；`StructurePieceAccessor` 在 `net.minecraft.world.level.levelgen.structure`。
26. **原版紫颂果树硬编码 `Blocks.END_STONE`**：想让新地表方块支持它，需 Mixin `ChorusPlantBlock.canSurvive`、`ChorusFlowerBlock.canSurvive` 与 `ChorusPlantFeature.place`；新增 Mixin 必须同步写入 `end_reverie.mixins.json` 与 `end_reverie.refmap.json`。**另**：Forge 已给紫颂方块加了 `forge:chorus_additionally_grows_on` 标签（生长/连接/存活判定都用它），把自己的地表方块加进 `data/forge/tags/block/chorus_additionally_grows_on.json` 即可让紫颂果树直接长在上面且不改地面。
27. **`features` 阶段写方块只有 3×3 区块写入半径（`blockStateWriteRadius=1`）**：一个 `placed_feature` 只在主区块跑一次却往大范围写，会被裁成 48×48 方形/小片；跨区块的大地块要每个区块各跑一次、各自只写自己 16×16 列，用 `ChunkGenerator.getBaseHeight(x,z,WORLD_SURFACE_WG,heightAccessor,randomState)` 做跨区块地形判定，计划用 `ConcurrentHashMap` 按岛缓存。

### 构建与运行
28. **换 jar 前确认 `javaw.exe` 未运行**：运行中覆盖 jar 会导致 `NoClassDefFoundError`（如 `RedstoneBlockerUtil`）；构建通过后直接覆盖，不备份，并校验 mods 目录 jar 与 `build/libs` 的 md5 一致（文件被占用时 `cp -f` 可能静默失败，导致仍加载旧包）。
29. **失效代理**：若 `git fetch/push` 报 `CONNECT tunnel failed, response 502`，可临时去掉 `HTTP_PROXY` / `HTTPS_PROXY` 直连并重试（DNS 会轮换 IP，个别 IP 会 reset，多试几次即可）。
30. **构建验证**：见 `开发辅助手册.md` 的命令；服务器跑到 `Done` 且日志无 `InvalidInjection` / `MixinApplyError` 即通过。

---

## 三、环境与构建（跨设备协作）

- 构建命令（**JDK 路径是 Kscienfer 本机的，其他设备改成自己的 JDK 21 / JDK 8 路径**）：
  ```bash
  JAVA_TOOL_OPTIONS='-Dorg.gradle.java.installations.paths=D:/JDK/jdk-21,D:/JDK/jdk8u514-b01' \
  JAVA_HOME='D:\JDK\jdk-21' \
  ./gradlew build --no-daemon --no-configuration-cache
  ```
- 产出 jar：`build/libs/end_reverie-0.3.0.jar`（**jar 不进 git**）。
- 架构决定：主体是**一个模组持续更新**，未来扩展做 DLC，不拆成多个配套模组；章节内容用标签 / 开关控制，不要按章节拆 modid。

## 渲染踩坑（补充）

30. **`CubeListBuilder.addBox` 带 `CubeDeformation` 的 9 参重载最后两个 float 是 UV 缩放**（默认 `1.0F, 1.0F`），传 `0.0F, 0.0F` 会让每个面 UV 面积坍缩成 0、只采样 `texOffs` 角上那一个像素；若该像素透明，整个立方体就完全看不见。末影龙重铸模型曾因此整条龙不可见，已把 `DragonMeshFactory` 全部改回 `1.0F, 1.0F`。
31. **结构方块保存的是“空气覆盖、结构空位不保存”**：`fillFromWorld` 保存所有方块（含空气），但会把 `structure_void` 排除；因此加载时模板里的空气会覆盖/清空目标位置，而结构空位那格保持原样不动。想在加载时保留原地形，应让模板里对应位置为结构空位（保存时它不进文件）。
32. **在 `StructurePiece.postProcess` 里手动放结构模板**：不要在某个区块直接 `template.placeInWorld` 整栋（跨区块会被写入半径拦截/重复放置）；像 `EndCityExpansionPiece.placeLibrary` 那样遍历调色板，只放置非空气方块（跳过模板里混入的原地形末地石），用 `chunkBox.isInside` 过滤只写当前区块，再在放置后处理方块实体（箱子 `RandomizableContainer.setBlockEntityLootTable`、书架按坐标派生种子随机塞书）。图书馆模板在 `data/end_reverie/structure/rarend_library.nbt`。模型约定（20:00 校正）：模板 y=4 是一层地板，放置时 origin.y = floorY - 4（地板对齐世界地面 floorY），地下室（模板 y=1~3 → 世界 floorY-3~floorY-1）在地面以下；地下室室内 y=1~3 为 air，代码先清基座列 origin.y+1~+4（地下室 3 格 + 地板层）的原地末地石、及一层室内（模板 y=5~6 的 air 格）凸起，再写非 air 方块；建筑 footprint 外是结构空位（不写、保持原地形）；y=4 地板 2×2 洞口是 air（清理后不回填成洞）。
33. **末地自定义群系与地表地块共用同一份岛划分**：群系在 `TheEndBiomeSource.getNoiseBiome` 决策，拿不到 chunkGenerator/高度，但 `Climate.Sampler.erosion()` 就是原版 `end_islands`（`erosion >= -0.0625` 即原版 highlands+midlands 大岛）。`PrimordialFungusBiome` 用 4 格网格 BFS 连通 erosion 陆地当一座岛、按 (seed, 岛 minGx/minGz) 抽签 1/3 选岛，缓存起来给群系 mixin 与 `EndFungusFeature` 共用；群系优先级必须在原版群系判断之前（主岛 1024 格保护区 return 让原版处理）。群系 id 数据驱动（`data/end_reverie/worldgen/biome/primordial_fungus.json`），但**必须把新群系加进 `data/end_reverie/forge/biome_modifier/add_crimson_fungus_patch.json` 的 biomes 列表**，否则群系里不会跑绯菌 feature；新群系的 features 要带上原版 `chorus_plant` 等条目否则没有紫颂果树。
34. **末地石大门占位格随角度移动**：`SLOT` 编码 `row*25 + (dz+2)*5 + (dx+2)`（dx/dz 相对门轴锚点格 -2..2，锚点格固定为 `ANCHOR_SLOT = encodeSlot(0,0,0)=12`）；每个角度的占位格由 `occupiedPositions` 采样门板（长 2、厚 0.5 贴在门轴后侧）得出，旋转时清旧格、写新格并像活塞一样用 `Entity.move(MoverType.PISTON, ...)` 把重叠实体挤开；方块只检查新占位格是否被不可替换方块占用；碰撞箱 `shapeFor` 按该格相对锚点的偏移裁剪。改 SLOT 含义需同时改 EndCityExpansionPiece 生成的门、物品放置与 renderer 的锚点判断。**铰链/配对/渲染**：方块新增 `HINGE = BlockStateProperties.DOOR_HINGE`（默认 RIGHT 保持旧存档行为）；`widthDirection/facingYaw/rotationDegrees/hingeX/hingeZ/occupiedMask/shapeFor` 全部按 hinge 计算，LEFT 为镜像（facingYaw − angle×45°，保证两扇 +1 角度时向同一侧对称摆开）；`findPairedAnchor` 沿 facing 顺时针宽方向找同墙面、同 facing、相反 hinge、锚点相隔 3（无墙柱）或 4 格（隔 1 格墙柱）的门；`rotateGate` 对主门和配对门同时检查阻挡、推实体、搬占位格；末地石大门只生成在普通地面大房屋 `buildCityHouse`：单扇锚点 x=1 RIGHT（覆盖 x=0,1）；两扇为左 x=0 锚点 LEFT（覆盖 x=0,1）+ 右 x=4 锚点 RIGHT（覆盖 x=3,4），中间留 x=2 墙柱；图书馆模板/放置不含大门；物品潜行放置 LEFT、否则 RIGHT。`EndStoneGateRenderer.shouldRenderOffScreen()=true` + `getViewDistance()=96`：门板伸出锚点格 2~3 格，走区块视锥剔除时贴脸看会被裁掉整扇消失，全局渲染修复。
35. **主世界高度 704 + 高山**：覆盖 `data/minecraft/dimension_type/overworld.json` 设 `height`/`logical_height`=704（min_y -64 → 顶 y=639，须 16 的倍数）。`noise_settings/overworld.json` 及 `large_biomes.json`：`noise.height`=704；顶部 `y_clamped_gradient` 改到 640→672（整个在世界上方，避免收顶）。`density_function/overworld*/depth.json` 的 `y_clamped_gradient` 为 [-64:1.5 → 704:-4.5]（保持原斜率 1/128；近似换算 y ≈ 128 + 128×offset；偏移上限 3.55 → 最高 y≈582）。`overworld*/offset.json` = `clamp(base_offset + end_reverie:mountain_height, -2.5, 3.55)`：`end_reverie:base_offset` 是原版 offset 原样（1×，平原/丘陵/普通山完全不变）；只在原本高地叠加：`mountain_land` 用 base_offset spline [(-0.75→0),(-0.40→0),(-0.22→0.25),(-0.05→0.65),(0.25→1),(1.2→1)]（平原 base≈-0.45 得 0，不动）；`mountain_height` = land × belt × (0.25 + 2.75×ridge²) × (0.55+0.45×belt)（max≈3.0）；`mountain_belt_mask`=噪声 `end_reverie:mountain_belt`（firstOctave -9, amps [1,0.6,0.35], xz_scale 0.4）经 spline [(-0.05→0),(0.2→0.3),(0.45→0.7),(0.8→1)]；`mountain_ridge_shape`=clamp(1−|噪声 `end_reverie:mountain_ridge` (firstOctave -7, amps [1,0.5,0.25], xz_scale 0.6)|,0,1)；自定义密度函数/噪声在 `data/end_reverie/worldgen/density_function|noise/`。山脉带内常见 y 350~500，最高峰约 y 560~582。注意：进新图卡顿另有主因（见第 37 条海龙选址强制加载区块），高度每加一截区块垂直采样同比增加（704 约为原版 1.83 倍）；新生成区块生效；y>256 的新增山体没有原版矿石生成；`amplified` 预设未处理。


36. **幕流体物理与外观**：Forge 的 `FluidType.density/viscosity` 不参与实体移动，Mo 不在 `WATER` 标签里，原版 `LivingEntity.travelInFluid` 会把幕当岩浆处理（快速下沉、没有浮力）。新增 `mixin/LivingEntityMoFluidMixin` 注入 `travelInFluid(Vec3, FluidState)` HEAD：当流体 `instanceof MoFluid` 时取消原逻辑，自行 `moveRelative(0.022~0.032)` → 水平 ×0.55、垂直先 −gravity×0.05 + 0.006 浮力，跳跃 +0.030 上潜、潜行 −0.016 下潜，再 ×0.5 阻尼并 clamp(−0.026, 0.032)，`move(SELF, v)` 后贴岸跳跃给 0.24 上跳助力（`isFree(v.x,0.7,v.z)`）。`MoFluid.Type` 染色改白色 `0xFFFFFFFF`，`mo_still/mo_flow` 贴图重画为深紫灰、alpha≈150~170（原贴图近黑再乘 0x101420 导致纯黑）。

37. **海龙欧格娜兜底选址不再强制加载区块（修复进新图卡顿）**：`OgnaPopulation.onServerTick` 每 100 tick 在存档无海龙时调用 `findNearbyOpenSea`，原实现按半径 80~896 格探测远海，`OgnaEntity.isOpenDeepSea`/`isDryLandColumn` 对未加载区块调用 `level.getBlockState`，在 ServerLevel 上会触发服务端**同步生成区块**，新图刚进服时一顿探测就生成大量远处区块，造成数十秒主线程卡死（日志 `Can't keep up ... 30~50s`，与世界高度无关、旧版本也有）。现改为：`findNearbyOpenSea` 先 `level.hasChunk(x>>4,z>>4)` 跳过未加载区块；`isOpenDeepSea` 入口与 `isDryLandColumn` 也加 hasChunk 守卫（未加载直接返回 false），只检查已加载区域，找不到就下次再试。

38. **高山雪线（温度平滑混合，非硬分段）**：主世界抬到 704 后原版绝对雪线（风袭丘陵 y≈120）会让整座新山积雪，但全局高度下限会误伤原有低海拔雪地且分段不自然。`SnowLine`：`SNOW_LINE=384`，`lineAt(x,z)=384 + Biome.BIOME_INFO_NOISE.getValue(x/64,z/64,false)×16`；`adjust(pos, vanilla, lowland)` = 目标曲线 `global = 0.1505 − (y − lineAt)×0.00125`，若 `global<=vanilla` 原样返回，否则在 `[BLEND_START=216, BLEND_END=320]` 上按 `t=(y+wobble−216)/104` 的 smoothstep 权重 `w` 把温度从 vanilla 混到 global（`wobble = BIOME_INFO_NOISE(x/48,z/48,true)×24` 让过渡带也有起伏）。效果：y≈216 以下完全原版温度（原有低海拔积雪全保留）；216~320 连续过渡无硬水平线；320 以上雪线≈384 才积雪。`mixin/BiomeSnowLineMixin` 注入 `Biome.getHeightAdjustedTemperature(BlockPos,int)` RETURN 调 `SnowLine.adjust`；`LOWLAND_SNOW` 白名单（snowy_plains/ice_spikes/snowy_beach/snowy_taiga/frozen_river/frozen_ocean/deep_frozen_ocean）跳过；拿不到群系注册表时保持原版。地表规则不再写死高度：`noise_settings/overworld.json` 与 `large_biomes.json` 的 `surface_rule` 中 frozen_peaks/snowy_slopes/jagged_peaks/grove 分支里，雪分支前插一条 `condition(if_true=NOT(minecraft:temperature), then_run=回退)`（frozen_peaks/snowy_slopes/jagged_peaks→stone，grove→grass_block snowy=false、水下→dirt）；`minecraft:temperature` 即 `Biome.coldEnoughToSnow(pos, seaLevel)`，直接跟随 mixin 温度，无需再同步 JSON 高度常量。改雪线只改 `SnowLine.SNOW_LINE` 即可。

39. **淬炼台两格高 + 概念图实装外观**：`QuenchTableBlock` 用 `BlockStateProperties.DOUBLE_BLOCK_HALF` 同 ID 两半；仅 LOWER 有 `QuenchTableBlockEntity`（燃料/容器/菜单表位置），`useItemOn` 上下半都打开下半的菜单；`updateShape` 缺侧即 AIR，`playerWillDestroy` 非创造掉 1 个物品 + `Containers.dropContents` + 拆另一半；`getTicker` 仅服务端。材质/模型：`textures/block/quench_table_side.png`（下半侧面，暗一档的金边+紫水晶菱形徽记）、`quench_table_front.png`（下半正面炉口：黑框、金色炉栅、紫色余烬）、`quench_table_top_side.png`（上半四面徽记）、`quench_table_top.png`（上半顶面：后方黑铁砧、右侧灰头棕柄锤、前方幕液淬火池）、`quench_table_base.png`（底面/下半顶面）；`models/block/quench_table_bottom.json` 为 `minecraft:block/cube` 六面分别贴（north=front），`quench_table_top.json` 同理（up=top）；方块没有 FACING 属性，炉口固定朝北。

40. **保守化调整雪线与山脉高度**：雪线从 384 下调到 240（`SnowLine.SNOW_LINE`，起伏 ±12 @/80，过渡带 `BLEND_START=168 → BLEND_END=224`，过渡抖动 ±12 @/64 从 ±24 收窄）——抬升后的普通山多在 y≈180~260，原 384 的雪线让它们整座都在雪线以下、只剩极高峰沾雪，且 216~320 过渡带横切原有雪坡，通过 `NOT(minecraft:temperature)` 把雪烤成零碎裸岩。山脉高度因子 `mountain_height(_large_biomes).json` 中 `(0.25+2.75·ridge²)` 改为 `(0.2+2.0·ridge²)`（最高额外 offset 3.0→2.2，主峰约 580→500 以下，普通山略缓）。改雪线只需动 `SnowLine` 三个常量；改高度改这两个 json 的数字。

41. **淬炼台跨格放置/无缝贴图**：`QuenchTableBlock.setPlacedBy` 去掉 `!level.isClientSide()` 守卫并检查上方 `canBeReplaced()`——客户端预测时也立刻补上半格，不再出现"先放下半格、再等服务器补上半格"的跳变（与床/门一次成型一致，仍由 `getStateForPlacement` 保证上方可替换才允许放）。贴图改为上下拼接连续：`quench_table_side.png`（下半侧面：无顶部横金边，底部两行金座）、`quench_table_top_side.png`（上半侧面：顶部两行金盖，底部无金边，最底行与下半最顶行同为暗铁面板）、`quench_table_front.png`（下半正面炉口同理不带上横边）；三条竖向金柱在两半的 col1/col14 连续贯通，接缝处只有暗铁面板。

42. **山脉/雪线保守化第二轮（山脉带收紧 + 雪线 224 + 雪坡回退草甸）**：`mountain_belt_mask.json` 门槛从 (-0.05→0, 0.2→0.3, 0.45→0.7, 0.8→1) 收紧为 (0.1→0, 0.35→0.25, 0.6→0.65, 0.9→1)、噪声 `xz_scale` 0.4→0.35；`mountain_height(_large_biomes).json` 的 `(0.2+2.0·ridge²)` 再降为 `(0.2+1.3·ridge²)`（带内最高额外 offset 1.5，普通山脊 y≈180~260、核心峰 y≈280~350、极限约 380）；`mountain_land` 不变（-0.4 以下为 0，-0.22 给 0.25，0.25 给 1；注意原版 y = 128 + 128×base_offset，y≥130 对应 offset≥0.02 已很少见，所以山脉靠 belt 在 y≈100+ 的丘陵上抬，不是只抬原版 160+ 的山）。`SnowLine`：`SNOW_LINE=224`（±10 @/80）、`BLEND_START=170`、`BLEND_END=216`、过渡抖动 ±10 @/64。地表回退改了两份 noise_settings 的普通地表段：snowy_slopes 的 `NOT(temperature)` 回退 stone → grass_block(snowy=false)，水下次回退 → dirt；frozen_peaks/jagged_peaks 仍 stone，grove 草/土不变。

43. **第三轮：放宽山脉带并提高高度因子（修正“看不到 200+ 的山”）**：用原版 `NormalNoise` 采样 6 万点实测：`mountain_belt`（firstOctave -9, amps 1/.6/.35）q75=0.194、q90=0.361、q99=0.67，上一版门槛 0.1→0.35→0.6→0.9 导致 64% 陆地山脉带为 0、均值仅 0.078，>200 山地只占陆地约 0.3%，所以跑很多地方看不到。现 `mountain_belt_mask` 点改为 (-0.15→0, 0.08→0.12, 0.25→0.4, 0.45→0.72, 0.7→1)（约 34% 陆地仍为 0）；`mountain_land(_large_biomes)` 样条改为 (-0.55→0, -0.38→0.2, -0.22→0.5, -0.05→0.8, 0.15→1)，让 y≈80 起的平地/丘陵在山脉带内也能被抬起（带外仍 ×0 不动）；`mountain_height(_large_biomes)` 因子 `0.2+1.8·ridge²`；估算陆地 >180 约 7%、>200 约 3.9%、>240 约 1.6%、>300 约 0.24%，极限约 400。`SnowLine` 同步调到 `SNOW_LINE=212`、`BLEND_START=162`、`BLEND_END=204`。


44. **雪线整体回退原版，只保留略高的山**：按用户要求简化——删除 `SnowLine` 与 `BiomeSnowLineMixin`（含 mixins.json / refmap 注册），`noise_settings/overworld.json`、`large_biomes.json` 还原为 0.4.3 版（原版 surface_rule，不再有 `NOT(minecraft:temperature)` 回退）；雪线、雪坡、冻峰等全部按原版温度逻辑。山脉仍只在原版高地上按「山脉带+山脊」叠加（`mountain_belt_mask` 与 `mountain_land` 沿用第 43 条放宽后的值），高度因子 `mountain_height(_large_biomes).json` 由 1.8 提到 `0.2+2.1·ridge²`，比上一版再高一点点。上面 38/40/42/43 中关于 SnowLine 的数值均已废弃，地表温度回退也已移除。


45. **主世界地形整体回退原版**：山脉抬升导致过大、过陡和地形撕裂，按用户要求全部撤销——删除 `data/minecraft/dimension_type/overworld.json`、`data/minecraft/worldgen/noise_settings/{overworld,large_biomes}.json`、`data/minecraft/worldgen/density_function/overworld{,_large_biomes}/{depth,offset}.json`，以及 `data/end_reverie/worldgen/density_function/*` 与 `noise/mountain_*`；主世界高度、地形、雪线全部回到原版。此前 35/38/40/42/43/44 条的地形与雪线内容均已作废。

46. **主世界只保留原版地形 + 温和抬高山（撤销 45 的全撤）**：不做自定义限高/雪线/地表规则（`dimension_type`、`noise_settings`、`depth.json` 均无覆盖，世界高度仍为原版 384、最高可建 y=319）。仅在 `data/minecraft/worldgen/density_function/overworld{,_large_biomes}/offset.json` 覆盖为 `clamp(原版 offset + 山高加成, -2.5, 1.5)`；原版 offset 原样复制为 `end_reverie:base_offset(_large_biomes)`；`end_reverie:mountain_boost(_large_biomes).json` 是 `flat_cache(cache_2d(spline(base_offset)))`，点 (-1→0, 0.30→0, 0.45→0.02, 0.60→0.08, 0.75→0.17, 0.90→0.27, 1.00→0.31, 1.20→0.36, 1.5→0.40)。只放大原本就高的地形（offset 0.30≈y166 以下完全原版），不引入任何新噪声，所以不会有撕裂/突兀爬升；最高峰约 y 300 左右（原版最高约 y 256），普通山地 +10~35 格。要调高矮只改 `mountain_boost*.json` 的点值。

47. **末地石大门修正（双门无缝、贴墙可开、旋转几何）**：① `EndCityExpansionPiece.buildCityHouse` 两扇门改为紧邻无墙柱：门洞 x=-1,0,1,2，左门锚点 x=-1 LEFT（占 -1,0）、右门锚点 x=2 RIGHT（占 2,1），台阶同步 x=-1,2；单扇仍锚点 x=1 RIGHT；`findPairedAnchor` 锚点间距 3（紧邻）/4（旧隔墙柱）仍兼容。② 铰链从“格边中点”改到“靠外侧面一条竖边”：`hingeX/hingeZ = 0.5 - 0.5*widthDir + 0.5*facing`；厚度范围按铰链分侧 `thickMin/thickMax`（LEFT 为 [-0.5,0]，RIGHT 为 [0,0.5]），关闭时两扇都贴墙外侧，45° 外摆不再扫进相邻墙体（原来 LEFT 门在墙洞里转到 45° 就会碰到左侧墙格，导致整对门都推不开）。`EndStoneGateRenderer` 对 LEFT 铰链在旋转后平移局部 Z -0.5 对齐模型。`occupiedMask`/`shapeFor`/`pushEntities` 均改用 thickMin/thickMax。③ `rotateGate` 新增 `canPlaceAngles`：+45° 被方块挡住时（如墙洞里开到 90° 后 135° 必然撞墙），改为直接收回 0°；已经关着且被挡才返回 false。

48. **末地城扩建限高**：`EndCityExpansion` 新增 `MAX_CITY_Y = 240`，`commit()` 中任何新片段包围盒 `maxY > 240` 即整批放弃（该候选不再接宽塔/塔群，换下一个父亲片段），避免在最高片段上继续叠塔/宽塔顶到末地 y=255 上限。`EndCityExpansionPiece` 房屋 `floorY + 21 >= level.getMaxY()-1` 时整片不建；图书馆模板 `originY + sizeY >= maxY-1` 时跳过。

49. **末地城：迭代回 8、间距 10/1、自建大殿与宽塔并存、随机内饰**：`EndCityExpansion.MAX_DEPTH=8`（原 10）；`data/minecraft/worldgen/structure_set/end_cities.json` 改 `spacing 10 / separation 1`（原 4/2，原版 20/11）。`expand()` 先以 1/4 概率尝试自建大殿（`tryCustomPalace`）：取全部原版片段最高 maxY，基座 baseY=maxY+4、中心为最高片段包围盒中心，若 `baseY+20 > MAX_CITY_Y(240)` 则退回宽塔；返回 `ExpansionResult.customPalace`。`EndCityExpansionPiece` 新增 `customPalace` 字段（NBT `PalaceX/Y/Z`，包围盒顶部随之扩大到 `baseY+20+8`）与 `buildCustomPalace`（24×24×14 紫珀宫殿：四角 3 格短柱、末地石砖露台地板、紫珀外墙+立柱+窗洞、南门、阶梯穹顶、内部四柱顶末地烛，内部 2~4 件内饰 + 1~3 个箱子/木桶/末影箱挂末地城战利品表）。随机内饰 `decorateRoom`（地毯、末地烛、花盆 POTTED_CRIMSON_FUNGUS/WARPED_FUNGUS/DEAD_BUSH/FERN/BLUE_ORCHID、紫珀桌两张台阶+摆件、书架 1~2 格、酿造台、紫珀柱矮凳；避开门口，只写本区块内且随机序列与区块无关）：房屋一层 1~3 件、两层时二层 1~2 件，自建大殿 2~4 件。`EndCityStructureMixin` 把 `result.customPalace` 传入片段构造函数。

50. **本轮小修（花盆 / 幕湖与黑木频率 / 幕浮力 / 托帕石来源 / 淬炼台 GUI 对齐）**：
- 末地城室内花盆 `EndCityExpansionPiece.randomPotted` 的 `POTTED_CRIMSON_FUNGUS`、`POTTED_WARPED_FUNGUS` 改为空花盆 `Blocks.FLOWER_POT`（其余死灌木/蕨/兰花保留）；后续会加入更多新花，届时在 `randomPotted` 里扩表。
- `EndFungusFeature` 提高频率：幕湖抽取 0.6→0.8；外岛黑木 有湖时 0.8 概率 1~2 棵 → 0.9 概率 1~3 棵、无湖时 0.55→0.72 概率 1~2 棵；主岛小片每区块长树 0.22→0.35。
- `LivingEntityMoFluidMixin`：去掉对所有生物的 +0.006 上托，大部分生物静止时缓慢下沉（黏稠阻尼使下沉很慢）；`EnderMan` 例外，仍保留 +0.006 轻微上浮。
- `ModEvents`：删除挖砂岩 5% 掉托帕石的 `onBreakSandstone`；`onLootTableLoad` 的托帕石池同时挂到 `minecraft:chests/village/village_desert_house`（沙漠村庄房屋箱子，20%），沙漠神殿 20% 保留。
- 淬炼台 GUI 按 `quench_table.png` 实测底色重排：输入格 (9,49)/(27,48)/(10,67)/(28,66)、燃料格 (178,82)、两个副槽 (183,126)/(183,152)、背包三行 y=102/120/138（快捷栏仍 160）；`QuenchTableScreen` 热量条改到贴图右侧 16×4 横条槽位 (200,113) 内自左向右填充。
- 文档把「非主导岛」的错字改为「非主岛」。
51. **末影龙机制调整（p1/p2 阶段、竖直速度、龙威、龙牙、脆化、索敌不锁创造、模型左翼修复）**：
- 模型：`DragonMeshFactory.addDragonWings` 原来左右翼都从各自轴心向 +X 伸出（左翼穿到右半边，双翼同侧），改为按原版约定镜像：`left_wing` 轴心 +X、翼面向 +X，`right_wing` 轴心 -X、翼面向 -X（新增 `addWingBox(dir,...)` 辅助），翼尖、翼骨爪、膜同向镜像；与 `EnderDragonModel.setupAnim` 里 `rightWing.zRot = -leftWing.zRot` 对称扇动对上。
- 阶段：`DragonPhaseCombat.isSecondPhase`：`health < maxHealth*0.5` 为 p2，其余（含刚好半血）为 p1。
- 竖直速度：`mixin/EnderDragonVerticalSpeedMixin` 对 `EnderDragon.aiStep` 的 `0.01d` 常量做 `@ModifyConstant`：俯冲（`DragonChargePlayerPhase`）→ 0.1，其他飞行阶段 → 0.05（原版 0.01 导致俯冲只能平飞）。
- 吐息：`EnderDragonBreathRateMixin` 只在 p2 生效（p1 恢复原版），目标筛选加上 `!isCreative() && !isSpectator()`。
- 龙威（仅 p1）：`DragonPhaseCombat.tickDragon` 每 20 tick 对龙 32 格内非创造/旁观玩家随机施加 `WEAKNESS / SLOWNESS / BRITTLE` 1 级 100 tick；若玩家 `ServerPlayerGameMode.isDestroyingBlock`，则改为在「虚弱 / 缓慢 / 脆化 / 打断挖掘」4 种里随机 1 种（非挖掘则仍 3 选 1）。打断实现：`mixin/ServerPlayerGameModeAccessor` 清标记，给玩家本人发 `ClientboundBlockDestructionPacket(id, pos, -1)`，客户端 `mixin/ClientMiningInterruptMixin` 监听 `handleBlockDestruction` 收到自己的 progress=-1 即 `gameMode.stopDestroyBlock()`。
- 龙牙（追击阶段 `DragonStrafePlayerPhase`/`DragonChargePlayerPhase`）：每 p1 100 tick / p2 50 tick，在 64 格内最近可攻击玩家脚下先放 `END_STONE_BRICK_WALL` 小刺（8 tick），随后收回并在原地向上长 3~9 格高的末地石刺（不覆盖不可替换方块）。玩家距 `SpikeFeature.EndSpike` 表面（中心距 - radius）≤2 格时改为黑曜石柱牙：按玩家相对柱心的主方向（|dx|≥|dz| 取 X 否则取 Z）从柱面外第一格 `center + dir*(radius+1)`、高度取玩家脚部 y 弹出小刺，随后沿同方向水平长出 3~9 格长的黑曜石刺（不覆盖不可替换方块）。队列由 `DragonPhaseCombat.onLevelTick`（`TickEvent.LevelTickEvent.Post`）推进。
- 脆化：`BrittleEffect`（`end_reverie:brittle`，图标 `textures/mob_effect/brittle.png`），`DragonPhaseCombat.onLivingDamage` 监听 `LivingDamageEvent`（护甲/抗性/吸收已算完）：额外 +2×等级，再按目标抗性提升等级 ×20% 减免。
- 索敌不锁创造：`mixin/MobTargetModeMixin` 拦截 `Mob.setTarget`，目标为创造/旁观玩家时清空并取消（覆盖各生物自定义 `setTarget`；原版 AI 目标本身已由 `canAttack → canBeSeenAsEnemy` 排除创造）。
- 盘旋降落节奏：`mixin/EnderDragonPatrolDurationMixin` 只保留「水晶全存活时强锁 HOLDING_PATTERN（不进攻不降落）」；原 80 tick 强制俯冲/降落已删除。新增 `mixin/DragonHoldingPatternLandingChanceMixin`：`@Redirect` `DragonHoldingPatternPhase.findNewTarget` 首处 `RandomSource.nextInt(I)`（降落判定），概率 = min(1, 2^连续未降落圈数 / (存活水晶数 + 3))，翻倍成功触发时计数清零；水晶全存活时直接返回不触发（计数清零）。注册于 `mixins.json` 与 `refmap.json`（`method:findNewTarget`）。
- 注册：`mixins.json` 新增 `EnderDragonVerticalSpeedMixin`、`EnderDragonCombatTickMixin`、`MobTargetModeMixin`、`ServerPlayerGameModeAccessor`（mixins）与 `ClientMiningInterruptMixin`（client），`refmap.json` 同步。
- 待确认默认值：龙威半径 32 格；龙牙间隔 p1 5s / p2 2.5s、小刺 0.75s、刺长/刺高 3~9；黑曜石柱判定改为玩家到柱体表面 ≤2 格（原按中心 ≤2 格实际几乎触发不到），横向刺方向取主轴的四个正方向之一。

## 52. 末影龙碰撞箱贴合 2 倍模型（2027-01-03）
- 新增 `DragonHitboxLayout`：按重铸模型静息几何 + 渲染变换换算部件尺寸/位置（头 4.4×2.6、颈 4.4×2.1、躯干 6.0×3.6、尾 4.6×1.9×3、翼 12.0×2.0×2；前向/竖向见常量表，整体随俯仰旋转）。
- `mixin/EnderDragonHitboxMixin` 重定向 `aiStep` 内全部 `tickPart` 调用；`mixin/EnderDragonPartHitboxMixin` 在部件构造结束时替换尺寸并 `refreshDimensions`。
- 注：判定箱放大后 `checkWalls`、头部撞击与翼部击退的判定范围同步变大；停栖阶段箭矢/风弹仍按原版免伤（未改动）。

## 53. 末影龙/守卫锁血护盾、冰刺龙牙与相关问题修复（2027-01-03）
- **龙牙形状**：`DragonPhaseCombat.grow` 从细柱改为冰刺锥形，按层半径 `(1 - layer/length) * baseRadius` 生成（baseRadius=length/4 + 0~1），水平黑曜石刺同样沿主轴截面铺开、遇不可替换方块停止。
- **护盾状态同步**：`EnderDragonShieldSyncMixin` 给 EnderDragon 加 SynchedEntityData 布尔 `endReverie$SHIELDED`（接口 `DragonShieldAccess`）；`EnderGuardianEntity` 加 `DATA_SHIELDED` 与 `isShielded/setShielded`。`EndDragonEncounterRules.tickDragonShield` 每 tick 在 `DragonPhaseCombat.tickDragon` 中同步并撒粒子；守卫在 `onGuardianTick` 同步。
- **护盾渲染**：`ShieldAuraRenderer` 提交自定义球体几何（`textures/entity/shield_aura.png` 平铺能量纹）；`EnderGuardianRenderer.submit` 与客户端 `mixin/EnderDragonShieldRenderMixin`（`EnderDragonShieldRenderMixin` + `EnderDragonRenderStateMixin` 给渲染状态挂 `DragonRenderStateShield` 标记）绘制椭球：龙 RX 15.5 / RY 7.5 / RZ 16.0 / 中心 Y 5.0；守卫 RX 1.85 / RY 2.95 / 中心 Y 2.5。
- **护盾弹射物**：`mixin/ProjectileShieldDeflectMixin` 注入 `Projectile.hitTargetOrDeflectSelf` 头部，命中护盾持有者时调用 `EndDragonEncounterRules.bounceFromShield` 反向弹飞（0.85 倍速 + 上抛 0.22）并返回 `ProjectileDeflection.REVERSE`；注意 1.21.11 Forge 的箭矢不发 `ProjectileImpactEvent`，所以没用事件。
- **撞墙判定**：`DragonHitboxLayout.wallCheckBox` 扩展为按尺寸匹配全部 8 个部位并缩回原版尺寸，`EnderDragonHitboxMixin.checkWalls` 通过 `@ModifyVariable` 使用；原版 checkWalls 在 mobGriefing 开且方块不在 `dragon_immune` 时会破坏方块，黑曜石在黑名单中不会破坏。
- **守卫丢失防护**：`EndDragonEncounterRules.rescueFallenGuardian` 当守卫 Y<20 时传回主岛地面并记录日志；`EnderGuardianSpawnEvents` 生成时也打日志 `[Guardian] spawned ...`。
- **顺带修的资源错误**（日志里查到的）：`recipe/dragon_breath_sword.json` 的 `.B.` 改为 ` B `（`.` 未在 key 定义导致配方解析失败）；`models/block/placed_bottle.json` 补 particle 贴图；`textures/block/HAPPY.png` 改小写 `happy.png`（资源路径不允许大写）。

## 54. 末地石移出 dragon_immune（2027-01-03）
- 新增 `data/minecraft/tags/block/dragon_immune.json`（`replace: true`），保留原版全部免疫方块但去掉 `minecraft:end_stone`；龙飞行撞到末地石会直接破坏（受 mobGriefing 控制）。因撞墙判定已缩回原版尺寸，龙不会因大命中箱误撞；龙牙末地石刺同样会被龙撞碎（用户认可）。

## 55. 龙牙三段流程：预警 → 一圈尖刺魔法伤害 → 中央石化（2027-01-03）
- `DragonPhaseCombat`：`TEETH_WARN_TICKS=15` 预警小刺（末地石砖墙，玩家脚下/柱侧面）；到期调用 `spawnRingAndDamage` 在玩家周围随机 6~9 根小刺（半径 1.4~2.6 随机角，`findGroundSpot` 找可站位置），并对中心 3 格内、上下 2 格内非创造/旁观存活实体（不含末影龙）造成 `TEETH_RING_DAMAGE=2.0F` 的 `level.damageSources().magic()` 魔法伤害；再经 `TEETH_RING_TICKS=10` 收掉一圈小刺后 `grow` 中央石化成大冰刺（末地石 / 近柱时黑曜石横向刺）。
- `PendingTooth` 由 record 改为可变字段类（`stage` 0→1、`growAtTick` 续期、`ringSpikes` 记录一圈小刺位置）。

## 56. 流浪商人交易扩展与下界/末地生成（2027-01-03）
- `WanderingTraderTrades` 监听 `WandererTradesEvent`：池顺序同原版 `WANDERING_TRADER_TRADES`（0=收购 6 抽 2、1=精选 15 抽 2、2=杂货 73 抽 5）。杂货池新增 64 绿宝石块→使徒之剑（1 次）、1 绿宝石→浓稠药水（2 次）、2 绿宝石→各新增宝石 1 个（蓝宝石/托帕石/石榴石/黑碧玺/月光石，各 1 次）；精选池新增 21 绿宝石→执剑之柄（1 次）。价格倍率 0（不随需求浮动）。
- `NetherEndWanderingTraderSpawner` 监听 `TickEvent.LevelTickEvent.Post`，对下界与末地关卡按原版生成器节奏（初始 24000 tick，每 1200 tick 结算，每 24000 tick 按 25%→75% 递增概率，1/10 实际生成）调用自写生成逻辑；下界避开 `WORLD_SURFACE`（会取到基岩顶），在玩家高度 ±范围内搜索可站立位置；生成 2 只行商羊驼、设置 48000 tick 消失延迟与游荡归属点。
- 注册：`EndReverie` 构造器添加两个 BUS 监听（未新增 mixin）。
