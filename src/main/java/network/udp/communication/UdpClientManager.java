package network.udp.communication;

import network.communication.ResponseCache;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class UdpClientManager {
    private static final int MAX_RESPONSES = 10000;
    private static final long RESPONSE_LIFETIME_MILLIS = 60000;

    private final Map<String, InetSocketAddress> clients = new ConcurrentHashMap<>();
    private final ResponseCache responses;

    public UdpClientManager() {
        this(MAX_RESPONSES, RESPONSE_LIFETIME_MILLIS);
    }

    public UdpClientManager(int maxResponses, long responseLifetimeMillis) {
        responses = new ResponseCache(maxResponses, responseLifetimeMillis);
    }

    public boolean addClient(String key, InetSocketAddress client) {
        return clients.putIfAbsent(key, client) == null;
    }

    public InetSocketAddress removeClient(String key) {
        return clients.remove(key);
    }

    public void addResponse(String key, byte[] data) {
        responses.put(key, data);
    }

    public byte[] getResponse(String key) {
        return responses.get(key);
    }

    public int getResponsesCount() {
        return responses.size();
    }
}
