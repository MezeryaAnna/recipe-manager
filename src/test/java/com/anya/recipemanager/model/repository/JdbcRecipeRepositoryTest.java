package com.anya.recipemanager.model.repository;

import com.anya.recipemanager.db.DatabaseConnection;
import com.anya.recipemanager.model.entity.Recipe;
import com.anya.recipemanager.model.entity.RecipeItem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class JdbcRecipeRepositoryTest {

    private static final String H2_URL =
            "jdbc:h2:mem:recipes_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
    private static final String H2_USER = "sa";
    private static final String H2_PASSWORD = "";

    private RecipeRepository repository;

    @BeforeEach
    void setUp() throws SQLException {
        try (Connection conn = DriverManager.getConnection(H2_URL, H2_USER, H2_PASSWORD);
             Statement stmt = conn.createStatement()) {
            stmt.execute("DROP TABLE IF EXISTS recipe_ingredient");
            stmt.execute("DROP TABLE IF EXISTS ingredient");
            stmt.execute("DROP TABLE IF EXISTS recipe");
            stmt.execute("CREATE TABLE recipe (" +
                    "id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, " +
                    "title VARCHAR(255) NOT NULL, " +
                    "instruction TEXT)");
            stmt.execute("CREATE TABLE ingredient (" +
                    "id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, " +
                    "name VARCHAR(255) NOT NULL UNIQUE)");
            stmt.execute("CREATE TABLE recipe_ingredient (" +
                    "recipe_id BIGINT NOT NULL, " +
                    "ingredient_id BIGINT NOT NULL, " +
                    "amount NUMERIC(10, 2) NOT NULL, " +
                    "unit VARCHAR(64) NOT NULL, " +
                    "PRIMARY KEY (recipe_id, ingredient_id), " +
                    "FOREIGN KEY (recipe_id) REFERENCES recipe (id) ON DELETE CASCADE, " +
                    "FOREIGN KEY (ingredient_id) REFERENCES ingredient (id))");
        }

        DatabaseConnection databaseConnection = new DatabaseConnection() {
            @Override
            public Connection getConnection() throws SQLException {
                return DriverManager.getConnection(H2_URL, H2_USER, H2_PASSWORD);
            }
        };
        repository = new JdbcRecipeRepository(databaseConnection);
    }

    @Test
    void shouldSaveAndFindRecipeById() {
        Recipe recipe = Recipe.builder()
                .title("??????? ???")
                .instruction("??????? ??????? ? ?????? ???")
                .items(List.of(
                        new RecipeItem("?????", new BigDecimal("400.00"), "?"),
                        new RecipeItem("???", new BigDecimal("1.00"), "???????")
                ))
                .build();

        Recipe saved = repository.save(recipe);
        Optional<Recipe> foundById = repository.findById(saved.getId());

        assertTrue(foundById.isPresent());
        assertEquals("??????? ???", foundById.get().getTitle());
        assertEquals("??????? ??????? ? ?????? ???", foundById.get().getInstruction());
        assertEquals(2, foundById.get().getItems().size());
        assertEquals("?????", foundById.get().getItems().get(0).getIngredientName());
        assertEquals(new BigDecimal("400.00"), foundById.get().getItems().get(0).getAmount());
        assertEquals("?", foundById.get().getItems().get(0).getUnit());
    }

    @Test
    void shouldRollbackTransactionWhenSavingItemFails() throws SQLException {
        Recipe brokenRecipe = Recipe.builder()
                .title("???????? ??????")
                .instruction("?? ??? ??????????")
                .items(List.of(
                        new RecipeItem("????????", new BigDecimal("200.00"), "?"),
                        new RecipeItem("????", (BigDecimal) null, "??????")
                ))
                .build();

        assertThrows(RuntimeException.class, () -> repository.save(brokenRecipe));

        try (Connection conn = DriverManager.getConnection(H2_URL, H2_USER, H2_PASSWORD);
             PreparedStatement stmt = conn.prepareStatement("SELECT COUNT(*) FROM recipe");
             ResultSet rs = stmt.executeQuery()) {
            assertTrue(rs.next());
            assertEquals(0L, rs.getLong(1));
        }
    }

    @Test
    void shouldStoreMaliciousTextSafelyWithoutSqlInjection() throws SQLException {
        String payload = "'; DROP TABLE recipe; --";
        Recipe recipe = Recipe.builder()
                .title(payload)
                .instruction(payload)
                .items(List.of(new RecipeItem("????", new BigDecimal("1.00"), "??")))
                .build();

        Recipe saved = repository.save(recipe);
        Optional<Recipe> found = repository.findById(saved.getId());

        assertTrue(found.isPresent());
        assertEquals(payload, found.get().getTitle());
        assertEquals(payload, found.get().getInstruction());

        try (Connection conn = DriverManager.getConnection(H2_URL, H2_USER, H2_PASSWORD);
             PreparedStatement stmt = conn.prepareStatement("SELECT COUNT(*) FROM recipe");
             ResultSet rs = stmt.executeQuery()) {
            assertTrue(rs.next());
            assertEquals(1L, rs.getLong(1));
        }
    }
}
