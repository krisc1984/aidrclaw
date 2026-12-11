# aidrclaw 智能双录系统：现状分析与开发／测试计划

> 分析基准：仓库当前工作区（master 分支，HEAD `b50666b`，含未提交改动），2026-12-10。
> 结论均来自实际代码与本地构建验证，不是照抄 `.planning/STATE.md` 的完成度声明。

---

## 一、现状快照

**定位**：金融理财／基金销售场景的私有化双录平台，微内核 + 插件化 + Agent 引导 + 预质检。

**技术栈（实际）**

| 层 | 实现 |
|---|---|
| 后端 | Java 17（编译目标）、Spring Boot 3.2.4、MyBatis 3.0.3、PostgreSQL、Guava EventBus、sensitive-word 0.29.5 |
| 前端 | React 18 + TypeScript + Vite 5 + Tailwind + shadcn 风格组件 + React Flow 11 |
| AI 服务 | Python FastAPI 三个独立服务（FunASR / InsightFace / TTS），端口 8000/8001/8002，Docker Compose 编排 |
| 移动端 | React Native 骨架（仅 App.tsx + 3 个组件，无原生模块） |

**规模与构建实测**

- Java：109 个文件、约 8,900 行；TypeScript：44 个文件、约 3,850 行。
- 6 个 Maven 模块，其中 `aidrclaw-plugins-flow` **只有 pom、零源码**。
- `mvn compile`：**BUILD SUCCESS**（全部 6 模块）。
- `mvn test`：**BUILD FAILURE**，`AiIntegrationTest` 编译错误 7 处，整个测试生命周期被阻断（日志见 `.planning/test-check.log`）。
- `admin-react` `npm run build`：**成功**，产物 405 KB（gzip 133 KB），说明前端类型检查与打包是通的（日志见 `.planning/frontend-build.log`）。

---

## 二、逐层完成度评估

| 模块 | 规划状态 | 实际状态 | 主要缺口 |
|---|---|---|---|
| 01 插件内核 | ✅ Complete | **可用**：`Plugin`/`PluginContext`/`PluginResult`、ServiceLoader 加载、`PluginManager`、`plugin_instance` 表 | 无热插拔（无卸载／版本升级／运行态监控）；插件参数未落库；`spring.mybatis` 配置键位置错误 |
| 02 采集插件 | ✅ Complete | **半成品**：`WebCapturePlugin` 121 行 + 单个 `POST /api/capture/web/upload` 整文件上传 | 无 WebSocket 信令，WebRTC 无法建连；无分片／断点续传；RN 端无原生采集实现 |
| 03 存储插件 | ✅ Complete | **可用但不能被加载**：Local/MinIO/加密归档三个插件共 700 行，AES-GCM 工具有测试 | `META-INF/services` 只注册了 `LocalStoragePlugin`，MinIO 与加密插件不参与加载；无下载／回放接口 |
| 04 AI 插件 | ✅ Complete | **未集成**：`AsrPlugin`/`FacePlugin`/`TtsPlugin` 放在**根目录** `src/main/java`，不属于任何模块，不参与编译；Python 服务是真实现（FunASR/InsightFace） | 需新建 `aidrclaw-plugins-ai` 模块承接；`AiIntegrationTest` 引用这些类导致测试编译失败 |
| 05 流程引擎 | ✅ Complete | **质量最好的部分**：Definition/Node/Transition/Loader/Engine/Instance + 重试、超时、SpEL 规则引擎，2 套 YAML 流程（基金／理财） | 实例仅内存态，不落 `flow_session`；无对外 API；设计器画完无法回写 YAML |
| 06 Agent 域 | ✅ Complete | **基本没建**：`VirtualAgentService` 不存在；无 EasyRules 依赖、无 `business_rules` 表与 `V6_2` 迁移；`DialogTreeManager` 从库加载是 TODO，直接抛异常；`ProcessDecisionAgent` 的 JSON 动作解析是 TODO | 对话树存储、决策动作执行、虚拟坐席服务、前端 store/hook 全部缺失 |
| 07 质检 | ✅ Complete | **规则链完整**：敏感词、话术完整性、评分、异步触发（线程池 + 3 分钟超时） | 报告不落库、不发通知（两处 TODO）；无 `quality_report` 表；零单元测试 |
| 08 后台／客户端 | ⏸ 待执行（SUMMARY 实为"已规划"） | **纯 UI**：7 个页面全部用 `MOCK_PLUGINS`/`MOCK_RECORDINGS`/`MOCK_RESULTS`，全仓库**零** `fetch`/`axios` 调用 | 后端无业务 API、无登录鉴权、无邀请实体与 token 校验、录制页未接信令 |

**总体判断**：当前是"插件内核 + 流程引擎骨架 + 一套高保真前端原型"，不是一个可运行的双录系统。`.planning/STATE.md` 标记的 8/8 阶段完成与代码事实不符——Phase 06、08 的 SUMMARY 本身就是"已规划、待执行"，但被 STATE 汇总成了 Complete。

数据库只有 4 张表（`flow_session`、`flow_state_history`、`storage_file`、`plugin_instance`），且**没有 Flyway 依赖，迁移脚本从未被执行过**。

---

## 三、阻断性问题（P0：先修这些，否则后续都是空转）

