# Fabric 历史记录

[当前文档](../README.md)

| 记录 | 内容 |
| --- | --- |
| [UltraTerraForged 缓存锁修复（2026-11-06）](ultraterraforged-cache-unlock-20261106.md) | 锁外执行批次、原待完成条目保留，以及两个实际发布版本的针对性检查 |
| [UltraTerraForged 表面与预测线程修复（2026-11-06）](ultraterraforged-surface-20261106.md) | 实际区块规则、任务释放、线程批次与完整滤波对照 |
| [UltraTerraForged 多版本兼容（2026-11-05）](ultraterraforged-20261105.md) | 五个实际 UTF 发布包、八目标聚焦回归、旧 FTF/RTF 回归及验证边界 |
| [26.3 装饰候选排除（2026-11-02）](performance/decoration-pruning-20261102.md) | 保守群系范围、环境查询前排除、最终库完整路径收益与地下计算边界 |
| [26.x 树木、GPU 选择与材质查询修复（2026-11-02）](performance/modern-generation-repair-20261102.md) | 树木环境准入、完整区域 GPU 复核、精确材质专门化，以及未追平 1.21.1 的完整路径结果 |
| [水平气候复用正式接入（2026-11-02）](performance/climate-sharing-implementation-20261102.md) | 八个 Fabric 目标的精确水平缓存、跨语言共享、逐版气候核对照与验证边界 |
| [公共查询与密度依赖复用（2026-11-01）](shared-optimizations-20261101.md) | 装饰分页、按需元数据、材料段高度、精确依赖复用及 Fabric 显示路径性能取舍 |
| [密度求值特化与跨仓库同步（2026-10-31）](density-specialization-20261031.md) | 正式库八目标结果、反序确认及 Forge / NeoForge 适用性与同步范围 |
| [Rust 底层优化隔离审查（2026-10-31）](low-level-audit-20261031.md) | 密度格式编译期特化的配对收益，以及位图、循环展开、函数边界和 PGO 的取舍 |
| [26.3 地表符号判断（2026-10-31）](modern-sign-20261031.md) | 复用专门符号计划、零结构贡献与有限 Min 短路、共享图展开预算和正式库增量收益 |
| [26.3 噪声角点并行（2026-10-31）](modern-simd-20261031.md) | 精确 SSE4.1／AVX2 梯度计算、正式库对照与排除的候选 |
| [Rust 核心跨版本同步（2026-10-31）](native-sync-20261031.md) | 通用噪声同步三个仓库、现代角点总预算、最终库收益与发布范围 |
| [阶段验证](validation.md) | 当前八目标候选构建，以及旧版移植、六社区组合、GPU 和两会话世界验证的范围 |
| [26.3 噪声与范围缓存后续审查（2026-10-31）](density-noise-followup-20261031.md) | 已修复的跨体积范围缓存错误，以及噪声指令分支、局部角点数组的隔离性能结果 |
| [密度与地表高度搜索优化（2026-10-31）](density-surface-optimization-20261031.md) | 末地有限范围、独立横向证明网格、噪声模式专门化，以及模组与文献审查 |
| [26.3 密度路径审查（2026-10-31）](modern-density-audit-20261031.md) | 末地范围缺失、横向单元复用、主世界噪声成本与实施前隔离候选收益 |
| [缓存细化与插值搜索（2026-10-31）](refinement-grid-20261031.md) | 部分缓存探测、26.3 末地网格、CPU 区域入口与八目标核心同步 |
| [八版本性能对照（2026-10-31）](performance-matrix-20261031.md) | 发布库与候选核心、三个维度、部分缓存细化入口及 26.2 范围修复 |
| [原始移植计划](fabric-port-plan.md) | 初始目标、多 agent 分工、实施步骤和各轮阶段进展的完整记录 |

历史计划中的“当前”“本轮”和构建标识按记录时点解读。后续路线以根目录 [PLAN](../../PLAN.md) 为入口，依赖选择以 [兼容矩阵](../compatibility/README.md) 为准。

- [气候与精确高度优化生产实施（2026-11-02）](performance/climate-height-production-20261102.md)

- [真实区块接管预测体素修复（2026-11-02）](rendering/real-authority-repair-20261102.md)

- [存储接管辅助类启动崩溃修复（2026-11-02）](rendering/storage-helper-loading-20261102.md)
