# Saturn 1.6.1 · 通用命名

Minecraft 1.21.1 / Java 21。包 `com.iafenvoy.saturn.data.naming`。完整词池、语言文件、Holder 和历史存档示例见 [Causality 接入说明](CAUSALITY-NAMING.md)。示例数据仅供调用方使用，不随 Saturn 安装。

## 依赖与生命周期

在 Saturn 目录运行 `./gradlew build verifyNaming publishToMavenLocal`。使用方开发环境：

```groovy
repositories { mavenLocal() }
dependencies {
    implementation('com.iafenvoy.saturn:saturn:1.6.1') { transitive = false }
}
```

Saturn 已内嵌 exp4j，ApricityUI 可选。公开签名暴露命名类型时用 `api`，运行时单独装 Saturn，并声明所需版本。不要用动态版本。

1. 原版注册表 `SaturnResourceKeys.NAME_POOL` 的类型为 `ResourceKey<Registry<NamePool>>`。注册表元素是 `NamePool.CODEC`，引用为 `NamePool.HOLDER_CODEC`。从 `Holder`、`ResourceKey` 或 `TagKey` 取定义用 `NamePool.from`。
2. 服务端资源装好后，在主线程一次性 `NamingSnapshot.capture(registry, resources, entries, tags)`。最后两个参数为要捕获的 **ID 集合**，不要把部分贡献当完整条目，条目和标签不可同名。只编译所选池，按 ID 取 `snapshot.pool(id)`。已有 Holder 时可自行 `NamePool.from(holder).compile(id, translations).getOrThrow()`。
3. 将完整快照一次发布给工作线程。它只含不可变编译表和词典，不留服务器、注册表或 Holder 引用。`draw`、`render`、`localized` 可并行；`displayName()` 查询当前客户端语言，不给模拟线程用。不要跨线程共享可变分配器。
4. 语言资源或标签重载后用新的 ResourceManager 重建快照，原任务继续使用旧快照。新增或替换动态注册表元素通常需要重新开服/进入世界。切换客户端语言只需读 `LocalizedName`。要让已有 LOCALIZED 索引采用新翻译，创建新分配器并重新预留历史结构名。

## 数据契约

- 定义：`data/<namespace>/saturn/name_pool/<path>.json`。`slots` 是槽名到数组的映射。`"demo:wind"` 等价于 `{"term":"demo:wind","weight":1}`。每槽独立加权；`patterns` 为 `{id,pattern,weight?}` 数组，权重均为 1–1,000,000 的整数，默认 1。模板 ID 应在所有使用方中唯一，复用 ID 意味着共享语言格式与绑定约定。
- `pattern` 可含固定文字。`{x}{x}` 重用一次选择；`{x}{x#2}` 独立抽两次，允许抽到相同 ID。`{x#1}` 与 `{x}` 也不同。省略某个词槽的模板表示可选项。单个完整名可用 `{whole}`。槽名为 `[a-z][a-z0-9_]{0,31}`，索引 1–99，`qualifier` 保留。最多 64 槽、每槽 65,536 项、256 个模板、模板 256 个 UTF-16 码元、32 次引用。权重按 long 累加，二分抽取。
- 标签：`data/<namespace>/tags/saturn/name_pool/<path>.json`。原版决定成员与 replace；合并按元素 ResourceLocation 自然顺序，再按文件内数组顺序。`merge` 则显式左先右后。同一槽内同 ID 同权重去重；同 ID 不同权重报错。相同模板 ID 仅允许定义完全一致。可只贡献一个槽，完整池必须有模板且每个引用槽非空。用 `compile(id)` 做结构校验，生成显示名优先用 `compile(id, translations)`，额外验证英文覆盖、格式绑定和最长文本。错误通过 DataResult 返回，`capture` 在构建时抛出，不延迟到抽取。
- 语言：`data/<namespace>/name_lang/<locale>.json`。按文件 ResourceLocation 自然顺序，同文件按原版资源栈从低到高优先级，逐键后者覆盖。覆盖第三方翻译请用相同资源路径。`terms` 键是词条 ID，值为 1–64 个码元的纯文本。`formats` 和 `qualified_formats` 以模板 ID 为键，必须用齐原绑定，可调整词序和固定文字；后者还必须含 `{qualifier}`。没有专用格式时使用模板自身，编号默认追加 ` (2)`。词条不齐时不混拼，按语言、基础语言、中文特例和 en_us 回退。历史 ID 缺失时英文以路径代替；要冻结原文请保存已解析快照。
- 最多 128 种语言，语言代码 2–16，名称 1–160 个 UTF-16 码元。编译检查为编号预留 32 个码元。结构化名称可用 `Naming.Name.CODEC`、`STREAM_CODEC`，显示快照可用 `LocalizedName.CODEC`、`STREAM_CODEC`。后者须含 `en_us`。只保存 seed 不能保留历史。

