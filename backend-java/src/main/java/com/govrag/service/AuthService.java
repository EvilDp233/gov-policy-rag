package com.govrag.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.govrag.common.BizException;
import com.govrag.common.ErrorCode;
import com.govrag.dto.LoginRequest;
import com.govrag.entity.SysUser;
import com.govrag.mapper.SysUserMapper;
import com.govrag.security.JwtTokenProvider;
import com.govrag.security.SecurityLevel;
import com.govrag.security.UserPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AuthService {

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;

    public AuthService(SysUserMapper userMapper, PasswordEncoder passwordEncoder, JwtTokenProvider jwtTokenProvider) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    public Map<String, Object> login(LoginRequest req) {
        SysUser user = userMapper.selectOne(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, req.getUsername().trim())
        );
        if (user == null || !Boolean.TRUE.equals(user.getEnabled())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "账号不存在或已禁用");
        }
        if (!passwordEncoder.matches(req.getPassword(), user.getPasswordHash())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }

        UserPrincipal principal = new UserPrincipal(
                user.getId(),
                user.getUsername(),
                user.getDisplayName(),
                user.getRole(),
                user.getDepartment(),
                user.getClearanceLevel()
        );
        String token = jwtTokenProvider.generateToken(principal);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("token", token);
        result.put("expiresIn", jwtTokenProvider.getExpirationSeconds());
        result.put("user", toUserProfile(principal));
        return result;
    }

    public Map<String, Object> toUserProfile(UserPrincipal p) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", p.getUserId());
        map.put("username", p.getUsername());
        map.put("displayName", p.getDisplayName());
        map.put("role", p.getRole());
        map.put("department", p.getDepartment());
        map.put("departmentLabel", SecurityLevel.deptLabel(p.getDepartment()));
        map.put("clearanceLevel", p.getClearanceLevel());
        map.put("clearanceCode", SecurityLevel.code(p.getClearanceLevel()));
        map.put("clearanceLabel", SecurityLevel.label(p.getClearanceLevel()));
        return map;
    }

    public List<Map<String, Object>> listDemoAccounts() {
        List<SysUser> users = userMapper.selectList(
                new LambdaQueryWrapper<SysUser>().orderByAsc(SysUser::getClearanceLevel, SysUser::getId)
        );
        return users.stream().map(u -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("username", u.getUsername());
            item.put("displayName", u.getDisplayName());
            item.put("role", u.getRole());
            item.put("department", u.getDepartment());
            item.put("departmentLabel", SecurityLevel.deptLabel(u.getDepartment()));
            item.put("clearanceLevel", u.getClearanceLevel());
            item.put("clearanceCode", SecurityLevel.code(u.getClearanceLevel()));
            item.put("clearanceLabel", SecurityLevel.label(u.getClearanceLevel()));
            item.put("scopeHint", switch (u.getClearanceLevel()) {
                case 1 -> "仅可查公开级制度（如差旅报销）";
                case 2 -> "可查公开级 + 全员内部 + 采购部内部制度";
                default -> "全密级访问 + 审计日志与离线评测管理";
            });
            return item;
        }).toList();
    }
}
