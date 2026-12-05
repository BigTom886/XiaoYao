# 逍遥 - 部署命令清单（可直接复制执行）

> 约定：下面用 `SERVER_IP`、`SSH_USER` 作为占位符，执行前先改成你自己的。
> 首次部署按 1 → 9 的顺序执行；以后发版只看第 10 节。
> 目录与配置的说明见 [README.md](README.md)。

---

## 0. 变量（先在你本地终端设置一次）

```bash
SERVER_IP=1.2.3.4
SSH_USER=root
DOMAIN=            # 没有域名就留空；有域名填 your-domain.com
```

---

## 1. 本地打包

```bash
cd /d/Github/XiaoYao          # Windows Git Bash；Linux/macOS 换成实际路径

mvn -f backend/pom.xml clean package -DskipTests
npm --prefix frontend ci
npm --prefix frontend run build
```

产物：

| 产物 | 路径 |
|---|---|
| 后端 jar | `backend/target/xiaoyao-backend-1.0.0.jar` |
| 前端静态文件 | `frontend/dist/` |

---

## 2. 上传产物到服务器

```bash
cd /d/Github/XiaoYao

scp backend/target/xiaoyao-backend-1.0.0.jar "$SSH_USER@$SERVER_IP:/tmp/xiaoyao.jar"
scp -r frontend/dist "$SSH_USER@$SERVER_IP:/tmp/xiaoyao-dist"

# 首次部署还要上传建库脚本和部署配置模板
scp backend/src/main/resources/db/schema.sql "$SSH_USER@$SERVER_IP:/tmp/schema.sql"
scp backend/src/main/resources/db/data.sql   "$SSH_USER@$SERVER_IP:/tmp/data.sql"
scp deploy/xiaoyao.service deploy/env.example "$SSH_USER@$SERVER_IP:/tmp/"
scp deploy/nginx/xiaoyao.conf "$SSH_USER@$SERVER_IP:/tmp/xiaoyao.conf"
```

---

## 3. 安装运行环境

SSH 登录服务器：

```bash
ssh "$SSH_USER@$SERVER_IP"
```

### Ubuntu / Debian

```bash
apt-get update
apt-get install -y openjdk-21-jdk-headless mysql-server nginx curl
```

> 如果提示找不到 `openjdk-21-jdk-headless`（老版本 Ubuntu），改用
> `apt-get install -y openjdk-21-jdk` 或先添加 Temurin 源。
> 确认版本：`java -version` 必须显示 21。

### RHEL / CentOS / Rocky / Alma

```bash
dnf install -y java-21-openjdk-headless mysql-server nginx curl
systemctl enable --now mysqld nginx
```

---

## 4. 建库、建账号、导数据（仅首次）

```bash
mysql -uroot -p
```

在 MySQL 里执行（把密码换成你自己的强密码）：

```sql
CREATE DATABASE IF NOT EXISTS xiaoyao
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE USER IF NOT EXISTS 'xiaoyao'@'127.0.0.1' IDENTIFIED BY 'CHANGE_ME_STRONG_PASSWORD';
GRANT ALL PRIVILEGES ON xiaoyao.* TO 'xiaoyao'@'127.0.0.1';
FLUSH PRIVILEGES;
EXIT;
```

回到 shell 导入表结构和初始数据：

```bash
mysql -uxiaoyao -p xiaoyao < /tmp/schema.sql
mysql -uxiaoyao -p xiaoyao < /tmp/data.sql
```

> ⚠️ `schema.sql` 开头是 `DROP TABLE IF EXISTS`，**重复执行会清空数据**。
> 已经上线的库不要重跑；结构升级用 `db/migration-v*.sql`。

---

## 5. 创建目录、用户、放文件

```bash
# 低权限运行账号（已存在会报错，可忽略）
useradd --system --no-create-home --shell /usr/sbin/nologin xiaoyao || true

mkdir -p /opt/xiaoyao /var/www/xiaoyao /data/xiaoyao/uploads /var/log/xiaoyao /etc/xiaoyao

cp /tmp/xiaoyao.jar /opt/xiaoyao/xiaoyao.jar
cp -r /tmp/xiaoyao-dist/* /var/www/xiaoyao/

chown -R root:root /opt/xiaoyao /var/www/xiaoyao
chown -R xiaoyao:xiaoyao /data/xiaoyao /var/log/xiaoyao
```

---

## 6. 写环境变量

```bash
cp /tmp/env.example /etc/xiaoyao/env
vi /etc/xiaoyao/env
```

至少改这三行：

```ini
XIAOYAO_DB_PASSWORD=CHANGE_ME_STRONG_PASSWORD
# 纯 HTTP（直接用 IP 访问）保持 false
# 配好 HTTPS 后再改成 true
XIAOYAO_COOKIE_SECURE=false
```

然后收紧权限：

```bash
chmod 600 /etc/xiaoyao/env
chown root:root /etc/xiaoyao/env
```

> 文件里已经默认设置：
> `SPRING_PROFILES_ACTIVE=prod`、`XIAOYAO_UPLOAD_DIR=/data/xiaoyao/uploads`、
> `XIAOYAO_LOG_DIR=/var/log/xiaoyao`。

