# 智能双录系统 - 调试指南

## 当前状态

**更新时间**: 2026 年 12 月 10 日  
**当前状态**: 后端已可启动（`mvn test` 全绿 82 用例，`aidrclaw-app` 可执行 jar 启动成功，Tomcat 8080 + actuator health UP，6 个插件加载）

---

## 应用启动状态

### ✅ 前端服务（已启动）

**状态**: 运行中  
**端口**: 3001（3000 被占用，自动切换到 3001）  
**地址**: http://localhost:3001/admin

**可用路由**:
- `/admin` → 管理后台（重定向到插件市场）
- `/admin/plugins` → 插件市场
- `/admin/flows` → 流程设计器
- `/admin/records` → 录制记录
- `/admin/quality` → 质检复核
- `/invite/:sessionId` → 邀请生成器
- `/record/:sessionId` → 客户端双录界面

### ✅ 后端服务（可启动）

**状态**: 已验证可启动（2026-12-10 实测）  
**端口**: 8080  
**地址**: http://localhost:8080

**启动命令**:
```bash
cd F:\claude-studio\projects\aidrclaw
mvn spring-boot:run -pl aidrclaw-app
# 或：java -jar aidrclaw-app/target/aidrclaw-app-1.0.0-SNAPSHOT.jar
```

**启动前检查**:
- [ ] PostgreSQL 数据库已启动
- [ ] 数据库 `aidrclaw` 已创建（表结构由 Flyway 自动迁移）
- [ ] 数据库用户名/密码：`postgres` / `123456`

### ⏳ AI 服务（可选）

**状态**: 未启动（可选功能）

**启动命令**（需要 Docker）:
```bash
docker-compose -f docker-compose.ai.yml up -d
```

**服务端口**:
- ASR: http://localhost:8000
- Face: http://localhost:8001
- TTS: http://localhost:8002

---

## 快速启动

### 方案 1：一键启动（推荐）

**Windows**:
```batch
start-dev.bat
```

此脚本会：
1. 检查环境（Java, Maven, Node.js）
2. 提示启动数据库
3. 启动后端服务（新窗口）
4. 启动前端服务（新窗口）
5. 自动打开浏览器

### 方案 2：手动启动

**步骤 1: 启动数据库**

使用 Docker:
```bash
docker run -d --name aidrclaw-postgres \
  -e POSTGRES_PASSWORD=123456 \
  -e POSTGRES_DB=aidrclaw \
  -p 5432:5432 \
  postgres:14
```

或使用本地 PostgreSQL:
```bash
# Windows
pg_ctl -D "C:\Program Files\PostgreSQL\14\data" start

# 创建数据库
createdb -U postgres aidrclaw
```

**步骤 2: 启动后端**

```bash
cd F:\claude-studio\projects\aidrclaw
mvn spring-boot:run -pl aidrclaw-app
```

**步骤 3: 启动前端**（如未运行）

```bash
cd admin-react
npm run dev
```

---

## 调试检查清单

### 前端问题

#### 页面无法访问

**检查**:
1. 前端服务是否运行：`http://localhost:3001`
2. 端口是否被占用：`netstat -ano | findstr 3001`
3. 防火墙是否阻止

**解决**:
```bash
# 重启前端
cd admin-react
npm run dev
```

#### Mock 数据不显示

**检查**:
- `src/pages/admin/PluginMarket.tsx` - MOCK_PLUGINS
- `src/pages/admin/RecordList.tsx` - MOCK_RECORDINGS
- `src/pages/admin/QualityReview.tsx` - MOCK_RESULTS

**解决**: Mock 数据是硬编码的，确保组件正确导入和使用这些数据。

#### 路由错误

**检查**:
- `src/App.tsx` - 路由配置
- `react-router-dom` 是否正确安装

**解决**:
```bash
npm install react-router-dom
```

### 后端问题

#### 数据库连接失败

**错误**: `org.postgresql.util.PSQLException: Connection refused`

**检查**:
1. PostgreSQL 是否运行
2. 端口 5432 是否被占用
3. 数据库 `aidrclaw` 是否存在

**解决**:
```bash
# 检查 PostgreSQL 状态
docker ps | grep postgres

# 或本地 PostgreSQL
pg_ctl status

# 创建数据库
createdb -U postgres aidrclaw
```

#### 端口被占用

**错误**: `Port 8080 was already in use`

