# 智能双录系统 - 启动指南

## V1.0 MVP 启动说明

**版本**: V1.0 MVP  
**更新日期**: 2026 年 12 月 10 日

> **模块结构（2026-12 调整后）**
> - `aidrclaw-app` — Spring Boot 启动模块，唯一可执行入口（`application.yml` 也在这里）
> - `aidrclaw-core` — 插件内核、流程引擎、状态机、规则引擎、加密工具（纯库，无启动类）
> - `aidrclaw-plugin-api` — 插件 SPI 接口
> - `aidrclaw-plugins-storage` / `-capture-web` / `-ai` — 存储、Web 采集、AI 三类插件
>
> 启动模块依赖所有插件模块，插件由 Spring 容器 + ServiceLoader 双通道注册。

---

## 前置条件

### 必需软件
- Java 21+
- Node.js 18+
- PostgreSQL 14+
- Docker Desktop (用于 AI 服务)

### 可选软件
- MinIO (对象存储，可使用本地磁盘替代)

---

## 快速启动（开发模式）

### 1. 启动数据库

**使用 Docker**:
```bash
docker run -d \
  --name aidrclaw-postgres \
  -e POSTGRES_PASSWORD=123456 \
  -e POSTGRES_DB=aidrclaw \
  -p 5432:5432 \
  -v aidrclaw-data:/var/lib/postgresql/data \
  postgres:14
```

**或使用本地 PostgreSQL**:
```bash
# Windows (使用 pg_ctl)
pg_ctl -D "C:\Program Files\PostgreSQL\14\data" start

# 创建数据库
createdb -U postgres aidrclaw
```

### 2. 启动 AI 服务（可选）

如果不需要 AI 功能（ASR、人脸、TTS），可跳过此步骤。

```bash
# 启动所有 AI 服务
docker-compose -f docker-compose.ai.yml up -d

# 查看状态
docker-compose -f docker-compose.ai.yml ps

# 停止 AI 服务
docker-compose -f docker-compose.ai.yml down
```

**AI 服务端口**:
- ASR 服务：http://localhost:8000
- 人脸服务：http://localhost:8001
- TTS 服务：http://localhost:8002

### 3. 启动后端服务

```bash
# 项目根目录
cd F:\claude-studio\projects\aidrclaw

# Maven 构建并启动（启动模块是 aidrclaw-app）
mvn spring-boot:run -pl aidrclaw-app

# 或先打包再运行
mvn -DskipTests package
java -jar aidrclaw-app/target/aidrclaw-app-1.0.0-SNAPSHOT.jar

# 或使用 IDE 启动 aidrclaw-app/src/main/java/com/aidrclaw/AidrclawApplication.java
```

数据库表结构由 **Flyway** 在启动时自动执行 `aidrclaw-core/src/main/resources/db/migration/` 下的脚本（`V1__init.sql`、`V2__add_storage_columns.sql`），无需手工建表。**数据库连接串默认指向 `localhost:5432/aidrclaw`，需先按第 1 步准备数据库，否则启动会失败。**

**后端服务地址**: http://localhost:8080

**验证后端启动**:
```bash
curl http://localhost:8080/actuator/health
# 应返回：{"status":"UP"}
```

### 4. 启动管理后台前端

```bash
# 新开终端
cd admin-react

# 安装依赖（首次运行）
npm install

# 启动开发服务器
npm run dev
```

**管理后台地址**: http://localhost:3000

**默认路由**:
- `/admin` - 管理后台首页（重定向到插件市场）
- `/admin/plugins` - 插件市场
- `/admin/flows` - 流程设计器
- `/admin/records` - 录制记录
- `/admin/quality` - 质检复核
- `/record/:sessionId` - 客户端双录界面
- `/invite/:sessionId` - 邀请生成器

---

## 生产环境启动

### 1. 构建后端

```bash
# 构建可执行 JAR（Spring Boot repackage，fat jar ≈ 55MB）
mvn clean package -DskipTests

# 输出：aidrclaw-app/target/aidrclaw-app-1.0.0-SNAPSHOT.jar
```

### 2. 构建前端

```bash
cd admin-react

# 生产构建
npm run build

# 输出：admin-react/dist/
```

### 3. 部署

**后端部署**:
```bash
java -jar aidrclaw-app/target/aidrclaw-app-1.0.0-SNAPSHOT.jar \
  --spring.profiles.active=prod \
  --server.port=8080
```

**前端部署**:
将 `admin-react/dist/` 部署到 Nginx 或其他 Web 服务器。

**Nginx 配置示例**:
```nginx
server {
    listen 80;
    server_name your-domain.com;

    location / {
        root /path/to/admin-react/dist;
        index index.html;
        try_files $uri $uri/ /index.html;
    }

    location /api {
        proxy_pass http://localhost:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
    }

    location /ws {
        proxy_pass http://localhost:8080;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "upgrade";
    }
}
```

---

## 配置说明

### 环境变量

