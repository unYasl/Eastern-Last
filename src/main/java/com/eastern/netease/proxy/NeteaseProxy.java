package com.eastern.netease.proxy;

import com.eastern.Eastern;

import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 网易本地 MITM 代理（Nirvana Interceptor 1:1 移植）。
 * <p>
 * 游戏客户端连接 127.0.0.1:{localPort}，代理转发到网易真实服务器。
 * 拦截加密握手触发 Yggdrasil 认证，替换角色名，注入 FML 地址标记。
 * <p>
 * 使用：
 * 1. NeteaseProxy.create(config)
 * 2. 游戏内多人游戏连接 127.0.0.1:{localPort}
 * 3. proxy.shutdown() 断开
 */
public class NeteaseProxy {

    private final InterceptorConfig config;
    private final ServerSocket serverSocket;
    private final Thread acceptThread;
    private final List<GameConnection> connections = new CopyOnWriteArrayList<>();
    private volatile boolean running = true;

    private NeteaseProxy(InterceptorConfig config, ServerSocket serverSocket) {
        this.config = config;
        this.serverSocket = serverSocket;
        this.acceptThread = new Thread(this::acceptLoop, "Netease-Proxy-" + serverSocket.getLocalPort());
        this.acceptThread.setDaemon(true);
    }

    /**
     * 创建代理（Interceptor.CreateInterceptor 1:1）。
     * localPort<=0 时从 25565 起找一个可用端口。
     */
    public static NeteaseProxy create(InterceptorConfig config) throws Exception {
        int port = config.getLocalPort();
        if (port <= 0) {
            port = findAvailablePort(25565);
        }
        config.setLocalPort(port);

        ServerSocket serverSocket = new ServerSocket(port, 50, java.net.InetAddress.getByName("127.0.0.1"));
        serverSocket.setReuseAddress(true);

        NeteaseProxy proxy = new NeteaseProxy(config, serverSocket);
        proxy.acceptThread.start();
        Eastern.logger.info("[NeteaseProxy] listening on {}:{} -> {}:{}",
                config.getLocalAddress(), port, config.getForwardAddress(), config.getForwardPort());
        return proxy;
    }

    /** 从起始端口找可用端口（NetworkUtil.GetAvailablePort）。 */
    private static int findAvailablePort(int start) {
        for (int port = start; port < start + 200; port++) {
            try (ServerSocket ss = new ServerSocket(port)) {
                return port;
            } catch (Exception ignored) {
            }
        }
        try {
            try (ServerSocket ss = new ServerSocket(0)) {
                return ss.getLocalPort();
            }
        } catch (Exception e) {
            throw new RuntimeException("no available port", e);
        }
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket client = serverSocket.accept();
                client.setTcpNoDelay(true);
                client.setKeepAlive(true);
                GameConnection connection = new GameConnection(this, client);
                connections.add(connection);
                com.eastern.netease.JoinGameFlow.markConnectionActivity();
                connection.prepare();
            } catch (Exception e) {
                if (running) {
                    Eastern.logger.debug("[NeteaseProxy] accept end: {}", e.getMessage());
                }
            }
        }
    }

    void removeConnection(GameConnection connection) {
        connections.remove(connection);
    }

    /** 是否存在活跃的游戏连接（断线延迟清理用）。 */
    public boolean hasActiveConnections() {
        return !connections.isEmpty();
    }

    public InterceptorConfig getConfig() {
        return config;
    }

    public void shutdown() {
        running = false;
        try {
            serverSocket.close();
        } catch (Exception ignored) {
        }
        for (GameConnection connection : connections) {
            connection.shutdown();
        }
        connections.clear();
        Eastern.logger.info("[NeteaseProxy] shutdown ({} -> {}:{})",
                config.getNickName(), config.getForwardAddress(), config.getForwardPort());
    }
}
