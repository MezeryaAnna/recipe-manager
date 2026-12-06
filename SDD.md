# SDD: Менеджер рецептів

## 1. Огляд і глосарій

Система — вебзастосунок на Java (Servlets + JSP), що працює на Apache Tomcat і зберігає кулінарні рецепти в PostgreSQL через JDBC. Для кожного рецепта зберігаються назва, список інгредієнтів із кількістю та одиницею виміру й інструкція приготування. Головна можливість — підібрати рецепти за наявними продуктами («Що приготувати»). Додаткова можливість — знайти готовий рецепт у TheMealDB, перекласти його українською через DeepL API Free та імпортувати в локальну колекцію (з кешуванням у БД).

**Поза скоупом першої версії:** авторизація; кілька користувачів; категорії; фото користувача; коментарі; планування меню.

**Глосарій:**

| Термін | Значення в цьому документі |
|---|---|
| Рецепт | Страва з назвою, інструкцією приготування та списком інгредієнтів |
| Інгредієнт | Назва продукту (наприклад, «курка»), яка може використовуватися в різних рецептах |
| Позиція рецепта | Зв'язок рецепта з інгредієнтом із кількістю та одиницею виміру |
| Збіг (match) | Результат порівняння інгредієнтів рецепта з наявними продуктами користувача |
| Імпорт | Створення локального рецепта на основі рецепта із зовнішнього API |

## 2. Функціональні вимоги

| ID | User story | Пріоритет |
|---|---|---|
| US-1 | Як користувач, я хочу додати рецепт із назвою, інгредієнтами та інструкцією, щоб зберегти страву в колекції. | Must |
| US-2 | Як користувач, я хочу бачити список усіх збережених рецептів, щоб швидко обрати страву. | Must |
| US-3 | Як користувач, я хочу відкрити деталі рецепта, щоб приготувати страву. | Must |
| US-4 | Як користувач, я хочу вказати наявні продукти й отримати список рецептів, відсортований за збігом, щоб зрозуміти, що можна приготувати зараз. | Must |
| US-5 | Як користувач, я хочу обрати спосіб сортування (за відсотком збігу або за найменшою кількістю відсутніх інгредієнтів). | Should |
| US-6 | Як користувач, я хочу редагувати рецепт, щоб виправити помилки або оновити інструкцію. | Should |
| US-7 | Як користувач, я хочу видалити рецепт, щоб прибрати застарілу страву. | Should |
| US-8 | Як користувач, я хочу знайти готовий рецепт у TheMealDB і імпортувати його українською в свою колекцію. | Should |

## 3. Нефункціональні вимоги

| ID | Категорія | Вимога (з метрикою) |
|---|---|---|
| NFR-1 | Продуктивність | Підбір рецептів за наявними продуктами (`findMatchingRecipes`) для колекції з 1000 рецептів виконується менш ніж за 200 мс на машині розробника (Java 21, локальний запуск). |
| NFR-2 | Цілісність даних | Збереження рецепта є атомарним: рецепт і його інгредієнти зберігаються повністю або не зберігаються взагалі. При збої 0 рецептів без інгредієнтів і 0 позицій без рецепта залишаються в БД. |
| NFR-3 | Безпека | Усі SQL-запити до БД виконуються через `PreparedStatement` з параметрами; 0 місць у коді, де SQL склеюється з тексту користувача. |
| NFR-4 | Надійність інтеграції | Повторний імпорт того самого зовнішнього рецепта (той самий `source + external_id`) не створює дублікат у локальній БД і не викликає повторний переклад (перевіряється кешем у таблиці `imported_recipe`). |

## 4. Архітектура

```mermaid
flowchart TD
    Browser["Браузер (JSP / HTML / CSS)"] --> Servlet["Servlets / Controllers"]
    Servlet --> Service["RecipeService"]
    Servlet --> ImportService["RecipeImportService"]
    Service --> Strategy["RankingStrategy"]
    Service --> Match["MatchCalculator + IngredientNameNormalizer"]
    Service --> Repo["RecipeRepository / JdbcRecipeRepository"]
    ImportService --> MealDb["TheMealDbClient (TheMealDB API)"]
    ImportService --> DeepL["DeepLTranslator (DeepL API)"]
    ImportService --> ImportRepo["ImportedRecipeRepository (cache)"]
    ImportService --> Service
    Repo --> DB[("PostgreSQL")]
    ImportRepo --> DB
```

## 5. Модель даних

```mermaid
erDiagram
    recipe ||--o{ recipe_ingredient : "має"
    ingredient ||--o{ recipe_ingredient : "використовується в"
    recipe ||--o{ imported_recipe : "може бути імпортований з"
    recipe {
        bigint id PK
        varchar title
        text instruction
    }
    ingredient {
        bigint id PK
        varchar name UK
    }
    recipe_ingredient {
        bigint recipe_id PK,FK
        bigint ingredient_id PK,FK
        numeric amount
        varchar unit
    }
    imported_recipe {
        varchar source PK
        varchar external_id PK
        bigint local_recipe_id FK
        timestamp created_at
    }
```

