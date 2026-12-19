package com.govrag.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class DocumentCreateRequest {
    @NotBlank(message = "制度编号不能为空")
    private String docCode;
    @NotBlank(message = "制度名称不能为空")
    private String title;
    @NotBlank(message = "归属部门不能为空")
    private String department;
    @NotNull(message = "密级不能为空")
    @Min(1)
    @Max(3)
    private Integer securityLevel;
    private String version = "v1.0";
    private String effectiveDate;
    private String contentText;

    public String getDocCode() { return docCode; }
    public void setDocCode(String docCode) { this.docCode = docCode; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public Integer getSecurityLevel() { return securityLevel; }
    public void setSecurityLevel(Integer securityLevel) { this.securityLevel = securityLevel; }
    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }
    public String getEffectiveDate() { return effectiveDate; }
    public void setEffectiveDate(String effectiveDate) { this.effectiveDate = effectiveDate; }
    public String getContentText() { return contentText; }
    public void setContentText(String contentText) { this.contentText = contentText; }
}
