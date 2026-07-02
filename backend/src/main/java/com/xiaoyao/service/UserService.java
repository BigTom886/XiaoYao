package com.xiaoyao.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.xiaoyao.dto.RegisterRequest;
import com.xiaoyao.entity.User;
import com.xiaoyao.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 用户业务服务
 *
 * 提供注册、登录验证、按用户名查询三个核心能力。
 *
 * 密码存储：全部使用 BCrypt 单向哈希（数据库里绝不会有明文密码）
 *   - BCrypt 每次加密同一个密码结果都不同（内部含随机盐），但验证时用 encoder.matches 能正确判断
 *   - 已在 SecurityConfig 里注册为 Bean，这里直接注入使用
 */
@Service
@RequiredArgsConstructor
public class UserService
{

    private final UserMapper userMapper;

    /**
     * PasswordEncoder：Spring Security 的密码编码器接口
     * 实际注入的是 SecurityConfig 里的 BCryptPasswordEncoder 实例
     */
    private final PasswordEncoder passwordEncoder;

    /**
     * 注册新用户
     *
     * 步骤：
     *   1. 校验用户名是否已存在
     *   2. 密码 BCrypt 加密
     *   3. 填充默认字段并入库
     *
     * @throws IllegalArgumentException 用户名已存在（GlobalExceptionHandler 会转成 400）
     */
    // @Transactional：Spring 事务注解
    //   - 方法执行过程中如果抛出 RuntimeException，Spring 会自动回滚事务
    //   - 虽然本方法只有一次 insert，加上它可以在未来扩展（比如同时写日志表）时天然获得事务保护
    //   - rollbackFor 显式指定要回滚的异常类型（默认只对 RuntimeException 生效，这里放宽到所有异常）
    @Transactional(rollbackFor = Exception.class)
    public User register(RegisterRequest req)
    {
        // 1. 用户名唯一性校验
        if (existsByUsername(req.getUsername()))
        {
            throw new IllegalArgumentException("用户名已被占用，请换一个");
        }

        // 2. 组装 User 实体
        User user = new User();
        user.setUsername(req.getUsername());
        // 关键：写入前对密码做 BCrypt 加密
        user.setPassword(passwordEncoder.encode(req.getPassword()));
        // 昵称缺省时用用户名兜底（避免前台展示空白）
        user.setNickname(req.getNickname() == null || req.getNickname().isBlank()
                ? req.getUsername()
                : req.getNickname());
        user.setContact(req.getContact());
        // 默认普通用户 & 启用状态
        user.setRole(0);
        user.setStatus(1);
        // create_time / update_time 由 MyBatisPlusConfig 的 MetaObjectHandler 自动填充

        // 3. 入库
        // insert：MyBatis-Plus BaseMapper 内置方法，插入成功后 user.id 会被自动回填
        userMapper.insert(user);

        // 出于安全考虑，返回给上层前抹掉密码字段（避免它被序列化到 JSON）
        user.setPassword(null);
        return user;
    }

    /**
     * 登录验证
     *
     * @return 校验通过返回用户（密码字段已抹除）；用户名不存在、密码错误或账号被禁用返回 null
     */
    public User login(String username, String rawPassword)
    {
        User user = findByUsername(username);

        // 用户不存在
        if (user == null)
        {
            return null;
        }
        // 账号被禁用（status=0）
        if (user.getStatus() != null && user.getStatus() != 1)
        {
            return null;
        }
        // BCrypt 校验：把明文和数据库里存的哈希比对，内部自动处理盐
        if (!passwordEncoder.matches(rawPassword, user.getPassword()))
        {
            return null;
        }

        // 更新最后登录时间（异步性能优化留给未来，v1 同步就够）
        user.setLastLoginTime(LocalDateTime.now());
        userMapper.updateById(user);

        // 抹掉密码再往外抛
        user.setPassword(null);
        return user;
    }

    /**
     * 按用户名查询用户（包含密码字段，供内部登录逻辑使用）
     * Controller 层想拿"当前登录用户"信息时，也可以复用这个方法但记得抹掉密码
     */
    public User findByUsername(String username)
    {
        QueryWrapper<User> wrapper = new QueryWrapper<>();
        wrapper.eq("username", username);
        // selectOne：查询单条，找不到返回 null；若匹配多条会抛异常（用户名唯一索引保证不会）
        return userMapper.selectOne(wrapper);
    }

    /**
     * 判断用户名是否已存在
     */
    public boolean existsByUsername(String username)
    {
        QueryWrapper<User> wrapper = new QueryWrapper<>();
        wrapper.eq("username", username);
        // selectCount：MyBatis-Plus 提供的计数方法，返回 Long
        return userMapper.selectCount(wrapper) > 0;
    }
}
