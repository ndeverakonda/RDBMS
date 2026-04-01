package com.logitrack.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

public class JdbcTemplate {

    private final ConnectionProvider connectionProvider;
    private final ThreadLocal<Connection> transactionalConnection = new ThreadLocal<>();

    public JdbcTemplate(ConnectionProvider connectionProvider) {
        this.connectionProvider = connectionProvider;
    }

    public void execute(String query, Object... args) {
        Connection connection = getConnection();
        boolean shouldCloseConnection = shouldCloseConnection(connection);

        try (PreparedStatement preparedStatement = connection.prepareStatement(query)) {

            bindArguments(preparedStatement, args);
            preparedStatement.executeUpdate();

        } catch (SQLException e) {
            throw new DatabaseException("Failed to execute query: " + query, e);
        } finally {
            closeConnection(connection, shouldCloseConnection);
        }
    }

    public void execute(String query, Consumer<PreparedStatement> statementConsumer) {
        Connection connection = getConnection();
        boolean shouldCloseConnection = shouldCloseConnection(connection);

        try (PreparedStatement preparedStatement = connection.prepareStatement(query)) {

            statementConsumer.accept(preparedStatement);
            preparedStatement.executeUpdate();

        } catch (SQLException e) {
            throw new DatabaseException("Failed to execute query: " + query, e);
        } finally {
            closeConnection(connection, shouldCloseConnection);
        }
    }

    public <T> T findOne(String query, Function<ResultSet, T> mapper, Object... args) {
        Connection connection = getConnection();
        boolean shouldCloseConnection = shouldCloseConnection(connection);

        try (PreparedStatement preparedStatement = connection.prepareStatement(query)) {

            bindArguments(preparedStatement, args);

            try (ResultSet resultSet = preparedStatement.executeQuery()) {
                if (!resultSet.next()) {
                    return null;
                }

                T result = mapper.apply(resultSet);

                if (resultSet.next()) {
                    throw new IncorrectResultSizeException(
                            "Expected exactly one result but found more than one for query: " + query
                    );
                }

                return result;
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to execute findOne query: " + query, e);
        } finally {
            closeConnection(connection, shouldCloseConnection);
        }
    }

    public <T> List<T> findMany(String query, Function<ResultSet, T> mapper, Object... args) {
        Connection connection = getConnection();
        boolean shouldCloseConnection = shouldCloseConnection(connection);

        try (PreparedStatement preparedStatement = connection.prepareStatement(query)) {

            bindArguments(preparedStatement, args);

            try (ResultSet resultSet = preparedStatement.executeQuery()) {
                List<T> results = new ArrayList<>();
                while (resultSet.next()) {
                    results.add(mapper.apply(resultSet));
                }
                return results;
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to execute findMany query: " + query, e);
        } finally {
            closeConnection(connection, shouldCloseConnection);
        }
    }

    public void executeInTransaction(Runnable action) {
        executeInTransaction(() -> {
            action.run();
            return null;
        });
    }

    public <T> T executeInTransaction(Supplier<T> action) {
        return executeInTransaction(Connection.TRANSACTION_READ_COMMITTED, action);
    }

    public void executeInTransaction(int isolationLevel, Runnable action) {
        executeInTransaction(isolationLevel, () -> {
            action.run();
            return null;
        });
    }

    public <T> T executeInTransaction(int isolationLevel, Supplier<T> action) {
        Connection existingConnection = transactionalConnection.get();
        if (existingConnection != null) {
            return action.get();
        }

        Connection connection = connectionProvider.getConnection();

        try {
            connection.setAutoCommit(false);
            connection.setTransactionIsolation(isolationLevel);
            transactionalConnection.set(connection);

            T result = action.get();
            connection.commit();
            return result;
        } catch (Exception e) {
            rollback(connection);
            if (e instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new DatabaseException("Transaction failed", e);
        } finally {
            transactionalConnection.remove();
            resetAutoCommit(connection);
            closeConnection(connection, true);
        }
    }

    private void bindArguments(PreparedStatement preparedStatement, Object... args) {
        try {
            for (int i = 0; i < args.length; i++) {
                preparedStatement.setObject(i + 1, args[i]);
            }
        } catch (SQLException e) {
            throw new DatabaseException("Failed to bind query arguments", e);
        }
    }

    private Connection getConnection() {
        Connection connection = transactionalConnection.get();
        if (connection != null) {
            return connection;
        }
        return connectionProvider.getConnection();
    }

    private boolean shouldCloseConnection(Connection connection) {
        return transactionalConnection.get() != connection;
    }

    private void closeConnection(Connection connection, boolean shouldCloseConnection) {
        if (!shouldCloseConnection) {
            return;
        }

        try {
            connection.close();
        } catch (SQLException e) {
            throw new DatabaseException("Failed to close connection", e);
        }
    }

    private void rollback(Connection connection) {
        try {
            connection.rollback();
        } catch (SQLException e) {
            throw new DatabaseException("Failed to roll back transaction", e);
        }
    }

    private void resetAutoCommit(Connection connection) {
        try {
            connection.setAutoCommit(true);
        } catch (SQLException e) {
            throw new DatabaseException("Failed to reset auto-commit state", e);
        }
    }
}
