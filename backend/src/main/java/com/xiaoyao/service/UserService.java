package com.xiaoyao.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiaoyao.dto.RegisterRequest;
import com.xiaoyao.entity.User;
import com.xiaoyao.mapper.UserMapper;
import com.xiaoyao.vo.AdminUserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

/**
 * 用户业务服务
 *
 * 提供注册、登录验证、按用户名查询三个核心能力。
 *
 * 密码存储：全部使用 BCrypt 单向哈希（数据库里绝不会有明文密码） - BCrypt 每次加密同一个密码结果都不同（内部含随机盐），但验证时用
 * encoder.matches 能正确判断 - 已在 SecurityConfig 里注册为 Bean，这里直接注入使用
 */
@Service // Spring 服务层组件注解
@RequiredArgsConstructor // 由 Lombok 提供，在编译时自动为所有 final 字段生成一个构造器。
public class UserService
{

    private final UserMapper userMapper;

    /**
     * PasswordEncoder：Spring Security 的密码编码器接口 实际注入的是 SecurityConfig 里的
     * BCryptPasswordEncoder 实例
     */
    private final PasswordEncoder passwordEncoder;

    /**
     * 注册新用户
     *
     * 步骤： 1. 校验用户名是否已存在 2. 密码 BCrypt 加密 3. 填充默认字段并入库
     *
     * @throws IllegalArgumentException 用户名已存在（GlobalExceptionHandler 会转成 400）
     */
    // @Transactional：Spring 事务注解
    // - 方法执行过程中如果抛出 RuntimeException，Spring 会自动回滚事务
    // - 虽然本方法只有一次 insert，加上它可以在未来扩展（比如同时写日志表）时天然获得事务保护
    // - rollbackFor 显式指定要回滚的异常类型（默认只对 RuntimeException 生效，这里放宽到所有异常）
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
        user.setNickname(
                req.getNickname() == null || req.getNickname().isBlank() ? req.getUsername() : req.getNickname());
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
     * 修改密码
     *
     * 业务规则：
     *   1. 用户必须存在（Session 里有名字但数据库里被删了 → 400）
     *   2. 原密码必须正确 —— 这是防"别人趁你没锁屏改掉密码"的关键一环
     *   3. 新密码不能和原密码相同（否则这次修改毫无意义，用户也以为自己改了）
     *   4. 新密码用 BCrypt 加密后入库（和注册走同一条路径）
     *
     * 为什么不在这里主动让 Session 失效：
     *   本项目的 Session 存在容器内存里，没有配 SessionRegistry，
     *   无法枚举"这个用户还有哪些会话"。强行 invalidate 只会把当前这次请求的会话也踢掉，
     *   用户改完密码立刻被登出，体验很差。
     *   代价是：如果密码是因为泄露而修改的，别处的旧会话仍然有效，
     *   直到它自己过期（当前配置是 7 天）。要真正做到"改密码即踢掉其它设备"，
     *   需要引入持久化 Session（Spring Session + Redis）或会话注册表，属于架构级改动。
     *
     * @param userId      当前登录用户 ID（Controller 从 Session 换出来，不接受客户端传参）
     * @param oldPassword 原密码（明文）
     * @param newPassword 新密码（明文）
     * @throws IllegalArgumentException 用户不存在 / 原密码错误 / 新旧密码相同
     */
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(Long userId, String oldPassword, String newPassword)
    {
        User user = userMapper.selectById(userId);
        if (user == null)
        {
            throw new IllegalArgumentException("用户不存在或已被删除");
        }

        // 原密码校验：BCrypt 比对（库里存的是哈希，不能直接字符串比较）
        if (!passwordEncoder.matches(oldPassword, user.getPassword()))
        {
            throw new IllegalArgumentException("原密码不正确");
        }

        if (passwordEncoder.matches(newPassword, user.getPassword()))
        {
            throw new IllegalArgumentException("新密码不能与原密码相同");
        }

        // 重新加密：BCrypt 每次结果都不同（内含随机盐），不能复用旧哈希
        user.setPassword(passwordEncoder.encode(newPassword));
        userMapper.updateById(user);
    }

