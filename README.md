# 网络拓展 · 天工开物维护版

本仓库 fork 自 [ytdd9527/NetworksExpansion](https://github.com/ytdd9527/NetworksExpansion)（原作者项目：[SlimefunGuguProject/Networks](https://github.com/SlimefunGuguProject/Networks)），基于上游 `ff2f8a2a`（v2.1.140）。`tiangong` 分支是 MiaoMC「天工开物」服务器使用的版本，下方保留上游原有说明。

## 相对上游的改动

### 修复
- **网络剪切器复制容器方块（刷物品）**：对饰纹陶罐、雕纹书架等不在货运存储方块标签里的容器，剪切器先把 1 个该方块放进网络，之后才判定它是容器并拒绝剪切，方块原样保留，每次运作都多复制 1 个。改为先判定目标是否为容器，是容器时直接拒绝，不向网络添加物品；只有成功剪切的普通方块才扣除 100 J。
- **合成管理器把蓝图变成任意物品（刷物品）**：向自动合成机投入蓝图时直接增加蓝图槽里已有堆叠的数量，不核对是否为同一蓝图；蓝图槽里放着普通物品时被当作「空」合成机，每张消耗的蓝图都会让它 +1，一次最多整组。改为只有已有堆叠与蓝图一致时才合并。
- **收纳符文背包模式掉落翻倍（刷物品）**：掉落物交给 `PlayerInventory#addItem` 后仍用原物品的数量判断是否移除掉落实体，物品既进背包又留在地上，每次挖掘翻倍。改为把放不进去的余量写回掉落物，只有余量进入网络，网络也放不下的留在原地。
- **手动合成台取消失效、原料不足仍可合成**：手动合成台（网络拓展工作台等）先扣料再逐个触发合成事件，事件被取消时原料已扣；多产物配方中第二个产物被取消时，第一个产物已放出。无序配方的原料检查在不足时只跳出循环而不中止，原料不够也会扣掉现有部分并输出产物。改为先按槽位预留原料（重复原料不能复用同一份），逐个产物触发事件并检查禁用状态与输出容量，全部通过后才扣料、耗电并输出。
- **量子工作台取消失效**：网络量子工作台在检查容量之后、触发合成事件之前已经扣掉配方格物品，事件被取消或产物无效时原料凭空消失。改为先触发事件、校验产物与容量，再扣料并输出。
- **网络抽屉升级台提前升级或吞料**：升级台在触发合成事件之前就升级了绑定抽屉的数据，事件被取消时抽屉仍被升级；事件把产物改为空时照样扣掉原料。改为先校验产物、禁用状态、输出容量以及输入仍匹配配方，通过后才扣料、放出产物，并在此之后升级产物绑定的抽屉。
- **网格合成在产物无效时仍扣料**：网格（带合成）与高级网格（带合成）在合成事件把产物改为空时仍扣除配方格原料，改写后的产物也不再检查输出容量与禁用状态。智能高级网格先从网络取走原料再触发事件，事件被取消时原料丢失；其实体数判断写反，附近实体少于 4096 时反而拒绝合成。改为事件、产物与容量检查通过后才扣料；智能高级网格先触发事件再取料，实体数达到 4096 才拒绝，中途取料不足时退回已取走的原料，放不回网络时依次放入机器或交给玩家。
- **遥控终端打不开高级网格（带合成）**：网络远程访问器绑定与打开各自维护网格类型清单，打开时漏掉了高级网格（带合成）；负坐标区块用整数除法取区块，边界上会误判为未加载。改为共用一份清单并覆盖该网格，区块坐标改用右移计算。
- **存储卡转换器无法使用**：读取量子存储的槽位写成 11，而槽 11 是背景格，界面中真正空出的输入格 10 不被读取，转换始终失败。改为读取槽 10（转换按钮 13、储存卡输出 16），转换条件不变。

### 兼容与构建
- 测试依赖改为天工维护版 `com.github.SlimefunGuguProject:Slimefun4:331a7f5-tiangong-20261204`（`mavenLocal` 只接受该坐标），测试运行时加入 RoseStacker；生产 `compileOnly` 依赖仍为 Slimefun `2025.1`。

## 验证
`src/test` 现有 4 个测试类，`gradlew.bat test` 运行：

- `CellTransferLogicTest`、`CellUseHandlerRegressionTest`：单元格转移与使用处理。
- `CraftingInputTransactionTest`：反复出现的同一原料只有一个剩余时退回已取走的那份；后续原料取不到时退回之前全部已取走的原料；完整配方不退回也不改动模板。
- `ManualCraftTransactionTest`：手动合成台在有形与无序配方下，事件取消、产物为空、产物被插件改写、第二个产物被取消、重复原料不足以及成功路径的扣料与耗电。

其余改动在测试服按场景手动验证。

## 构建
使用 JDK 25 工具链，输出 Java 21 字节码。生产编译使用 Slimefun `2025.1` API；直接运行测试需要与本服 Paper `Sound` 接口一致的粘液科技构建。先把它安装到本地 Maven 坐标，再运行：

```sh
./gradlew.bat clean build --no-daemon
```

`build.gradle.kts` 中的 `mavenLocal` 只接受 `com.github.SlimefunGuguProject:Slimefun4:331a7f5-tiangong-20261204` 这一个坐标，不替换生产 `compileOnly` 依赖；该 JAR 不随源码提交。

## 许可证
沿用上游 GPL-3.0，见 LICENSE。

---

> 以下为上游原 README。

![](https://cdn.jsdelivr.net/gh/SlimefunGuguProject/Networks@master/images/logo/logo_large.png)

[网络拓展](https://github.com/balugaq/NetworksExpansion)是一个[Slimefun](https://github.com/SlimefunGuguProject/Slimefun4)附属插件，基于[网络](https://github.com/SlimefunGuguProject/Networks)进行再开发以及 bug 修复，可以创建一个简单有效的物品存储与运输系统，并可以与货运系统交互。

![](https://cdn.jsdelivr.net/gh/SlimefunGuguProject/Networks@master/images/wiki/setup.png)

> [!IMPORTANT]
> [网络拓展](https://github.com/balugaq/NetworksExpansion)不需要[网络](https://github.com/SlimefunGuguProject/Networks)作为前置

## 下载

[![构建状态](https://builds.guizhanss.com/api/badge/ytdd9527/NetworksExpansion/master/latest)](https://builds.guizhanss.com/ytdd9527/NetworksExpansion/master)

## Wiki / 文档

你可以在这里查看[网络](https://github.com/SlimefunGuguProject/Networks)所有物品的功能：[点击查看](https://slimefun-addons-wiki.guizhanss.cn/networks/)

## 感谢

感谢 Boomer, Cai 以及 Lucky 帮忙测试并完善插件。

感谢 **mct.tantrum.org** 的服主提供的测试环境。

另外，感谢 **mc.talosmp.net** 的 **[GentlemanCheesy](https://github.com/GentlemanCheesy)** 成为[本人](https://github.com/Sefiraat)的首位赞助者！每个月能多喝一杯咖啡让我能有动力更好地编写插件。

感谢 [m1919810 / matl114](https://github.com/m1919810) — 帮助[我](https://github.com/balugaq)找到了一些[网络拓展](https://github.com/balugaq/NetworksExpansion)的 bug

如果你觉得这个附属不错，可以请[作者](https://github.com/balugaq)喝一杯奶茶喵~
<img width="657" height="657" alt="cd7ab045e33de6267ee2c167f1e63e9c" src="https://github.com/user-attachments/assets/cdcd8276-a24a-4614-a156-41dfbc328219" />