| 编号 | 问题 | 证据 | 处理 |
|---|---|---|---|
| P0-1 | `mvn test` 编译失败，测试全废 | `AiIntegrationTest` 调 `result.getMessage()`（应为 `getErrorMessage()`），且未 import `PluginMetadata` | 改 7 处调用 + 补 import，10 分钟可修 |
| P0-2 | 后端没有 Web 层 | `aidrclaw-core/pom.xml` 只有 `spring-boot-starter`，无 web/actuator；无 `spring-boot-maven-plugin`，`application.yml` 的 `server.port: 8080` 不生效 | 新建 `aidrclaw-app` 启动模块（引入 core + web + actuator + 全部插件），core 退化为库 |
| P0-3 | MyBatis 配置键错位 | `application.yml` 写成 `spring.mybatis.*`，正确是顶层 `mybatis.*` | 移出 `spring` 节点，否则 `mapper-locations` 静默失效 |
| P0-4 | 迁移脚本不执行 | 有 `db/migration/V1__init.sql`、`V2__*.sql`，但 pom 无 Flyway | 加 `flyway-core` + `flyway-database-postgresql`，`baseline-on-migrate` |
| P0-5 | MinIO／加密插件加载不到 | `aidrclaw-plugins-storage/.../services/com.aidrclaw.plugin.Plugin` 只有一行 `LocalStoragePlugin` | 补齐两行；并把"插件注册"写进开发规范 |
| P0-6 | AI 插件游离于构建 | 根目录 `src/main/java/com/aidrclaw/ai/**` 不在任何 `<module>` 内 | 移到新模块 `aidrclaw-plugins-ai`，注册 ServiceLoader |
| P0-7 | 卫生问题 | 空模块 `aidrclaw-plugins-flow`；根目录 `nul`、`record-page`、`record-page-full`、`invite-page`、`client-record-page` 等调试产物 | 删除或归入 `docs/debug/`；空模块要么补实现要么移除 |

另建议 P0-8：把 `@SpringBootTest` 的 4 个测试（`PluginLoaderTest`、`CaptureConfigTest`、`LocalStoragePluginTest`、`AiIntegrationTest`）改成带 `test` profile 的独立数据源（H2 或 Testcontainers），否则 CI 里永远跑不起来。

---

## 四、待开发清单（按迭代拆分，每项可独立验收）

### 迭代 0：工程化收口（约 1 周）
- **D-01** 修复 P0-1～P0-7，`mvn verify` 与 `npm run build` 全绿，接入 CI（GitHub Actions：JDK 17 + Node 18 + 缓存）。
- **D-02** 建 `aidrclaw-app` 启动模块，`java -jar` 可起，`/actuator/health` 返回 UP。
- **D-03** 落地 Flyway，`docker compose` 一键起 PostgreSQL + MinIO，`/actuator/health` 显示 db、minio 均 UP。
- **D-04** 统一错误码与响应体（`ApiResponse<T>`），全局异常处理，OpenAPI（springdoc）可访问 `/swagger-ui`。
- 验收：新人按 README 三条命令起环境，`mvn verify` 通过。

### 迭代 1：跑通"一条完整双录"（约 2 周）
- **D-05** 会话 API：`POST /api/sessions`（创建，返回 sessionId + 邀请 token）、`GET /api/sessions/{id}`、`POST /{id}/start|stop|abort`，状态机事件全部落 `flow_session` + `flow_state_history`。
- **D-06** 录制上传：分片上传（`/upload/init`、`/chunk`、`/complete`）、断点续传、文件 SHA-256 校验、超时清理；上传完成触发存储编排（大小/敏感度选策略）。
- **D-07** WebRTC 信令：`/ws/signaling`（Spring WebSocket），offer/answer/ICE 转发；前端 `useWebRTC` 改为真实信令（当前只 `getUserMedia`）。
- **D-08** 存储落地：`storage_file` 落库（含 encrypted、storage_backend、hash、大小、时长）；注册 MinIO 与加密插件；录制完成自动加密归档。
- **D-09** 回放：`GET /api/records/{id}/media`（Range 支持）+ 前端 `VideoPlayer` 接真。
- 验收：浏览器录制 60 秒 → 分片上传 → 落 MinIO → 加密 → 记录可查可播，全链路无 Mock。

### 迭代 2：Agent 引导 + 质检落库（约 2 周）
- **D-10** 对话树：`dialog_tree` / `dialog_node` 表 + JSON 配置导入，替换 `DialogTreeManager` 的 TODO 异常；补 `DialogTreeManagerTest`。
- **D-11** `VirtualAgentService`：`processTurn(sessionId, 用户输入)` → ASR 文本 → 意图（关键词/规则）→ 下一节点 + TTS 音频；状态存 `agent_state`。
- **D-12** 决策 Agent：引入 EasyRules（或自研规则表 + SpEL），`business_rules` 表 + `V3__` 迁移，把 `ProcessDecisionAgent` 的 JSON 动作解析实现掉（跳转/重复讲解/转人工/终止）。
- **D-13** 质检落库：`quality_report` / `violation_record` 表 + `V4__` 迁移；`QualityInspectionTrigger` 完成两处 TODO（保存 + 通知）；5 分钟内出报告可查。
- **D-14** AI 插件联通：`AsrPlugin`/`TtsPlugin`/`FacePlugin` 进 `aidrclaw-plugins-ai` 并注册；AI 服务不可用时降级（跳过 TTS、仅文本引导）并有熔断。
- 验收：无人工干预完成"身份核验→风险揭示→产品介绍→确认签字"四节点，产出质检报告（分数 + 违规词 + 缺失话术）。

### 迭代 3：管理后台接真（约 2 周）
- **D-15** 插件市场 API：`GET /api/plugins`、`POST /{id}/enable|disable`、`PUT /{id}/config`，版本信息读 `plugin_instance`；前端去掉 `MOCK_PLUGINS`。
- **D-16** 流程定义 API：`GET/POST/PUT /api/flows`，设计器保存为 YAML（与服务端 `ProcessDefinitionLoader` 同构），支持发布/停用版本。
- **D-17** 记录检索：按客户、时间、产品、合规状态分页筛选（`GET /api/records`），前端 `RecordList` 接真 + 服务端分页排序。
- **D-18** 质检复核：`GET /api/quality`、`POST /{id}/review`（改结论、备注、复核人、时间），落 `review_record`。
- **D-19** 登录与 RBAC：`/api/auth/login`（JWT）+ 角色（理财经理／合规管理员／系统管理员），前端路由守卫。
- 验收：三个角色登录后，各自页面均来自真实接口，权限越界返回 403。

### 迭代 4：邀请与客户端（约 1.5 周）
- **D-20** 邀请：`invite` 表（token、过期时间、状态、客户信息），二维码内容为 `${base}/record/{sessionId}?token=`，一次性校验 + 过期回收。
- **D-21** 客户端录制页：接信令 + 虚拟坐席 + 异常提示（遮挡/离席/噪音，先用前端 CV 粗判，后续接 AI-05）。
- 验收：理财经理生成邀请 → 手机扫码 → 完成录制 → 后台立刻可见该记录。

