package com.xiaoyao.util;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 客户端 IP 解析
 *
 * 抽成工具类是因为注册限流、浏览量限流都要用同一套取 IP 逻辑 ——
 * 各写一份迟早会出现"注册按一种 IP、浏览量按另一种 IP"的偏差。
 */
public final class ClientIpResolver
{

    /**
     * 工具类不需要实例化，私有构造器挡住 new
     */
    private ClientIpResolver()
    {
    }

    /**
     * 取客户端 IP
     *
     * 直接 remoteAddr 在反向代理（Nginx / Vite dev server 代理）后面永远是 127.0.0.1，
     * 所有用户会被算成同一个 IP，限流就变成了"全站共享配额"。
     * X-Forwarded-For 的第一段是原始客户端地址（后面的是各级代理）。
     *
     * ⚠️ 这个头是客户端可以伪造的。只有当请求确实经过我们信任的代理时才可靠。
     * 生产环境应确保网关会覆写（而不是追加）这个头，
     * 或者改用网关自己的真实 IP 头。
     */
    public static String clientIp(HttpServletRequest request)
    {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank())
        {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank())
        {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }
}
