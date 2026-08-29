package com.eastern.netease.proxy;

import com.eastern.Eastern;

import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;


// 本地监听 127.0.0.1 的代理服务器，把客户端流量转发到网易服务器，每条连接一个 GameConnection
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
