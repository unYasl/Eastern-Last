# Eastern Bundle 打包工具（Windows PowerShell）
# 用法：
#   1) 打包配置包：  .\make-bundle.ps1 -Id killaura -Name "KillAura配置" -Version 1.0.0 -Author "you" -Description "描述" -BundleJson .\bundle.json
#   2) 打包资源包：  .\make-bundle.ps1 -Id mybg -Name "背景包" -Type resource -Description "描述" -FilesDir .\files
#   3) 上传到服务器：.\make-bundle.ps1 ... -Server http://你的IP:33555 -Token 你的token -Upload
param(
    [Parameter(Mandatory = $true)][string]$Id,
    [Parameter(Mandatory = $true)][string]$Name,
    [string]$Version = "1.0.0",
    [string]$Author = "Eastern",
    [string]$Description = "",
    [ValidateSet("config", "resource")][string]$Type = "config",
    [string]$BundleJson = "",      # config 类型：ModuleConfig 格式 JSON 路径
    [string]$FilesDir = "",        # resource 类型：文件目录（将打进 files/）
    [string]$Icon = "",            # 可选图标 png 路径
    [string]$Out = "",             # 输出 ebp 路径（默认 .\output\id-version.ebp）
    [string]$Server = "",          # 上传：服务器地址
    [string]$Token = "",           # 上传：管理员 token
    [switch]$Upload                # 打包后直接上传
)

$ErrorActionPreference = "Stop"

# 校验
if ($Type -eq "config" -and (-not $BundleJson -or -not (Test-Path $BundleJson))) {
    Write-Host "[!] config 类型必须提供 -BundleJson（存在）" -ForegroundColor Red
    exit 1
}
if ($Type -eq "resource" -and (-not $FilesDir -or -not (Test-Path $FilesDir))) {
    Write-Host "[!] resource 类型必须提供 -FilesDir（存在）" -ForegroundColor Red
    exit 1
}

# 工作目录
$work = Join-Path $env:TEMP "ebp-$Id-$([guid]::NewGuid().ToString('N').Substring(0,8))"
if (Test-Path $work) { Remove-Item $work -Recurse -Force }
New-Item -ItemType Directory -Path $work | Out-Null

# manifest.json
$manifest = [ordered]@{
    id          = $Id
    name        = $Name
    version     = $Version
    type        = $Type
}
($manifest | ConvertTo-Json) | Out-File -FilePath (Join-Path $work "manifest.json") -Encoding utf8

# 内容
if ($Type -eq "config") {
    Copy-Item $BundleJson (Join-Path $work "bundle.json")
} else {
    $filesOut = Join-Path $work "files"
    New-Item -ItemType Directory -Path $filesOut | Out-Null
    Copy-Item (Join-Path $FilesDir "*") $filesOut -Recurse -Force
}

# 打 zip（Compress-Archive 只认 .zip，压完改名 .ebp）
if (-not $Out) {
    $outDir = Join-Path $PSScriptRoot "output"
    if (-not (Test-Path $outDir)) { New-Item -ItemType Directory -Path $outDir | Out-Null }
    $Out = Join-Path $outDir "$Id-$Version.ebp"
}
if (Test-Path $Out) { Remove-Item $Out -Force }
$zipTmp = "$Out.zip"
if (Test-Path $zipTmp) { Remove-Item $zipTmp -Force }
Compress-Archive -Path (Join-Path $work "*") -DestinationPath $zipTmp -CompressionLevel Optimal
Move-Item $zipTmp $Out -Force
Remove-Item $work -Recurse -Force

$md5 = (Get-FileHash $Out -Algorithm MD5).Hash.ToLower()
$size = (Get-Item $Out).Length
Write-Host "[+] 打包完成: $Out" -ForegroundColor Green
Write-Host "    id=$Id version=$Version type=$Type"
Write-Host "    md5=$md5 size=$size"

# 上传
if ($Upload -or ($Server -and $Token)) {
    if (-not $Server -or -not $Token) {
        Write-Host "[!] 上传需要 -Server 和 -Token" -ForegroundColor Red
        exit 1
    }
    $iconB64 = ""
    if ($Icon -and (Test-Path $Icon)) {
        $iconB64 = [Convert]::ToBase64String([IO.File]::ReadAllBytes($Icon))
    }
    $query = "token=$([uri]::EscapeDataString($Token))" +
             "&id=$([uri]::EscapeDataString($Id))" +
             "&name=$([uri]::EscapeDataString($Name))" +
             "&version=$([uri]::EscapeDataString($Version))" +
             "&author=$([uri]::EscapeDataString($Author))" +
             "&description=$([uri]::EscapeDataString($Description))" +
             "&type=$Type" +
             "&iconBase64=$([uri]::EscapeDataString($iconB64))"
    $url = "$($Server.TrimEnd('/'))/api/admin/upload?$query"
    Write-Host "[>] 上传到 $Server ..."
    $bytes = [IO.File]::ReadAllBytes($Out)
    $resp = Invoke-RestMethod -Uri $url -Method Post -Body $bytes -ContentType "application/octet-stream"
    if ($resp.code -eq 0) {
        Write-Host "[+] 上传成功！" -ForegroundColor Green
        Write-Host ($resp.data | ConvertTo-Json)
    } else {
        Write-Host "[!] 上传失败: $($resp.message)" -ForegroundColor Red
        exit 1
    }
}
