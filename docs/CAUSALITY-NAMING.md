# Causality 接入 Saturn 命名系统 · 1.6.1

本说明是接入示例，不要求依赖 Sect。依赖 `com.iafenvoy.saturn:saturn:1.6.1`，包 `com.iafenvoy.saturn.data.naming`，注册表 `com.iafenvoy.saturn.registry.SaturnResourceKeys.NAME_POOL`，即 `ResourceKey<Registry<NamePool>>`，ID `saturn:name_pool`。完整约束与性能数据见 [通用命名](NAMING.md)。以下文件由使用方提供，命名空间 `causality` 仅为示例。

## 1. 词池和标签

年号：`data/causality/saturn/name_pool/era.json`

```json
{
  "slots": {
    "first": ["causality:yong", {"term":"causality:tai","weight":2}],
    "last": ["causality:he", "causality:ning"]
  },
  "patterns": [{"id":"causality:era","pattern":"{first} {last}"}]
}
```

宗门：`data/causality/saturn/name_pool/sect.json`

```json
{
  "slots": {
    "modifier": ["causality:grand"],
    "prefix": ["causality:azure", "causality:dark"],
    "root": ["causality:cloud", "causality:sky"],
    "suffix": [{"term":"causality:sect","weight":5}, "causality:gate"]
  },
  "patterns": [
    {"id":"causality:sect","pattern":"{prefix} {root} {suffix}","weight":4},
    {"id":"causality:grand_sect","pattern":"{modifier} {prefix} {root} {suffix}","weight":1}
  ]
}
```

人名：`data/causality/saturn/name_pool/person.json`

```json
{
  "slots": {
    "surname": ["causality:li", "causality:wang"],
    "given": ["causality:xuan", "causality:qing", "causality:yun"]
  },
  "patterns": [
    {"id":"causality:person_short","pattern":"{surname}{given}","weight":30},
    {"id":"causality:person_long","pattern":"{surname}{given}{given#2}","weight":70}
  ]
}
```

`{given#2}` 是同槽的第二次独立抽取；`{given}{given}` 则必为叠字。两次独立抽取也可能恰好相同。

标签：`data/causality/tags/saturn/name_pool/eras.json`

```json
{"replace":false,"values":["causality:era"]}
```

第三方可在同一路径追加自身词池 ID。比如 `data/addon/saturn/name_pool/extra.json` 只含 `{"slots":{"last":["addon:ping"]}}`，在标签 values 追加 `addon:extra` 并提供英文词条。直接读取 `causality:era` 不会合并标签，以下计算使用 `#causality:eras`。

## 2. 翻译与格式

`data/causality/name_lang/en_us.json`

```json
{
  "terms": {
    "causality:yong":"Yong", "causality:tai":"Tai", "causality:he":"He", "causality:ning":"Ning",
    "causality:grand":"Grand", "causality:azure":"Azure", "causality:dark":"Dark",
    "causality:cloud":"Cloud", "causality:sky":"Sky", "causality:sect":"Sect", "causality:gate":"Gate",
    "causality:li":"Li", "causality:wang":"Wang", "causality:xuan":"Xuan", "causality:qing":"Qing", "causality:yun":"Yun"
  },
  "formats": {
    "causality:era":"{first}{last}",
    "causality:person_short":"{given} {surname}",
    "causality:person_long":"{given}{given#2} {surname}"
  }
}
```

`data/causality/name_lang/zh_cn.json`

```json
{
  "terms": {
    "causality:yong":"永", "causality:tai":"太", "causality:he":"和", "causality:ning":"宁",
    "causality:grand":"太上", "causality:azure":"青", "causality:dark":"玄",
    "causality:cloud":"云", "causality:sky":"天", "causality:sect":"宗", "causality:gate":"门",
    "causality:li":"李", "causality:wang":"王", "causality:xuan":"玄", "causality:qing":"清", "causality:yun":"云"
  },
  "formats": {
    "causality:era":"{first}{last}",
    "causality:sect":"{prefix}{root}{suffix}",
    "causality:grand_sect":"{modifier}{prefix}{root}{suffix}"
  },
  "qualified_formats": {
    "causality:era":"{first}{last}·{qualifier}",
    "causality:sect":"{prefix}{root}·{qualifier}{suffix}",
    "causality:grand_sect":"{modifier}{prefix}{root}·{qualifier}{suffix}"
  }
}
```

## 3. 主线程捕获

