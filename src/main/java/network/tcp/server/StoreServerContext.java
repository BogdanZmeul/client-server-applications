package network.tcp.server;

import db.service.ProductService;
import network.tcp.communication.TcpClientManager;
import network.tcp.communication.TcpReceiverAdapter;
import network.tcp.communication.TcpSenderAdapter;

import java.net.Socket;
import java.security.Key;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

public class StoreServerContext {
    private final Key secretKey;
    private final ProductService productService;
    private final int receiversCount;
    private final int decriptorsCount;
    private final int processorsCount;
    private final int encriptorsCount;
    private final int sendersCount;
    private final TcpClientManager clientManager = new TcpClientManager();
    private final TcpSenderAdapter senderAdapter = new TcpSenderAdapter(clientManager);
    private final TcpReceiverAdapter receiverAdapter = new TcpReceiverAdapter(clientManager, senderAdapter);
    private final BlockingQueue<Socket> clientSockets = new LinkedBlockingQueue<>();
    private final BlockingQueue<Thread> clientThreads = new LinkedBlockingQueue<>();

    public StoreServerContext(Key secretKey, ProductService productService,
                              int receiversCount, int decriptorsCount, int processorsCount,
                              int encriptorsCount, int sendersCount) {
        this.secretKey = secretKey;
        this.productService = productService;
        this.receiversCount = receiversCount;
        this.decriptorsCount = decriptorsCount;
        this.processorsCount = processorsCount;
        this.encriptorsCount = encriptorsCount;
        this.sendersCount = sendersCount;
    }

    public Key getSecretKey() {
        return secretKey;
    }

    public ProductService getProductService() {
        return productService;
    }

    public int getReceiversCount() {
        return receiversCount;
    }

    public int getDecriptorsCount() {
        return decriptorsCount;
    }

    public int getProcessorsCount() {
        return processorsCount;
    }

    public int getEncriptorsCount() {
        return encriptorsCount;
    }

    public int getSendersCount() {
        return sendersCount;
    }

    public TcpReceiverAdapter getReceiverAdapter() {
        return receiverAdapter;
    }

    public TcpSenderAdapter getSenderAdapter() {
        return senderAdapter;
    }

    public BlockingQueue<Socket> getClientSockets() {
        return clientSockets;
    }

    public BlockingQueue<Thread> getClientThreads() {
        return clientThreads;
    }
}
