package com.anya.recipemanager.model.repository;

import com.anya.recipemanager.db.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

public class JdbcImportedRecipeRepository implements ImportedRecipeRepository {
    private static final String FIND_SQL =
            "SELECT local_recipe_id FROM imported_recipe WHERE source = ? AND external_id = ?";
    private static final String INSERT_SQL =
            "INSERT INTO imported_recipe (source, external_id, local_recipe_id) " +
                    "SELECT ?, ?, ? WHERE NOT EXISTS (" +
                    "SELECT 1 FROM imported_recipe WHERE source = ? AND external_id = ?)";

    private final DatabaseConnection databaseConnection;

    public JdbcImportedRecipeRepository(DatabaseConnection databaseConnection) {
        this.databaseConnection = databaseConnection;
    }

    @Override
    public Optional<Long> findLocalRecipeId(String source, String externalId) {
        try (Connection conn = databaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(FIND_SQL)) {
            stmt.setString(1, source);
            stmt.setString(2, externalId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(rs.getLong("local_recipe_id"));
                }
                return Optional.empty();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to find imported recipe mapping", e);
        }
    }

    @Override
    public void saveMapping(String source, String externalId, long localRecipeId) {
        try (Connection conn = databaseConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(INSERT_SQL)) {
            stmt.setString(1, source);
            stmt.setString(2, externalId);
            stmt.setLong(3, localRecipeId);
            stmt.setString(4, source);
            stmt.setString(5, externalId);
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save imported recipe mapping", e);
        }
    }
}
