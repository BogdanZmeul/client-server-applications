import cipher.Decoder;
import cipher.Encoder;
import db.service.SqliteProductService;
import network.Server;
import network.communication.receiver.FakeNetworkReceiver;
import network.communication.sender.FakeNetworkSender;
import network.http.StoreServerHTTP;
import network.processor.Processor;
import service.StoreService;

import javax.crypto.spec.SecretKeySpec;
import java.security.Key;

public class Main {
    public static void main(String[] args) throws Exception {
        byte[] keyBytes = "very_strong_key1".getBytes();
        Key secretKey = new SecretKeySpec(keyBytes, "AES");

        Encoder encoder = new Encoder(secretKey);
        Decoder decoder = new Decoder(secretKey);
        FakeNetworkReceiver receiver = new FakeNetworkReceiver(encoder, 5);
        FakeNetworkSender sender = new FakeNetworkSender();

        try (SqliteProductService productService = new SqliteProductService("store.db")) {
            StoreService storeService = new StoreService(productService);
            Processor processor = new Processor(storeService);
            Server server = new Server(receiver, decoder, processor, encoder, sender,
                    2, 2, 2, 2, 2);
            StoreServerHTTP httpServer = new StoreServerHTTP(
                    StoreServerHTTP.PORT, storeService, productService);

            try {
                System.out.println("Server started");
                server.start();
                httpServer.start();

                server.awaitStop();

                System.out.println("HTTP server works on port " + StoreServerHTTP.PORT);
                System.out.println("Press Enter to stop the server");
                System.in.read();
            } finally {
                httpServer.stop();
                System.out.println("Server finished");
            }
        }
    }
}
