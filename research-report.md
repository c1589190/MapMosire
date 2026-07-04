# MapCore Java 21 空间/GIS技术调研报告

> 调研时间：2025年7月
> 目标：为文本兵棋推演系统构建 MapCore 库（Phase 1：数据模型与文件I/O）
> 约束：Java 21，纯Java实现（无本地依赖），仅数据模型阶段

---

## 一、核心发现总结

| 关注点 | 推荐方案 | 理由 |
|--------|---------|------|
| **空间索引** | JTS STRtree（R-tree变体） | 纯Java，工业级，支持矩形/多边形索引 |
| **地图数据格式** | 自定义JSON（基于GeoJSON扩展） | 灵活，可嵌入省份元数据，Phase 1无需二进制格式 |
| **省份数据模型** | JTS Polygon + 自定义Province类 | 复用成熟几何库，避免重复造轮子 |
| **邻接关系存储** | TopoJSON风格的共享边 + 邻接矩阵 | 高效存储，自动推导邻接关系 |
| **坐标系统** | 世界坐标(int) → 屏幕坐标的仿射变换 | 分离逻辑与渲染，支持多级缩放 |
| **Maven依赖** | jts-core (1.20+) | 仅一个核心依赖，无传递native依赖 |

---

## 二、Java空间索引库调研

### 2.1 JTS Topology Suite（推荐首选）

**Maven坐标**：`org.locationtech.jts:jts-core:1.20.0`

JTS是Java生态中最成熟的空间库，提供以下空间索引结构：

#### STRtree（Sort-Tile-Recursive Tree）⭐推荐
- 包路径：`org.locationtech.jts.index.strtree`
- 类型：**R-tree 变体**，使用 Sort-Tile-Recursive 批量加载算法
- 特点：
  - 查询优化的只读R-tree（构建后不可修改，适合地图数据加载后不变场景）
  - 支持2D和1D版本
  - 提供 `query(Envelope)` 范围查询、`nearestNeighbour()` 最近邻查询
  - 构建效率高（批量加载），查询性能优秀
- 适用场景：**省份地图数据加载后索引多边形**，点击测试、范围查询

```java
// 典型用法
STRtree tree = new STRtree();
for (Province p : provinces) {
    tree.insert(p.getGeometry().getEnvelopeInternal(), p);
}
tree.build(); // 批量构建
List<Province> hits = tree.query(searchEnvelope);
```

#### Quadtree（四叉树）
- 包路径：`org.locationtech.jts.index.quadtree`
- 类型：**四叉树**（2D空间划分）
- 特点：
  - 简单直观的2D空间划分
  - 支持动态插入和删除
  - 适合点数据和均匀分布数据
  - 多边形过多时可能退化
- 适用场景：**单位位置查询、稀疏点数据索引**

#### KdTree（K-D树）
- 包路径：`org.locationtech.jts.index.kdtree`
- 类型：**K-D树**（仅2D点）
- 特点：
  - 仅支持点数据
  - 最近邻查询高效
  - v1.21新增 `nearestNeighbor()` 和 `nearestNeighbors()` 方法
- 适用场景：**城市/据点快速最近邻查找**

#### HPRtree（Hilbert-Packed R-tree）
- 包路径：`org.locationtech.jts.index.hprtree`
- 类型：**Hilbert曲线排序的R-tree**
- 特点：使用Hilbert空间填充曲线排序，空间局部性更好
- 适用场景：高性能只读场景

### 2.2 其他Java空间库

#### Spatial4j
- **Maven坐标**：`org.locationtech.spatial4j:spatial4j:0.8`
- 定位：更高层的空间抽象
- 特点：
  - 支持欧几里得、圆柱、球面三种模型
  - 内置Circle（点+半径）形状
  - 支持WKT、GeoJSON读写
  - 多边形支持依赖JTS
  - 提供Geohash等网格索引方案
- 评价：**对MapCore来说过于抽象**，JTS更直接

#### ELKI
- 定位：数据挖掘框架
- 包含多种R-tree实现（R*-tree等）
- 评价：太重，不适合作为库依赖

