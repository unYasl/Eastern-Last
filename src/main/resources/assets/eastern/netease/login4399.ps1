param(
    [string]$Mode = "init",     # init: 拉验证码 | login: 提交登录拿 token
    [string]$User = "",
    [string]$Pass = "",
    [string]$Captcha = "",
    [string]$StateDir = ""
)

# Eastern 内置 NEL：4399 ptlogin 登录（.NET HttpWebRequest 栈，过 202 风控）
# 输出协议（stdout 单行）：
#   init  成功: OK|<cid>            （验证码图在 $StateDir\captcha.png）
#   login 成功: OK|<uid>|<token>|<username>
#   失败:     ERR|<原因>
# 风控特征说明：Java JSSE / curl(Schannel) 直发 login.do 均 202，.NET HttpWebRequest 稳定通过。

$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Web
try {
    if ($StateDir -eq "") { $StateDir = $PSScriptRoot }
    $cookieFile = Join-Path $StateDir "pt-cookies.txt"
    $cidFile = Join-Path $StateDir "pt-cid.txt"
    $imgFile = Join-Path $StateDir "captcha.png"
    $UA = "WPFLauncher/0.0.0.0"

    function New-Session {
        $s = New-Object Microsoft.PowerShell.Commands.WebRequestSession
        if (Test-Path $cookieFile) {
            foreach ($line in Get-Content $cookieFile) {
                if ($line -match '^([^=]+)=(.*)$') {
                    $c = New-Object System.Net.Cookie($Matches[1], $Matches[2], "/", "ptlogin.4399.com")
                    $s.Cookies.Add($c)
                }
            }
        }
        return $s
    }

    function Save-Cookies($session) {
        $lines = @()
        foreach ($c in $session.Cookies.GetCookies("https://ptlogin.4399.com")) {
            $lines += "$($c.Name)=$($c.Value)"
        }
        Set-Content -Path $cookieFile -Value $lines -Encoding ASCII
    }

    if ($Mode -eq "init") {
        # ===== 第 1+2 步：GET loginFrame（初始 cookie，风控关键）→ 拉验证码 =====
        $cid = -join (([guid]::NewGuid().ToString("N") + [guid]::NewGuid().ToString("N") + [guid]::NewGuid().ToString("N")))
        $session = New-Object Microsoft.PowerShell.Commands.WebRequestSession
        Invoke-WebRequest -Uri "https://ptlogin.4399.com/ptlogin/loginFrame.do?appId=kid_wdsj&gameId=wd" `
            -WebSession $session -UserAgent $UA -TimeoutSec 10 -UseBasicParsing | Out-Null
        $img = Invoke-WebRequest -Uri "https://ptlogin.4399.com/ptlogin/captcha.do?captchaId=$cid" `
            -WebSession $session -UserAgent $UA -TimeoutSec 10 -UseBasicParsing
        [IO.File]::WriteAllBytes($imgFile, $img.Content)
        Save-Cookies $session
        Set-Content -Path $cidFile -Value $cid -Encoding ASCII
        Write-Output "OK|$cid"
    }
    elseif ($Mode -eq "login") {
        # ===== 第 3 步：POST login.do（明文 popup 表单） =====
        $cid = (Get-Content $cidFile -Raw).Trim()
        $session = New-Session
        $form = @{
            postLoginHandler = "default"; layoutSelfAdapting = "true"; externalLogin = "qq"
            displayMode = "popup"; layout = "vertical"; bizId = "2201001794"
            appId = "kid_wdsj"; gameId = "wd"; redirectUrl = ""
            mainDivId = "popup_login_div"; includeFcmInfo = "false"; level = "8"; regLevel = "8"
            userNameLabel = "4399用户名"; userNameTip = "请输入4399用户名"; welcomeTip = "欢迎回到4399"
            sec = "1"; iframeId = "popup_login_frame"; autoLogin = "on"
            username = $User; password = $Pass; sessionId = $cid; inputCaptcha = $Captcha
        }
        $body = ""
        try {
            $resp = Invoke-WebRequest -Uri "https://ptlogin.4399.com/ptlogin/login.do?v=1" `
                -Method POST -Body $form -WebSession $session `
                -ContentType "application/x-www-form-urlencoded" `
                -Headers @{ Referer = "http://ptlogin.4399.com/ptlogin/loginFrame.do" } `
                -UserAgent $UA -TimeoutSec 15 -UseBasicParsing
            $body = $resp.Content
        } catch {
            Write-Output "ERR|HTTP$($_.Exception.Response.StatusCode.value__)"
            exit 1
        }
        # 业务错误（验证码/密码错——风控已过的标志）
        if ($body -match 'login_err_tip">\s*([^<]+?)\s*</div>') {
            Write-Output "ERR|$($Matches[1])"
            exit 1
        }
        if ($body.Length -gt 0 -and $body.Length -lt 50) {
            Write-Output "ERR|$body"
            exit 1
        }
        Save-Cookies $session

        # ===== 第 4 步：checkKidLoginUserCookie（重定向链提取 sig/uid/time/validateState） =====
        $randTime = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
        $retUrl = "https://ptlogin.4399.com/resource/ucenter.html?action=login&appId=kid_wdsj&loginLevel=8&regLevel=8&bizId=2201001794&externalLogin=qq&qrLogin=true&layout=vertical&level=101"
        $checkUrl = "https://ptlogin.4399.com/ptlogin/checkKidLoginUserCookie.do?appId=kid_wdsj" `
            + "&gameUrl=" + [uri]::EscapeDataString("https://cdn.h5wan.4399sj.com/microterminal-h5-frame?game_id=500352") `
            + "&isCrossDomain=1&nick=null&onLineStart=false&ptLogin=true&rand_time=$randTime" `
            + "&retUrl=" + [uri]::EscapeDataString($retUrl) + "&show=1"
        $checkResp = Invoke-WebRequest -Uri $checkUrl -WebSession $session -UserAgent $UA -TimeoutSec 15 -UseBasicParsing
        $finalUri = $checkResp.BaseResponse.ResponseUri.ToString()

        $q = [System.Web.HttpUtility]::ParseQueryString(([uri]$finalUri).Query)
        $sig = $q["sig"]; $uid = $q["uid"]; $time = $q["time"]; $validateState = $q["validateState"]
        $userName = $q["username"]; $pageRandTime = $q["rand_time"]
        if (-not $sig -or -not $uid) {
            Write-Output "ERR|checkKid_no_sig"
            exit 1
        }

        # ===== 第 5 步：sdk/info（uid/token/username）=====
        # rand_time 必须用 checkKid 返回的数字（实测："$randTime" 字面量会 10003）
        $queryStr = "game_id=500352&nick=null&sig=$sig&uid=$uid&fcm=0&isCrossDomain=1&show=1" `
            + "&rand_time=$pageRandTime&ptusertype=4399&ptLogin=true&time=$time&validateState=$validateState&username=$userName"
        $infoUrl = "https://microgame.5054399.net/v2/service/sdk/info?_=$time&queryStr=" + [uri]::EscapeDataString($queryStr)
        $infoResp = Invoke-WebRequest -Uri $infoUrl -UserAgent $UA -TimeoutSec 15 -UseBasicParsing
        $infoJson = $infoResp.Content | ConvertFrom-Json
        $sdkData = $infoJson.data.sdk_login_data
        $sdk = [System.Web.HttpUtility]::ParseQueryString($sdkData)
        $sdkUid = $sdk["uid"]; $sdkToken = $sdk["token"]; $sdkUsername = $sdk["username"]; $sdkTime = $sdk["time"]
        if (-not $sdkToken) {
            Write-Output "ERR|no_token"
            exit 1
        }
        Write-Output "OK|$sdkUid|$sdkToken|$sdkUsername|$sdkTime"
    }
    else {
        Write-Output "ERR|bad_mode"
    }
} catch {
    Write-Output "ERR|$($_.Exception.Message)"
    exit 1
}
