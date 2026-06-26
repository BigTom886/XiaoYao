# API 契约

## 统一响应格式

```json
{
  "code": 200,
  "message": "success",
  "data": {}
}
```

**错误响应**:
```json
{
  "code": 400,
  "message": "参数错误：标题不能为空",
  "data": null
}
```

**HTTP 状态码映射**:
- 200: 成功
- 400: 请求参数错误
- 401: 未认证
- 403: 无权限
- 404: 资源不存在
- 500: 服务器内部错误

---

## 认证相关

### POST /api/auth/register
注册用户

**Request**:
```json
{
  "username": "player01",
  "password": "abc12345",
  "nickname": "逍遥玩家",
  "contact": "13800138000"
}
```

**Response**:
```json
{
  "code": 200,
  "message": "注册成功",
  "data": {
    "id": 1,
    "username": "player01",
    "nickname": "逍遥玩家",
    "contact": "13800138000"
  }
}
```

### POST /api/auth/login
用户登录

**Request**:
```json
{
  "username": "player01",
  "password": "abc12345"
}
```

**Response**:
```json
{
  "code": 200,
  "message": "登录成功",
  "data": {
    "id": 1,
    "username": "player01",
    "nickname": "逍遥玩家",
    "role": 0,
    "avatar": null
  }
}
```

### POST /api/auth/logout
用户登出

**Response**:
```json
{
  "code": 200,
  "message": "登出成功",
  "data": null
}
```

### GET /api/auth/me
获取当前登录用户信息

**Response**:
```json
{
  "code": 200,
  "message": "success",
  "data": {
    "id": 1,
    "username": "player01",
    "nickname": "逍遥玩家",
    "role": 0,
    "avatar": null
  }
}
```

---

## 信息相关

### GET /api/listings
获取信息列表（公开，无需认证）

**Query Parameters**:
| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| type | int | 否 | 类型: 1-售卖, 2-求购 |
| categoryId | long | 否 | 分类ID |
| keyword | string | 否 | 搜索关键词 |
| page | int | 否 | 页码，默认1 |
| size | int | 否 | 每页数量，默认20 |

**Response**:
```json
{
  "code": 200,
  "message": "success",
  "data": {
    "records": [
      {
        "id": 1,
        "type": 1,
        "categoryName": "宠物装备",
        "title": "出售极品凤凰",
        "price": 500.00,
        "images": ["/uploads/listings/20250625/xxx.jpg"],
        "userNickname": "逍遥玩家",
        "createTime": "2026-06-25 10:00:00"
      }
    ],
    "total": 100,
    "size": 20,
    "current": 1,
    "pages": 5
  }
}
```

### GET /api/listings/{id}
获取信息详情（公开）

**Response**:
```json
{
  "code": 200,
  "message": "success",
  "data": {
    "id": 1,
    "type": 1,
    "categoryName": "宠物装备",
    "title": "出售极品凤凰",
    "description": "满级凤凰，技能全满...",
    "price": 500.00,
    "images": ["/uploads/listings/20250625/xxx.jpg"],
    "contact": "13800138000",
    "serverName": null,
    "accountLevel": null,
    "characterName": null,
    "userId": 1,
    "userNickname": "逍遥玩家",
    "createTime": "2026-06-25 10:00:00"
  }
}
```

### POST /api/listings
发布信息（需认证）

**Request**:
```json
{
  "type": 1,
  "categoryId": 1,
  "title": "出售极品凤凰",
  "description": "满级凤凰，技能全满...",
  "price": 500.00,
  "contact": "13800138000",
  "serverName": null,
  "accountLevel": null,
  "characterName": null
}
```

**Response**:
```json
{
  "code": 200,
  "message": "发布成功",
  "data": {
    "id": 1
  }
}
```

### POST /api/listings/{id}/images
上传信息图片（需认证）

**Content-Type**: `multipart/form-data`

**Form Data**:
| 字段 | 类型 | 说明 |
|------|------|------|
| files | File[] | 图片文件，最多5张 |

**Response**:
```json
{
  "code": 200,
  "message": "上传成功",
  "data": [
    "/uploads/listings/20250625/xxx.jpg",
    "/uploads/listings/20250625/yyy.jpg"
  ]
}
```

### DELETE /api/listings/{id}
删除自己的信息（需认证）

**Response**:
```json
{
  "code": 200,
  "message": "删除成功",
  "data": null
}
```

### GET /api/listings/my
获取我的发布列表（需认证）

**Query Parameters**:
| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| page | int | 否 | 页码，默认1 |
| size | int | 否 | 每页数量，默认20 |

**Response**: 同 GET /api/listings

---

## 分类相关

### GET /api/categories
获取所有分类（公开）

**Response**:
```json
{
  "code": 200,
  "message": "success",
  "data": [
    {
      "id": 1,
      "name": "宠物装备",
      "icon": null,
      "sortOrder": 1
    }
  ]
}
```

---

## 管理后台相关（需管理员权限）

### GET /api/admin/listings
获取所有信息（含已隐藏/已删除）

**Query Parameters**:
| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| status | int | 否 | 状态筛选 |
| keyword | string | 否 | 搜索关键词 |
| page | int | 否 | 页码 |
| size | int | 否 | 每页数量 |

### PUT /api/admin/listings/{id}/hide
隐藏信息

**Response**:
```json
{
  "code": 200,
  "message": "隐藏成功",
  "data": null
}
```

### DELETE /api/admin/listings/{id}
物理删除信息

### GET /api/admin/statistics
获取平台统计

**Response**:
```json
{
  "code": 200,
  "message": "success",
  "data": {
    "totalListings": 150,
    "totalUsers": 50,
    "listingsByCategory": [
      {"categoryName": "宠物装备", "count": 60},
      {"categoryName": "丹药", "count": 30}
    ],
    "recent7DaysListings": 25
  }
}
```

### POST /api/admin/categories
添加分类

**Request**:
```json
{
  "name": "稀有坐骑",
  "icon": null,
  "sortOrder": 4
}
```

### PUT /api/admin/categories/{id}
修改分类

### DELETE /api/admin/categories/{id}
删除分类