#### 自研选项评估
- **自定义四叉树**：简单，100-200行代码，适合Phase 1快速原型
- **自定义网格索引**：对均匀分布的省份数据，固定网格比R-tree更简单高效
- 评估结论：**Phase 1可先用自定义简单索引，后续替换为JTS STRtree**

---

## 三、真实GIS系统的地图数据存储

### 3.1 GeoPackage（基于SQLite）

**标准**：OGC GeoPackage Encoding Standard
**本质**：SQLite数据库 + 标准化表结构

核心表结构：
```
gpkg_contents          — 目录（列出所有图层）
gpkg_spatial_ref_sys   — 空间参考系统定义
gpkg_geometry_columns  — 几何列元数据

// 矢量要素表（用户定义）
<feature_table>        — 包含geometry列（BLOB，存储WKB格式）
  
// 瓦片金字塔表（用户定义）  
gpkg_tile_matrix       — 瓦片矩阵定义（缩放级别）
gpkg_tile_matrix_set   — 瓦片矩阵集
<tile_table>           — 瓦片数据（PNG/JPEG BLOB）
```

**Java实现**：
- **GeoPackage Java**（NGA官方）：`mil.nga:geopackage`
  - 完整实现OGC GeoPackage规范
  - 支持矢量要素和瓦片读写
  - 依赖：SQLite JDBC (org.xerial:sqlite-jdbc) + JTS + Android兼容层
  - 注意：依赖较重，有Android相关传递依赖

### 3.2 OGC Simple Features 规范

定义了标准几何类型体系：
```
Geometry (抽象)
├── Point                    — 点
├── LineString               — 线串
├── Polygon                  — 多边形（外环+内环）
├── MultiPoint               — 多点
├── MultiLineString          — 多线串
├── MultiPolygon             — 多多边形
└── GeometryCollection       — 几何集合
```

这正好对应GeoJSON的7种几何类型，也与JTS的Geometry类层次一一对应。

### 3.3 GeoJSON（RFC 7946）

**坐标系**：WGS84（经纬度，十进制角度）
**多边形规则**：右手法则（外环逆时针，内环顺时针）

```json
{
  "type": "FeatureCollection",
  "features": [
    {
      "type": "Feature",
      "geometry": {
        "type": "Polygon",
        "coordinates": [[[100,0],[101,0],[101,1],[100,1],[100,0]]]
      },
      "properties": {
        "name": "河北",
        "population": 74610000,
        "terrain": "plains"
      }
    }
  ]
}
```

**对MapCore的启示**：Feature.properties 天然适合存储省份属性（名称、人口、地形、控制者等）

### 3.4 TopoJSON（拓扑JSON）

GeoJSON的扩展，核心创新：**共享边（arcs）**

```json
{
  "type": "Topology",
  "arcs": [[[0,0],[1,0],[1,1],[0,1],[0,0]]],   // 去重边集合
  "objects": {
    "province_a": {"type": "Polygon", "arcs": [[0]]},
    "province_b": {"type": "Polygon", "arcs": [[-0]]}  // 负号=反向
  }
}
```

**对MapCore的核心价值**：
- 相邻省份自动共享边界弧段 → **邻接关系可从共享弧段直接推导**
- 坐标量化压缩（transform/scale）
- 无冗余坐标存储

---

## 四、多边形省份地图的代码表示

### 4.1 数据结构设计（推荐）

```java
// 核心数据模型
public record Province(
    String id,                  // 唯一标识符
    String name,                // 省份名称
    Polygon geometry,           // JTS Polygon（经纬度坐标）
    Map<String, Object> properties  // 可扩展属性
) {}

// 地图数据
public record MapData(
    String name,                // 地图名称
    Envelope bounds,            // 边界范围
    List<Province> provinces,   // 省份列表
    AdjacencyGraph adjacency,   // 邻接图
    List<Edge> sharedEdges      // 共享边（TopoJSON风格）
) {}

// 邻接图
public class AdjacencyGraph {
    // 邻接矩阵：adjacency[i][j] = (省i与省j相邻 ? 共享边长 : -1)
    private final int[][] adjacency;
    // 邻接列表：更内存友好
    private final Map<String, Set<String>> neighborMap;
    
    public Set<String> getNeighbors(String provinceId);
    public boolean areAdjacent(String a, String b);
}
```

### 4.2 多边形表示选择

