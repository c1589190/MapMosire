# GitHub 地图项目数据模型调研

> Phase 1 MapCore 设计参考 — 聚焦数据结构与文件 I/O，不涉及渲染/UI
> 目标：GIS-lite + 大战略省份地图 + 任意对象数据库，用于文本 RPG / 兵棋推演 / 架空历史模拟

---

## 1. mapeditor/tiled

- **URL**: https://github.com/mapeditor/tiled
- **定位**: 通用 2D 瓦片地图编辑器，RPG/平台游戏等行业标准工具
- **格式**: TMX (XML) + JSON 导出

### 核心数据模型

**TMX 顶层结构** (XML):
```
<map>                          — 地图根元素
  ├─ version, orientation, width, height, tilewidth, tileheight
  ├─ nextlayerid, nextobjectid — ID 分配器（防止删除后重用）
  ├─ <tileset>[]               — 图块集（外部 .tsx 或内嵌）
  │    ├─ firstgid             — 全局起始 ID（跨tileset唯一）
  │    ├─ <tile>[]             — 每个 tile 可带自定义属性、动画
  │    └─ <wangsets> / <terraintypes>
  ├─ <layer>[]                 — 瓦片层（tile layer）
  │    └─ data: 二维 GID 数组（CSV / base64+zlib/gzip/zstd）
  ├─ <objectgroup>[]           — 对象层
  │    └─ <object>[]
  │         ├─ id, name, type(即class), x, y, width, height
  │         ├─ gid (可选，表示此对象"是一个图块")
  │         ├─ polygon / polyline / ellipse / point
  │         └─ <properties>    — 自定义属性
  ├─ <imagelayer>[]            — 图像层
  ├─ <group>[]                 — 分组层（可嵌套，Tiled 1.0+）
  └─ <properties>              — 地图级自定义属性
```

**JSON 格式** (等同结构，字段名略有差异):
- `layers[].type` = `"tilelayer"` | `"objectgroup"` | `"imagelayer"` | `"group"`
- `layers[].data` = JSON 数组 或 base64 字符串
- `layers[].chunks[]` = 无限地图的分块数据 (`{x, y, width, height, data}`)

