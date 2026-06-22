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

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.notNullValue;

class StoreServerHTTPTest {
    private static final int PORT = StoreServerHTTP.PORT;
    @TempDir
    Path tempDir;

    private SqliteProductService productDb;
    private StoreServerHTTP server;

    @BeforeEach
    void start() throws Exception {
        productDb = new SqliteProductService(tempDir.resolve("http-test.db").toString());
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
    void shouldLoginAndReturnToken() {
        given()
                .contentType("application/json")
                .body("""
                        {
                            "email": "admin@example.com",
                            "password": "password"
                        }
                        """)
                .expect()
                .statusCode(200)
                .body("token", notNullValue())
                .when()
                .post("/login");
    }

    @Test
    void shouldLoginSecondDefaultUser() {
        given()
                .contentType("application/json")
                .body("""
                        {
                            "email": "worker@example.com",
                            "password": "password"
                        }
                        """)
                .expect()
                .statusCode(200)
                .body("token", notNullValue())
                .when()
                .post("/login");
    }

    @Test
    void shouldRejectWrongLogin() {
        given()
                .contentType("application/json")
                .body("""
                        {
                            "email": "admin@example.com",
                            "password": "wrong"
                        }
                        """)
                .expect()
                .statusCode(401)
                .body("error", CoreMatchers.is("Wrong email or password"))
                .when()
                .post("/login");
    }

    @Test
    void shouldReturnBadRequestForInvalidLoginJson() {
        given()
                .contentType("application/json")
                .body("{wrong json}")
                .expect()
                .statusCode(400)
                .body("error", CoreMatchers.is("Bad login request"))
                .when()
                .post("/login");
    }

    @Test
    void shouldReturnMethodNotAllowedForLogin() {
        given()
                .expect()
                .statusCode(405)
                .body("error", CoreMatchers.is("Method not allowed"))
                .when()
                .get("/login");
    }

    @Test
    void shouldRejectRequestWithoutToken() {
        given()
                .expect()
                .statusCode(401)
                .when()
                .get("/products");
    }

    @Test
    void shouldRejectRequestWithInvalidToken() {
        given()
                .header("Authorization", "Bearer wrong-token")
                .expect()
                .statusCode(401)
                .when()
                .get("/groups");
    }

    @Test
    void shouldGetEmptyProductAndGroupLists() {
        String token = login();

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(200)
                .body("size()", CoreMatchers.is(0))
                .when()
                .get("/products");

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(200)
                .body("size()", CoreMatchers.is(0))
                .when()
                .get("/groups");
    }

    @Test
    void shouldCreateReadUpdateAndDeleteProduct() {
        String token = login();

        int id = createProduct(token, "apple", 10, 5.5);

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(200)
                .body("id", CoreMatchers.is(id))
                .body("name", CoreMatchers.is("apple"))
                .body("count", CoreMatchers.is(10))
                .body("price", CoreMatchers.is(5.5f))
                .when()
                .get("/products/" + id);

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                            "name": "green apple",
                            "count": 15,
                            "price": 6.0
                        }
                        """)
                .expect()
                .statusCode(204)
                .when()
                .post("/products/" + id);

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(200)
                .body("name", CoreMatchers.is("green apple"))
                .body("count", CoreMatchers.is(15))
                .body("price", CoreMatchers.is(6.0f))
                .when()
                .get("/products/" + id);

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(204)
                .when()
                .delete("/products/" + id);

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(404)
                .body("error", CoreMatchers.is("Product not found"))
                .when()
                .get("/products/" + id);
    }

    @Test
    void shouldWorkWithProductQuantityAndPrice() {
        String token = login();
        int id = createProduct(token, "banana", 20, 3.0);

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                            "count": 5
                        }
                        """)
                .expect()
                .statusCode(204)
                .when()
                .post("/products/" + id + "/add");

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                            "count": 10
                        }
                        """)
                .expect()
                .statusCode(204)
                .when()
                .post("/products/" + id + "/take");

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(200)
                .body("count", CoreMatchers.is(15))
                .when()
                .get("/products/" + id + "/count");

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                            "price": 4.25
                        }
                        """)
                .expect()
                .statusCode(204)
                .when()
                .put("/products/" + id + "/price");

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(200)
                .body("price", CoreMatchers.is(4.25f))
                .when()
                .get("/products/" + id + "/price");
    }

    @Test
    void shouldCreateReadUpdateAndDeleteGroup() {
        String token = login();

        int id = createGroup(token, "fruits");

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(200)
                .body("id", CoreMatchers.is(id))
                .body("name", CoreMatchers.is("fruits"))
                .when()
                .get("/groups/" + id);

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                            "name": "fresh fruits"
                        }
                        """)
                .expect()
                .statusCode(204)
                .when()
                .put("/groups/" + id);

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(200)
                .body("name", CoreMatchers.is("fresh fruits"))
                .when()
                .get("/groups/" + id);

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(204)
                .when()
                .delete("/groups/" + id);
    }

    @Test
    void shouldAddProductToGroupAndSearchProducts() {
        String token = login();
        int productId = createProduct(token, "apple", 12, 7.0);
        createProduct(token, "book", 4, 20.0);
        int groupId = createGroup(token, "fruits");

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(204)
                .when()
                .post("/groups/" + groupId + "/products/" + productId);

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(200)
                .body("value", CoreMatchers.is(true))
                .when()
                .get("/groups/" + groupId + "/products/" + productId);

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                            "name": "app",
                            "groups": ["fruits"],
                            "minCount": 1,
                            "maxPrice": 10.0,
                            "page": 1,
                            "pageSize": 10
                        }
                        """)
                .expect()
                .statusCode(200)
                .body("totalCount", CoreMatchers.is(1))
                .body("products.size()", CoreMatchers.is(1))
                .body("products[0].name", CoreMatchers.is("apple"))
                .when()
                .post("/products/search");
    }

    @Test
    void shouldReturnErrorWhenRequestIsInvalid() {
        String token = login();

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                            "name": "wrong",
                            "count": -1,
                            "price": 1.0
                        }
                        """)
                .expect()
                .statusCode(400)
                .body("error", CoreMatchers.is("Count cannot be negative"))
                .when()
                .put("/products");
    }

    @Test
    void shouldReturnProductErrorsWithCorrectStatuses() {
        String token = login();
        int firstId = createProduct(token, "apple", 5, 2.0);
        int secondId = createProduct(token, "banana", 4, 3.0);

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(400)
                .body("error", CoreMatchers.is("Wrong id"))
                .when()
                .get("/products/wrong");

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                            "name": "apple",
                            "count": 4,
                            "price": 3.0
                        }
                        """)
                .expect()
                .statusCode(409)
                .body("error", CoreMatchers.is("Product already exists"))
                .when()
                .post("/products/" + secondId);

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                            "name": "missing",
                            "count": 1,
                            "price": 1.0
                        }
                        """)
                .expect()
                .statusCode(404)
                .body("error", CoreMatchers.is("Product not found"))
                .when()
                .post("/products/99999");

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(404)
                .body("error", CoreMatchers.is("Product not found"))
                .when()
                .delete("/products/99999");

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(404)
                .body("error", CoreMatchers.is("Not found"))
                .when()
                .get("/products/" + firstId + "/unknown");
    }

    @Test
    void shouldReturnQuantityAndPriceErrorsWithCorrectStatuses() {
        String token = login();
        int id = createProduct(token, "apple", 2, 5.0);

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                            "count": 3
                        }
                        """)
                .expect()
                .statusCode(409)
                .body("error", CoreMatchers.is("Product not found or not enough quantity"))
                .when()
                .post("/products/" + id + "/take");

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                            "count": -1
                        }
                        """)
                .expect()
                .statusCode(400)
                .body("error", CoreMatchers.is("Count cannot be negative"))
                .when()
                .post("/products/" + id + "/add");

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                            "price": -1
                        }
                        """)
                .expect()
                .statusCode(400)
                .body("error", CoreMatchers.is("Price cannot be negative"))
                .when()
                .put("/products/" + id + "/price");

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(404)
                .body("error", CoreMatchers.is("Product not found"))
                .when()
                .get("/products/99999/count");

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(405)
                .body("error", CoreMatchers.is("Method not allowed"))
                .when()
                .delete("/products/" + id + "/price");
    }

    @Test
    void shouldReturnConflictWhenProductAlreadyExists() {
        String token = login();
        createProduct(token, "apple", 10, 5.0);

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                            "name": "apple",
                            "count": 5,
                            "price": 3.0
                        }
                        """)
                .expect()
                .statusCode(409)
                .body("error", CoreMatchers.is("Product already exists"))
                .when()
                .put("/products");
    }

    @Test
    void shouldReturnMethodNotAllowed() {
        String token = login();

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(405)
                .body("error", CoreMatchers.is("Method not allowed"))
                .when()
                .post("/products");
    }

    @Test
    void shouldReturnSearchErrorsWithCorrectStatuses() {
        String token = login();

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                            "minPrice": 10,
                            "maxPrice": 2
                        }
                        """)
                .expect()
                .statusCode(400)
                .body("error", CoreMatchers.is("Min price cannot be greater than max price"))
                .when()
                .post("/products/search");

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(405)
                .body("error", CoreMatchers.is("Method not allowed"))
                .when()
                .get("/products/search");
    }

    @Test
    void shouldReturnGroupErrorsWithCorrectStatuses() {
        String token = login();
        int firstId = createGroup(token, "fruits");
        int secondId = createGroup(token, "vegetables");

        given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                            "name": "fruits"
                        }
                        """)
                .expect()
                .statusCode(409)
                .body("error", CoreMatchers.is("Group already exists"))
                .when()
                .put("/groups/" + secondId);

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(404)
                .body("error", CoreMatchers.is("Group not found"))
                .when()
                .get("/groups/99999");

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(404)
                .body("error", CoreMatchers.is("Group not found"))
                .when()
                .delete("/groups/99999");

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(405)
                .body("error", CoreMatchers.is("Method not allowed"))
                .when()
                .post("/groups/" + firstId);
    }

    @Test
    void shouldNotDeleteGroupWithProducts() {
        String token = login();
        int productId = createProduct(token, "apple", 5, 2.0);
        int groupId = createGroup(token, "fruits");

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(204)
                .when()
                .post("/groups/" + groupId + "/products/" + productId);

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(409)
                .body("error", CoreMatchers.is("Cannot delete group with products"))
                .when()
                .delete("/groups/" + groupId);
    }

    @Test
    void shouldProcessManyHttpRequests() {
        String token = login();

        for (int i = 0; i < 20; i++) {
            createProduct(token, "apple-" + i, i, 2.5);
        }

        given()
                .header("Authorization", "Bearer " + token)
                .expect()
                .statusCode(200)
                .body("size()", CoreMatchers.is(20))
                .body("id.max()", greaterThan(0))
                .when()
                .get("/products");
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
                .header("Location", CoreMatchers.startsWith("/products/"))
                .body("id", notNullValue())
                .when()
                .put("/products")
                .jsonPath()
                .getInt("id");
    }

    private int createGroup(String token, String name) {
        return given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .body("""
                        {
                            "name": "%s"
                        }
                        """.formatted(name))
                .expect()
                .statusCode(201)
                .header("Location", CoreMatchers.startsWith("/groups/"))
                .body("id", notNullValue())
                .when()
                .post("/groups")
                .jsonPath()
                .getInt("id");
    }
}