    /**
     * 按用户名查询用户（包含密码字段，供内部登录逻辑使用） Controller 层想拿"当前登录用户"信息时，也可以复用这个方法但记得抹掉密码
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

    /**
     * 按 ID 查询用户（含密码字段，仅供内部使用；对外暴露前记得抹掉）
     */
    public User findById(Long id)
    {
        return id == null ? null : userMapper.selectById(id);
    }

    /**
     * 从 Authentication 解析当前用户 ID
     *
     * 公开接口（列表、详情、用户主页）也需要知道"当前这个访客是不是收藏了这条信息"，
     * 但这些接口是 permitAll 的 —— 游客访问时 Spring Security 会注入
     * AnonymousAuthenticationToken，它的 principal 是字符串 "anonymousUser"。
     *
     * ⚠️ 游客的 Authentication **不是 null**，而且 isAuthenticated() 返回 true
     *   （匿名认证对 Spring Security 而言就是"一种已认证的身份"）。
     *   不显式排除它的话，就会去查一个叫 "anonymousUser" 的用户，
     *   查不到返回 null —— 恰好和"登录了但用户被删"混在一起，两种情况都说不清。
     *
     * @param authentication Spring Security 注入的当前认证信息
     * @return 当前用户 ID；未登录时返回 null
     */
    public Long resolveCurrentUserId(Authentication authentication)
    {
        if (authentication == null || !authentication.isAuthenticated())
        {
            return null;
        }
        Object principal = authentication.getPrincipal();
        if (principal == null || "anonymousUser".equals(principal.toString()))
        {
            return null;
        }
        User user = findByUsername(authentication.getName());
        return user == null ? null : user.getId();
    }

    /**
     * 展示用名字：昵称优先，为空时回退到用户名
     *
     * 抽成公开方法是因为列表、详情、主页三处都要用同一套兜底逻辑，
     * 各写一遍迟早会不一致（一处显示"匿名玩家"，另一处显示空字符串）。
     */
    public String displayName(User user)
    {
        if (user == null)
        {
            return "匿名玩家";
        }
        return user.getNickname() == null || user.getNickname().isBlank()
                ? user.getUsername()
                : user.getNickname();
    }

    /* ============ 管理后台 ============ */

    /**
     * 管理员分页查询用户
     *
     * 所有筛选条件都是可选的（null 表示不筛），写法与 ListingService.getAllListings 一致。
     * 关键字同时匹配用户名和昵称 —— 管理员通常只知道其中一个。
     *
     * 排序里加 id 作为第二排序键：批量导入的用户 create_time 可能完全相同，
     * 只按时间排序时翻页会出现重复/遗漏。
     */
    public Page<AdminUserVO> pageUsers(String keyword, Integer status, Integer role, int page, int size)
    {
        QueryWrapper<User> wrapper = new QueryWrapper<>();
        if (status != null)
        {
            wrapper.eq("status", status);
        }
        if (role != null)
        {
            wrapper.eq("role", role);
        }
        if (StringUtils.hasText(keyword))
        {
            String kw = keyword.trim();
            wrapper.and(w -> w.like("username", kw).or().like("nickname", kw));
        }
        wrapper.orderByDesc("create_time").orderByDesc("id");

        Page<User> entityPage = userMapper.selectPage(new Page<>(page, size), wrapper);

        // 逐页转换成 VO —— 密码字段在这里被结构性排除，永远不会出现在响应里
        Page<AdminUserVO> voPage = new Page<>(entityPage.getCurrent(), entityPage.getSize());
        voPage.setTotal(entityPage.getTotal());
        voPage.setRecords(entityPage.getRecords().stream().map(this::toAdminUserVO).toList());
        return voPage;
    }