**自定义属性系统** (Properties):
```
<property name="hp" type="int" value="12"/>
<property name="faction" type="string" value="elves"/>
```
支持类型: `string`, `int`, `float`, `bool`, `color` (#AARRGGBB), `file` (相对路径), `object` (引用同一地图对象ID), `class` (嵌套结构，Tiled 1.8+)

**Global Tile ID (GID)**:
- 每个 tile 在全局有唯一 GID
- `firstgid` 是 tileset 第一个 tile 的 GID，后续 tile 的 GID = firstgid + local_id
- GID=0 表示"空白"

### 可借鉴点

1. **分层架构非常清晰** — Map → Layer[] → Tile/Object，分层的概念可以直接套用到地图管理系统
2. **自定义属性系统** — `name + type + value` 三元组，可附加到 Map/Layer/Tile/Object 任意层级。这种"任意节点都能挂属性"的模型非常适合做灵活的地图数据存储
3. **对象层 (ObjectGroup)** — 在瓦片网格之上叠加自由放置的对象，每个对象有像素坐标、形状（矩形/多边形/折线/椭圆/点），本质上是"空间实体"的自由存储层
4. **nextlayerid / nextobjectid** — 简单的 ID 分配器模式，防止删除-重用问题
5. **外部引用 + 内嵌混合** — tileset 可外部引用 (.tsx) 或内联，这种模式适合大型地图的模块化管理
6. **分块 (Chunk)** — 无限地图的数据按固定大小分块存储，大世界地图可参考

### 不可照搬点

1. **瓦片网格是强假设** — 所有东西围绕 tile grid 组织，不适合连续坐标的 GIS 系统
2. **GID 模型依赖 tileset** — 瓦片 ID 系统是"图像图集索引"，不是语义化的地理实体 ID
3. **XML 过于冗长** — TMX 格式是 XML，对大型地图（数十万 cells）解析开销大
4. **无空间索引** — 没有 quadtree/R-tree，对象查找靠遍历
5. **图层渲染顺序耦合存储** — 图层数组的顺序 = 渲染顺序，数据模型和渲染逻辑未分离

---

## 2. deepnight/ldtk

- **URL**: https://github.com/deepnight/ldtk
- **定位**: 现代 2D 关卡编辑器，强调"数据驱动"和类型安全

### 核心数据模型

**JSON 顶层结构**:
```
Project
├─ defs (Definitions)           — 项目级类型定义（schema）
│   ├─ layers[]                 — 层定义
│   │    ├─ identifier, type    — IntGrid / Entities / Tiles / AutoLayer
│   │    ├─ gridSize            — 网格大小
│   │    └─ autoRuleGroups[]    — 自动瓦片规则
│   ├─ entities[]               — 实体定义
│   │    ├─ identifier, width, height
│   │    └─ fieldDefs[]         — 字段定义（schema）
│   │         ├─ identifier, type
│   │         └─ type ∈ {Int, Float, String, Bool, Color, Enum, Point, FilePath, EntityRef, Tile}
│   ├─ tilesets[]
│   └─ enums[]
├─ levels[]                     — 关卡实例
│   ├─ identifier, uid, iid
│   ├─ worldX, worldY           — 世界坐标
│   ├─ pxWid, pxHei
│   ├─ layerInstances[]         — 层实例
│   │    ├─ __type              — IntGrid / Entities / Tiles / AutoLayer
│   │    ├─ __cWid, __cHei, __gridSize
│   │    ├─ gridTiles[]         — 瓦片实例 {px, src, t, f}
│   │    ├─ autoLayerTiles[]
│   │    ├─ entityInstances[]   — 实体实例
│   │    │    ├─ __identifier, iid
│   │    │    ├─ px[x,y], width, height
│   │    │    └─ fieldInstances[]  — 字段值
│   │    │         ├─ __identifier, __type, __value
│   │    │         └─ value 类型由 schema 决定
│   │    └─ intGridCsv[]        — IntGrid 值（CSV格式一维数组）
│   └─ neighbours[]             — 相邻关卡引用
└─ worlds[]                     — 多世界支持（1.0+）
```

**IntGrid Layer** — 这是最接近"地图数据层"的概念:
- 每个 cell 存储一个整数值（0=空白，1..N=有意义的类别）
- 以 CSV 一维数组存储：`[row0col0, row0col1, ..., row1col0, ...]`
- 大小 = `__cWid × __cHei`
- 用于驱动 AutoLayer 规则

**AutoLayer**:
- 基于 IntGrid 值的自动瓦片规则系统
- 规则定义 pattern → tile mapping
- 支持 Perlin 噪声随机化

**Entity 模型**:
- 定义（schema）与实例（data）完全分离
- 字段类型丰富：Int, Float, String, Bool, Color, Enum(my_enum), Point, FilePath, EntityRef, Tile
- 支持数组类型（`Array<Int>` 等）
- 实体引用 (EntityRef) 可跨层级引用其他实体

### 可借鉴点

1. **Schema/Data 分离** — `defs` 定义类型系统，`levels` 是实例数据。这是 LDtk 最核心的设计：项目级定义字段类型，关卡级填值。非常适合 MapCore 的"先定义有哪些数据层，再填充数据"的思路
2. **IntGrid 作为基础数据层** — 每个 cell 一个整数，通过 CSV 存储。极度简洁，可直接映射到 Java `int[]` 或 `byte[]`。省份 ID、地形类型、政治归属都可以用 IntGrid 建模
3. **实体 + 自定义字段** — Entity 是"有位置 + 有属性"的任意对象。fieldInstances 携带类型化数据。这比 Tiled 的 plain string properties 强很多
4. **worldX / worldY / worldDepth** — 每个 Level 有世界坐标和深度，支持多个 Level 在 2D 空间中自由排布。对大战略地图的"多个区域拼接"有参考价值
5. **IID (Instance ID)** — 字符串形式的全局唯一标识符，比整数 UID 更稳定，适合跨文件引用
6. **多 World 架构** — World → Level → Layer → Entity，层级清晰

### 不可照搬点

1. **强绑定 2D 像素游戏引擎** — 坐标系是像素，非地理坐标
2. **项目文件是单体 JSON** — 大型世界数据全部内嵌在单个 JSON 文件中，不适合 GB 级地图数据
3. **AutoLayer 规则系统** — 编辑器的内部实现细节，对数据存储无意义
4. **没有矢量几何** — 不支持 Polygon geometry（只有 tile-based），不适合边界精细的地图
5. **Field type 过于游戏化** — EntityRef, Tile 等类型是游戏编辑器的需求，地图系统不需要

---

## 3. ScottyThePilot/hoi4_province_editor

- **URL**: https://github.com/ScottyThePilot/hoi4_province_editor
- **定位**: Hearts of Iron IV 地图编辑器，专门编辑 `provinces.bmp` + `definition.csv`

### 核心数据模型

**文件格式 — provinces.bmp**:
- 一张**索引色位图**（indexed-color BMP）
- 每个像素的颜色 = 一个省份的唯一标识
- 颜色 → 省份 ID 的映射关系存储在 `definition.csv` 中
- 同一省份的所有像素必须是**完全相同**的颜色值
- 省份必须是**连通区域**（单一连续块）

**文件格式 — definition.csv**:
```
province_id;r;g;b;name;type
1;255;0;0;Paris;land
2;0;255;0;Berlin;land
3;0;0;255;English_Channel;sea
```
- `province_id`: 省份唯一 ID（正整数）
- `r, g, b`: 对应 provinces.bmp 中的 RGB 分量（0-255）
- `name`: 省份名称（字符串，下划线分隔）
- `type`: `land` | `sea` | `lake`

**数据流**:
```
provinces.bmp (图像)  +  definition.csv (映射表)
        ↓                        ↓
   每个像素 RGB 值    →    查表得 province_id
        ↓
   得到: 每个像素所属的省份 ID
```

**额外功能**:
- 地形模式 — 另一种颜色映射（与省份颜色独立）
- 海岸线检测 — 自动计算哪些省份是沿海的
- 邻接关系 — 通过像素邻域检测省与省之间的邻接
- 大陆 ID — 区分不同大陆块

### 可借鉴点

1. **像素→ID 映射是最简省份模型** — 一张图 + 一个 CSV，不需要复杂的几何数据结构。对于"栅格化省份地图"来说极简且直观
2. **颜色作为中间键** — 不直接用 RGB 当 ID，而是用 CSV 做一层映射。这样颜色冲突时只需改 CSV，不改 bmp
3. **双文件分离关注点** — 空间数据（bmp）与属性数据（csv）分离，各自可独立编辑
4. **province_id 是稳定引用** — 游戏逻辑（事件、科技、外交）全部引用 province_id，而不是坐标
5. **类型区分 land/sea** — 在 CSV 中标记，而非在 bmp 中用不同颜色编码
6. **自动计算邻接** — 从像素数据推导拓扑关系（哪些省份相邻），不需要显式存储
7. **preserve-ids 策略** — 编辑器提供"尽可能保持 ID 不变"的选项，避免 ID 变更破坏下游数据

### 不可照搬点

1. **仅支持栅格** — 完全像素化，没有矢量边界。不适合需要精确边界坐标的场景
2. **BMP 格式限制** — 索引色最多 256 种颜色 = 最多 256 个省份。扩展需要多张 bmp 或更深的位深度
3. **CSV 无类型系统** — `definition.csv` 的字段是硬编码的（r,g,b,name,type），不支持任意自定义属性
4. **无多层级** — 没有"省→州→国"的层级嵌套，所有省份平级
5. **无空间索引** — 查找"某个坐标属于哪个省"需要遍历 bmp 像素，大图会慢
6. **邻接仅限 4/8 邻域** — 不是真正的几何邻接（如通过一个像素宽的海峡连接的邻接需要手动处理）

---

## 4. Azgaar/Fantasy-Map-Generator

- **URL**: https://github.com/Azgaar/Fantasy-Map-Generator
- **定位**: 程序化奇幻地图生成器，从地形到政治文化全自动生成

### 核心数据模型

**双层 Voronoi 架构** — `grid` + `pack`:

- `grid`: 初始方形抖动网格的 Voronoi 图（~10,000 cells）
- `pack`: 重打包后的优化 Voronoi 图（适配陆地形状）
- 两者共享相同的数据结构，`pack.cells.g[]` 映射 pack cell → grid cell

**Cell 数据** (typed arrays, pack.cells.*):
```
pack.cells.p[n]          — cell 坐标 [x, y]
pack.cells.h[n]          — 海拔 (0-100, Uint8Array, 20=陆地)
pack.cells.f[n]          — 所属 feature ID
pack.cells.t[n]          — 距水体距离场 (正值=陆地, 负值=水体)
pack.cells.biome[n]      — 生物群系 ID
pack.cells.burg[n]       — 所属城镇 ID
pack.cells.culture[n]    — 所属文化 ID
pack.cells.state[n]      — 所属国家 ID
pack.cells.province[n]   — 所属省份 ID
pack.cells.religion[n]   — 所属宗教 ID
pack.cells.pop[n]        — 人口 (Float32Array, 1单位=1000人)
pack.cells.r[n]          — 河流 ID
pack.cells.fl[n]         — 水流量 (用于计算河流)
pack.cells.conf[n]       — 汇流点水流量
pack.cells.harbor[n]     — 港口评分 (相邻水体cell数)
pack.cells.haven[n]      — 港口对应水域 cell ID
pack.cells.area[n]       — cell 面积 (像素)
pack.cells.c[n][]        — 相邻 cell 索引列表
pack.cells.v[n][]        — cell 顶点索引列表
pack.cells.b[n]          — 是否边界 cell (0/1)
pack.cells.routes        — 路线邻接 {cellId: {neighborId: routeId}}
pack.cells.q             — Quadtree (快速最近cell查询)
```

**Feature** (岛屿/湖泊/海洋):
```json
{
  "i": 1, "land": true, "border": false,
  "type": "island", "group": "continent",
  "cells": 5432, "firstCell": 100,
  "vertices": [12, 45, 78, ...]
}
```

**二级实体** (数组，索引即ID，删除只标记 `removed: true`):
```
states[]      — 国家 {name, color, culture, capital, neighbors[], provinces[], diplomacy[], military[], ...}
provinces[]   — 省 {name, color, state, burg, center, area, ...}
cultures[]    — 文化 {name, color, type, origins[], ...}
burgs[]       — 城镇 {name, cell, culture, state, population, type, coa, ...}
religions[]   — 宗教 {name, type, form, deity, color, culture, ...}
rivers[]      — 河流 {name, source, mouth, parent, basin, cells[], discharge, length, width, ...}
routes[]      — 路线 {points[], feature, group, length, ...}
markers[]     — 标记 {icon, x, y, cell, type, ...}
zones[]       — 区域 {name, type, color, cells[], ...}
```

**.map 文件格式**:
- 存储的是打包后的 pack 数据（约 1-2 MB JSON）
- 只存 pack，不存 grid（grid 可重建）
- 二级实体全部序列化进 .map

### 可借鉴点

1. **Typed Arrays 存储 cell 属性** — 每种属性独立一个 typed array（Uint8Array / Uint16Array / Float32Array），按 cell 索引对齐。这是极致的内存效率设计。Java 21 可直接用 `int[]`, `byte[]`, `float[]` 对应
2. **多语义层叠加在同一 cell 网格上** — biome, culture, state, province, religion 都是按 cell 索引的数组，实现了"同一个空间划分承载多种语义"
3. **Cell 为中心的邻接拓扑** — `pack.cells.c[n]` 存储邻接 cell 列表，所有空间关系都基于 cell-level adjacency 推导
4. **Feature 作为地理分组单位** — 岛屿/湖泊/海洋是独立实体，cell 通过 `pack.cells.f[n]` 归属
5. **软删除模式** — 删除实体不真的移除数组元素，只标记 `removed: true`。ID 稳定，适合游戏存档
6. **Quadtree** — 用 quadtree 做 O(log n) 的"坐标→最近 cell"查询
7. **Venetian 路径系统** — routes 存储为 `{cellA: {cellB: routeId}}` 的邻接表，支持多路线重叠
8. **数据层与渲染层分离** — .map 文件只存世界数据，渲染是独立的步骤

### 不可照搬点

1. **Voronoi 是强假设** — 整个数据模型建立在 Voronoi 图上（每个 cell 是一个多边形），不适合规则网格或矢量地图
2. **JavaScript 全局命名空间污染** — `grid`, `pack`, `states`, `cultures` 全是全局变量，不是良好的模块化设计
3. **.map 文件是单体 JSON** — 10万 cells 时 .map 文件可达 10+ MB，增量修改需要全量序列化
4. **Cell 过多（1万-10万）** — 对文本 RPG 过于细粒度，通常 200-5000 个 province 足够
5. **无坐标系统抽象** — 所有坐标基于 SVG 画布的像素空间，没有经纬度/投影概念
6. **硬编码的 Uint8/Uint16 范围** — 海拔 0-100，温度存摄氏度（0-100），实际上受 8-bit 限制，不够灵活

---

## 5. mapbox/vector-tile-spec

- **URL**: https://github.com/mapbox/vector-tile-spec
- **定位**: 瓦片化矢量地理数据的编码规范

### 核心数据模型

**Protobuf 定义** (vector_tile.proto):
```protobuf
message Tile {
    repeated Layer layers = 3;
}

message Layer {
    required uint32 version = 15;     // 规范版本号 (如 2)
    required string name = 1;         // 层名 (如 "water", "roads", "buildings")
    repeated Feature features = 2;    // 该层的所有要素
    repeated string keys = 3;         // 字典: 所有属性键
    repeated Value values = 4;        // 字典: 所有属性值 (去重)
    optional uint32 extent = 5;       // 坐标范围 (默认 4096)
}

message Feature {
    optional uint64 id = 1;           // 可选要素ID (层内唯一)
    repeated uint32 tags = 2;         // [key_idx, val_idx, key_idx, val_idx, ...]
    optional GeomType type = 3;       // UNKNOWN | POINT | LINESTRING | POLYGON
    repeated uint32 geometry = 4;     // 编码后的几何命令流
}
```

**字典编码** (Shared Dictionaries):
- Layer 级别的 `keys[]` 和 `values[]` 去重
- 每个 Feature 的 `tags[]` 只存整数索引对: `[keyIndex, valueIndex, ...]`
- Value 类型: `string_value`, `float_value`, `double_value`, `int_value`, `uint_value`, `sint_value`, `bool_value`
- 这种设计让大量相似属性的要素（如同一道路类型的所有路段）共享同一套 key/value 字符串

**几何编码** (Command + Parameter):
- `geometry[]` = 32-bit 无符号整数流
- 低 3 bits = 命令 ID: `1=MoveTo`, `2=LineTo`, `7=ClosePath`
- 高 29 bits = 命令计数
- 参数用 ZigZag 编码（小负数也能紧凑表示）
- 坐标是相对于"光标"的增量 (`delta encoding`)
- 支持: POINT, MULTIPOINT, LINESTRING, MULTILINESTRING, POLYGON (含环), MULTIPOLYGON

**坐标系统**:
- 左上角为原点，X 向右，Y 向下
- extent 定义分辨率（如 4096 → 坐标范围 [0, 4095]）
- 几何可以超出 extent（缓冲区），用于跨瓦片渲染

**瓦片方案**:
- 假设 Web Mercator 投影 + Google 瓦片编号方案
- URL: `/z/x/y.mvt` （z=缩放级别, x/y=瓦片坐标）
- 每个瓦片覆盖固定的地理范围

### 可借鉴点

1. **Layer 是数据的逻辑分组** — `named layers` 将不同语义的数据分到不同层（如 roads, water, buildings），每层独立存储 features。MapCore 的直接对应：一个地图可以有 "provinces" 层、"rivers" 层、"cities" 层
2. **字典编码 (Shared Dictionaries)** — keys 和 values 去重后按索引引用。大规模地图中同一个属性名/值会重复出现数千次，字典编码可大幅压缩 JSON/二进制
3. **几何命令流** — 增量坐标 + MoveTo/LineTo/ClosePath 命令。比存储完整坐标对更紧凑，适合序列化边界
4. **extent 坐标系** — 将连续坐标映射到 [0, extent] 整数范围，去耦合真实投影。MapCore 可定义自己的"地图内部坐标单位"
5. **Feature ID** — 可选的层内唯一 ID，可用于跨层级引用
6. **明确的几何类型** — POINT, LINESTRING, POLYGON 三种基础类型覆盖所有矢量地图需求
7. **紧凑的二进制格式** — Protobuf 序列化比 JSON/XML 小 5-10 倍，适合大型地图数据

### 不可照搬点

1. **瓦片化是核心假设** — 整个格式设计围绕"被切成 N×N tiles"的 Web 地图渲染。离线 RPG 地图通常是一张完整地图，不需要瓦片切分
2. **Web Mercator 投影耦合** — extent 和坐标系统默认为 Web Mercator。历史模拟可能需要等距矩形或自定义投影
3. **无拓扑关系** — 要素之间没有显式的邻接/包含/相交关系，纯粹是独立几何片段
4. **无元数据层级** — Layer 只有 name + version，没有自定义属性/描述/分类
5. **Protobuf 强依赖** — 引入 protobuf 编译器依赖。如果最终目标是纯 Java 自包含，protobuf 可能过重
6. **Feature 无 type/class 概念** — 无法区分"这是一条河" vs "这是一条路"，区分只能靠 layer name + tag 约定
7. **Tags 是扁平键值对** — 不支持嵌套对象/数组属性（除非 value 编码为 JSON string）

---

## 综合对比总结

| 维度 | Tiled | LDtk | HOI4 PE | FMG | Vector Tile |
|------|-------|------|---------|-----|-------------|
| 空间模型 | 瓦片网格 | 瓦片网格 | 像素栅格 | Voronoi 多边形 | 矢量几何 |
| 属性模型 | 自由 key-value | 类型化字段定义 | 固定 CSV 列 | Typed Arrays | 字典索引 key-value |
| 分层 | ✓ 多层 | ✓ 多层+多类型 | ✗ 单层 | ✓ 多语义层 | ✓ 命名 Layer |
| 文件格式 | TMX/JSON | JSON | BMP+CSV | JSON(.map) | Protobuf(.mvt) |
| ID 策略 | GID(全局)+局部ID | UID+IID(字符串) | province_id(int) | 数组索引 | Feature ID |
| 可扩展性 | 高(属性系统) | 高(schema定义) | 低(固定字段) | 中(typed array) | 中(dict编码) |

**MapCore 建议采纳的组合方案**:
- **分层模型**: 借鉴 Tiled + LDtk 的多层设计，每种数据类型独立一层
- **属性系统**: 借鉴 LDtk 的类型化字段定义（Int, Float, String, Bool, Enum, Point）
- **栅格基础**: 借鉴 HOI4 PE 的像素→ID 映射，但用 int[] 代替 BMP
- **Cell 属性数组**: 借鉴 FMG 的 typed array 模式（int[]/float[] 按 cell 索引）
- **序列化格式**: 借鉴 Vector Tile 的紧凑编码思路，但用更简单的自定义二进制或 MessagePack
- **空间索引**: 借鉴 FMG 的 Quadtree 做快速查找
