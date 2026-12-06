<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html lang="uk">
<head>
    <meta charset="UTF-8">
    <title>Готові рецепти - Recipe Manager</title>
    <link rel="stylesheet" href="<c:url value='/static/style.css'/>">
</head>
<body>
<div class="app-shell">
    <aside class="sidebar">
        <div class="brand">
            <span>Recipe Manager</span>
        </div>
        <nav class="side-nav">
            <a href="<c:url value='/'/>">Головна</a>
            <a href="<c:url value='/recipes'/>">Усі рецепти</a>
            <a href="<c:url value='/recipe/new'/>">+ Додати рецепт</a>
            <a href="<c:url value='/fridge-match'/>">Що приготувати</a>
            <a href="<c:url value='/external-recipes'/>">Готові рецепти</a>
        </nav>
    </aside>

    <main class="main-panel">
        <h1>Готові рецепти</h1>
        <p class="subtitle">Пошук рецептів з TheMealDB. Введіть назву українською або англійською — запит буде перекладено для пошуку, а імпортований рецепт збереже українською мовою.</p>

        <c:if test="${not translationConfigured}">
            <div class="error">DeepL API ключ не налаштовано (змінна <code>DEEPL_API_KEY</code>). Пошук працюватиме, але імпорт може зберегтися без перекладу.</div>
        </c:if>

        <c:if test="${not empty error}">
            <div class="error"><c:out value="${error}"/></div>
        </c:if>

        <c:if test="${not empty info}">
            <div class="recipe-card" style="margin-bottom: 16px;"><p class="meta" style="margin:0;"><c:out value="${info}"/></p></div>
        </c:if>

        <form action="<c:url value='/external-recipes'/>" method="get" style="margin-bottom: 16px;">
            <div class="field">
                <label for="q">Пошук рецепта</label>
                <input id="q" type="text" name="q" placeholder="Наприклад: курка, паста, суп"
                       value="<c:out value='${query}'/>"/>
            </div>
            <div class="actions-bar">
                <button type="submit">Знайти</button>
                <a class="btn btn-secondary" href="<c:url value='/external-recipes?random=1'/>">Випадковий рецепт</a>
            </div>
        </form>

        <c:if test="${not empty recipes}">
            <h2>Результати</h2>
            <div class="recipe-list-stack">
                <c:forEach var="r" items="${recipes}">
                    <div class="recipe-row-card">
                        <div style="display:flex; gap:14px; align-items:center;">
                            <c:if test="${not empty r.imageUrl()}">
                                <img src="<c:out value='${r.imageUrl()}'/>" alt="" style="width:72px;height:72px;object-fit:cover;border-radius:10px;"/>
                            </c:if>
                            <div>
                                <div class="recipe-card-title"><c:out value="${r.title()}"/></div>
                                <span class="meta">TheMealDB ID: <c:out value="${r.externalId()}"/> · інгредієнтів: <c:out value="${r.ingredients().size()}"/></span>
                            </div>
                        </div>
                        <form action="<c:url value='/external-recipes'/>" method="post" style="margin:0;">
                            <input type="hidden" name="externalId" value="<c:out value='${r.externalId()}'/>"/>
                            <button type="submit">Імпортувати</button>
                        </form>
                    </div>
                </c:forEach>
            </div>
        </c:if>
    </main>
</div>
</body>
</html>
