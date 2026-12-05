package com.xiaoyao.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Locale;
import java.util.Set;

/**
 * {@link ValidImagePaths} 的实际校验逻辑
 */
public class ImagePathsValidator implements ConstraintValidator<ValidImagePaths, String>
{

    /**
     * 本站图片的固定前缀
     *
     * 由 FileStorageService 拼接（见 store() 方法最后一行），
     * WebMvcConfig 把它映射到磁盘上的 uploads/listings 目录。
     */
    static final String UPLOAD_PREFIX = "/uploads/listings/";

    /**
     * 允许的图片扩展名，与 FileStorageService.ALLOWED_EXTENSIONS 保持一致
     */
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");

    private int maxImages;

    /**
     * 初始化：从注解上把 max() 的值读进来
     * 这是 ConstraintValidator 拿到注解参数的标准姿势，比在 isValid 里重复解析快
     */
    @Override
    public void initialize(ValidImagePaths annotation)
    {
        this.maxImages = annotation.max();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context)
    {
        // 空值放行：图片本来就是选填，没传就是没有图
        if (value == null || value.isBlank())
        {
            return true;
        }

        // 按逗号切。注意用 split(",", -1) 保留末尾空串，
        // 否则 "a.jpg," 会被切成 ["a.jpg"]，"末尾多了个逗号"这种脏数据就漏过去了
        String[] parts = value.split(",", -1);
        if (parts.length > maxImages)
        {
            return false;
        }

        for (String part : parts)
        {
            if (!isValidPath(part.trim()))
            {
                return false;
            }
        }
        return true;
    }

    /**
     * 单条路径校验
     */
    private boolean isValidPath(String path)
    {
        if (path.isEmpty())
        {
            return false;
        }

        // 必须是本站上传目录下的路径。
        // 这一条同时挡掉了外链（https://...）、协议相对地址（//evil.com/x.jpg）
        // 和非本站的绝对路径
        if (!path.startsWith(UPLOAD_PREFIX))
        {
            return false;
        }

        // 路径穿越："/uploads/listings/../../etc/passwd"
        // 用 .. 判断比逐段规范化更直观，也不依赖文件系统
        if (path.contains(".."))
        {
            return false;
        }

        // 反斜杠在 Windows 上也是路径分隔符，混进来会让"前缀检查"失去意义
        if (path.contains("\\") || path.contains("//"))
        {
            return false;
        }

        // 扩展名白名单
        return ALLOWED_EXTENSIONS.contains(extensionOf(path));
    }

    private String extensionOf(String path)
    {
        int dot = path.lastIndexOf('.');
        // 没有扩展名，或者点在最后一位（"xxx."）都算不合法
        if (dot < 0 || dot == path.length() - 1)
        {
            return "";
        }
        return path.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