### 迭代 5：合规与加固（约 1.5 周）
- **D-22** 审计日志（谁在何时看了／复核实录，留存 ≥6 个月）、文件哈希防篡改校验任务、TLS 1.3 配置说明。
- **D-23** 可观测：结构化日志 + Micrometer 指标（在线会话数、上传吞吐、质检耗时）+ 关键告警。
- **D-24** 并发压测（见测试计划），单节点 100 并发会话目标。
- 验收：压测报告达标，审计可查，密钥不入库明文（KMS/环境变量）。

---

## 五、测试计划

### 5.1 现状
- 15 个 `*Test` 文件，覆盖插件、加密、流程模型、会话状态机、存储插件、采集配置；**质检域、Agent 域、流程引擎集成链路、任何 REST 接口零测试**。
- 4 个 `@SpringBootTest` 绑真实上下文与外部依赖，无独立 test 配置；无 JaCoCo、无前端 E2E。

### 5.2 分层策略与门槛

| 层级 | 工具 | 覆盖对象 | 门槛 |
|---|---|---|---|
| 单元 | JUnit 5 + Mockito | 状态机、规则引擎、质检规则、加密、存储策略 | 核心包行覆盖 ≥ 70% |
| 集成 | Spring Boot Test + Testcontainers（PostgreSQL、MinIO） | Mapper、Flyway、存储编排、插件加载 | 关键链路 100% 用例通过 |
| 契约 | WireMock 模拟 8000/8001/8002 | AI 插件请求/响应、超时、降级 | 正常 + 超时 + 5xx 三类 |
| 接口 | MockMvc / REST Assured | 全部 `/api/**` | 每个端点 ≤ 正例 1 + 异常 2 |
| 前端 | Vitest + Testing Library | hooks、状态机展示、表单校验 | 核心组件有测试 |
| E2E | Playwright | 邀请→录制→上传→质检→复核 | 主流程 1 条 + 异常 3 条 |

### 5.3 必补用例（优先级从高到低）

| 编号 | 模块 | 用例 | 断言要点 |
|---|---|---|---|
| T-01 | 会话 | 状态机全路径：IDLE→INITIALIZING→RECORDING→INSPECTING→COMPLETED | 非法跃迁抛异常；每次跃迁落 history |
| T-02 | 会话 | 录制中断网 → ERROR → 恢复重录 | 状态可回退且不丢已上传分片 |
| T-03 | 存储 | 分片上传 + 断点续传 + 哈希校验 | 合并后 hash 一致；乱序分片可重组 |
| T-04 | 存储 | 加密归档后解密还原 | 字节级一致；密钥轮换后旧文件可解 |
| T-05 | 存储 | MinIO 不可用 → 降级本地盘 | 记录标记 storage_backend，不丢文件 |
| T-06 | 插件 | 三个 storage 插件均被 ServiceLoader 加载 | `getLoadedPluginCount() >= 3` |
| T-07 | 插件 | 插件 execute 抛异常 / 超时 | 主流程不崩，返回明确错误码 |
| T-08 | 流程 | YAML 加载 → 执行 → 条件跳转（人脸失败重试 3 次） | 重试计数与最终分支正确 |
| T-09 | 流程 | 节点超时 → 重复讲解 → 仍超时终止 | 事件序列与耗时符合配置 |
| T-10 | 质检 | 严重违规词"保本保收益" | 判定不通过、扣 20、命中位置准确 |
| T-11 | 质检 | 话术缺"风险揭示" | 完成率 75% < 80%，扣 20 |
| T-12 | 质检 | 白名单词不误报 | 命中为 0 |
| T-13 | 质检 | 2 分钟音频异步质检 | 5 分钟内出报告，线程池不被打满 |
| T-14 | Agent | 对话树缺失 → 明确业务异常（非 NPE） | 错误码可读 |
| T-15 | Agent | 客户答非所问 2 次 → 重复讲解 → 3 次转人工 | 决策动作与规则一致 |
| T-16 | 接口 | 无 token / 过期 token 访问录制页 | 401/403，不泄露 session 数据 |
| T-17 | 接口 | 越权：理财经理查他人记录 | 403 且审计留痕 |
| T-18 | 前端 | 设计器保存 → 服务端 YAML → 重新加载 | 节点/连线/条件无损往返 |

### 5.4 手工／合规 UAT 剧本（业务方验收用）
1. 理财经理 A 创建会话并生成邀请 → 客户 B 扫码 → 身份核验（正例 + 人脸不匹配重试）→ 风险揭示（漏读一句，看质检是否标出）→ 产品介绍 → 确认签字 → 提交。
2. 异常场景：中途关摄像头（遮挡）、离席 30 秒、环境噪音、网络断开 10 秒后恢复。
3. 合规管理员复核：报告分数、违规片段定位、改判结论并填写理由，检查审计记录。
4. 记录检索：按产品/日期/合规状态交叉筛选，回放拖动进度条。

### 5.5 非功能
- **性能**：单节点 100 并发会话（JMeter/k6，模拟分片上传 1 MB × 60 + 信令保活），观察 CPU、GC、连接池；质检 5 分钟 SLO。
- **安全**：TLS 1.3、密码/MINIO 密钥不入库、上传白名单与大小限制、SQL 注入与越权扫描、文件哈希抽检。
- **兼容**：Chrome/Edge/Safari 最新两版 + iOS Safari、Android Chrome；移动端 RN 骨架暂不纳入。

### 5.6 准入准出
- 准入：`mvn verify` 绿、镜像可起、Flyway 迁移成功、测试数据脚本可用。
- 准出：P0/P1 缺陷清零，核心覆盖率 ≥70%，E2E 主流程 + 3 条异常通过，压测与安全报告签字。

---

## 六、里程碑与投入估算

