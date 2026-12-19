package com.govrag.security;

public final class SecurityLevel {
    public static final int PUBLIC = 1;
    public static final int INTERNAL = 2;
    public static final int CONFIDENTIAL = 3;

    private SecurityLevel() {
    }

    public static String label(int level) {
        return switch (level) {
            case PUBLIC -> "公开 (PUBLIC)";
            case INTERNAL -> "内部 (INTERNAL)";
            case CONFIDENTIAL -> "机密 (CONFIDENTIAL)";
            default -> "未知 (" + level + ")";
        };
    }

    public static String code(int level) {
        return switch (level) {
            case PUBLIC -> "PUBLIC";
            case INTERNAL -> "INTERNAL";
            case CONFIDENTIAL -> "CONFIDENTIAL";
            default -> "PUBLIC";
        };
    }

    public static String deptLabel(String dept) {
        if (dept == null) {
            return "未知部门";
        }
        return switch (dept.toUpperCase()) {
            case "ALL" -> "全员通用";
            case "RD" -> "研发部";
            case "PROCUREMENT" -> "采购与招投标部";
            case "FINANCE" -> "财务风控部";
            case "INFOSEC" -> "信息安全部";
            default -> dept;
        };
    }
}
