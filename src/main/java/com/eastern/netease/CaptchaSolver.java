package com.eastern.netease;

/**
 * 4399 验证码获取（委托 PowerShellLogin——必须先 GET loginFrame.do 拿会话 cookie，
 * 否则 login.do 提交会被 202 风控拦截；验证码图与会话 cookie 必须同一 PS 状态目录）。
 * <p>
 * 流程（PS 脚本内完成）：
 * 1. 生成 captchaId
 * 2. GET loginFrame.do（拿 USESSIONID/phlogact 初始 cookie【风控关键】）
 * 3. GET captcha.do?captchaId=xxx（注册 session + 返回图片）
 * 4. UI 展示图片，用户手动输入，带码提交登录
 */
public final class CaptchaSolver {

    private CaptchaSolver() {
    }

    /** 拉取一张新验证码（下载图片即注册 session）。失败返回 null。 */
    public static PowerShellLogin.Captcha fetch() {
        try {
            return PowerShellLogin.fetchCaptcha().join();
        } catch (Exception e) {
            return null;
        }
    }
}