| 迭代 | 内容 | 工期（2 人） | 交付判定 |
|---|---|---|---|
| 0 | 工程化收口、CI、Flyway、启动模块 | 1 周 | 一条命令起环境 |
| 1 | 会话 + 上传 + 信令 + 存储 + 回放 | 2 周 | 真实录一条可播 |
| 2 | Agent + 质检落库 + AI 联通 | 2 周 | 全流程无人工，出报告 |
| 3 | 后台四页面接真 + 登录 RBAC | 2 周 | 三角色可用 |
| 4 | 邀请 + 客户端 | 1.5 周 | 扫码即录 |
| 5 | 合规、可观测、压测 | 1.5 周 | 达 SLO |

合计约 **10 周 / 2 人**。若只有 1 人，按 1.8 倍折算约 18 周；建议迭代 1 与迭代 2 的质检部分并行给第二人。

---

## 七、风险

| 风险 | 影响 | 应对 |
|---|---|---|
| WebRTC 在私有化网络（无公网 STUN）建连困难 | 迭代 1 卡壳 | 部署内网 TURN（coturn），先做同网段验证 |
| 状态文档与实际严重不符，后续排期失真 | 计划失控 | 每次迭代末回写 STATE/ROADMAP，Done 必须有测试与接口证据 |
| AI 服务依赖大模型镜像（FunASR/InsightFace），离线环境拉取困难 | 私有化交付延迟 | 提前做镜像离线包与降级开关（纯文本引导） |
| 质检准确率被业务当成"合规结论" | 合规风险 | 明确定位为"预质检，人工复核为准"，报告页显著提示 |
| 未提交改动与新模块并存，易冲突 | 返工 | 迭代 0 先合并／清理工作区，之后一迭代一分支 |

---

## 附：本次实测命令与结果

```text
mvn -B -DskipTests compile   → BUILD SUCCESS（6 模块，2.4s）
mvn -B test                  → BUILD FAILURE（AiIntegrationTest 7 处编译错误，后续模块 SKIPPED）
npm run build (admin-react)  → 成功，dist 405.89 kB / gzip 132.95 kB
java -version                → 21.0.11（项目编译目标为 17）
```

日志留存：`.planning/build-check.log`、`.planning/test-check.log`、`.planning/frontend-build.log`。

---

## 八、执行进展：P0 攻坚结果（2026-12-10）

> 本节记录计划落地后的真实执行状态，全部结论有构建/启动日志支撑。

### 8.1 结果总览

| 验证项 | 修复前 | 修复后 |
|---|---|---|
| `mvn test` | BUILD FAILURE（编译错 + 多处失败） | **BUILD SUCCESS，8 模块 82 用例全绿** |
| 可执行 jar | 无（core 没有 boot 插件） | `aidrclaw-app/target/aidrclaw-app-1.0.0-SNAPSHOT.jar`（55 MB） |
| 应用启动 | 无法启动（无 Web 层、无启动类所在模块） | **Tomcat 8080 启动成功，`/actuator/health` = UP** |
| 建表 | 无 Flyway，脚本是 MySQL 语法 | Flyway 自动迁移 V1/V2 成功（已按 PostgreSQL 重写） |
| 插件注册 | AI 插件不在任何模块内 | 6 个插件启动加载成功 |

启动日志摘要（`.planning/app-start-3.log`）：

```text
Tomcat started on port 8080 (http)
Started AidrclawApplication in 7.743 seconds
成功加载 6 个插件，插件列表：[asr, encryption-archive, web-capture, face, tts, local-storage]
```

MinIO 未启动只会让 `minio-storage` 插件初始化失败并记 ERROR，**不阻断应用启动**（降级符合预期）。

### 8.2 结构调整（P0-1 / P0-6）

- 新增 `aidrclaw-plugins-ai`：把原先游离在根目录 `src/main/java` 的 AsrPlugin / FacePlugin / TtsPlugin 收进模块，并补 `META-INF/services` 注册。
- 新增 `aidrclaw-app`：Spring Boot 启动模块（`AidrclawApplication` + `application.yml` + web/actuator/flyway/boot-maven-plugin），`aidrclaw-core` 退化为纯库。
- 移除 storage / capture-web 两个模块的 `META-INF/services` 注册，改为纯 Spring Bean，避免插件被实例化两次（启动日志中的 "已存在，跳过加载" 即此前的双注册隐患）。

### 8.3 修掉的真实缺陷（不只是让它编译过）

| # | 缺陷 | 影响 | 处理 |
|---|---|---|---|
| 1 | `PluginContext.getConfig()/getInput()` 返回**不可变视图**，而 5 处代码往里 `putAll` | 上传接口、存储编排、加密归档、插件加载**运行时必崩** `UnsupportedOperationException` | 改为构造时传入配置/输入 |
| 2 | `db/migration/V2` 是 MySQL 语法（`COMMENT` 列注释） | PostgreSQL 下 Flyway 直接失败，应用起不来 | 重写为 `ALTER TABLE ... ADD COLUMN` + `COMMENT ON COLUMN` |
| 3 | `EncryptionKeyStore` 不是 Spring Bean | 加密归档插件注入失败，应用起不来 | 新增 `CryptoConfig`，路径/口令走 `encryption.keystore.*` |
| 4 | `application.yml` 里 `spring.mybatis` 写错层级 | MyBatis 配置静默失效 | 提到顶层 `mybatis:` |
| 5 | `EncryptionKeyStore` 加载 0 字节文件抛 EOFException，且 `destroy()` 会清零调用方口令数组 | 密钥库二次初始化失败 | 空文件视为新库 + 口令防御性拷贝 |
| 6 | `EncryptionUtils` 测试断言 "不同 IV 密文相同" | 断言与 GCM 语义相反，掩盖真实行为 | 改为断言密文不同；密文长度按 明文+16(GCM tag)+12(IV) 校验 |
| 7 | 规则引擎依赖 Nashorn | JDK 17/21 无内置 JS 引擎，7 个用例报 `Script engine not available` | 引入 `nashorn-core:15.4`；`executeAction` 变量回写修正（原 `retryCount` 永远为 0） |
| 8 | `LocalStoragePlugin` 用 `Map.of` 装可能为 null 的主键 | mapper 未回填 id 时 NPE | 改 `HashMap` |
| 9 | 4 个 `@SpringBootTest` 在无 boot 配置类的模块里 | 测试跑不起来 | 改为纯 JUnit / Mockito |
| 10 | `ProcessInstanceTest` 取未定义节点 | 必然 null | 测试内注入节点定义 |

