import cipher.Decoder;
import cipher.Encoder;
import data.Message;
import data.Package;
import db.model.Product;
import db.model.ProductGroup;
import db.service.SqliteProductService;
import network.udp.client.StoreClientUDP;
import network.udp.server.StoreServerUDP;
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

class StoreUDPTest {
    private static final int PORT = StoreServerUDP.PORT;

    @TempDir
    Path tempDir;

    @Test
    void shouldSendMessageToUdpServerAndReceiveResponse() throws Exception {
        Key secretKey = createKey();
        SqliteProductService productDb = createProductDb();
        StoreService productService = new StoreService(productDb);
        int productId = productService.createProduct(new Product("apple", 0, 0));
        StoreServerUDP server = new StoreServerUDP(PORT, secretKey, productService);
        StoreClientUDP client = null;

        try {
            server.start();
            client = createClient(secretKey);

            Package response = client.sendPackage(createPackage(1, MessageType.ADD_PRODUCT, productId + ";7"));
            Package countResponse = client.sendPackage(createPackage(2, MessageType.GET_PRODUCT_COUNT, String.valueOf(productId)));

            assertEquals("Ok", response.getMessage().getMessage());
            assertEquals("Ok:7", countResponse.getMessage().getMessage());
            assertEquals(7, productService.getProductQuantity(productId));
        } finally {
            if (client != null) {
                client.close();
            }
            server.stop();
            server.awaitStop();
            productDb.close();
        }
    }

    @Test
    void shouldProcessMainCommandsOverUdp() throws Exception {
        Key secretKey = createKey();
        SqliteProductService productDb = createProductDb();
        StoreService productService = new StoreService(productDb);
        int productId = productService.createProduct(new Product("apple", 0, 0));
        int groupId = productService.createGroup(new ProductGroup("fruits"));
        StoreServerUDP server = new StoreServerUDP(PORT, secretKey, productService);
        StoreClientUDP client = null;

        try {
            server.start();
            client = createClient(secretKey);

            Package productToGroupResponse = client.sendPackage(createPackage(1,
                    MessageType.ADD_PRODUCT_TO_GROUP, groupId + ";" + productId));
            Package addResponse = client.sendPackage(createPackage(2, MessageType.ADD_PRODUCT, productId + ";10"));
            Package takeResponse = client.sendPackage(createPackage(3, MessageType.TAKE_PRODUCT, productId + ";4"));
            Package priceResponse = client.sendPackage(createPackage(4, MessageType.SET_PRICE, productId + ";12.5"));
            Package countResponse = client.sendPackage(createPackage(5, MessageType.GET_PRODUCT_COUNT, String.valueOf(productId)));

            assertEquals("Ok", productToGroupResponse.getMessage().getMessage());
            assertEquals("Ok", addResponse.getMessage().getMessage());
            assertEquals("Ok", takeResponse.getMessage().getMessage());
            assertEquals("Ok", priceResponse.getMessage().getMessage());
            assertEquals("Ok:6", countResponse.getMessage().getMessage());

            assertTrue(productService.isProductInGroup(groupId, productId));
            assertEquals(6, productService.getProductQuantity(productId));
            assertEquals(12.5, productService.getProductPrice(productId));
        } finally {
            if (client != null) {
                client.close();
            }
            server.stop();
            server.awaitStop();
            productDb.close();
        }
    }

    @Test
    void shouldReturnErrorResponseOverUdp() throws Exception {
        Key secretKey = createKey();
        SqliteProductService productDb = createProductDb();
        StoreService productService = new StoreService(productDb);
        StoreServerUDP server = new StoreServerUDP(PORT, secretKey, productService);
        StoreClientUDP client = null;

        try {
            server.start();
            client = createClient(secretKey);

            Package response = client.sendPackage(createPackage(1, MessageType.TAKE_PRODUCT, "1;3"));

            assertEquals("Error:Product not found or not enough quantity", response.getMessage().getMessage());
        } finally {
            if (client != null) {
                client.close();
            }
            server.stop();
            server.awaitStop();
            productDb.close();
        }
    }

