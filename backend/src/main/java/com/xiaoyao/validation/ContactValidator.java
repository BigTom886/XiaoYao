package com.xiaoyao.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.regex.Pattern;

/**
 * {@link ValidContact} 的实际校验逻辑
 *
 * 规则：字符白名单
 *   中文字符、英文字母、数字、空格，以及 - _ + @ . : /
 *
 * 为什么用白名单而不是黑名单：
 *   黑名单（"不许包含 &lt;script&gt;"）永远列不全 —— HTML 能做的事远不止标签，
 *   而白名单只需要回答一个问题："这些字符够不够写联系方式？"
 *   答案是够的，多出来的字符本来就该拒绝。
 */
public class ContactValidator implements ConstraintValidator<ValidContact, String>
{

    /**
     * 允许的字符集合
     *
     * 逐段解释：
     *   一-龥   中文字符（常用汉字区）
     *   a-zA-Z0-9       英文和数字
     *   \\-             连字符，用户常写 "qq-12345"
     *   _ @ . : / +     微信 ID、邮箱、手机/QQ 分隔符、URL 风格写法
     *   空格            允许 "QQ: 123456" 这种带空格的写法
     */
    private static final Pattern ALLOWED = Pattern.compile("^[\\u4e00-\\u9fa5a-zA-Z0-9\\-_@.:/+ ]+$");

    /**
     * 长度上限，和数据库列 VARCHAR(128) / DTO 的 @Size 保持一致
     * 这里再兜一次是因为校验器可能被别处复用
     */
    private static final int MAX_LENGTH = 100;

    /**
     * @param value          待校验的值
     * @param context        校验上下文（这里用不到）
     * @return true 表示校验通过
     */
    @Override
    public boolean isValid(String value, ConstraintValidatorContext context)
    {
        // null / 空白放行：是否必填交给 @NotBlank 决定。
        // Bean Validation 的惯例是"约束只管自己那件事"，
        // 否则同一字段上 @NotBlank 和 @ValidContact 会叠出两条重复的错误提示。
        if (value == null || value.isBlank())
        {
            return true;
        }

        // 长度超限不在这里报：@Size 会给出更准确的提示（"最多 100 个字符"）
        if (value.length() > MAX_LENGTH)
        {
            return true;
        }

        return ALLOWED.matcher(value).matches();
    }
}
