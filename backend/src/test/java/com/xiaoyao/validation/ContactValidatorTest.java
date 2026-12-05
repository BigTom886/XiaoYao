package com.xiaoyao.validation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 联系方式校验器的测试（tasks.md T077）
 *
 * 重点不是"能通过多少种写法"，而是"能挡住哪些写法"——
 * 放行的样例只挑几种真实会出现的，拒绝的样例才是这个校验器存在的理由。
 */
class ContactValidatorTest
{

    private final ContactValidator validator = new ContactValidator();

    @ParameterizedTest(name = "放行：{0}")
    @ValueSource(strings = {
            "qq-13579",              // 项目测试里实际用过的写法
            "QQ: 123456789",         // 带冒号空格
            "微信 wx_abc123",         // 中文 + 下划线
            "13800138000",           // 纯手机号
            "seller@example.com",    // 邮箱
            "站内私信我",              // 纯中文
            "https://example.com/x"  // URL 风格
    })
    @DisplayName("合法的联系方式放行")
    void acceptsReasonableContacts(String contact)
    {
        assertTrue(validator.isValid(contact, null));
    }

    @ParameterizedTest(name = "拒绝：{0}")
    @ValueSource(strings = {
            "<script>alert(1)</script>",     // HTML 标签
            "a&amp;b",                       // HTML 实体
            "quote\"inject",                 // 双引号：能截断属性值
            "single'quote",                  // 单引号同理
            "back\\slash",                   // 反斜杠
            "tab\there",                     // 控制字符
            "line\nbreak",                   // 换行：会破坏日志一行一条的假设
            "emoji😀",                        // 白名单外的字符
            "null\u0000byte"                 // NUL 字节
    })
    @DisplayName("含 HTML 特殊字符或控制字符的联系方式被拒绝")
    void rejectsDangerousContacts(String contact)
    {
        assertFalse(validator.isValid(contact, null),
                "应当拒绝：" + contact);
    }

    @Test
    @DisplayName("null 和空白放行：必填与否交给 @NotBlank 决定")
    void allowsNullOrBlank()
    {
        // 这条很重要。如果这里返回 false，
        // 同一字段上的 @NotBlank 和 @ValidContact 会同时报错，
        // 用户会看到两条重复的提示，而且顺序还不确定
        assertTrue(validator.isValid(null, null));
        assertTrue(validator.isValid("", null));
        assertTrue(validator.isValid("   ", null));
    }

    @Test
    @DisplayName("超长输入不在这里报错：交给 @Size，提示更准确")
    void defersLengthCheckToSizeConstraint()
    {
        String tooLong = "a".repeat(200);
        assertTrue(validator.isValid(tooLong, null),
                "长度问题应由 @Size 报，校验器不重复报错");
    }
}
