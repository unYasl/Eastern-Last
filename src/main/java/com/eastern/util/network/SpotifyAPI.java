package com.eastern.util.network;

import com.eastern.module.impl.hud.notification.NotificationManager;
import com.eastern.module.impl.hud.notification.NotificationType;
import com.eastern.util.IMinecraft;
import net.minecraft.text.Text;
import se.michaelthelin.spotify.SpotifyApi;
import se.michaelthelin.spotify.SpotifyHttpManager;
import se.michaelthelin.spotify.model_objects.credentials.AuthorizationCodeCredentials;
import se.michaelthelin.spotify.model_objects.miscellaneous.CurrentlyPlayingContext;
import se.michaelthelin.spotify.model_objects.specification.Track;
import se.michaelthelin.spotify.requests.authorization.authorization_code.AuthorizationCodeUriRequest;
import se.michaelthelin.spotify.requests.authorization.authorization_code.pkce.AuthorizationCodePKCERequest;

import com.sun.net.httpserver.HttpServer;

import java.awt.Desktop;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * SpotifyAPI —— Nitro utlis/network/SpotifyAPI.java 1:1 移植。
 * <p>
 * PKCE 授权链路（与 Nitro 完全一致）：
 * - build(clientID)：构造 authorizationCodePKCEUri（CODE_CHALLENGE/S256/scope）
 * - startConnection()：打开默认浏览器授权 + localhost:4030 HttpServer 接收回调 code
 * - codeCallback：authorizationCodePKCE(code, CODE_VERIFIER) 换 token →
 *   token 刷新线程（expiresIn-2s 循环）+ 1s 轮询线程（getInformationAboutUsersCurrentPlayback + getTrack）
 * <p>
 * Eastern 适配：
 * - GenericNotification → NotificationManager.post（Nitro 通知语义）
 * - ClientInstance.displayClientMessage → mc.player.sendMessage
 * - AsyncUtil.runAsync → CompletableFuture.runAsync
 * - 刷新/轮询线程设为 daemon（防止游戏退出时 JVM 挂起；Nitro 原线程逻辑不变）
 */
public class SpotifyAPI implements IMinecraft {

    public final static String CODE_CHALLENGE = "w6iZIj99vHGtEx_NVl9u3sthTN646vvkiP8OMCGfPmo";
    private final static String CODE_VERIFIER = "NlJx4kD4opk4HY7zBM6WfUHxX7HoF8A2TUhOIPGA74w";
    private int tokenRefreshInterval = 2;
    public SpotifyApi spotifyApi;
    public AuthorizationCodeUriRequest authCodeUriRequest;
    public Track currentTrack;
    public CurrentlyPlayingContext currentPlayingContext;
    public boolean authenticated;
    private HttpServer callbackServer;