### 8.4 测试分层（P0-2 的落地）

- 根 pom 增加 `test.excluded.groups=integration`，surefire 默认排除 `@Tag("integration")`。
- 需要真实 MinIO 的 `MinioStoragePluginTest` 已归类为集成测试。
- 跑集成测试：`mvn test -Pintegration-tests`（需本地 MinIO）。

### 8.5 仍未做（下一轮 P1）

1. **前端接真**：`admin-react` 7 个页面仍是 Mock，零 `fetch/axios`；后端也没有对应的业务 REST 接口（目前只有 `/capture/upload` 一类插件接口）。
2. **空模块 `aidrclaw-plugins-flow`**：只有 pom，无任何源码——需决定是补实现还是从构建里摘掉。
3. **仓库卫生**：根目录调试产物 `record-page`、`record-page-full`、`invite-page`、`client-record-page`、`nul` 未清理（均未被 git 跟踪，不影响构建）。
4. **CI**：GitHub Actions 未配置（建议 `mvn -B verify` + `npm ci && npm run build`）。
5. **提交**：本轮改动全部留在工作区未提交，等你确认后再拆 commit（建议拆成"构造调整"、"缺陷修复"、"文档更新"三个）。
6. **依赖升级**：Flyway 9.22.3 对 PostgreSQL 18 提示"版本未经测试"，生产前建议升到 Flyway 10.x。

---

## 九、执行进展：P1 第一刀（2026-12-10 下午）

### 9.1 本轮交付

| 项 | 结果 |
|---|---|
| `aidrclaw-plugins-flow` 空模块 | 已实现 `FlowPlugin`（pluginId `flow-engine`），支持 list / detail / start / status / advance |
| 业务 REST 层 | `/api/plugins`、`/api/flows`、`/api/sessions` 三组接口，统一 `{code,message,data}` 响应 + 全局异常处理 + CORS |
| 数据库 | 新增 `V3__add_session_business_fields.sql`：会话表补客户名、产品、质检分数字段 |
| 前端 | 新增 `lib/api.ts`；插件市场、录制记录改为读真实接口；流程设计器从 classpath 流程定义渲染画布 |
| 测试 | 新增 11 个用例（flow 插件 5 + 接口层 6），全量 **93 用例全绿** |

实测（本地 PostgreSQL + `aidrclaw-app` fat jar）：

```text
GET  /api/plugins  → 7 个插件（含 flow-engine）
GET  /api/flows    → 2 个流程定义：fund-product-recording / wealth-product-recording
POST /api/sessions → 201 等价成功，返回 sessionId + 状态 IDLE
GET  /api/sessions → 能读回刚写入的会话（V3 字段生效）
Vite :3000/api/*   → 代理到 :8080 返回同一份 JSON，前端构建通过（409.82 kB / gzip 134.64 kB）
```

### 9.2 当时刻意没做、本章已补的部分

- ~~插件启停不持久化~~ → 第十章已落库到 `plugin_instance`。
- ~~会话全链路未闭环~~ → 第十章已打通 start / status / advance 到 `COMPLETED`。

### 9.3 仍刻意没做的部分（避免假装完成）

- **流程设计器只读**：画布可以从真实流程定义加载并继续编辑，但没有「保存回 YAML」，节点类型也只映射了 AI/CONDITION/HUMAN 三类。
- **录制回放未接**：`flow_session` 没有视频地址字段，录制记录页已去掉回放按钮，等存储链路打通后再加。
- **质检结果仍无表**：`quality_score` / `quality_passed` 字段已就位，但质检 Agent 还没把结果写进去。

---

## 十、执行进展：P1 第二刀（2026-12-11）

### 10.1 本轮交付

| 项 | 结果 |
|---|---|
| 插件启停持久化 | `PluginStateService` 改写为读写 `plugin_instance`（ACTIVE / DISABLED），启动时 `PluginLoaderRunner` 登记插件并**保留人工停用状态**；接口返回 `persistent: true` |
| 会话闭环 | 新增 `POST /api/sessions/{id}/start`、`GET .../flow`、`POST .../advance`，串起 flow-engine 的 start/status/advance |
| 会话状态回写 | 流程走到 END_NODE 时 `flow_session` 置 `COMPLETED`，`result` 区分 `PASS` / `MANUAL_PASS`（有节点失败但人工复核兜住），并写入 `end_time` |
| 客户端双录页 | 接入真实接口：显示会话状态与「当前环节」，可「启动流程」「下一环节」，节点失败时提示原因 |
| 测试 | core 新增 `ProcessEngineTest` 3 例，全量 **101 用例全绿** |

### 10.2 又挖出 4 个真实缺陷（都是这轮实测撞出来的）

| # | 缺陷 | 后果 | 处理 |
|---|---|---|---|
| 1 | `NodeExecutor.executeAiNode` 往 `PluginContext.getConfig()` 里 `put`（不可变视图） | 会话数据非空时抛 `UnsupportedOperationException` | 改为构造注入；同时**不再对共享插件调 init/destroy**，避免把 MinIO 客户端等资源销毁 |
| 2 | `TransitionManager` 把 `result` 绑定成 `result.getData()`，而流程 YAML 写的是 `result.success == true` | 所有基于 `result.success` 的条件恒为假，分支失效 | 绑定改为含 `success`/`statusCode`/`errorMessage` 的合并 Map |
| 3 | 没人调 `incrementRetryCount`，`retryCount` 恒为 0 | 条件 `retryCount < maxRetries` 永远真 → **节点原地死循环** | 自跳转时累加重试次数；新增 `MAX_AUTO_STEPS=20` 防止递归打爆栈 |
| 4 | 到达 END_NODE 时不执行结束节点 | 流程实例永远停在 RUNNING/PAUSED，会话无法结束 | 显式执行 END_NODE 并标记完成 |

另外两处配置与代码不一致，也一并修了：

- 两个流程 YAML 里写 `plugin: face-plugin`，实际插件 ID 是 `face` → 全部改掉。
- 基金流程的 `risk-assessment` 引用了不存在的 `risk-eval-plugin` → 改为 `MANUAL_NODE`（坐席录入测评结果），并在 YAML 里注明原因。