## 6. Ключовий сценарій (sequence diagram)

Сценарій: користувач імпортує готовий рецепт з TheMealDB.

```mermaid
sequenceDiagram
    actor User as Користувач
    participant Browser as Браузер
    participant Servlet as ExternalRecipeServlet
    participant Import as RecipeImportService
    participant Cache as ImportedRecipeRepository
    participant MealDB as TheMealDB API
    participant DeepL as DeepL API
    participant Service as RecipeService

    User->>Browser: Вводить "курка" і натискає "Знайти"
    Browser->>Servlet: GET /external-recipes?q=курка
    Servlet->>Import: searchExternalRecipes("курка", ukrainianQuery=true)
    Import->>DeepL: translate UK->EN ("курка" -> "chicken")
    DeepL-->>Import: "chicken"
    Import->>MealDB: search.php?s=chicken
    MealDB-->>Import: список рецептів
    Import-->>Servlet: ExternalRecipe list
    Servlet-->>Browser: external-recipes.jsp

    User->>Browser: Натискає "Імпортувати"
    Browser->>Servlet: POST /external-recipes (externalId)
    Servlet->>Import: importFromTheMealDb(externalId)
    Import->>Cache: findLocalRecipeId(source, externalId)
    alt Вже імпортовано
        Cache-->>Import: localRecipeId
        Import->>Service: getRecipeById(localRecipeId)
    else Новий рецепт
        Import->>MealDB: lookup.php?i=externalId
        Import->>DeepL: translate EN->UK (title, instruction, ingredients)
        Import->>Service: createRecipe(mapped Recipe)
        Import->>Cache: saveMapping(source, externalId, localRecipeId)
    end
    Import-->>Servlet: Recipe
    Servlet-->>Browser: redirect /recipe?id=...
```

## 7. API / маршрути (Servlets)

| Метод | Шлях | Призначення | Відповідь |
|---|---|---|---|
| GET | `/recipes` | Список рецептів (US-2) | HTML |
| GET | `/recipe?id=...` | Деталі рецепта (US-3) | HTML |
| GET | `/recipe/new` | Форма створення (US-1) | HTML |
| POST | `/recipe/save` | Створення/оновлення (US-1, US-6) | Redirect |
| GET | `/recipe/edit?id=...` | Форма редагування (US-6) | HTML |
| POST | `/recipe/delete` | Видалення (US-7) | Redirect |
| GET/POST | `/fridge-match` | Підбір рецептів за продуктами (US-4, US-5) | HTML |
| GET/POST | `/external-recipes` | Пошук/імпорт готових рецептів (US-8) | HTML / Redirect |

## 8. Definition of Done (для US-4 «Що приготувати»)

Вимога US-4 вважається виконаною, коли:

- Є UI-форма на `/fridge-match`, де користувач вводить список продуктів і запускає підбір.
- `RecipeService.findMatchingRecipes(...)` повертає результат для кожного рецепта з `matchPercentage` та `missingIngredients`.
- Рецепти відсортовані обраною стратегією (`ByPercentStrategy` або `ByFewestMissingStrategy`); за замовчуванням — за відсотком збігу.
- Нормалізація назв нечутлива до регістру та зайвих пробілів.
- Є автоматизовані JUnit 5 тести, які перевіряють 0%/100% збіг, порожній рецепт, ігнорування зайвих продуктів, ранжування.
- `mvn test` проходить без помилок.

## 9. Ризики та альтернативи

**Ризики:**

| Ризик | Імовірність | Вплив | Як пом'якшуємо |
|---|---|---|---|
| DeepL ключ не налаштований / ліміт вичерпано | Середня | Середній: немає перекладу | Fallback на оригінальний текст; кешування імпортованих рецептів у БД. |
| TheMealDB недоступний | Низька | Середній: імпорт тимчасово не працює | Показ помилки в UI; локальні рецепти працюють незалежно. |
| Формат мір TheMealDB неоднорідний | Висока | Низький: неточний парсинг кількості | Простий парсер з fallback (`1` + оригінальна міра/`за смаком`). |

**Альтернативи:**

- **Ukoshiku API** — українські рецепти без перекладу, але публічна стрічка може бути порожньою/нестабільною для демо.
- **TheMealDB без перекладу** — простіше, але контент англійською.
- **Зберігати переклад у окремій кеш-таблиці текстів** — гнучкіше, але складніше; для цього проєкту достатньо кешу імпортованих рецептів у `imported_recipe` + збереження перекладеного рецепта в `recipe`.
