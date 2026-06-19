package db.service;

import db.DatabaseException;
import db.connection.ConnectionPool;
import db.model.Filter;
import db.model.Product;
import db.model.ProductGroup;
import db.model.User;
import db.table.GroupTable;
import db.table.ProductTable;
import db.table.UserTable;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

public class SqliteProductService implements ProductDatabase, UserDatabase, AutoCloseable {
    public SqliteProductService(String dbName) {
        this(dbName, 5);
    }

    private final ConnectionPool connectionPool;

    public SqliteProductService(String dbName, int poolSize) {
        connectionPool = new ConnectionPool(dbName, poolSize);
        init();
    }

    @Override
    public int createProduct(Product product) {
        return withProductTable(productTable -> productTable.createProduct(product));
    }

    @Override
    public int getProductsCount() {
        return withProductTable(ProductTable::getProductsCount);
    }

    @Override
    public List<Product> getAllProducts() {
        return withProductTable(ProductTable::getAllProducts);
    }

    @Override
    public List<Product> searchProducts(Filter filter) {
        return withProductTable(productTable -> productTable.searchProducts(filter));
    }

    @Override
    public int countProducts(Filter filter) {
        return withProductTable(productTable -> productTable.countProducts(filter));
    }

    @Override
    public Optional<Product> getProduct(int id) {
        return withProductTable(productTable -> productTable.getProduct(id));
    }

    @Override
    public void updateProduct(Product product) {
        withProductTable(productTable -> {
            productTable.updateProduct(product);
            return null;
        });
    }

    @Override
    public void deleteProduct(int id) {
        withProductTable(productTable -> {
            productTable.deleteProduct(id);
            return null;
        });
    }

    @Override
    public int deleteAllProducts() {
        return withProductTable(ProductTable::deleteAllProducts);
    }

    @Override
    public int getProductQuantity(int productId) {
        return withProductTable(productTable -> productTable.getProductQuantity(productId));
    }

    @Override
    public void takeProductQuantity(int productId, int count) {
        withProductTable(productTable -> {
            productTable.takeProductQuantity(productId, count);
            return null;
        });
    }

    @Override
    public void addProductQuantity(int productId, int count) {
        withProductTable(productTable -> {
            productTable.addProductQuantity(productId, count);
            return null;
        });
    }

    @Override
    public void setProductPrice(int productId, double price) {
        withProductTable(productTable -> {
            productTable.setProductPrice(productId, price);
            return null;
        });
    }

    @Override
    public double getProductPrice(int productId) {
        return withProductTable(productTable -> productTable.getProductPrice(productId));
    }

    @Override
    public int createGroup(ProductGroup group) {
        return withGroupTable(groupTable -> groupTable.createGroup(group));
    }

    @Override
    public int getGroupsCount() {
        return withGroupTable(GroupTable::getGroupsCount);
    }

    @Override
    public List<ProductGroup> getAllGroups() {
        return withGroupTable(GroupTable::getAllGroups);
    }

    @Override
    public Optional<ProductGroup> getGroup(int id) {
        return withGroupTable(groupTable -> groupTable.getGroup(id));
    }

    @Override
    public void updateGroup(ProductGroup group) {
        withGroupTable(groupTable -> {
            groupTable.updateGroup(group);
            return null;
        });
    }

    @Override
    public void deleteGroup(int id) {
        withGroupTable(groupTable -> {
            groupTable.deleteGroup(id);
            return null;
        });
    }

    @Override
    public void addProductToGroup(int groupId, int productId) {
        withGroupTable(groupTable -> {
            groupTable.addProductToGroup(groupId, productId);
            return null;
        });
    }

    @Override
    public boolean hasProductsInGroup(int groupId) {
        return withGroupTable(groupTable -> groupTable.hasProductsInGroup(groupId));
    }

    @Override
    public boolean isProductInGroup(int groupId, int productId) {
        return withGroupTable(groupTable -> groupTable.isProductInGroup(groupId, productId));
    }

    @Override
    public int createUser(User user) {
        return withUserTable(userTable -> userTable.createUser(user));
    }

    @Override
    public Optional<User> getUserByEmail(String email) {
        return withUserTable(userTable -> userTable.getUserByEmail(email));
    }

    @Override
    public void close() {
        connectionPool.close();
    }

    private void init() {
        Connection connection = connectionPool.getConnection();

        try (Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS users (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        email VARCHAR(100) NOT NULL UNIQUE,
                        password VARCHAR(100) NOT NULL
                    )
                    """);

            statement.execute("""
                    CREATE TABLE IF NOT EXISTS product_group (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        name VARCHAR(100) NOT NULL UNIQUE
                    )
                    """);

            statement.execute("""
                    CREATE TABLE IF NOT EXISTS product (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        name VARCHAR(100) NOT NULL UNIQUE,
                        count INT NOT NULL,
                        price REAL NOT NULL,
                        group_id INT,
                        FOREIGN KEY(group_id) REFERENCES product_group(id) ON DELETE RESTRICT
                    )
                    """);
        } catch (SQLException e) {
            throw new DatabaseException("Exception while DB init", e);
        } finally {
            connectionPool.returnConnection(connection);
        }

        createDefaultUsers();
    }

    private void createDefaultUsers() {
        withUserTable(userTable -> {
            userTable.createUserIfNotExists(new User("admin@example.com", "password"));
            userTable.createUserIfNotExists(new User("worker@example.com", "password"));
            return null;
        });
    }

    private <T> T withProductTable(Function<ProductTable, T> operation) {
        Connection connection = connectionPool.getConnection();

        try {
            return operation.apply(new ProductTable(connection));
        } finally {
            connectionPool.returnConnection(connection);
        }
    }

    private <T> T withGroupTable(Function<GroupTable, T> operation) {
        Connection connection = connectionPool.getConnection();

        try {
            return operation.apply(new GroupTable(connection));
        } finally {
            connectionPool.returnConnection(connection);
        }
    }

    private <T> T withUserTable(Function<UserTable, T> operation) {
        Connection connection = connectionPool.getConnection();

        try {
            return operation.apply(new UserTable(connection));
        } finally {
            connectionPool.returnConnection(connection);
        }
    }

}
