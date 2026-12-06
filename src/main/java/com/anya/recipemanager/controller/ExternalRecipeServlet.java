package com.anya.recipemanager.controller;

import com.anya.recipemanager.model.entity.Recipe;
import com.anya.recipemanager.model.external.ExternalRecipe;
import com.anya.recipemanager.model.service.RecipeImportService;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.List;

@WebServlet("/external-recipes")
public class ExternalRecipeServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        RecipeImportService importService = getImportService(req);

        String query = req.getParameter("q");
        String random = req.getParameter("random");
        req.setAttribute("query", query == null ? "" : query);
        req.setAttribute("translationConfigured", importService.isTranslationConfigured());

        try {
            if ("1".equals(random)) {
                List<ExternalRecipe> recipes = importService.randomExternalRecipe();
                req.setAttribute("recipes", recipes);
                req.setAttribute("info", "Показано випадковий рецепт з TheMealDB.");
            } else if (query != null && !query.isBlank()) {
                List<ExternalRecipe> recipes = importService.searchExternalRecipes(query, true);
                req.setAttribute("recipes", recipes);
                if (recipes.isEmpty()) {
                    req.setAttribute("info", "Нічого не знайдено. Спробуйте іншу назву (наприклад: chicken, pasta або курка). ");
                }
            }
        } catch (RuntimeException e) {
            req.setAttribute("error", "Не вдалося отримати рецепти: " + e.getMessage());
        }

        req.getRequestDispatcher("/WEB-INF/view/external-recipes.jsp").forward(req, resp);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        RecipeImportService importService = getImportService(req);
        String externalId = req.getParameter("externalId");

        try {
            Recipe saved = importService.importFromTheMealDb(externalId);
            resp.sendRedirect(req.getContextPath() + "/recipe?id=" + saved.getId());
        } catch (RuntimeException e) {
            req.setAttribute("error", "Не вдалося імпортувати рецепт: " + e.getMessage());
            req.setAttribute("query", "");
            req.setAttribute("translationConfigured", importService.isTranslationConfigured());
            req.getRequestDispatcher("/WEB-INF/view/external-recipes.jsp").forward(req, resp);
        }
    }

    private RecipeImportService getImportService(HttpServletRequest req) {
        Object service = req.getServletContext().getAttribute(AppContextListener.IMPORT_SERVICE_ATTR);
        if (!(service instanceof RecipeImportService importService)) {
            throw new IllegalStateException("RecipeImportService is not initialized");
        }
        return importService;
    }
}
