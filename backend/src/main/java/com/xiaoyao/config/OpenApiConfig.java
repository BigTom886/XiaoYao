package com.xiaoyao.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * OpenAPI 文档配置（tasks.md T081）
 *
 * Controller 上的 @RequestMapping / @GetMapping 会被 springdoc 自动扫描成接口文档，
 * 这里只补三件自动扫描推不出来的信息：
 *   1. 项目简介（标题、版本、说明）
 *   2. 认证方式 —— 本项目用 Session + Cookie，不是 JWT，
 *      Swagger UI 里必须先调 /api/auth/login，拿到 JSESSIONID 后再调其它接口
 *   3. 服务地址
 *
 * 访问地址：
 *   Swagger UI : /swagger-ui.html
 *   JSON 描述  : /v3/api-docs
 *
 * 什么时候开：
 *   默认关闭（application.yml 里 springdoc.api-docs.enabled=false），
 *   只有 dev 环境打开。API 文档会把所有接口和字段结构摊开给任何人看，
 *   上线后开着等于白送一份攻击面清单。
 */
@Configuration
public class OpenApiConfig
{

    /**
     * 会话认证在 OpenAPI 里的表示方式
     *
     * 这里用 apiKey + in: cookie 来描述 JSESSIONID，
     * 而不是 http/bearer（那是 JWT 的写法）。
     * 用错了类型，Swagger UI 会给你一个 Token 输入框，
     * 可项目根本不读 Authorization 头 —— 结果就是"填了 Token 还是 401"。
     */
    private static final String SESSION_SCHEME = "sessionCookie";

    @Bean
    public OpenAPI xiaoyaoOpenApi()
    {
        return new OpenAPI()
                .info(new Info()
                        .title("逍遥 - 游戏交易集市 API")
                        .version("1.0.0")
                        .description("""
                                游戏账号与虚拟物品交易平台的后端接口。

                                **认证方式**：基于 Session + Cookie，不是 JWT。
                                调用顺序：
                                  1. `POST /api/auth/login` 传入用户名密码
                                  2. 浏览器/客户端自动保存返回的 `JSESSIONID`
                                  3. 后续请求带上这个 Cookie 即可

                                **响应约定**：所有接口都返回统一结构
                                `{ "code": 200, "message": "…", "data": … }`。
                                注意业务错误也是 **HTTP 200**，靠 `code` 区分（4xx 表示业务失败）；
                                只有 Spring Security 过滤器链拦下的未登录/越权才是真正的 HTTP 401/403。
                                """)
                        .contact(new Contact().name("逍遥项目组"))
                        .license(new License().name("MIT")))
                // 相对地址：本地、测试、线上各自指向自己的服务，不用改配置
                .servers(List.of(new Server().url("/").description("当前服务")))
                .components(new Components()
                        .addSecuritySchemes(SESSION_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.COOKIE)
                                .name("JSESSIONID")
                                .description("登录后由服务端下发的会话 Cookie")))
                // 声明成"全局生效"：每个接口都会在 Swagger UI 里带上这个 Cookie，
                // 否则要一个个接口点 Authorize
                .addSecurityItem(new SecurityRequirement().addList(SESSION_SCHEME));
    }
}
