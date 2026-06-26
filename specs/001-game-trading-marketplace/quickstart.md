# 快速开始

## 环境要求

- JDK 17+
- Node.js 18+
- MySQL 8.0+
- Maven 3.8+

## 后端启动

### 1. 创建数据库

```sql
CREATE DATABASE xiaoyao DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

### 2. 配置数据库连接

编辑 `backend/src/main/resources/application-dev.yml`:

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/xiaoyao?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai
    username: root
    password: your_password
  servlet:
    multipart:
      max-file-size: 5MB
      max-request-size: 25MB

server:
  port: 8080
```

### 3. 编译并运行

```bash
cd backend
mvn clean install
mvn spring-boot:run
```

后端服务将在 `http://localhost:8080` 启动。

## 前端启动

```bash
cd frontend
npm install
npm run dev
```

前端开发服务器将在 `http://localhost:5173` 启动。

## 图片存储目录

确保项目根目录存在 `uploads/` 目录：

```bash
mkdir -p uploads/listings
```

## 初始数据

后端启动时会自动执行 `schema.sql` 和 `data.sql` 创建表结构并插入初始分类数据。

## 访问应用

- 用户端: http://localhost:5173
- 管理后台: http://localhost:5173/admin
- 后端 API: http://localhost:8080/api

## 默认管理员账号

- 用户名: `admin`
- 密码: `admin123` (首次登录后建议修改)

## 生产部署

### 后端打包

```bash
cd backend
mvn clean package -P prod
```

生成 `target/xiaoyao-1.0.0.jar`，使用 `java -jar` 运行。

### 前端打包

```bash
cd frontend
npm run build
```

生成 `dist/` 目录，部署到 Nginx 或静态文件服务器。

### Nginx 配置示例

```nginx
server {
    listen 80;
    server_name xiaoyao.example.com;

    location / {
        root /path/to/frontend/dist;
        try_files $uri $uri/ /index.html;
    }

    location /api {
        proxy_pass http://localhost:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
    }

    location /uploads {
        alias /path/to/uploads;
    }
}
```
