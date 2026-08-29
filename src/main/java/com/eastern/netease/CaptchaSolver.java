package com.eastern.netease;


// 验证码获取的薄壳，出错返回 null，由调用方兜底
public final class CaptchaSolver {

    private CaptchaSolver() {
    }


    public static PowerShellLogin.Captcha fetch() {
        try {
            return PowerShellLogin.fetchCaptcha().join();
        } catch (Exception e) {
            return null;
        }
    }
}