### 10.3 实测（真实 PostgreSQL + fat jar）

```text
PATCH /api/plugins/tts/enabled {enabled:false} → {"enabled":false,"persistent":true}
重启应用 → GET /api/plugins → tts=False        ← 停用状态跨重启保持
POST /api/sessions → sessionId
POST /api/sessions/{id}/start {processId} → currentNodeId=identity-verification
POST /api/sessions/{id}/advance → identity-verification 失败 → manual-review
POST /api/sessions/{id}/advance → manual-review → complete，processState=COMPLETED
GET  /api/sessions/{id} → state=COMPLETED, result=MANUAL_PASS, endTime 已写入
```

### 10.4 下一轮

1. **AI 节点入参缺失**：节点执行时没有把 action/媒体输入传给 ASR/Face 插件，目前 identity-verification 必然报「缺少 action 参数」——这是真实链路缺口，需要前端上传音视频后再补。
2. 质检落库：QualityInspectionAgent 产出写回 `flow_session.quality_*`。
3. 流程设计器「保存回 YAML」。

## 十一、执行进展：P1 第三刀（录制上传 + 质检落库，2026-12-11）

### 11.1 本轮交付

| 接口 | 说明 |
| --- | --- |
| `POST /api/sessions/{id}/recording` | multipart 上传，交给 `local-storage` 插件落盘（SHA-256 去重），文件引用回写 `flow_session` |
| `GET /api/sessions/{id}/recording` | 按会话回放/下载，`Content-Type` 取 `recording_mime`，`inline` 便于浏览器直接播 |
| `POST /api/sessions/{id}/inspect` | 调用 `QualityInspectionAgent`，把分数、通过标记、完整报告 JSON 写入 `flow_session` |
| `GET /api/sessions` / `{id}` | 新增 `hasRecording` / `recordingSize` / `playUrl` 三个视图字段 |

数据层：V4 迁移给 `flow_session` 加 `recording_file_id` / `recording_path` / `recording_size` / `recording_mime` / `quality_report`，并建 `idx_flow_session_recording_file` 索引；`FlowSession` 实体与 `FlowSessionMapper.xml` 同步补齐。

### 11.2 顺手修掉的 3 个缺陷

1. **Jackson 版本错配（运行期必炸）**：父 pom 只把 `jackson-databind` 钉到 2.17.0，`jackson-core` 仍是 Boot 3.2.4 带的 2.15.4，`databind` 调用 `core` 2.16+ 才有的 `BufferRecycler.releaseToPool()` → 任何 `ObjectMapper.writeValueAsString` 抛 `NoSuchMethodError`。改为 import `jackson-bom` 统一全家版本。这个坑原先被"没人手动序列化 JSON"掩盖着。
2. **`LocalStoragePlugin.loadFile` 的 hash 分支复制粘贴错误**：按 `fileHash` 查询时误调 `selectById(fileId)`，导致按哈希秒传永远读不到文件；新增 `StorageFileMapper.selectByHash` 修正。
3. **`storage_file` 主键不回填**：insert 缺 `useGeneratedKeys`，保存后 `fileId` 恒为 null，无法建立会话与文件的关联。

### 11.3 实测（真实 PostgreSQL + fat jar + 真实文件）

```text
POST /api/sessions {sessionId:smoke-093111} → state=IDLE
POST /api/sessions/smoke-093111/recording (8192 字节 webm)
  → fileId=1, size=8192, hash=708a0b06…bcf7
GET  /api/sessions/smoke-093111/recording → 200, 8192 字节
POST /api/sessions/smoke-093111/inspect → score=0, passed=false, reason=未找到对话状态
GET  /api/sessions/smoke-093111
  → hasRecording=true, recordingSize=8192, qualityScore=0,
    playUrl=/api/sessions/smoke-093111/recording
DB  : flow_session 该行 recording_file_id=1 / recording_size=8192 /
      recording_mime=application/octet-stream / quality_score=0 /
      quality_passed=false / quality_report={"score":0,...,"sessionId":"smoke-093111"}
```

测试从 101 → 104（新增上传、质检落库、无文件回放 400 三例）。

### 11.4 已知语义问题

`QualityInspectionAgent.inspect` 依赖 `DialogTreeManager` 的对话状态；没走对话环节的双录会直接判"未找到对话状态"→ score=0 / passed=false。对"AI 质检"这条语义是自洽的（没对话就无从质检），但会污染"纯人工双录"的通过率统计。下一轮需要区分"未质检"与"质检不通过"两个状态（建议加 `quality_state: PENDING/PASSED/FAILED/SKIPPED`），而不是用 `quality_passed=false` 一把兜住。

### 11.5 仍未做

1. AI 节点入参（见 10.4 第 1 条）——现在文件能存下来，但还没喂给 flow 节点的 ASR/Face 插件。
2. 流程设计器保存回 YAML。
3. 质检复核结论落库（前端"通过/拒绝"目前只在页面会话内有效，后端无复核接口）。

### 11.6 前端接真（同轮完成）

- `RecordList`：新增"录制文件"列（大小）、"回放"弹窗（`<video src=playUrl>` 直接播）与"质检"按钮（`POST /inspect` 后刷新）；质检结果用绿色提示条回显分数与原因。
- `QualityReview`：彻底去掉 MOCK，改为读 `/api/sessions`，分"已质检 / 待质检"，详情弹窗按需拉 `GET /api/sessions/{id}` 还原完整 `qualityReport`（含违规明细）；说明文字明确写出"复核结论暂未落库"。
- `ui/dialog.tsx`：原先没有关闭能力（遮罩不可点），补 `onClose`，两处弹窗都能关了。
- 后端配合：列表返回 `qualityReason` / `violationCount`，详情返回解析后的 `qualityReport` 对象，前端不用二次解析 JSON 字符串。

`admin-react` 构建通过（1685 modules，dist 416 KB / gzip 136 KB）。

### 11.7 质检语义拆分（同轮完成）

问题：原先只用 `quality_passed` 表达结果，没质检、质检不通过、根本没有质检条件（比如没走对话）三种情况全落到 `false`，通过率被污染。上一轮实测那条 `score=0 / passed=false / 未找到对话状态` 就是典型。

