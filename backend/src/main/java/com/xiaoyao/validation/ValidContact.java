package com.xiaoyao.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 联系方式格式校验（tasks.md T077）
 *
 * 能通过的写法（都是真实用户会填的）：
 *   QQ: 123456789
 *   微信 wx_abc123
 *   138****1234
 *   qq-13579
 *
 * 拒绝的写法：
 *   &lt;script&gt;alert(1)&lt;/script&gt;   —— 带 HTML 特殊字符，可能被渲染成标签
 *   "换行 + 制表符"          —— 控制字符，会把日志和表格排版冲乱
 *
 * 为什么不用"手机号/QQ号"这种严格正则：
 *   联系方式是个开放字段，用户可能填手机、QQ、微信号、甚至"站内私信我"。
 *   严格限定格式必然误杀真实用户，收益却很小 —— 填错了最多是联系不上，
 *   不影响系统安全。
 *   这里真正要挡住的是"能把页面或日志搞坏"的输入，所以按字符白名单来。
 *
 * 空值不归这个校验管：字段可选时由调用方自己决定要不要加 @NotBlank，
 * null 一律放行（Bean Validation 的惯例，组合注解时行为才不会互相打架）。
 */
@Documented
// @Constraint：声明这是 Bean Validation 约束，validatedBy 指定真正干活的校验器
@Constraint(validatedBy = ContactValidator.class)
// @Target：能标在字段上，也能标在方法参数/方法上（将来做查询参数时用得上）
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.METHOD})
// @Retention(RUNTIME)：Bean Validation 在运行时通过反射读注解，必须保留到运行期
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidContact
{

    /**
     * 校验失败时的提示语
     */
    String message() default "联系方式格式不正确，只能包含中英文、数字和 - _ + @ . : / 空格";

    /**
     * 校验分组（配合 @Validated(Group.class) 使用时才有意义）
     */
    Class<?>[] groups() default {};

    /**
     * 负载信息，Bean Validation 规范要求的固定成员
     */
    Class<? extends Payload>[] payload() default {};
}