| 方案 | 优点 | 缺点 |
|------|------|------|
| **JTS Polygon** | 成熟稳定，空间操作完备，WKT/WKB读写 | 增加依赖（~700KB），API学习曲线 |
| 自定义double[][] points | 零依赖，完全可控 | 需要自己实现包含判断、面积计算等 |
| Java AWT Polygon | JDK自带 | 仅整数坐标，不支持复杂多边形 |
| JavaFX Polygon | JDK自带 | 不适用于数据模型层 |

**推荐**：**JTS Polygon**，因为省去了实现约1000+行几何算法代码，且`contains()`、`intersects()`、`area()`等方法在后续Phase中必然用到。

### 4.3 省份邻接图存储方式

**方案A：邻接矩阵**
```
       冀  鲁  豫  晋
河北    0   1   1   1
山东    1   0   1   0
河南    1   1   0   1
山西    1   0   1   0
```
- 优点：O(1)查询
- 缺点：O(n²)空间，稀疏矩阵浪费

**方案B：邻接列表**（推荐）
```json
{
  "河北": ["山东", "河南", "山西", "内蒙古", "辽宁"],
  "山东": ["河北", "河南", "江苏"]
}
```
- 优点：紧凑，适合稀疏图
- 缺点：O(d)查询（d=度数，通常很小）

**方案C：共享边推导**（最优）
存储TopoJSON风格的共享弧段，邻接关系从共享弧段的provinceId对中推导。这是最优雅的方案——不需要显式存储邻接关系，数据一致性自动保证。

### 4.4 带洞省份处理

有些省份可能包含飞地或内湖（如河北包围北京天津）：
```java
// JTS Polygon 原生支持
Polygon hebei = geometryFactory.createPolygon(
    shellCoords,     // 外环
    new LinearRing[]{beijingHole, tianjinHole}  // 内环(洞)
);
```

---

## 五、坐标系统设计

### 5.1 分层坐标体系

```
世界坐标（逻辑坐标）
  │  类型：double/int，无物理单位
  │  范围：[0, MAP_WIDTH] × [0, MAP_HEIGHT]
  │  用于：所有空间计算、存储、邻接判断
  │
  ├── 瓦片坐标（可选，Phase 2+）
  │     类型：int (tileX, tileY, zoom)
  │     范围：0 ~ 2^zoom - 1
  │     用于：按需加载、多级缩放
  │
  └── 屏幕坐标（渲染坐标）
        类型：float (pixelX, pixelY)
        用于：渲染时计算
        转换：affineTransform(logicalCoords, viewport, zoom)
```

### 5.2 多级缩放方案

**方案A：矢量缩放**（推荐Phase 1）
- 存储原始矢量坐标，渲染时应用缩放矩阵
- 无需额外存储
- 适合省份数量有限（数百个）的场景

**方案B：瓦片金字塔**（Phase 2+）
- 预生成多级LOD
- 类似GeoPackage的tile_matrix
- 适合大规模地图

### 5.3 坐标转换类设计

```java
public class CoordinateTransformer {
    private final double scaleX, scaleY;
    private final double offsetX, offsetY;
    
    // 世界坐标 → 屏幕坐标
    public Point2D worldToScreen(double wx, double wy, double zoom, 
                                  Rectangle2D viewport) { ... }
    
    // 屏幕坐标 → 世界坐标（点击测试）
    public Point2D screenToWorld(double sx, double sy, double zoom, 
                                  Rectangle2D viewport) { ... }
}
```

---

## 六、关键Java依赖评估

### 6.1 推荐依赖（Phase 1）

| 依赖 | GroupId:ArtifactId | 大小 | 必要性 |
|------|-------------------|------|--------|
| **JTS Core** | `org.locationtech.jts:jts-core:1.20.0` | ~700KB | ⭐⭐⭐⭐⭐ |
| Jackson | `com.fasterxml.jackson.core:jackson-databind` | ~1.5MB | ⭐⭐⭐⭐ |

### 6.2 不推荐（Phase 1）的理由

| 库 | 理由 |
|----|------|
| GeoPackage Java | 依赖SQLite JDBC（有native组件），依赖过重 |
| Spatial4j | 过度抽象，增加的Circle/Sphere模型对兵棋地图无用 |
| GeoTools | 依赖庞大（50+传递依赖），适合完整GIS而非嵌入式 |