做法：新增 `quality_state`（`PENDING` / `PASSED` / `FAILED` / `SKIPPED`），`quality_score` / `quality_passed` 只在 PASSED / FAILED 时有值。

| 状态 | 含义 | 分数 |
| --- | --- | --- |
| `PENDING` | 还没质检（建会话时的默认值） | 空 |
| `PASSED` | 质检通过 | 0–100 |
| `FAILED` | 质检不通过（扣分或命中违规） | 0–100 |
| `SKIPPED` | 不适用：缺对话/录制等前置条件 | 空 |

配套改动：

- `QualityReport` 加 `applicable`（默认 true）与 `setSkipped()`；`QualityInspectionAgent` 在"没有对话状态"时改走 `createSkippedReport`（分数、通过标记都为 null），不再伪造成 0 分不通过。
- `QualityState.fromReport()` 收敛判定逻辑，REST 层与 `QualityInspectionTrigger` 共用，避免两处各写一套。
- V5 迁移：加列 + `idx_flow_session_quality_state` 索引；回填历史（有分数的按 passed 填 PASSED/FAILED，`quality_report` 含"未找到对话状态"的修正为 SKIPPED 并清空伪分数）。
- **顺手修掉 `QualityInspectionTrigger` 的 NPE**：`if (report.getPassed())` 在 SKIPPED（passed 为 null）时会拆箱炸掉；同时把它原先"TODO: 保存质检报告到数据库"真正接上 `saveQuality`，自动质检不再只是打日志。
- 前端：新增 `lib/quality.ts` 与 `components/admin/QualityCell.tsx` 统一渲染；录制记录页质检筛选改成四态；质检复核页头部改为「通过 / 不通过 / 未质检 / 不适用 + 通过率（不含不适用）」。

实测：

```text
Flyway: Migrating schema "public" to version "5 - add quality state"
GET  /api/sessions → smoke-093111  qualityState=SKIPPED  score=空  （历史数据已被迁移修正）
POST /api/sessions/state-104339/inspect
  → {"qualityState":"SKIPPED","score":null,"passed":null,"reason":"未找到对话状态，无可质检内容"}
DB   → quality_state=SKIPPED, quality_score=NULL, quality_passed=NULL, quality_report 仍保留完整 JSON
```

测试 106 → 111（core 新增 `QualityStateTest` 5 例：空报告、不适用、通过、不通过、`setSkipped` 清空分数；app 新增 SKIPPED / FAILED 两个接口分支）。

## 十二、执行进展：P1 第四刀（AI 节点入参，2026-12-11）

### 12.1 问题

`NodeExecutor.executeAiNode` 构造 `PluginContext` 时 input 写死为 `Map.of()`，插件永远收不到 `action`；`identity-verification` 因此必然报「缺少 action 参数」。这不是配置问题，是链路缺了一段：**文件能存进对象存储，但没人把字节喂给插件**。

### 12.2 方案

三层打通，节点参数与媒体分开：

1. **节点固定参数**：`ProcessNode` 新增 `params`，YAML 里可直接声明。
   ```yaml
   - nodeId: identity-verification
     plugin: face
     params: { action: compare }
   ```
2. **会话级媒体输入**：`start` / `advance` 接受可选 `inputs`，落在 `processInstance.context.sessionData["inputs"]`。
   键名以 `FileId` 结尾的（如 `image1FileId`）由 `NodeExecutor` 调 `local-storage` 的 `load` 读出 `byte[]`，
   并以去掉后缀的名字（`image1`）注入——正好对上 face 插件的入参约定，前端不用关心存储细节。
3. **上传入口分离**：新增 `POST /api/sessions/{id}/assets`（`type=id-card` / `selfie` / 任意业务类型），
   只返回 `fileId`，**不写 `recording_*` 字段**。原来只能借 `/recording` 传身份证照，会把会话的"录制文件"覆盖成一张 jpg，语义是错的。

优先级：节点 `params` 先入 map，会话 `inputs` 后入覆盖，因此同一参数以会话输入为准。

### 12.3 实测（本地 stub 人脸服务 + 真实 PostgreSQL）

用 `.planning/face-stub.js` 起 8001 端口的假服务（`/face/compare` 返回 `similarity=0.93, match=true`），跑真实链路：

```text
POST /api/sessions {sessionId: verify-105923}
POST /api/sessions/{id}/assets  (id-card.jpg, type=id-card) → fileId=4
POST /api/sessions/{id}/assets  (selfie.jpg,  type=selfie)  → fileId=5
POST /api/sessions/{id}/start {processId, inputs:{image1FileId:4, image2FileId:5}} → identity-verification
POST /api/sessions/{id}/advance → identity-verification → risk-assessment      [RUNNING]
POST /api/sessions/{id}/advance → risk-assessment → confirmation              [PAUSED]
POST /api/sessions/{id}/advance → confirmation → complete                     [COMPLETED]
GET  /api/sessions/{id} → state=COMPLETED result=PASS hasRecording=false
history: identity-verification → risk-assessment → risk-disclosure → product-introduction → confirmation → complete
```

关键点：`hasRecording=false` 说明资产上传没有污染录制字段；日志里 `人脸比对完成：相似度=0.93, 匹配=true` 说明 face 插件真的拿到了两张图的字节，而不是空参数。

### 12.4 顺手修掉的两个瑕疵

1. **`history` 里 `complete` 出现两次**：`ProcessEngine` 在 END_NODE 分支调完 `executeNode` 后又 `markNodeCompleted` 一次，而 `executeEndNode` 内部已经标记过。去掉外层那次。
2. `FacePlugin` 的日志用 `{:.4f}`（不是 slf4j 占位符），打出来是字面量，改回 `{}`。

### 12.5 前端

- `ClientRecord`：录制停止后真正调用 `/recording` 上传（原来只有一句"实际应用中会上传"的注释）；新增「身份核验」卡片，选两张图 → 自动上传 → start / advance 带 `image1FileId`、`image2FileId`，结果用提示条回显。
- `api.sessions.start/advance` 支持可选 `inputs`；新增 `uploadAsset`。