**后端配置** (`aidrclaw-app/src/main/resources/application.yml`):

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `spring.datasource.url` | `jdbc:postgresql://localhost:5432/aidrclaw` | PostgreSQL 连接 |
| `spring.datasource.username` | `postgres` | 数据库用户名 |
| `spring.datasource.password` | `123456` | 数据库密码 |
| `server.port` | `8080` | 后端服务端口 |
| `spring.flyway.enabled` | `true` | 启动时自动迁移表结构 |
| `encryption.keystore.path` | `./data/keystore/aidrclaw.jceks` | 加密密钥库（可用 `AIDRCLAW_KEYSTORE_PATH` 覆盖） |
| `encryption.keystore.password` | `aidrclaw-dev` | 密钥库口令（生产用 `AIDRCLAW_KEYSTORE_PASSWORD` 覆盖） |
| `minio.endpoint` | `http://localhost:9000` | MinIO 端点（不可用时插件降级，不影响启动） |
| `plugins.asr.asr.service.url` | `http://localhost:8000` | ASR 服务地址 |
| `plugins.face.face.service.url` | `http://localhost:8001` | 人脸服务地址 |
| `plugins.tts.tts.service.url` | `http://localhost:8002` | TTS 服务地址 |

插件配置统一写在 `plugins.<pluginId>.*` 节点下，启动时由 `PluginLoaderRunner` 注入对应插件；配置写错只会让该插件初始化失败并记 ERROR，不会阻断应用启动。

**前端配置** (`admin-react/vite.config.ts`):

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `server.port` | `3000` | 前端开发服务器端口 |
| `server.proxy./api` | `http://localhost:8080` | API 代理地址 |
| `server.proxy./ws` | `ws://localhost:8080` | WebSocket 代理地址 |

### 禁用 AI 服务

如果不需要 AI 功能，在 `application.yml` 中设置：

```yaml
ai:
  asr:
    enabled: false
  face:
    enabled: false
  tts:
    enabled: false
```

---

## 常见问题

### 1. 数据库连接失败

**错误**: `org.postgresql.util.PSQLException: Connection refused`

**解决方案**:
1. 检查 PostgreSQL 是否运行：`docker ps | grep postgres` 或 `pg_ctl status`
2. 检查端口是否被占用：`netstat -ano | findstr 5432`
3. 检查防火墙设置

### 2. 前端构建失败

**错误**: `npm run build` 失败

**解决方案**:
1. 删除 `node_modules` 和 `package-lock.json`
2. 重新安装依赖：`npm install`
3. 检查 Node.js 版本：`node -v`（需要 18+）

### 3. 后端启动失败

**错误**: `Port 8080 was already in use`

**解决方案**:
1. 查找占用端口的进程：`netstat -ano | findstr 8080`
2. 终止进程或修改端口：`server.port=8081`

### 4. AI 服务无法启动

**错误**: Docker 容器启动失败

**解决方案**:
1. 检查 Docker Desktop 是否运行
2. 检查端口占用：`netstat -ano | findstr 8000`
3. 查看容器日志：`docker-compose -f docker-compose.ai.yml logs`

---

## 测试验证

### 0. 跑测试

```bash
# 单元测试（默认排除需要 MinIO 等外部依赖的集成测试）
mvn test

# 连同集成测试一起跑（需本地 MinIO 已启动）
mvn test -Pintegration-tests
```

### 1. 后端健康检查

```bash
curl http://localhost:8080/actuator/health
# 应返回：{"status":"UP"}
```

### 2. 前端页面访问

- 访问 http://localhost:3000/admin
- 应看到插件市场页面
- 可切换插件启用状态

### 3. 流程设计器

- 访问 http://localhost:3000/admin/flows
- 应看到 4 个流程节点（身份核验、风险揭示、产品介绍、确认签字）
- 可拖拽和连接节点

### 4. 录制记录

- 访问 http://localhost:3000/admin/records
- 应看到 Mock 数据（2 条录制记录）
- 可搜索和筛选

### 5. 质检复核

- 访问 http://localhost:3000/admin/quality
- 应看到 Mock 质检结果
- 可打开复核对话框

### 6. 邀请生成器

- 访问 http://localhost:3000/invite/test-session
- 应看到二维码和邀请链接
- 可复制链接

### 7. 客户端双录界面

- 访问 http://localhost:3000/record/test-session?token=test-token
- 应看到欢迎提示
- 应显示虚拟坐席界面占位

---

## 开发工作流

### 1. 启动开发环境

```bash
# 终端 1: 数据库
docker run -d --name aidrclaw-postgres -e POSTGRES_PASSWORD=123456 -e POSTGRES_DB=aidrclaw -p 5432:5432 postgres:14

# 终端 2: AI 服务（可选）
docker-compose -f docker-compose.ai.yml up -d

# 终端 3: 后端
cd F:\claude-studio\projects\aidrclaw
mvn spring-boot:run -pl aidrclaw-app

# 终端 4: 前端
cd admin-react
npm run dev
```

### 2. 热重载

- **后端**: 未引入 Spring DevTools，改完代码需重启（`mvn spring-boot:run -pl aidrclaw-app` 重新执行，或 IDE 重启）
- **前端**: 代码修改后自动刷新页面（Vite HMR）

### 3. 日志查看

**后端日志**:
```bash
# 控制台输出
# 或在 application.yml 配置日志文件路径
```

**前端日志**:
- 浏览器开发者工具 Console
- 终端输出（Vite 日志）

**AI 服务日志**:
```bash
docker-compose -f docker-compose.ai.yml logs -f
```

---

## 下一步

V1.0 MVP 已完成！建议：

1. **功能测试**: 验证所有页面和功能正常工作
2. **性能优化**: 根据需要调整数据库连接池、前端构建优化
3. **安全加固**: 配置生产环境密码、启用 HTTPS
4. **部署准备**: 配置 CI/CD、准备生产环境

---

*Last updated: 2026 年 3 月 25 日 - V1.0 MVP*