    @Test
    void shouldProcessMessagesFromManyUdpClients() throws Exception {
        Key secretKey = createKey();
        SqliteProductService productDb = createProductDb();
        StoreService productService = new StoreService(productDb);
        int productId = productService.createProduct(new Product("apple", 0, 0));
        StoreServerUDP server = new StoreServerUDP(PORT, secretKey, productService);
        int clientsCount = 20;
        int messagesCount = 5;
        Thread[] threads = new Thread[clientsCount];
        Exception[] errors = new Exception[clientsCount];
        AtomicLong packetId = new AtomicLong(1);

        try {
            server.start();

            for (int i = 0; i < clientsCount; i++) {
                int index = i;
                threads[i] = new Thread(() -> {
                    StoreClientUDP client = null;
                    try {
                        client = createClient(secretKey);
                        for (int j = 0; j < messagesCount; j++) {
                            Package response = client.sendPackage(createPackage(packetId.getAndIncrement(),
                                    MessageType.ADD_PRODUCT, productId + ";1"));

                            assertEquals("Ok", response.getMessage().getMessage());
                        }
                    } catch (Exception e) {
                        errors[index] = e;
                    } finally {
                        if (client != null) {
                            client.close();
                        }
                    }
                });

                threads[i].start();
            }

            for (Thread thread : threads) {
                thread.join();
            }

            for (Exception error : errors) {
                assertNull(error);
            }

            assertEquals(clientsCount * messagesCount, productService.getProductQuantity(productId));
        } finally {
            server.stop();
            server.awaitStop();
            productDb.close();
        }
    }

    @Test
    void shouldNotProcessSameUdpPackageTwice() throws Exception {
        Key secretKey = createKey();
        SqliteProductService productDb = createProductDb();
        StoreService productService = new StoreService(productDb);
        int productId = productService.createProduct(new Product("apple", 0, 0));
        StoreServerUDP server = new StoreServerUDP(PORT, secretKey, productService);
        StoreClientUDP client = null;

        try {
            server.start();
            client = createClient(secretKey);

            Package pack = createPackage(1, MessageType.ADD_PRODUCT, productId + ";5");
            Package firstResponse = client.sendPackage(pack);
            Package secondResponse = client.sendPackage(pack);

            assertEquals("Ok", firstResponse.getMessage().getMessage());
            assertEquals("Ok", secondResponse.getMessage().getMessage());
            assertEquals(5, productService.getProductQuantity(productId));
        } finally {
            if (client != null) {
                client.close();
            }
            server.stop();
            server.awaitStop();
            productDb.close();
        }
    }

    @Test
    void shouldRepeatUdpRequestWhenServerStartsLater() throws Exception {
        Key secretKey = createKey();
        SqliteProductService productDb = createProductDb();
        StoreService productService = new StoreService(productDb);
        int productId = productService.createProduct(new Product("apple", 0, 0));
        StoreClientUDP client = createClient(secretKey);
        StoreServerUDP server = new StoreServerUDP(PORT, secretKey, productService);
        Package[] response = new Package[1];
        Exception[] error = new Exception[1];

        Thread clientThread = new Thread(() -> {
            try {
                response[0] = client.sendPackage(createPackage(1, MessageType.ADD_PRODUCT, productId + ";4"));
            } catch (Exception e) {
                error[0] = e;
            }
        });

        try {
            clientThread.start();
            Thread.sleep(1500);

            server.start();

            clientThread.join(7000);

            assertFalse(clientThread.isAlive());
            assertNull(error[0]);
            assertNotNull(response[0]);
            assertEquals("Ok", response[0].getMessage().getMessage());
            assertEquals(4, productService.getProductQuantity(productId));
        } finally {
            client.close();
            server.stop();
            server.awaitStop();
            productDb.close();
        }
    }

    private SqliteProductService createProductDb() {
        return new SqliteProductService(tempDir.resolve("udp-test.db").toString());
    }

    private Key createKey() {
        byte[] keyBytes = "very_strong_key1".getBytes();
        return new SecretKeySpec(keyBytes, "AES");
    }

    private StoreClientUDP createClient(Key secretKey) throws Exception {
        return new StoreClientUDP(InetAddress.getByName("localhost"), PORT,
                new Encoder(secretKey), new Decoder(secretKey));
    }

    private Package createPackage(long packetId, int type, String text) {
        return new Package((byte) 1, packetId, new Message(type, 1, text));
    }
}
