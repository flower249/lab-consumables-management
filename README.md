# 高校实验室耗材申领与库存管理系统

Vue 3 + Vite 前端通过 REST API 调用 Spring Boot。MySQL 保存业务数据，Redis 缓存分类。两个课程演示账号分别作为申领人和管理员。

## 前期文档

- [可行性分析报告](docs/feasibility.md)
- [需求规格说明书](docs/requirements.md)

## Windows 演示一键启停

在项目根目录双击 `start-demo.cmd` 启动，双击 `stop-demo.cmd` 停止。脚本依次启动现有 MySQL 数据目录、便携 Redis、Spring Boot 和手机预览，等待服务就绪后显示电脑和手机访问地址。重复启动会复用脚本已管理的进程。手机和电脑应连接同一 Wi-Fi，手机地址会按电脑当前的局域网地址生成。

演示账号沿用现有数据库。数据保存在 `.run/mysql`，停止或重启会保留申领、库存和流水。日志和进程记录保存在 `.run`。脚本使用已有前端构建和后端 JAR，MySQL 安装目录可通过 `LAB_MYSQL_BIN` 指定。手机预览只监听选中的局域网地址，并限制访问来源在同一子网。

## 本地运行

依赖 Java 21、Maven、Node.js、MySQL 8.0.16 及以上和 Redis。请在已有 MySQL 实例中建库，并为项目单独配置账号，允许在该库内初始化表和读写。

```sql
CREATE DATABASE IF NOT EXISTS lab_consumables CHARACTER SET utf8mb4;
```

从仓库根目录打开 PowerShell。设置实际连接口令，为两个演示账号设置不同的 12–72 UTF-8 字节密码。应用首次启动时按配置创建尚不存在的账号。

```powershell
$env:LAB_DB_USER = 'lab'
$env:LAB_DB_PASSWORD = Read-Host '数据库账号密码' -MaskInput
$env:LAB_ADMIN_PASSWORD = Read-Host 'admin 初始密码' -MaskInput
$env:LAB_STUDENT_PASSWORD = Read-Host 'student 初始密码' -MaskInput
mvn "-Dmaven.repo.local=$PWD/.maven-local" spring-boot:run
```

默认 MySQL 连接为 `127.0.0.1:3306/lab_consumables`，可用 `LAB_DB_URL` 修改。Redis 默认在 `127.0.0.1:6379`，可用 `LAB_REDIS_HOST` 和 `LAB_REDIS_PORT` 修改。部署在 HTTPS 后可设置 `LAB_SECURE_COOKIE=true`。

另开一个 PowerShell，从仓库根目录启动前端。Vite 把同源的 `/api` 请求转发到本机 8080 端口。

```powershell
Set-Location frontend
npm.cmd install --cache ../.cache/npm
npm.cmd run dev -- --host 0.0.0.0
```

用浏览器访问 `http://localhost:5173`。同一局域网的手机可访问 `http://电脑局域网地址:5173`。前端生产构建使用 `npm.cmd run build`，将 `frontend/dist` 交给静态服务器托管，并将同站点的 `/api` 转发到 Spring Boot，两个进程的端口可按机器配置调整。

## 演示和答辩

1. 使用 admin 登录，新增“标签纸”，分类“办公耗材”，单位“包”，登记入库 10 包。
2. 使用另一浏览器或无痕窗口，登录 student，申请 3 包并填写用途。
3. 回到管理员页面审核申请，查看库存变为 7 包及流水里的 −3。
4. 提交一笔数量超过剩余库存的申请，尝试通过，检查申请仍为待审核。录入驳回原因后驳回，检查库存没有变化。

核心流程在 `Inventory.review`。申请行锁阻止同一申请被重复处理，并发申请通过带余额条件的更新争用库存。审批结果、扣减、流水在一个数据库事务内提交。缓存只服务于分类查询。答辩前应结合实际部署填写实验报告里的测试结果。

## 本次验证记录

- Maven 后端打包和 Vite 前端生产构建通过。
- 在独立 MySQL 8.0.46 实例验证登录退出、角色权限、重复名称、非整数数量、入库、并发争用库存、重复审批、驳回与流水。
- Chrome 1280 px 与 Edge 390 px 移动视口通过登录、库存浏览与申领记录检查。390 px 为浏览器模拟视口。
- 100 种耗材、1000 笔申请，10 并发共发送 50 次库存和申请列表查询，本机端到端 p95 为 109 ms。
- 验证了 Redis 不可用时从 MySQL 读取分类。本机 Redis 8.12.2 实测分类缓存写入后 TTL 为 30 秒，重复查询使命中计数增加，新增耗材会立即清除缓存，下一次查询重新写入分类。