    private final SpotifyCallBack callback = code -> {
        NotificationManager.post(NotificationType.INFO, "Spotify", "Connecting,,,", 1000);
        AuthorizationCodePKCERequest authCodePKCERequest = spotifyApi.authorizationCodePKCE(code, CODE_VERIFIER).build();
        try {
            final AuthorizationCodeCredentials authCredentials = authCodePKCERequest.execute();
            spotifyApi.setAccessToken(authCredentials.getAccessToken());
            spotifyApi.setRefreshToken(authCredentials.getRefreshToken());
            tokenRefreshInterval = authCredentials.getExpiresIn();
            authenticated = true;
            Thread refreshThread = new Thread(() -> {
                while (!Thread.currentThread().isInterrupted()) {
                    try {
                        TimeUnit.SECONDS.sleep(tokenRefreshInterval - 2);
                        final AuthorizationCodeCredentials refreshRequest = spotifyApi.authorizationCodePKCERefresh().build().execute();
                        spotifyApi.setAccessToken(refreshRequest.getAccessToken());
                        spotifyApi.setRefreshToken(refreshRequest.getRefreshToken());
                        tokenRefreshInterval = refreshRequest.getExpiresIn();
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }, "Eastern-Spotify-Refresh");
            refreshThread.setDaemon(true);
            refreshThread.start();

            Thread pollThread = new Thread(() -> {
                while (!Thread.currentThread().isInterrupted()) {
                    try {
                        TimeUnit.SECONDS.sleep(1);
                        final CurrentlyPlayingContext currentlyPlayingContext = spotifyApi.getInformationAboutUsersCurrentPlayback().build().execute();
                        final String currentTrackId = currentlyPlayingContext.getItem().getId();
                        this.currentTrack = spotifyApi.getTrack(currentTrackId).build().execute();
                        this.currentPlayingContext = currentlyPlayingContext;
                    } catch (Exception e) {
                        // Nitro 原版 e.printStackTrace()（未播放/无设备时 204 轮询噪声），静默处理
                    }
                }
            }, "Eastern-Spotify-Poll");
            pollThread.setDaemon(true);
            pollThread.start();
        } catch (Exception e) {
            e.printStackTrace();
        }
    };

    public void startConnection() {
        if (!authenticated) {
            try {
                // Open the authorization window on the default browser
                Desktop.getDesktop().browse(authCodeUriRequest.execute());
                CompletableFuture.runAsync(() -> {
                    try {
                        if (callbackServer != null) {
                            // Close the server if the module was disabled and re-enabled, to prevent already bound exception.
                            callbackServer.stop(0);
                        }
                        displayClientMessage("Spotify - Please allow access to the application.");
                        callbackServer = HttpServer.create(new InetSocketAddress(4030), 0);
                        callbackServer.createContext("/", context -> {
                            callback.codeCallback(context.getRequestURI().getQuery().split("=")[1]);
                            final String messageSuccess = context.getRequestURI().getQuery().contains("code")
                                    ? "Successfully authorized.\nYou can now close this window"
                                    : "Unable to Authorize client, re-toggle the module.";
                            context.sendResponseHeaders(200, messageSuccess.length());
                            OutputStream out = context.getResponseBody();
                            out.write(messageSuccess.getBytes());
                            out.close();
                            callbackServer.stop(0);
                        });
                        callbackServer.start();
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                });
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    public void build(String clientID) {
        spotifyApi = new SpotifyApi.Builder().setClientId(clientID)
                .setRedirectUri(SpotifyHttpManager.makeUri("http://localhost:4030"))
                .build();

        authCodeUriRequest = spotifyApi.authorizationCodePKCEUri(CODE_CHALLENGE)
                .code_challenge_method("S256")
                .scope("user-read-playback-state user-read-playback-position user-modify-playback-state user-read-currently-playing")
                .build();
    }

    public void skipToPreviousTrack() {
        try {
            spotifyApi.skipUsersPlaybackToPreviousTrack().build().execute();
        } catch (Exception e) {
            displayClientMessage("Spotify - " + e.getMessage());
        }
    }

    public void skipTrack() {
        try {
            spotifyApi.skipUsersPlaybackToNextTrack().build().execute();
        } catch (Exception e) {
            displayClientMessage("Spotify - " + e.getMessage());
        }
    }

    public void toggleShuffleState() {
        try {
            spotifyApi.toggleShuffleForUsersPlayback(!currentPlayingContext.getShuffle_state()).build().execute();
        } catch (Exception e) {
            displayClientMessage("Spotify - " + e.getMessage());
        }
    }

    public void pausePlayback() {
        try {
            spotifyApi.pauseUsersPlayback().build().execute();
        } catch (Exception e) {
            displayClientMessage("Spotify - " + e.getMessage());
        }
    }

    public void resumePlayback() {
        try {
            spotifyApi.startResumeUsersPlayback().build().execute();
        } catch (Exception e) {
            displayClientMessage("Spotify - " + e.getMessage());
        }
    }

    public boolean isPlaying() {
        return currentPlayingContext.getIs_playing();
    }

    /** Nitro ClientInstance.displayClientMessage 等价：聊天栏消息 */
    private void displayClientMessage(String message) {
        try {
            if (mc.player != null) {
                mc.player.sendMessage(Text.literal(message), false);
            } else {
                System.out.println(message);
            }
        } catch (Throwable t) {
            System.out.println(message);
        }
    }

    interface SpotifyCallBack {
        void codeCallback(final String code);
    }
}
