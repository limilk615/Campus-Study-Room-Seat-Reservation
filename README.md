# Campus-Study-Room-Seat-Reservation 校园自习室座位预约系统

课程设计项目：面向校内图书馆 / 自习室的座位预约与履约管理系统，前后端分离，覆盖学生选座预约、签到履约、信用分约束、研讨室组队与管理端工单闭环。

## 技术栈

- **后端**：Java 17、Spring Boot 3.3.5、Spring Data JPA / Hibernate、Session 登录鉴权、REST 接口
- **前端**：Vue 3.5、Element Plus 2.8、Vue Router 4（Hash 模式）、Vite 5、axios、qrcode
- **数据库**：MySQL 9.1，6 张业务表（用户、房间、座位、预约、信用流水、报修工单）

## 目录结构

```
seat-reservation/
├── pom.xml                              Maven 依赖与构建配置
├── src/main/resources/application.yml   端口、数据源、JPA 等配置
├── src/main/java/com/limilk/seatreservation/
│   ├── SeatReservationApplication.java  Spring Boot 启动入口
│   ├── controller/   各模块 REST 接口：登录、房间座位、预约、信用、报修、管理端
│   ├── service/      业务规则：登录校验、预约履约、信用分与封禁恢复、报修、座位、管理员身份校验
│   ├── repository/   各实体的 JPA 数据访问接口
│   ├── entity/       数据库实体类与预约、座位状态枚举
│   ├── dto/          接口请求参数与返回视图对象（VO）
│   ├── interceptor/  登录拦截器，校验 Session 登录态
│   ├── common/       统一返回结构 Result、业务异常 BizException、全局异常处理
│   ├── config/       跨域与拦截器配置、演示种子数据初始化
│   ├── web/          健康检查接口
│   └── util/         密码比对、会话取值、时间处理工具类
└── frontend/
    ├── index.html          前端入口页面
    ├── package.json        前端依赖与启动脚本
    ├── vite.config.js      Vite 构建与代理配置
    └── src/
        ├── main.js         应用入口，注册 Vue、路由与 Element Plus
        ├── App.vue         根组件与导航外壳
        ├── style.css       全局样式
        ├── api/index.js    后端接口封装（axios）
        ├── router/index.js 路由表与页面守卫
        ├── store/user.js   当前登录用户状态
        ├── utils/reminder.js 预约到点提醒轮询
        └── views/          页面：Login 登录、Rooms 阅览室列表、SeatMap 座位图、
                             Mine 我的预约、Credit 信用记录、Repairs 我的报修、Admin 管理后台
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