### 12.6 仍未做

1. 流程里没有 ASR 节点——`asr` 插件能拿到 `audioData` 了，但没有流程定义调用它（需要补"话术播报/客户应答"节点）。
2. 质检复核结论落库。
3. 前端流程设计器保存回 YAML。
## 十三、执行进展：P1 第五刀（ASR 节点 + 复核落库，2026-12-11）

两件事依次做：先补流程缺口，再把复核结论真正写进库。

### 13.1 流程补 ASR 客户应答节点

基金 / 理财两个流程在 `risk-disclosure` 之后插入 `customer-response`：

```yaml
- nodeId: customer-response
  name: 客户应答
  nodeType: AI_NODE
  plugin: asr
  params: { sampleRate: 16000 }
  timeout: 300
  maxRetries: 2
  retryDelay: 1000
  transitions:
    - condition: "result.success == true && result.confidence >= 0.8"
      next: product-introduction
    - condition: "result.success == false && retryCount < maxRetries"
      next: customer-response
    - condition: "result.success == false && retryCount >= maxRetries"
      next: manual-review
```

`ProcessDefinitionLoaderTest` 新增 3 例，锁住节点存在性、插件名、采样率与 face 节点的 `params.action`。

### 13.2 挖出的坑：`audioFileId` 注入成了 `audio`

第一轮实测 ASR 节点连挂 3 次（重试耗尽转人工复核）。根因是两套命名撞车：
`NodeExecutor` 的约定是「键名去掉 `FileId` 后缀即参数名」，所以 `audioFileId` → `audio`；
而 `AsrPlugin` 读的是 `getInput("audioData", byte[].class)`。参数名对不上，插件拿到 null。

修法不加隐式魔法，而是把映射写成显式的：

```json
{ "inputs": { "image1FileId": 6, "image2FileId": 7, "audioData": { "fileId": 8 } } }
```

`NodeExecutor.buildNodeInput` 同时支持两种写法：`xxxFileId` 简写、`{参数名: {fileId: n}}` 显式映射。
后者专门用于「插件参数名与文件名不一致」的场景，将来 TTS 之类同名冲突也不用再改引擎。`NodeExecutorTest` 补 1 例。

### 13.3 实测（face stub 8001 + asr stub 8000 + 真实 PostgreSQL）

```text
POST /api/sessions {sessionId: asr-111253}
POST /{id}/assets  id-card → 6 / selfie → 7 / audio → 8
POST /{id}/start {processId: fund-product-recording,
                  inputs: {image1FileId:6, image2FileId:7, audioData:{fileId:8}}}
POST /{id}/advance → identity-verification → risk-assessment [RUNNING]  (similarity=0.93)
POST /{id}/advance → risk-assessment → confirmation          [PAUSED]
POST /{id}/advance → confirmation → complete                 [COMPLETED]
GET  /{id} → state=COMPLETED result=PASS
history: identity-verification → risk-assessment → risk-disclosure
         → customer-response → product-introduction → confirmation → complete
```

`customer-response` 只出现一次（不再重试），终态 `PASS`，说明 ASR 节点拿到音频字节、置信度 0.92 过线、
转场按 `confidence >= 0.8` 走到 `product-introduction`。

顺带解释上一轮那个「`risk-assessment` 返回 success=false」的怪现象：`advance` 返回的 `nodeId` 是**上一次执行**的节点，
`currentNodeId` 才是落点。当 ASR 失败时，流程会一路跑到 `manual-review` 才停，于是响应里看到
`nodeId=risk-assessment, currentNodeId=manual-review, success=false`。不是 MANUAL_NODE 的语义问题。

### 13.4 复核结论落库

| 层 | 改动 |
| --- | --- |
| 迁移 | `V6__add_review_fields.sql`：`review_state`（默认 PENDING）、`review_comment`、`reviewer`、`reviewed_at` + 索引 |
| 实体 | `ReviewState` 枚举（PENDING/APPROVED/REJECTED，`fromDecision` 兼容 approve/approved/pass、reject/rejected/refuse）；`FlowSession` 加 4 个字段 |
| Mapper | resultMap / insert / update 补齐 4 列 |
| Service | `FlowSessionService.saveReview`：只有质检状态是 PASSED/FAILED 才允许复核，PENDING/SKIPPED 直接 400，避免脏数据 |
| 接口 | `POST /api/sessions/{id}/review`，body `{decision, comment, reviewer}`，返回复核状态与时间；`toView` 输出 reviewState/reviewComment/reviewer/reviewedAt |
| 前端 | `QualityReview` 去掉本地 `decisions` state，改调接口；列表新增复核徽标 + 复核人；详情弹窗回显已有复核结论与时间；头部统计加「已复核 N」 |

### 13.5 实测

```text
POST /review {decision: approve, comment: 录像完整，话术合规, reviewer: 李四}
  → 200 {"reviewState":"APPROVED","reviewedAt":"2026-12-11T11:19:04.536"}
POST /review {decision: reject, comment: 风险揭示语速过快, reviewer: 王五}
  → 200 {"reviewState":"REJECTED"}                 # 允许改判，覆盖旧结论
POST /review  (SKIPPED 会话) → 400 该会话质检状态为 SKIPPED，没有可复核的质检结论
POST /review  (PENDING 会话) → 400 该会话质检状态为 PENDING
POST /review  {decision: maybe} → 400 非法 decision
SELECT … → quality_state=PASSED quality_score=88 review_state=REJECTED reviewer/comment/时间均已落库
```

测试：全 reactor 118 例全绿（core 68 / storage 2 / capture-web 12 / ai 10 / flow 5 / app 21），
`SessionControllerTest` 新增 3 例（复核成功、SKIPPED 拒绝、缺 decision 拒绝）。

### 13.6 仍未做

1. 前端流程设计器保存回 YAML（`FlowDesigner` 目前只读）。
2. 质检报告里的「对话状态」来源——ASR 识别的文本还没有写进质检用的会话记录，所以 `inspect` 仍大概率落到 `SKIPPED`。
   要让自动质检真正生效，得把 `customer-response` 节点的识别文本按节点顺序存进会话上下文，质检 Agent 从那里读。