    /**
     * 管理员启用/禁用用户
     *
     * 生效范围：只影响后续登录（login 会拒绝 status != 1 的账号）。
     * 已登录的 Session 仍然有效，直到自然过期 —— 要立即踢下线需要
     * SessionRegistry / Spring Session，属于架构级改动，见 changePassword 的说明。
     *
     * @param operatorId 当前管理员 ID（由 Controller 从认证信息中取出，不接受客户端传入）
     * @param targetUserId 要操作的用户 ID
     * @param status 目标状态：0-禁用，1-正常
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateUserStatus(Long operatorId, Long targetUserId, Integer status)
    {
        // 双重保险：SecurityConfig 已经挡住非管理员，这里再确认操作者本身没有被禁用
        requireActiveAdmin(operatorId);

        if (status == null || (status != 0 && status != 1))
        {
            throw new IllegalArgumentException("状态值不合法");
        }

        User target = userMapper.selectById(targetUserId);
        if (target == null)
        {
            throw new IllegalArgumentException("用户不存在或已被删除");
        }

        // 禁用自己的账号会导致当前管理员直接失去登录能力，必须挡住
        if (status == 0 && operatorId.equals(targetUserId))
        {
            throw new IllegalArgumentException("不能禁用当前登录的管理员账号");
        }

        // 已是目标状态：直接返回，保持幂等（与 ListingService.hideListing 一致）
        if (status.equals(target.getStatus()))
        {
            return;
        }

        target.setStatus(status);
        // User 的 updateTime 没有声明自动填充策略，需要手动写
        target.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(target);
    }

    /**
     * 管理员重置用户密码
     *
     * 不需要原密码：这个接口的使用场景就是用户忘记密码后由管理员代为重置。
     * 新密码同样走 BCrypt，数据库里不会出现明文。
     *
     * 不允许管理员通过本接口重置自己的密码：
     *   自己改密码应该走 PUT /api/auth/password，那里要求验证原密码，
     *   是"人在电脑前"的第二道确认。绕过它会让这条防线形同虚设。
     *
     * 重置后不会让目标用户已登录的 Session 失效（原因同上，没有集中会话管理）。
     *
     * @param operatorId 当前管理员 ID
     * @param targetUserId 要重置密码的用户 ID
     * @param newPassword 新密码（明文，只在传输中出现）
     */
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(Long operatorId, Long targetUserId, String newPassword)
    {
        requireActiveAdmin(operatorId);

        if (operatorId.equals(targetUserId))
        {
            throw new IllegalArgumentException("请使用“修改密码”功能修改自己的密码");
        }

        User target = userMapper.selectById(targetUserId);
        if (target == null)
        {
            throw new IllegalArgumentException("用户不存在或已被删除");
        }

        target.setPassword(passwordEncoder.encode(newPassword));
        target.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(target);
    }

    /**
     * 确认操作者确实是一个处于启用状态的管理员
     *
     * 为什么要查库而不只看 Authentication：
     *   Session 里缓存的权限是登录那一刻的快照。如果管理员账号随后被禁用，
     *   他手里的旧 Session 在过期前仍然能通过 SecurityConfig 的角色检查。
     *   这里多查一次库，堵住"已禁用管理员继续操作"的窗口。
     */
    private User requireActiveAdmin(Long operatorId)
    {
        User operator = operatorId == null ? null : userMapper.selectById(operatorId);
        if (operator == null || operator.getRole() == null || operator.getRole() != 1)
        {
            throw new SecurityException("当前操作用户不是管理员");
        }
        if (operator.getStatus() == null || operator.getStatus() != 1)
        {
            throw new SecurityException("当前管理员账号已被禁用，请重新登录后再操作");
        }
        return operator;
    }

    /**
     * User 实体 → 后台 VO
     *
     * 逐字段复制而不是 BeanUtils.copyProperties：
     *   后者会把实体上以后新增的字段自动带出去，万一哪天加了敏感字段就会悄悄泄露。
     */
    private AdminUserVO toAdminUserVO(User user)
    {
        AdminUserVO vo = new AdminUserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setContact(user.getContact());
        vo.setRole(user.getRole());
        vo.setAvatar(user.getAvatar());
        vo.setStatus(user.getStatus());
        vo.setCreateTime(user.getCreateTime());
        vo.setLastLoginTime(user.getLastLoginTime());
        return vo;
    }
}