```java
var registry = level.registryAccess().lookupOrThrow(SaturnResourceKeys.NAME_POOL);
var resources = level.getServer().getResourceManager();
var era = ResourceLocation.parse("causality:era");
var eras = ResourceLocation.parse("causality:eras");
var key = ResourceKey.create(SaturnResourceKeys.NAME_POOL, era);
Holder<NamePool> holder = registry.getHolderOrThrow(key);
NamePool definition = NamePool.from(holder);  // 或 NamePool.from(registry, key)
var tag = TagKey.create(SaturnResourceKeys.NAME_POOL, eras);
NamePool merged = NamePool.from(registry, tag);
// 如果已有 Holder 或合并定义，下面两条可独立使用；不要每次抽名都编译。
var translations = NameTranslations.read(resources);
CompiledNamePool direct = definition.compile(era, translations).getOrThrow();
CompiledNamePool combined = merged.compile(eras, translations).getOrThrow();

// 通常直接 capture 即可，前面的逐项操作仅作对照。
NamingSnapshot snapshot = NamingSnapshot.capture(registry, resources,
        List.of(ResourceLocation.parse("causality:sect"), ResourceLocation.parse("causality:person")), List.of(eras));
```

在其他数据包定义中引用词池可以使用 `NamePool.HOLDER_CODEC.fieldOf("pool")`，JSON 对应 `"pool":"causality:era"`，使用带注册表上下文的 Ops。不要把 Holder、ServerLevel 或 ResourceManager 放进模拟任务。

## 4. 后台生成与增量分配

```java
// 传入 snapshot、worldSeed、稳定数值 objectId 和历史结构名列表 history。
var poolId = ResourceLocation.parse("causality:eras");
var pool = snapshot.pool(poolId);
var naming = snapshot.naming();
long seed = Naming.key(worldSeed, poolId, objectId);
Naming.Name candidate = pool.draw(seed);       // 仅预览，不自动预留
LocalizedName preview = naming.render(candidate);

// 每个作用域只初始化一次，随模拟上下文持有。
NameAllocator index = naming.allocator(Naming.CollisionPolicy.TERMS);
history.forEach(index::reserve);
Naming.Name assigned = index.allocate(pool, seed); // 已预留，无需再 reserve
LocalizedName frozen = naming.render(assigned);
String chinese = frozen.localized("zh_cn");
// 确认业务允许复用后才调用；若保留历史禁用，则不要释放。
boolean released = index.release(assigned);
```

多次 `reserve` 须逐次 `release`。加载历史只恢复占用，原对象继续使用已保存的名字，不再 `allocate`。分支回档时从该分支历史重建索引。若不允许重名但也不接受编号，可构造 `new NameAllocator(snapshot.translations(), Naming.CollisionPolicy.TERMS, Naming.ExhaustionPolicy.FAIL, 16)` 并处理预算用尽。不同线程可独立持有各自索引；共享作用域的请求先汇总，在一个写线程用 `index.assign(pool, id -> Naming.key(worldSeed, poolId, id.longValue()), ids)` 按 Long ID 排序提交。跨池共享索引时由调用方对所有事件定义稳定全序。

## 5. 双轨持久化与确定性

```java
record HistoricalName(Naming.Name selected, LocalizedName frozen) {
    static final Codec<HistoricalName> CODEC = RecordCodecBuilder.create(i -> i.group(
            Naming.Name.CODEC.fieldOf("selected").forGetter(HistoricalName::selected),
            LocalizedName.CODEC.fieldOf("frozen").forGetter(HistoricalName::frozen)
    ).apply(i, HistoricalName::new));
}
```

用 `HistoricalName.CODEC.encodeStart(NbtOps.INSTANCE, value)` 写入，`HistoricalName.CODEC.parse(NbtOps.INSTANCE, tag)` 读取并处理错误。`selected` 存模板 ID、默认格式、每次绑定的词条 ID 和编号，可用新版本词典渲染。`frozen` 存当时实际显示文本，不依赖词池存在。传输可分别用 `Naming.Name.STREAM_CODEC` 和 `LocalizedName.STREAM_CODEC`。历史标题应取 frozen，不应仅保存 seed。

算法 `Naming.ALGORITHM_VERSION = 1`。同一算法、相同合并结果（含数组顺序、模板、权重）、相同派生键得到相同结构名。`Naming.key(seed, String/ResourceLocation/long)` 可逐层派生，不要用系统时间、对象地址、线程顺序、未排序集合的下标或运行时注册表数字 ID。增量还要求同一占用状态、事件顺序、重试与回退配置。TERMS 不读翻译；LOCALIZED 受语言、格式和词条变动影响。修改数据、算法或提交顺序不承诺重新生成相同历史；语言切换本身绝不重抽。
