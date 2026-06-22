import network.udp.communication.UdpClientManager;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;

import static org.junit.jupiter.api.Assertions.*;

class UdpClientManagerTest {
    @Test
    void shouldSaveAndRemoveClientAddress() {
        UdpClientManager manager = new UdpClientManager();
        InetSocketAddress client = new InetSocketAddress("localhost", 9001);

        assertTrue(manager.addClient("1:10", client));
        assertFalse(manager.addClient("1:10", new InetSocketAddress("localhost", 9002)));
        assertEquals(client, manager.removeClient("1:10"));
        assertNull(manager.removeClient("1:10"));
    }

    @Test
    void shouldSaveResponseByPacketKey() {
        UdpClientManager manager = new UdpClientManager();
        byte[] response = new byte[] {1, 2, 3};

        manager.addResponse("1:10", response);

        assertArrayEquals(response, manager.getResponse("1:10"));
        assertNull(manager.getResponse("1:11"));
    }

    @Test
    void shouldRemoveExpiredResponses() throws Exception {
        UdpClientManager manager = new UdpClientManager(10, 20);

        manager.addResponse("1:10", new byte[] {1});
        Thread.sleep(30);

        assertNull(manager.getResponse("1:10"));
        assertEquals(0, manager.getResponsesCount());
    }

    @Test
    void shouldLimitResponsesCount() {
        UdpClientManager manager = new UdpClientManager(2, 60_000);

        manager.addResponse("1:10", new byte[] {1});
        manager.addResponse("1:11", new byte[] {2});
        manager.addResponse("1:12", new byte[] {3});

        assertEquals(2, manager.getResponsesCount());
        assertNull(manager.getResponse("1:10"));
        assertArrayEquals(new byte[] {3}, manager.getResponse("1:12"));
    }
}
