package network.tcp.communication;

import java.net.Socket;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class TcpClientManager {
    private final Map<String, Socket> sockets = new ConcurrentHashMap<>();

    public boolean addClient(String key, Socket socket) {
        return sockets.putIfAbsent(key, socket) == null;
    }

    public Socket removeClient(String key) {
        return sockets.remove(key);
    }
}