**解决**:
```bash
# 查找占用进程
netstat -ano | findstr 8080

# 终止进程或使用其他端口
# 修改 application.yml: server.port=8081
```

#### AI 服务连接失败

**错误**: `Connect to localhost:8000 failed`

**解决**:
1. 禁用 AI 服务（临时）:
   ```yaml
   # application.yml
   ai:
     asr:
       enabled: false
     face:
       enabled: false
     tts:
       enabled: false
   ```

2. 或启动 AI 服务:
   ```bash
   docker-compose -f docker-compose.ai.yml up -d
   ```

---

## 日志查看

### 前端日志

**位置**:
- 浏览器开发者工具 Console
- 启动前端的终端窗口

**常见日志**:
```
VITE v5.4.21  ready in 1026 ms
➜  Local:   http://localhost:3001/
```

### 后端日志

**位置**: Spring Boot 启动终端

**常见日志**:
```
  .   ____          _            __ _ _
 /\\ / ___'_ __ _ _(_)_ __  __ _ \ \ \ \
( ( )\___ | '_ | '_| | '_ \/ _` | \ \ \ \
 \\/  ___)| |_)| | | | | || (_| |  ) ) ) )
  '  |____| .__|_| |_|_| |_\__, | / / / /
 =========|_|==============|___/=/_/_/_/
 :: Spring Boot ::  (v3.x.x)

2026-03-25T... INFO  - Started Application in X.XXX seconds
```

### 数据库日志

**Docker**:
```bash
docker logs aidrclaw-postgres
```

**本地 PostgreSQL**:
```bash
# Windows 事件查看器
# 或 PostgreSQL 日志目录
```

---

## API 测试

### 健康检查

```bash
curl http://localhost:8080/actuator/health
# 预期：{"status":"UP"}
```

### 插件列表（待实现）

```bash
curl http://localhost:8080/api/admin/plugins
# 预期：插件列表 JSON
```

### 录制记录（待实现）

```bash
curl http://localhost:8080/api/admin/records
# 预期：录制记录列表 JSON
```

---

## 性能调试

### 前端性能

**Chrome DevTools**:
1. F12 → Performance 标签
2. 录制页面加载
3. 分析瓶颈

**常见问题**:
- 组件渲染过慢 → 使用 React.memo
- 网络请求慢 → 检查 API 响应时间
- 内存泄漏 → 检查 useEffect cleanup

### 后端性能

**JVM 监控**:
```bash
# 使用 jvisualvm 或 jconsole
jvisualvm
```

**慢查询日志**:
```yaml
# application.yml
spring:
  jpa:
    show-sql: true
    properties:
      hibernate:
        format_sql: true
```

---

## 常见问题 FAQ

### Q1: 前端页面空白

**A**: 检查：
1. 浏览器 Console 是否有错误
2. 路由配置是否正确
3. 组件是否正确导入

### Q2: 后端启动慢

**A**: 可能原因：
1. 数据库连接慢 → 检查网络
2. Maven 依赖下载 → 使用镜像
3. Spring 初始化 → 正常现象

### Q3: Mock 数据不显示

**A**: 检查：
1. 组件是否正确导入 Mock 数据
2. useState 是否正确初始化
3. Table 组件是否正确渲染

### Q4: 端口冲突

**A**: 解决：
1. 查找占用进程：`netstat -ano | findstr PORT`
2. 终止进程或修改配置端口

---

## 开发工具

### 推荐 IDE

- **前端**: VS Code + React 插件
- **后端**: IntelliJ IDEA 或 Eclipse
- **数据库**: DBeaver 或 pgAdmin

### 浏览器扩展

- React Developer Tools
- Redux DevTools
- JSON Viewer

### API 测试工具

- Postman
- curl
- httpie

---

## 下一步

1. **启动后端服务**
   ```bash
   cd F:\claude-studio\projects\aidrclaw
   mvn spring-boot:run -pl aidrclaw-app
   ```

2. **验证后端启动**
   ```bash
   curl http://localhost:8080/actuator/health
   ```

3. **访问管理后台**
   - http://localhost:3001/admin

4. **测试功能**
   - 插件市场：切换插件状态
   - 流程设计器：查看流程节点
   - 录制记录：搜索和筛选
   - 质检复核：打开复核对话框
   - 邀请生成器：生成二维码
   - 客户端双录：访问双录界面

---

*Last updated: 2026 年 3 月 25 日 - V1.0 MVP*
