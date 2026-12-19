package com.govrag.security;

public class UserPrincipal {
    private final Long userId;
    private final String username;
    private final String displayName;
    private final String role;
    private final String department;
    private final int clearanceLevel;

    public UserPrincipal(Long userId, String username, String displayName, String role, String department, int clearanceLevel) {
        this.userId = userId;
        this.username = username;
        this.displayName = displayName;
        this.role = role;
        this.department = department;
        this.clearanceLevel = clearanceLevel;
    }

    public Long getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getRole() {
        return role;
    }

    public String getDepartment() {
        return department;
    }

    public int getClearanceLevel() {
        return clearanceLevel;
    }

    public boolean isAdmin() {
        return "ADMIN".equalsIgnoreCase(role);
    }

    public boolean canAccessDocument(String docDepartment, int docSecurityLevel) {
        if (docSecurityLevel > clearanceLevel) {
            return false;
        }
        return isAdmin()
                || "ALL".equalsIgnoreCase(docDepartment)
                || department.equalsIgnoreCase(docDepartment);
    }
}
