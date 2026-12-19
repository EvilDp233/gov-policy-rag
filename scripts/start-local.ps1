<#
.SYNOPSIS
  GovPolicyRAG Windows 零 Docker 一键启动脚本（所有运行数据与缓存严格位于 E 盘）
.DESCRIPTION
  依次启动：
    1) Python AI & RAG 微服务 (Port 8001)
    2) Java Spring Boot 3 核心网关 (Port 8080, local Profile)
    3) Vue 3 + Vite 企业级前端 (Port 5173)
#>

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot

$env:PIP_CACHE_DIR = "E:\Projects\.cache\pip"
$env:npm_config_cache = "E:\Projects\.cache\npm"
$env:HF_HOME = "E:\Projects\.cache\hf"
$env:TEMP = "E:\Projects\.cache\tmp"
$env:TMP = "E:\Projects\.cache\tmp"

Write-Host "=== GovPolicyRAG 本地零 Docker 一键启动 ===" -ForegroundColor Cyan

# 1. 启动 Python AI 微服务
$PyDir = Join-Path $RepoRoot "ai-service-python"
$PyExe = Join-Path $PyDir ".venv\Scripts\python.exe"
if (-not (Test-Path $PyExe)) {
    Write-Error "未找到 Python 虚拟环境：$PyExe，请先安装依赖。"
}
Write-Host "[1/3] 启动 Python AI 微服务 (http://127.0.0.1:8001)..." -ForegroundColor Green
Start-Process powershell -ArgumentList "-NoExit", "-Command", "`$env:TEMP='E:\Projects\.cache\tmp'; `$env:TMP='E:\Projects\.cache\tmp'; Set-Location '$PyDir'; & '$PyExe' -m uvicorn app.main:app --host 127.0.0.1 --port 8001"

Write-Host "    等待 Python AI 微服务就绪..." -ForegroundColor DarkGray
for ($i = 0; $i -lt 30; $i++) {
    Start-Sleep -Milliseconds 500
    try {
        $h = Invoke-RestMethod -Uri "http://127.0.0.1:8001/internal/v1/health" -TimeoutSec 2
        if ($h.status -eq "UP") { break }
    } catch {}
}

# 2. 启动 Java Spring Boot 3 业务网关
$JavaDir = Join-Path $RepoRoot "backend-java"
Write-Host "[2/3] 启动 Java Spring Boot 3 网关 (http://127.0.0.1:8080)..." -ForegroundColor Green
Start-Process powershell -ArgumentList "-NoExit", "-Command", "`$env:TEMP='E:\Projects\.cache\tmp'; `$env:TMP='E:\Projects\.cache\tmp'; `$env:SPRING_PROFILES_ACTIVE='local'; Set-Location '$JavaDir'; mvn spring-boot:run"

# 3. 启动 Vue 3 前端控制台
$VueDir = Join-Path $RepoRoot "frontend-vue"
Write-Host "[3/3] 启动 Vue 3 前端控制台 (http://127.0.0.1:5173)..." -ForegroundColor Green
Start-Process powershell -ArgumentList "-NoExit", "-Command", "`$env:npm_config_cache='E:\Projects\.cache\npm'; `$env:TEMP='E:\Projects\.cache\tmp'; Set-Location '$VueDir'; npm run dev"

Write-Host ""
Write-Host "全部服务已在新窗口拉起！请稍等 10-15 秒待 Java 启动后访问：" -ForegroundColor Yellow
Write-Host "  前端控制台 : http://localhost:5173"
Write-Host "  Swagger UI : http://localhost:8080/swagger-ui.html"
Write-Host "  AI 健康检查: http://127.0.0.1:8001/internal/v1/health"
Write-Host "  演示账号   : emp_zhang / mgr_li / fin_admin （统一密码: GovRag@2026）"
