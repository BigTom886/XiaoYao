# 生产部署说明

> 本目录下所有文件都是**模板**。复制到服务器对应位置后才生效，放在仓库里不会被自动读取。
> 需要一份从头到尾可直接复制执行的命令清单：见 **[DEPLOY-COMMANDS.md](DEPLOY-COMMANDS.md)**。

## 目录约定

| 内容 | 服务器路径 |
|---|---|
| 后端 jar | `/opt/xiaoyao/xiaoyao.jar` |
| 前端静态文件 | `/var/www/xiaoyao/` |
| 上传图片 | `/data/xiaoyao/uploads/` |
| 日志 | `/var/log/xiaoyao/` |
| 环境变量 | `/etc/xiaoyao/env` |
| systemd 服务 | `/etc/systemd/system/xiaoyao.service` |
| Nginx 配置 | `/etc/nginx/conf.d/xiaoyao.conf` |

## 部署步骤

### 1. 建库

```bash
mysql -uroot -p
```

```sql
CREATE DATABASE xiaoyao DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'xiaoyao'@'127.0.0.1' IDENTIFIED BY '换成强密码';
GRANT ALL PRIVILEGES ON xiaoyao.* TO 'xiaoyao'@'127.0.0.1';
FLUSH PRIVILEGES;
```

```bash
mysql -uxiaoyao -p xiaoyao < backend/src/main/resources/db/schema.sql
mysql -uxiaoyao -p xiaoyao < backend/src/main/resources/db/data.sql
```

### 2. 打包（本地或服务器都行）

```bash
mvn -f backend/pom.xml clean package -DskipTests
cd frontend && npm ci && npm run build && cd ..
```

### 3. 放文件

```bash
sudo useradd --system --no-create-home --shell /usr/sbin/nologin xiaoyao
sudo mkdir -p /opt/xiaoyao /var/www/xiaoyao /data/xiaoyao/uploads /var/log/xiaoyao /etc/xiaoyao

sudo cp backend/target/*.jar /opt/xiaoyao/xiaoyao.jar
sudo cp -r frontend/dist/* /var/www/xiaoyao/

# 目录属主：jar 只需要读，uploads 需要写
sudo chown -R root:root /opt/xiaoyao /var/www/xiaoyao
sudo chown -R xiaoyao:xiaoyao /data/xiaoyao /var/log/xiaoyao
```

### 4. 环境变量 + 服务

```bash
sudo cp deploy/env.example /etc/xiaoyao/env
sudo chmod 600 /etc/xiaoyao/env
sudo nano /etc/xiaoyao/env          # 改数据库密码

sudo cp deploy/xiaoyao.service /etc/systemd/system/xiaoyao.service
sudo systemctl daemon-reload
sudo systemctl enable --now xiaoyao
sudo systemctl status xiaoyao
sudo journalctl -u xiaoyao -f
```

### 5. Nginx

```bash
sudo cp deploy/nginx/xiaoyao.conf /etc/nginx/conf.d/xiaoyao.conf
sudo nginx -t
sudo systemctl reload nginx
```

没有域名时，直接访问 `http://服务器公网IP` 即可。

有域名时，把模板里的 `server_name _;` 改成你的域名，然后：

```bash
sudo apt install certbot python3-certbot-nginx
sudo certbot --nginx -d your-domain.com -d www.your-domain.com
```

拿到证书后，**必须**把 `/etc/xiaoyao/env` 里的 `XIAOYAO_COOKIE_SECURE` 改成 `true` 并重启服务：

```bash
sudo systemctl restart xiaoyao
```

### 6. 安全组 / 防火墙

只放行 80/443（或你实际使用的端口）。**8080 和 3306 不要对公网开放**——prod 配置默认把应用绑定在 `127.0.0.1`，但云安全组也应确认一遍。

## 上线后检查

```bash
curl -i http://127.0.0.1:8080/api/listings      # 后端直连
curl -i http://服务器IP/api/listings            # 经过 Nginx
curl -i http://服务器IP/uploads/listings/...    # 图片
```

- 首屏能打开、刷新子路由不 404 → SPA 回退正确
- 能登录、刷新后仍是登录态 → Cookie / `X-Forwarded-*` 正确
- 上传一张图片后能在页面看到 → `XIAOYAO_UPLOAD_DIR` 与 Nginx `alias` 一致

## 关于限流

`ClientIpResolver` 取 `X-Forwarded-For` 的第一段。Nginx 模板里用的是：

```nginx
proxy_set_header X-Forwarded-For $remote_addr;
```

这是**覆写**，客户端自己伪造的头会被丢掉。如果改成 `$proxy_add_x_forwarded_for`，任何人都能通过自带头绕过注册限流。