### 6.3 JTS核心依赖评估

```xml
<dependency>
    <groupId>org.locationtech.jts</groupId>
    <artifactId>jts-core</artifactId>
    <version>1.20.0</version>
</dependency>
```

- **零native依赖**：纯Java实现
- **Java模块化支持**：提供了`module-info.class`（`requires org.locationtech.jts;`）
- **许可证**：EPL 2.0 / BSD 双许可证，商业友好
- **成熟度**：超过20年历史，PostGIS/GEOS的参考实现

### 6.4 可选Phase 2依赖

```
嵌入式SQLite:      org.xerial:sqlite-jdbc        (有native，需要评估)
GeoJSON验证:       com.fasterxml.jackson:jackson  (纯Java)
ProtoBuf:          com.google.protobuf            (二进制序列化备选)
```

---

## 七、Phase 1数据模型建议架构

```
MapMosire/
├── mapcore-model/          ← 核心数据模型模块
│   └── src/main/java/com/mapmosire/model/
│       ├── Province.java           — 省份（持有JTS Polygon）
│       ├── MapData.java            — 地图数据容器
│       ├── AdjacencyGraph.java     — 邻接图
│       ├── Edge.java               — 共享边（TopoJSON风格）
│       ├── CoordinateTransformer.java — 坐标转换器
│       └── SpatialIndex.java       — 空间索引接口
│
├── mapcore-io/             ← 文件I/O模块
│   └── src/main/java/com/mapmosire/io/
│       ├── MapReader.java          — 地图读取接口
│       ├── MapWriter.java          — 地图写入接口
│       ├── GeoJsonAdapter.java     — GeoJSON格式适配器
│       └── MosireFormat.java       — 自定义MapMosire格式
│
└── mapcore-spatial/        ← 空间操作模块（Phase 2）
    └── src/main/java/com/mapmosire/spatial/
        ├── PointInPolygon.java     — 点在多边形内判断
        ├── Pathfinding.java        — 路径查找
        └── SpatialQuery.java       — 空间查询
```

### 自定义MapMosire文件格式（.mosire）

基于JSON，扩展GeoJSON结构，增加兵棋推演所需元数据：

```json
{
  "format": "mosire-v1",
  "name": "三国地图",
  "bounds": [0, 0, 1000, 800],
  "crs": "pixel",
  "provinces": [
    {
      "id": "ji",
      "name": "冀州",
      "geometry": {
        "type": "Polygon",
        "coordinates": [[[100,200],[300,200],...]]
      },
      "properties": {
        "terrain": "plains",
        "capital": "邺城",
        "population": 500000
      }
    }
  ],
  "adjacency": {
    "ji": ["yan", "qing", "yanzhou", "sili"],
    "yan": ["ji", "qing", "xuzhou"]
  }
}
```

---

## 八、关键决策建议

1. **依赖JTS，不重复造轮子**：几何算法极其容易出错，JTS经过20年验证
2. **Phase 1使用JSON格式，不使用SQLite**：Phase 1只读地图数据，JSON足够且更易调试；Phase 2考虑SQLite用于大规模场景
3. **自定义地图格式而非纯GeoJSON**：需要嵌入兵棋特有元数据（控制者、地形类型、资源等）
4. **使用JTS STRtree做空间索引**：构建一次，支持点击测试和范围查询
5. **邻接图独立存储**：从地图数据中预计算邻接关系，避免运行时重复拓扑分析
6. **世界坐标用int/float，不模拟经纬度**：兵棋地图通常不是真实地理地图，用逻辑坐标更简洁

---

## 九、参考资料

- **JTS GitHub**: https://github.com/locationtech/jts
- **JTS Javadoc**: https://locationtech.github.io/jts/javadoc/
- **RFC 7946 (GeoJSON)**: https://tools.ietf.org/html/rfc7946
- **TopoJSON Spec**: https://github.com/topojson/topojson-specification
- **GeoPackage Spec**: http://www.geopackage.org/spec/
- **GeoPackage Java**: https://github.com/ngageoint/geopackage-java
- **Spatial4j**: https://github.com/locationtech/spatial4j
