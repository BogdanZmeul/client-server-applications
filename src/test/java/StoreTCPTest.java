import cipher.Decoder;
import cipher.Encoder;
import data.Message;
import data.Package;
import db.model.Product;
import db.model.ProductGroup;
import db.service.SqliteProductService;
import network.tcp.client.StoreClientTCP;
import network.tcp.server.StoreServerTCP;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import service.StoreService;
import utils.MessageType;

import javax.crypto.spec.SecretKeySpec;
import java.net.InetAddress;
import java.nio.file.Path;
import java.security.Key;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class StoreTCPTest {
    private static final int PORT = StoreServerTCP.PORT;

    @TempDir
    Path tempDir;

    @Test
    void shouldSendMessageToServerAndReceiveResponse() throws Exception {
        Key secretKey = createKey();
        SqliteProductService productDb = createProductDb();
        StoreService productService = new StoreService(productDb);
        int productId = productService.createProduct(new Product("apple", 0, 0));
        StoreServerTCP server = new StoreServerTCP(PORT, secretKey, productService,
                1, 1, 1, 1, 1);
        StoreClientTCP client = null;

        try {
            server.start();
            client = createClient(secretKey);
            client.start();

            client.sendPackage(createPackage(1, MessageType.ADD_PRODUCT, productId + ";7"));
            client.sendPackage(createPackage(2, MessageType.GET_PRODUCT_COUNT, String.valueOf(productId)));

            Package firstResponse = client.receiveResponse(3000);
            Package secondResponse = client.receiveResponse(3000);

            assertNotNull(firstResponse);
            assertNotNull(secondResponse);
            assertEquals("Ok", firstResponse.getMessage().getMessage());
            assertEquals("Ok:7", secondResponse.getMessage().getMessage());
        } finally {
            if (client != null) {
                client.stop();
                client.awaitStop();
            }
            server.stop();
            server.awaitStop();
            productDb.close();
        }
    }

    @Test
    void shouldProcessMainCommandsOverTcp() throws Exception {
        Key secretKey = createKey();
        SqliteProductService productDb = createProductDb();
        StoreService productService = new StoreService(productDb);
        int productId = productService.createProduct(new Product("apple", 0, 0));
        int groupId = productService.createGroup(new ProductGroup("fruits"));
        StoreServerTCP server = new StoreServerTCP(PORT, secretKey, productService,
                2, 2, 2, 2, 2);
        StoreClientTCP client = null;

        try {
            server.start();
            client = createClient(secretKey);
            client.start();

            client.sendPackage(createPackage(1, MessageType.ADD_PRODUCT_TO_GROUP, groupId + ";" + productId));
            client.sendPackage(createPackage(2, MessageType.ADD_PRODUCT, productId + ";10"));
            client.sendPackage(createPackage(3, MessageType.TAKE_PRODUCT, productId + ";4"));
            client.sendPackage(createPackage(4, MessageType.SET_PRICE, productId + ";12.5"));
            client.sendPackage(createPackage(5, MessageType.GET_PRODUCT_COUNT, String.valueOf(productId)));

            assertEquals("Ok", client.receiveResponse(3000).getMessage().getMessage());
            assertEquals("Ok", client.receiveResponse(3000).getMessage().getMessage());
            assertEquals("Ok", client.receiveResponse(3000).getMessage().getMessage());
            assertEquals("Ok", client.receiveResponse(3000).getMessage().getMessage());
            assertEquals("Ok:6", client.receiveResponse(3000).getMessage().getMessage());

            assertTrue(productService.isProductInGroup(groupId, productId));
            assertEquals(6, productService.getProductQuantity(productId));
            assertEquals(12.5, productService.getProductPrice(productId));
        } finally {
            if (client != null) {
                client.stop();
                client.awaitStop();
            }
            server.stop();
            server.awaitStop();
            productDb.close();
        }
    }

    @Test
    void shouldReturnErrorResponseOverTcp() throws Exception {
        Key secretKey = createKey();
        SqliteProductService productDb = createProductDb();
        StoreService productService = new StoreService(productDb);
        StoreServerTCP server = new StoreServerTCP(PORT, secretKey, productService,
                1, 1, 1, 1, 1);
        StoreClientTCP client = null;

        try {
            server.start();
            client = createClient(secretKey);
            client.start();

            client.sendPackage(createPackage(1, MessageType.TAKE_PRODUCT, "1;3"));

            Package response = client.receiveResponse(3000);

            assertNotNull(response);
            assertEquals("Error:Product not found or not enough quantity", response.getMessage().getMessage());
        } finally {
            if (client != null) {
                client.stop();
                client.awaitStop();
            }
            server.stop();
            server.awaitStop();
            productDb.close();
        }
    }

    @Test
    void shouldProcessMessagesFromManyTcpClients() throws Exception {
        Key secretKey = createKey();
        SqliteProductService productDb = createProductDb();
        StoreService productService = new StoreService(productDb);
        int productId = productService.createProduct(new Product("apple", 0, 0));
        StoreServerTCP server = new StoreServerTCP(PORT, secretKey, productService,
                2, 2, 4, 3, 5);
        StoreClientTCP[] clients = new StoreClientTCP[20];
        int messagesCount = 10;
        AtomicLong packetId = new AtomicLong(1);

        try {
            server.start();

            for (int i = 0; i < clients.length; i++) {
                clients[i] = createClient(secretKey);
                clients[i].start();
            }

            for (StoreClientTCP client : clients) {
                for (int i = 0; i < messagesCount; i++) {
                    client.sendPackage(createPackage(packetId.getAndIncrement(),
                            MessageType.ADD_PRODUCT, productId + ";1"));
                }
            }

            for (StoreClientTCP client : clients) {
                for (int i = 0; i < messagesCount; i++) {
                    Package response = client.receiveResponse(5000);

                    assertNotNull(response);
                    assertEquals("Ok", response.getMessage().getMessage());
                }
            }

            assertEquals(clients.length * messagesCount, productService.getProductQuantity(productId));
        } finally {
            for (StoreClientTCP client : clients) {
                if (client != null) {
                    client.stop();
                    client.awaitStop();
                }
            }
            server.stop();
            server.awaitStop();
            productDb.close();
        }
    }

    @Test
    void shouldWaitAndSendPackageWhenServerStartsLater() throws Exception {
        Key secretKey = createKey();
        SqliteProductService productDb = createProductDb();
        StoreService productService = new StoreService(productDb);
        int productId = productService.createProduct(new Product("apple", 0, 0));
        StoreClientTCP client = createClient(secretKey);
        StoreServerTCP server = new StoreServerTCP(PORT, secretKey, productService,
                1, 1, 1, 1, 1);

        try {
            client.start();
            client.sendPackage(createPackage(1, MessageType.ADD_PRODUCT, productId + ";3"));

            Thread.sleep(2000);

            assertFalse(client.getIsConnected());
            assertEquals(1, client.getPackagesToSendCount());

            server.start();

            Package response = client.receiveResponse(5000);

            assertNotNull(response);
            assertEquals("Ok", response.getMessage().getMessage());
            assertEquals(3, productService.getProductQuantity(productId));
        } finally {
            client.stop();
            client.awaitStop();
            server.stop();
            server.awaitStop();
            productDb.close();
        }
    }

    private SqliteProductService createProductDb() {
        return new SqliteProductService(tempDir.resolve("tcp-test.db").toString());
    }

    private Key createKey() {
        byte[] keyBytes = "very_strong_key1".getBytes();
        return new SecretKeySpec(keyBytes, "AES");
    }

    private StoreClientTCP createClient(Key secretKey) throws Exception {
        return new StoreClientTCP(InetAddress.getByName("localhost"), StoreTCPTest.PORT,
                new Encoder(secretKey), new Decoder(secretKey));
    }

    private Package createPackage(long packetId, int type, String text) {
        return new Package((byte) 1, packetId, new Message(type, 1, text));
    }
}
