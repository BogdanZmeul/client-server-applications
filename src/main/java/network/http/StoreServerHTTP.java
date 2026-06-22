package network.http;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import db.DatabaseException;
import db.model.Filter;
import db.model.Product;
import db.model.ProductGroup;
import db.model.User;
import db.service.ProductService;
import db.service.UserDatabase;
import network.http.auth.BearerAuthenticator;
import network.http.auth.JwtTokenService;
import network.http.auth.UserService;
import network.http.dto.CredentialsDto;
import network.http.dto.ErrorResponse;
import network.http.dto.GroupDto;
import network.http.dto.IdResponse;
import network.http.dto.PriceDto;
import network.http.dto.ProductDto;
import network.http.dto.QuantityDto;
import network.http.dto.TokenResponse;
import service.StoreException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class StoreServerHTTP {
    public static final int PORT = 9002;

    private final HttpServer server;
    private final ExecutorService executor;
    private final ProductService productService;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final JwtTokenService tokenService;
    private final UserService userService;

    public StoreServerHTTP(int port, ProductService productService, UserDatabase userDatabase) throws IOException {
        this.productService = productService;
        this.userService = new UserService(userDatabase);
        this.tokenService = new JwtTokenService();
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.executor = Executors.newFixedThreadPool(8);

        server.setExecutor(executor);
        server.createContext("/login", this::handleLogin);

        BearerAuthenticator authenticator = new BearerAuthenticator(tokenService);
        HttpContext products = server.createContext("/products", this::handleProducts);
        products.setAuthenticator(authenticator);

        HttpContext groups = server.createContext("/groups", this::handleGroups);
        groups.setAuthenticator(authenticator);
    }

    public void start() {
        server.start();
        System.out.println("HTTP server started");
    }

    public void stop() {
        server.stop(0);
        executor.shutdownNow();
        System.out.println("HTTP server stopped");
    }

    private void handleLogin(HttpExchange exchange) throws IOException {
        try {
            if (!isMethod(exchange, "POST")) {
                sendError(exchange, 405, "Method not allowed");
                return;
            }

            CredentialsDto credentials = read(exchange, CredentialsDto.class);
            Optional<User> user = userService.login(credentials.getEmail(), credentials.getPassword());
            if (user.isEmpty()) {
                sendError(exchange, 401, "Wrong email or password");
                return;
            }

            String token = tokenService.createToken(user.get());
            sendJson(exchange, 200, new TokenResponse(token));
        } catch (JsonProcessingException e) {
            sendError(exchange, 400, "Bad login request");
        } catch (Exception e) {
            sendError(exchange, 500, "Internal server error");
        }
    }

    private void handleProducts(HttpExchange exchange) throws IOException {
        try {
            String[] path = getPath(exchange);
            String method = exchange.getRequestMethod();

            if (path.length == 1) {
                if (method.equals("GET")) {
                    sendJson(exchange, 200, productService.getAllProducts());
                    return;
                }

                if (method.equals("PUT")) {
                    ProductDto dto = read(exchange, ProductDto.class);
                    int id = productService.createProduct(new Product(dto.getName(), dto.getCount(), dto.getPrice()));
                    sendCreated(exchange, "/products/" + id, new IdResponse(id));
                    return;
                }

                sendError(exchange, 405, "Method not allowed");
                return;
            }

            if (path.length == 2 && path[1].equals("search")) {
                if (method.equals("POST")) {
                    sendJson(exchange, 200, productService.searchProducts(read(exchange, Filter.class)));
                    return;
                }

                sendError(exchange, 405, "Method not allowed");
                return;
            }

            if (path.length >= 2) {
                handleProductById(exchange, path, method);
                return;
            }

            sendError(exchange, 404, "Not found");
        } catch (NumberFormatException e) {
            sendError(exchange, 400, "Wrong id");
        } catch (JsonProcessingException e) {
            sendError(exchange, 400, "Bad product request");
        } catch (StoreException e) {
            sendError(exchange, getStoreErrorStatus(e), e.getMessage());
        } catch (DatabaseException e) {
            sendDatabaseError(exchange, e);
        } catch (Exception e) {
            sendError(exchange, 500, "Internal server error");
        }
    }

    private void handleProductById(HttpExchange exchange, String[] path, String method) throws IOException {
        int productId = Integer.parseInt(path[1]);

        if (path.length == 2) {
            if (method.equals("GET")) {
                Optional<Product> product = productService.getProduct(productId);
                if (product.isEmpty()) {
                    sendError(exchange, 404, "Product not found");
                    return;
                }

                sendJson(exchange, 200, product.get());
                return;
            }

            if (method.equals("POST")) {
                ProductDto dto = read(exchange, ProductDto.class);
                productService.updateProduct(new Product(productId, dto.getName(), dto.getCount(), dto.getPrice()));
                sendNoContent(exchange);
                return;
            }

            if (method.equals("DELETE")) {
                productService.deleteProduct(productId);
                sendNoContent(exchange);
                return;
            }

            sendError(exchange, 405, "Method not allowed");
            return;
        }

        if (path.length == 3) {
            if (path[2].equals("count")) {
                if (method.equals("GET")) {
                    sendJson(exchange, 200, Map.of("count", productService.getProductQuantity(productId)));
                    return;
                }

                sendError(exchange, 405, "Method not allowed");
                return;
            }

            if (path[2].equals("add")) {
                if (method.equals("POST")) {
                    productService.addProductQuantity(productId, read(exchange, QuantityDto.class).getCount());
                    sendNoContent(exchange);
                    return;
                }

                sendError(exchange, 405, "Method not allowed");
                return;
            }

            if (path[2].equals("take")) {
                if (method.equals("POST")) {
                    productService.takeProductQuantity(productId, read(exchange, QuantityDto.class).getCount());
                    sendNoContent(exchange);
                    return;
                }

                sendError(exchange, 405, "Method not allowed");
                return;
            }

            if (path[2].equals("price")) {
                if (method.equals("GET")) {
                    sendJson(exchange, 200, Map.of("price", productService.getProductPrice(productId)));
                    return;
                }

                if (method.equals("PUT")) {
                    productService.setProductPrice(productId, read(exchange, PriceDto.class).getPrice());
                    sendNoContent(exchange);
                    return;
                }

                sendError(exchange, 405, "Method not allowed");
                return;
            }
        }

        sendError(exchange, 404, "Not found");
    }

    private void handleGroups(HttpExchange exchange) throws IOException {
        try {
            String[] path = getPath(exchange);
            String method = exchange.getRequestMethod();

            if (path.length == 1) {
                if (method.equals("GET")) {
                    sendJson(exchange, 200, productService.getAllGroups());
                    return;
                }

                if (method.equals("POST")) {
                    GroupDto dto = read(exchange, GroupDto.class);
                    int id = productService.createGroup(new ProductGroup(dto.getName()));
                    sendCreated(exchange, "/groups/" + id, new IdResponse(id));
                    return;
                }

                sendError(exchange, 405, "Method not allowed");
                return;
            }

            if (path.length >= 2) {
                handleGroupById(exchange, path, method);
                return;
            }

            sendError(exchange, 404, "Not found");
        } catch (NumberFormatException e) {
            sendError(exchange, 400, "Wrong id");
        } catch (JsonProcessingException e) {
            sendError(exchange, 400, "Bad group request");
        } catch (StoreException e) {
            sendError(exchange, getStoreErrorStatus(e), e.getMessage());
        } catch (DatabaseException e) {
            sendDatabaseError(exchange, e);
        } catch (Exception e) {
            sendError(exchange, 500, "Internal server error");
        }
    }

    private void handleGroupById(HttpExchange exchange, String[] path, String method) throws IOException {
        int groupId = Integer.parseInt(path[1]);

        if (path.length == 2) {
            if (method.equals("GET")) {
                Optional<ProductGroup> group = productService.getGroup(groupId);
                if (group.isEmpty()) {
                    sendError(exchange, 404, "Group not found");
                    return;
                }

                sendJson(exchange, 200, group.get());
                return;
            }

            if (method.equals("PUT")) {
                productService.updateGroup(new ProductGroup(groupId, read(exchange, GroupDto.class).getName()));
                sendNoContent(exchange);
                return;
            }

            if (method.equals("DELETE")) {
                productService.deleteGroup(groupId);
                sendNoContent(exchange);
                return;
            }

            sendError(exchange, 405, "Method not allowed");
            return;
        }

        if (path.length == 4 && path[2].equals("products")) {
            int productId = Integer.parseInt(path[3]);
            if (method.equals("POST")) {
                productService.addProductToGroup(groupId, productId);
                sendNoContent(exchange);
                return;
            }

            if (method.equals("GET")) {
                sendJson(exchange, 200, Map.of("value", productService.isProductInGroup(groupId, productId)));
                return;
            }

            sendError(exchange, 405, "Method not allowed");
            return;
        }

        sendError(exchange, 404, "Not found");
    }

    private <T> T read(HttpExchange exchange, Class<T> type) throws IOException {
        return objectMapper.readValue(exchange.getRequestBody(), type);
    }

    private void sendCreated(HttpExchange exchange, String location, Object value) throws IOException {
        exchange.getResponseHeaders().set("Location", location);
        sendJson(exchange, 201, value);
    }

    private void sendNoContent(HttpExchange exchange) throws IOException {
        exchange.sendResponseHeaders(204, -1);
        exchange.close();
    }

    private void sendError(HttpExchange exchange, int status, String error) throws IOException {
        sendJson(exchange, status, new ErrorResponse(error));
    }

    private void sendJson(HttpExchange exchange, int status, Object value) throws IOException {
        byte[] data = objectMapper.writeValueAsBytes(value);

        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, data.length);

        try (OutputStream output = exchange.getResponseBody()) {
            output.write(data);
        }
    }

    private void sendDatabaseError(HttpExchange exchange, DatabaseException e) throws IOException {
        if (e.getMessage() != null && e.getMessage().contains("not found")) {
            sendError(exchange, 404, e.getMessage());
            return;
        }

        sendError(exchange, 500, "Internal server error");
    }

    private int getStoreErrorStatus(StoreException e) {
        String message = e.getMessage();
        if (message == null) {
            return 400;
        }

        if (message.equals("Product not found") || message.equals("Group not found")) {
            return 404;
        }

        if (message.contains("already exists") ||
                message.contains("not enough quantity") ||
                message.contains("Cannot delete group with products")) {
            return 409;
        }

        return 400;
    }

    private boolean isMethod(HttpExchange exchange, String method) {
        return exchange.getRequestMethod().equals(method);
    }

    private String[] getPath(HttpExchange exchange) {
        String path = exchange.getRequestURI().getPath();
        if (path.startsWith("/")) {
            path = path.substring(1);
        }

        if (path.isBlank()) {
            return new String[0];
        }

        return path.split("/");
    }
}
