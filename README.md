# Campus-Study-Room-Seat-Reservation 校园自习室座位预约系统

课程设计项目：面向校内图书馆 / 自习室的座位预约与履约管理系统，前后端分离，覆盖学生选座预约、签到履约、信用分约束、研讨室组队与管理端工单闭环。

## 技术栈

- **后端**：Java 17、Spring Boot 3.3.5、Spring Data JPA / Hibernate、Session 登录鉴权、REST 接口
- **前端**：Vue 3.5、Element Plus 2.8、Vue Router 4（Hash 模式）、Vite 5、axios、qrcode
- **数据库**：MySQL 9.1，6 张业务表（用户、房间、座位、预约、信用流水、报修工单）

## 目录结构

```
seat-reservation/
├── src/main/java/com/limilk/seatreservation/
│   ├── controller/   接口控制层，参数校验与 Session 鉴权
│   ├── service/      业务规则：预约、信用分、组队、报修、封禁恢复
│   ├── repository/   JPA 数据访问
│   ├── entity/       数据实体与状态枚举
│   ├── dto/          请求 / 视图对象
│   ├── common/       统一返回结构与业务异常
│   └── config/       跨域、拦截器与演示种子数据初始化
├── frontend/
│   └── src/views/    登录、阅览室列表、座位图、我的预约、信用记录、报修、管理后台
└── pom.xml
```

## 本地运行

### 1. 数据库

准备 MySQL，创建数据库 `seat_reservation`（JPA 配置为自动建表），在 `src/main/resources/application.yml` 中确认数据源地址、端口与账号。

### 2. 后端

```bash
mvn spring-boot:run
```

后端默认监听 `8080`，首次启动由初始化程序写入演示房间、座位与账号。

### 3. 前端

```bash
cd frontend
npm install
npm run dev
```

前端默认监听 `5173`，浏览器打开对应地址即可。

## 演示账号

| 角色 | 账号 | 密码 |
| --- | --- | --- |
| 管理员 | `admin` | `admin123` |
| 学生 | `2023001` ~ `2023006` | `123456` |

## 说明

- 本项目为课程设计演示：密码按演示要求明文存库，正式环境应改用 BCrypt 等带盐哈希算法。
- 演示数据覆盖 8 间自习空间、138 个座位；业务规则包括单次最长 4 小时、每日最多 3 次预约、提前 3 天可约、签到加分 / 违约扣分、低于 60 分封禁 7 天期满自动恢复、研讨室 4 人成团等。
