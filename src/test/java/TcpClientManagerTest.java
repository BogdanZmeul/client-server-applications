import network.tcp.communication.TcpClientManager;
import org.junit.jupiter.api.Test;

import java.net.Socket;

import static org.junit.jupiter.api.Assertions.*;

class TcpClientManagerTest {
    @Test
    void shouldSaveAndRemoveClientSocket() {
        TcpClientManager manager = new TcpClientManager();
        Socket socket = new Socket();

        assertTrue(manager.addClient("1:10", socket));
        assertFalse(manager.addClient("1:10", new Socket()));
        assertSame(socket, manager.removeClient("1:10"));
        assertNull(manager.removeClient("1:10"));
    }

    @Test
    void shouldSaveDifferentClientSockets() {
        TcpClientManager manager = new TcpClientManager();
        Socket firstSocket = new Socket();
        Socket secondSocket = new Socket();

        assertTrue(manager.addClient("1:10", firstSocket));
        assertTrue(manager.addClient("1:11", secondSocket));

        assertSame(firstSocket, manager.removeClient("1:10"));
        assertSame(secondSocket, manager.removeClient("1:11"));
    }

    @Test
    void shouldReturnNullForUnknownClient() {
        TcpClientManager manager = new TcpClientManager();

        assertNull(manager.removeClient("1:10"));
    }

    @Test
    void shouldAddSameClientAgainAfterRemove() {
        TcpClientManager manager = new TcpClientManager();
        Socket firstSocket = new Socket();
        Socket secondSocket = new Socket();

        assertTrue(manager.addClient("1:10", firstSocket));
        assertSame(firstSocket, manager.removeClient("1:10"));

        assertTrue(manager.addClient("1:10", secondSocket));
        assertSame(secondSocket, manager.removeClient("1:10"));
    }

}
