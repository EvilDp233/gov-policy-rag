package com.govrag.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.govrag.common.BizException;
import com.govrag.common.ErrorCode;
import com.govrag.entity.PolicyDocument;
import com.govrag.entity.SysUser;
import com.govrag.mapper.PolicyDocumentMapper;
import com.govrag.mapper.SysUserMapper;
import com.govrag.security.SecurityLevel;
import com.govrag.security.UserPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class UserAdminService {

    private final SysUserMapper userMapper;
    private final PolicyDocumentMapper documentMapper;
    private final PasswordEncoder passwordEncoder;

    public UserAdminService(
            SysUserMapper userMapper,
            PolicyDocumentMapper documentMapper,
            PasswordEncoder passwordEncoder
    ) {
        this.userMapper = userMapper;
        this.documentMapper = documentMapper;
        this.passwordEncoder = passwordEncoder;
    }

    public List<Map<String, Object>> listUsers() {
        List<SysUser> users = userMapper.selectList(
                new LambdaQueryWrapper<SysUser>().orderByDesc(SysUser::getClearanceLevel).orderByAsc(SysUser::getId)
        );
        return users.stream().map(this::toUserMap).toList();
    }

    public Map<String, Object> createUser(Map<String, Object> body) {
        String username = str(body.get("username"));
        String displayName = str(body.get("displayName"));
        String password = str(body.get("password"));
        String role = str(body.get("role")).toUpperCase();
        String department = str(body.get("department")).toUpperCase();
        int clearance = body.get("clearanceLevel") instanceof Number n ? n.intValue() : 1;

        if (username.isBlank() || displayName.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "账号名和姓名不能为空");
        }
        if (password.isBlank()) {
            password = "GovRag@2026";
        }
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        if (exists != null && exists > 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "账号已存在：" + username);
        }

        SysUser u = new SysUser();
        u.setUsername(username);
        u.setDisplayName(displayName);
        u.setPasswordHash(passwordEncoder.encode(password));
        u.setRole(List.of("EMPLOYEE", "MANAGER", "ADMIN").contains(role) ? role : "EMPLOYEE");
        u.setDepartment(department.isBlank() ? "RD" : department);
        u.setClearanceLevel(Math.max(1, Math.min(3, clearance)));
        u.setEnabled(true);
        u.setCreatedAt(LocalDateTime.now());
        userMapper.insert(u);
        return toUserMap(u);
    }

    public Map<String, Object> updateUser(Long id, Map<String, Object> body) {
        SysUser u = userMapper.selectById(id);
        if (u == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在：" + id);
        }
        if (body.get("displayName") != null && !str(body.get("displayName")).isBlank()) {
            u.setDisplayName(str(body.get("displayName")));
        }
        if (body.get("role") != null) {
            String role = str(body.get("role")).toUpperCase();
            if (List.of("EMPLOYEE", "MANAGER", "ADMIN").contains(role)) {
                u.setRole(role);
            }
        }
        if (body.get("department") != null && !str(body.get("department")).isBlank()) {
            u.setDepartment(str(body.get("department")).toUpperCase());
        }
        if (body.get("clearanceLevel") instanceof Number n) {
            u.setClearanceLevel(Math.max(1, Math.min(3, n.intValue())));
        }
        if (body.get("enabled") instanceof Boolean b) {
            u.setEnabled(b);
        }
        userMapper.updateById(u);
        return toUserMap(u);
    }

    /**
     * 实时计算「用户 × 制度文档」RBAC 访问权限矩阵，直观呈现角色、部门与三级密级隔离规则。
     */
    public Map<String, Object> buildPermissionMatrix() {
        List<SysUser> users = userMapper.selectList(
                new LambdaQueryWrapper<SysUser>().orderByAsc(SysUser::getClearanceLevel, SysUser::getId)
        );
        List<PolicyDocument> docs = documentMapper.selectList(
                new LambdaQueryWrapper<PolicyDocument>().orderByAsc(PolicyDocument::getSecurityLevel, PolicyDocument::getId)
        );

        List<Map<String, Object>> docCols = docs.stream().map(d -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", d.getId());
            m.put("docCode", d.getDocCode());
            m.put("title", d.getTitle());
            m.put("department", d.getDepartment());
            m.put("departmentLabel", SecurityLevel.deptLabel(d.getDepartment()));
            m.put("securityLevel", d.getSecurityLevel());
            m.put("securityCode", SecurityLevel.code(d.getSecurityLevel()));
            m.put("status", d.getStatus());
            return m;
        }).toList();

        List<Map<String, Object>> rows = users.stream().map(u -> {
            UserPrincipal p = new UserPrincipal(
                    u.getId(), u.getUsername(), u.getDisplayName(),
                    u.getRole(), u.getDepartment(), u.getClearanceLevel()
            );
            Map<String, Object> accessMap = new LinkedHashMap<>();
            int allowedCount = 0;
            for (PolicyDocument d : docs) {
                boolean active = "ACTIVE".equalsIgnoreCase(d.getStatus());
                boolean allowed = active && Boolean.TRUE.equals(u.getEnabled())
                        && p.canAccessDocument(d.getDepartment(), d.getSecurityLevel());
                String reason;
                if (!Boolean.TRUE.equals(u.getEnabled())) {
                    reason = "账号已禁用";
                } else if (!active) {
                    reason = "制度已停用";
                } else if (d.getSecurityLevel() > u.getClearanceLevel()) {
                    reason = "密级不足";
                } else if (!allowed) {
                    reason = "部门隔离";
                } else {
                    reason = "允许检索";
                    allowedCount++;
                }
                accessMap.put(String.valueOf(d.getId()), Map.of("allowed", allowed, "reason", reason));
            }
            Map<String, Object> row = toUserMap(u);
            row.put("allowedDocCount", allowedCount);
            row.put("access", accessMap);
            return row;
        }).toList();

        return Map.of("documents", docCols, "matrix", rows);
    }

    private Map<String, Object> toUserMap(SysUser u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("username", u.getUsername());
        m.put("displayName", u.getDisplayName());
        m.put("role", u.getRole());
        m.put("department", u.getDepartment());
        m.put("departmentLabel", SecurityLevel.deptLabel(u.getDepartment()));
        m.put("clearanceLevel", u.getClearanceLevel());
        m.put("clearanceCode", SecurityLevel.code(u.getClearanceLevel()));
        m.put("clearanceLabel", SecurityLevel.label(u.getClearanceLevel()));
        m.put("enabled", u.getEnabled());
        m.put("createdAt", u.getCreatedAt());
        return m;
    }

    private String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }
}