---

## 7. 启动后端（systemd）

```bash
cp /tmp/xiaoyao.service /etc/systemd/system/xiaoyao.service
systemctl daemon-reload
systemctl enable --now xiaoyao

systemctl status xiaoyao --no-pager
journalctl -u xiaoyao -n 100 --no-pager
```

看到 `Started XiaoYao backend` 且没有异常堆栈即可。

---

## 8. 配置 Nginx

```bash
cp /tmp/xiaoyao.conf /etc/nginx/conf.d/xiaoyao.conf
```

**有域名**时把 `server_name _;` 换成你的域名：

```bash
sed -i 's/server_name _;/server_name your-domain.com www.your-domain.com;/' \
  /etc/nginx/conf.d/xiaoyao.conf
```

检查并重载：

```bash
nginx -t
systemctl reload nginx
```

放行防火墙：

```bash
# Ubuntu
ufw allow OpenSSH
ufw allow 80/tcp
ufw allow 443/tcp
ufw --force enable

# RHEL
firewall-cmd --permanent --add-service=http
firewall-cmd --permanent --add-service=https
firewall-cmd --reload
```

> 云厂商安全组也要放行 80/443。**8080 和 3306 不要对公网开放**：
> prod 配置已把应用绑定在 `127.0.0.1`。

---

## 9. 验证

```bash
# 后端直连
curl -i http://127.0.0.1:8080/api/listings

# 经过 Nginx
curl -i "http://$SERVER_IP/api/listings?page=1&size=1"

# 首页
curl -I "http://$SERVER_IP/"
```

浏览器打开 `http://SERVER_IP`：

- 首页能显示商品列表
- 刷新 `/listing/1` 不 404（SPA 回退生效）
- 能注册、登录；刷新后仍是登录态
- 上传图片后页面能显示（`/data/xiaoyao/uploads` 与 Nginx alias 一致）

默认管理员：

| 用户名 | 密码 |
|---|---|
| `wangcheng` | `wangcheng666` |

**首次登录后立即修改密码。**

### 有域名时加 HTTPS

```bash
apt-get install -y certbot python3-certbot-nginx     # RHEL 用 dnf
certbot --nginx -d your-domain.com -d www.your-domain.com
```

然后**必须**把环境变量改成 `XIAOYAO_COOKIE_SECURE=true` 并重启：

```bash
sed -i 's/^XIAOYAO_COOKIE_SECURE=.*/XIAOYAO_COOKIE_SECURE=true/' /etc/xiaoyao/env
systemctl restart xiaoyao
```

---

## 10. 以后发版（只跑这一段）

本地打包并上传：

```bash
cd /d/Github/XiaoYao

mvn -f backend/pom.xml clean package -DskipTests
npm --prefix frontend run build

scp backend/target/xiaoyao-backend-1.0.0.jar "$SSH_USER@$SERVER_IP:/tmp/xiaoyao.jar"
scp -r frontend/dist/* "$SSH_USER@$SERVER_IP:/tmp/xiaoyao-dist/"
```

服务器上替换并重启：

```bash
ssh "$SSH_USER@$SERVER_IP" '
  set -e
  cp /tmp/xiaoyao.jar /opt/xiaoyao/xiaoyao.jar
  rm -rf /var/www/xiaoyao/*
  cp -r /tmp/xiaoyao-dist/* /var/www/xiaoyao/
  chown -R root:root /opt/xiaoyao /var/www/xiaoyao
  systemctl restart xiaoyao
  systemctl reload nginx
  systemctl --no-pager status xiaoyao | head -5
'
```

> 重启会清空内存里的 Session，所有用户需要重新登录（当前是单实例内存会话，属预期行为）。

---

## 11. 常见问题

| 现象 | 原因 / 处理 |
|---|---|
| 启动报 `Unknown database 'xiaoyao'` | 没建库或没导 `schema.sql`，回到第 4 步 |
| 启动报 `Access denied for user 'xiaoyao'` | 第 6 步密码与第 4 步建的用户密码不一致 |
| 页面 502 | 后端没起来：`journalctl -u xiaoyao -n 200` |
| 页面能开但接口全 404 | Nginx 没加载配置：`nginx -t && systemctl reload nginx` |
| 刷新子路由 404 | Nginx 缺 `try_files $uri $uri/ /index.html`，用仓库模板覆盖 |
| 登录成功但立刻掉线 | HTTP 下把 `XIAOYAO_COOKIE_SECURE` 设成了 `true`，改回 `false` |
| 注册提示频繁 | 反代没覆写 `X-Forwarded-For`，检查 Nginx 是否为 `$remote_addr` |
| 图片上传成功但显示破图 | `XIAOYAO_UPLOAD_DIR` 与 Nginx `/uploads/` 的 `alias` 不是同一路径 |
| 上传 413 | Nginx `client_max_body_size` 小于后端 25MB（模板已设 25m） |
| 内存不够 / 频繁 OOM | 2C2G 以下不合适；或把 systemd 里 `-Xmx768m` 调低并限制 MySQL |

日志位置：

```bash
journalctl -u xiaoyao -f
tail -f /var/log/xiaoyao/xiaoyao.log
```
