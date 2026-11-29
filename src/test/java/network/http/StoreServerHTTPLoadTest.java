package network.http;

import db.service.SqliteProductService;
import io.restassured.RestAssured;
import org.hamcrest.CoreMatchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import service.StoreService;

import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StoreServerHTTPLoadTest {
    private static final int PORT = StoreServerHTTP.PORT;

    @TempDir
    Path tempDir;

    private SqliteProductService productDb;
    private StoreServerHTTP server;

    @BeforeEach
    void start() throws Exception {
        productDb = new SqliteProductService(tempDir.resolve("http-load-test.db").toString(), 10);
        server = new StoreServerHTTP(PORT, new StoreService(productDb), productDb);
        server.start();

        RestAssured.port = PORT;
        RestAssured.enableLoggingOfRequestAndResponseIfValidationFails();
    }

    @AfterEach
    void close() {
        server.stop();
        productDb.close();
        RestAssured.reset();
    }

    @Test
    void shouldAddProductQuantityInManyHttpThreads() throws Exception {
        String token = login();
        int productId = createProduct(token, "apple", 0, 2.0);
        int requestsCount = 100;

        BlockingQueue<Throwable> errors = executeConcurrent(requestsCount, index -> {
            int status = given()
                    .header("Authorization", "Bearer " + token)
                    .contentType("application/json")
                    .body("""
                            {
                                "count": 1
                            }
                            """)
                    .when()
                    .post("/products/" + productId + "/add")
                    .statusCode();

            assertEquals(204, status);
        });

        assertTrue(errors.isEmpty(), getErrors(errors));

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(200)
                .body("count", CoreMatchers.is(requestsCount))
                .when()
                .get("/products/" + productId + "/count");
    }

    @Test
    void shouldAllowOnlyAvailableQuantityToBeTaken() throws Exception {
        String token = login();
        int availableCount = 50;
        int requestsCount = 100;
        int productId = createProduct(token, "apple", availableCount, 2.0);
        AtomicInteger successfulRequests = new AtomicInteger();
        AtomicInteger conflictRequests = new AtomicInteger();

        BlockingQueue<Throwable> errors = executeConcurrent(requestsCount, index -> {
            int status = given()
                    .header("Authorization", "Bearer " + token)
                    .contentType("application/json")
                    .body("""
                            {
                                "count": 1
                            }
                            """)
                    .when()
                    .post("/products/" + productId + "/take")
                    .statusCode();

            if (status == 204) {
                successfulRequests.incrementAndGet();
            } else if (status == 409) {
                conflictRequests.incrementAndGet();
            } else {
                throw new AssertionError("Unexpected status: " + status);
            }
        });

        assertTrue(errors.isEmpty(), getErrors(errors));
        assertEquals(availableCount, successfulRequests.get());
        assertEquals(requestsCount - availableCount, conflictRequests.get());

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(200)
                .body("count", CoreMatchers.is(0))
                .when()
                .get("/products/" + productId + "/count");
    }

    @Test
    void shouldCreateManyProductsInParallel() throws Exception {
        String token = login();
        int productsCount = 60;

        BlockingQueue<Throwable> errors = executeConcurrent(productsCount, index -> {
            int status = given()
                    .header("Authorization", "Bearer " + token)
                    .contentType("application/json")
                    .body(String.format(Locale.US, """
                            {
                                "name": "product-%d",
                                "count": %d,
                                "price": %.2f
                            }
                            """, index, index, index + 0.5))
                    .when()
                    .put("/products")
                    .statusCode();

            assertEquals(201, status);
        });

        assertTrue(errors.isEmpty(), getErrors(errors));

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(200)
                .body("size()", CoreMatchers.is(productsCount))
                .when()
                .get("/products");
    }

    private BlockingQueue<Throwable> executeConcurrent(int tasksCount, IntConsumer operation)
            throws InterruptedException {
        ExecutorService executor = Executors.newFixedThreadPool(20);
        BlockingQueue<Throwable> errors = new LinkedBlockingQueue<>();

        for (int i = 0; i < tasksCount; i++) {
            int index = i;
            executor.submit(() -> {
                try {
                    operation.accept(index);
                } catch (Throwable e) {
                    errors.add(e);
                }
            });
        }

        executor.shutdown();
        assertTrue(executor.awaitTermination(60, TimeUnit.SECONDS));
        return errors;
    }

    private String login() {
        return given()
                .contentType("application/json")
                .body("""
                        {
                            "email": "admin@example.com",
                            "password": "password"
                        }
                        """)
                .expect()
                .statusCode(200)
                .when()
                .post("/login")
                .jsonPath()
                .getString("token");
    }

    private int createProduct(String token, String name, int count, double price) {
        return given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body(String.format(Locale.US, """
                        {
                            "name": "%s",
                            "count": %d,
                            "price": %.2f
                        }
                        """, name, count, price))
                .expect()
                .statusCode(201)
                .when()
                .put("/products")
                .jsonPath()
                .getInt("id");
    }

    private String getErrors(BlockingQueue<Throwable> errors) {
        if (errors.isEmpty()) {
            return "";
        }

        return errors.peek().toString();
    }
}