## 分配规则

`pool.draw(key)` 无状态。`new Naming(translations).allocator(policy)` 每次创建独立索引，默认 8 次重试后编号。无语言环境可用 `NameAllocator.terms()`。自定义用 `new NameAllocator(translations, policy, exhaustion, retries)`，重试次数 0–1024，不含首次。

| 策略 | 判等 |
| --- | --- |
| NONE | 不检查冲突，允许重复；直接抽取不需要索引时优先 draw |
| TERMS | 默认模板实际顺序中的固定文字、词条 ID、重复次数与编号；不按模板 ID 或翻译区分。未抽中的槽不参与 |
| LOCALIZED | 同一语言下任一最终文本冲突即重复，包括回退；去外空白、NFKC、Locale.ROOT 小写 |

`reserve` 可重复，每次增加一个精确结构名引用；`allocate` 成功自动预留一次。`release` 仅释放所给结构名的一次引用，不释放同音或同译名，未知返回 false。`occupied` 按策略而非所有者判断。多个池可共用同一索引。`QUALIFY` 给首次抽到的名称加最小可用十进制编号（从 2 起，缓存搜索起点，释放后允许填空）；`ALLOW_DUPLICATE` 使用首次结果；`FAIL` 抛 IllegalStateException，表示用完随机尝试预算，不代表数学耗尽。

`allocator.assign(pool, keys, ids)` 对不同 ID 按自然顺序逐个提交，比较器须为与 equals 一致的全序。若中途 FAIL，已提交部分不会回滚。`naming.assign(pool, keys, reserved, ids)` 从历史重建临时索引，只返回新 ID。`naming.sequence(seed, pools)` 按列表顺序给出 LOCALIZED 去重的显示名。增量使用请复用分配器而非反复重建。作用域、回档与历史保留均由调用方决定。

## 同算法 26.1.2 分支实测（非 1.21.1 跑分）

`./gradlew verifyNaming` 使用独立 verification source set，不打包测试。Windows、Core Ultra 9 285H、Microsoft OpenJDK 25、最大堆 1 GiB。预热 10,000 次 TERMS，单次墙钟毫秒，含最终中英文渲染和校验和，不含编译与资源加载。NONE 直接抽取两个加权模板，另两列使用只有一个基础结果的极端冲突池、8 次重试与编号。不同列负载不同，不是相同工作量的排名。

|次数|直接抽取|TERMS|LOCALIZED|
|---:|---:|---:|---:|
|1,000|2.42|12.24|17.40|
|10,000|13.43|35.34|51.59|
|100,000|101.80|326.43|528.22|

4 个独立线程各 25,000 次多模板 TERMS 分配与双语渲染，共 156.27 ms，四份校验和均与串行一致。结果仅代表本机这一轮，不是性能保证。测试另用原版 MappedRegistry、标签和两代 MultiPackResourceManager 验证贡献合并、资源覆盖与旧快照隔离。
