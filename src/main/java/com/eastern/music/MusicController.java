package com.eastern.music;

import io.github.humbleui.skija.Image;

import java.util.Base64;


public final class MusicController {


    public static final String SERVER_URL = "http://154.201.83.36:8848";
    public static volatile int volume = 80;
    public static volatile boolean shuffle = false;
    public static volatile boolean loop = false;
    public enum LoginState { OFF, LOADING, WAIT_SCAN, WAIT_CONFIRM, EXPIRED, LOGGED_IN }
    public static volatile LoginState loginState = LoginState.OFF;
    public static volatile Image qrImage;
    public static volatile String nickname;
    public static volatile String avatarUrl;
    private static volatile String qrKeyValue;
    private static volatile boolean polling;
    public static final MusicLibrary.SearchSession session = new MusicLibrary.SearchSession();
    private static final String DEFAULT_PLAYLIST = "3778674";
    private static boolean defaultLoaded = false;

    static {
        MusicPlayerEngine.INSTANCE.setEndCallback(MusicController::onSongEnd);
    }

    private MusicController() {}
    public static void ensureLoaded() {
        if (defaultLoaded) return;
        defaultLoaded = true;
        if (session.results.isEmpty()) {
            loadPlaylist();
        }
    }

    public static void loadPlaylist() {
        session.keywords = "";
        session.state = MusicLibrary.LoadState.LOADING;
        session.error = null;
        MusicLibrary.playlistTracks(SERVER_URL, DEFAULT_PLAYLIST, 50)
                .whenComplete((songs, err) -> {
                    if (err != null) {
                        session.state = MusicLibrary.LoadState.ERROR;
                        session.error = err.getMessage() == null ? err.getClass().getSimpleName() : err.getMessage();
                        session.results.clear();
                    } else {
                        session.state = MusicLibrary.LoadState.IDLE;
                        session.results = songs;
                        session.currentIndex = -1;
                    }
                });
    }

    public static void applyVolume() {
        MusicPlayerEngine.INSTANCE.setVolume(volume / 100f);
    }

    public static void search(String keywords) {
        session.keywords = keywords;
        session.state = MusicLibrary.LoadState.LOADING;
        session.error = null;
        MusicLibrary.search(SERVER_URL, keywords, 50)
                .whenComplete((songs, err) -> {
                    if (err != null) {
                        session.state = MusicLibrary.LoadState.ERROR;
                        session.error = err.getMessage() == null ? err.getClass().getSimpleName() : err.getMessage();
                        session.results.clear();
                    } else {
                        session.state = MusicLibrary.LoadState.IDLE;
                        session.results = songs;
                        session.currentIndex = -1;
                    }
                });
    }

    public static void playIndex(int index) {
        if (index < 0 || index >= session.results.size()) return;
        session.currentIndex = index;
        playSong(session.results.get(index));
    }

    public static void playSong(MusicLibrary.Song song) {
        applyVolume();
        MusicLibrary.resolveStreamUrl(SERVER_URL, song.id())
                .whenComplete((url, err) -> {
                    if (err != null || url == null) {
                        // 不可播（版权/网络）：通知 + 自动下一首（防死循环：仅当前不是刚跳过的）
                        MusicPlayerEngine.INSTANCE.stop();
                        com.eastern.module.impl.hud.notification.NotificationManager.post(
                                com.eastern.module.impl.hud.notification.NotificationType.WARNING,
                                "Unavailable: " + song.title());
                        if (session.current() == song) {
                            playNext();
                        }
                        return;
                    }
                    MusicPlayerEngine.INSTANCE.play(song.id(), url);
                });
    }

    public static void playNext() {
        MusicLibrary.Song next = session.next(shuffle);
        if (next != null) playSong(next);
    }

    public static void playPrev() {
        MusicLibrary.Song prev = session.prev();
        if (prev != null) playSong(prev);
    }

    public static void togglePause() {
        MusicPlayerEngine.INSTANCE.togglePause();
    }

    private static void onSongEnd(String songId) {
        if (loop) {
            MusicLibrary.Song cur = session.current();
            if (cur != null) playSong(cur);
        } else {
            playNext();
        }
    }

    public static void openLogin() {
        loginState = LoginState.LOADING;
        nickname = null;
        avatarUrl = null;
        qrKeyValue = null;
        disposeQr();

        MusicLibrary.qrKey(SERVER_URL)
                .thenCompose(key -> {
                    qrKeyValue = key;
                    return MusicLibrary.qrImage(SERVER_URL, key);
                })
                .whenComplete((dataUrl, err) -> {
                    if (err != null || dataUrl == null) {
                        if (loginState == LoginState.LOADING) loginState = LoginState.EXPIRED; // 失败可点击重试
                        return;
                    }
                    try {
                        String b64 = dataUrl.contains("base64,")
                                ? dataUrl.substring(dataUrl.indexOf("base64,") + 7) : dataUrl;
                        qrImage = Image.makeFromEncoded(Base64.getDecoder().decode(b64));
                    } catch (Throwable ignored) {
                    }
                    if (loginState == LoginState.LOADING) loginState = LoginState.WAIT_SCAN;
                    startPolling();
                });
    }

    public static void closeLogin() {
        loginState = LoginState.OFF;
        qrKeyValue = null;
        disposeQr();
    }

    public static void logout() {
        MusicLibrary.logout(SERVER_URL);
        nickname = null;
        avatarUrl = null;
        loginState = LoginState.OFF;
    }

    private static void disposeQr() {
        Image old = qrImage;
        qrImage = null;
        if (old != null) {
            try { old.close(); } catch (Throwable ignored) {}
        }
    }

    private static void startPolling() {
        if (polling) return;
        polling = true;
        Thread t = new Thread(() -> {
            try {
                while (polling && qrKeyValue != null) {
                    Thread.sleep(2500);
                    String key = qrKeyValue;
                    if (key == null) break;
                    MusicLibrary.QrCheck check = MusicLibrary.qrCheck(SERVER_URL, key)
                            .exceptionally(e -> null).join();
                    if (check == null) continue;   // 网络抖动不终止轮询
                    switch (check.code()) {
                        case 800 -> {   // 过期
                            loginState = LoginState.EXPIRED;
                            return;
                        }
                        case 801 -> loginState = LoginState.WAIT_SCAN;
                        case 802 -> loginState = LoginState.WAIT_CONFIRM;
                        case 803 -> {   // 成功：合并 VIP 凭证 + 拉取昵称头像
                            MusicLibrary.mergeCookie(check.cookie());
                            MusicLibrary.loginStatus(SERVER_URL).thenAccept(u -> {
                                if (u != null) {
                                    nickname = u.nickname();
                                    avatarUrl = u.avatarUrl();
                                }
                                loginState = LoginState.LOGGED_IN;
                                disposeQr();
                            });
                            return;
                        }
                        default -> {}
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                polling = false;
            }
        }, "Eastern-MusicQR");
        t.setDaemon(true);
        t.start();
    }
}
