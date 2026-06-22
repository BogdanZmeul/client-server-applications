package network.communication;

import java.util.LinkedHashMap;
import java.util.Map;

public class ResponseCache {
    private final Map<String, CachedResponse> responses;
    private final int maxSize;
    private final long lifetimeMillis;

    public ResponseCache(int maxSize, long lifetimeMillis) {
        if (maxSize < 1) {
            throw new IllegalArgumentException("Cache size cannot be less than 1");
        }
        if (lifetimeMillis < 1) {
            throw new IllegalArgumentException("Cache lifetime cannot be less than 1");
        }

        this.maxSize = maxSize;
        this.lifetimeMillis = lifetimeMillis;
        this.responses = new LinkedHashMap<>() {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, CachedResponse> eldest) {
                return size() > ResponseCache.this.maxSize;
            }
        };
    }

    public synchronized void put(String key, byte[] data) {
        responses.put(key, new CachedResponse(data, System.currentTimeMillis()));
    }

    public synchronized byte[] get(String key) {
        CachedResponse response = responses.get(key);
        if (response == null) {
            return null;
        }

        if (isExpired(response)) {
            responses.remove(key);
            return null;
        }

        return response.data;
    }

    public synchronized int size() {
        return responses.size();
    }

    private boolean isExpired(CachedResponse response) {
        return System.currentTimeMillis() - response.createdAt >= lifetimeMillis;
    }

    private static class CachedResponse {
        private final byte[] data;
        private final long createdAt;

        private CachedResponse(byte[] data, long createdAt) {
            this.data = data;
            this.createdAt = createdAt;
        }
    }
}
