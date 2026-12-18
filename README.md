# Open Invoker Neoforged

NeoForge-порт мода **Open Invoker** на Minecraft **1.21.1** — восстановление механик мода **Invoker** (автор оригинала — **heercett**, CurseForge: <https://www.curseforge.com/minecraft/mc-mods/invoker>).

Это **порт Forge-версии** ([ericnorthwest/open-invoker](https://github.com/ericnorthwest/open-invoker), Minecraft 1.20.1 / Forge 47.x) на NeoForge: та же механика, те же числа и те же ассеты, но код переведён на API NeoForge 21.x. Механика перенесена 1-в-1, без «улучшений».

Чистая игровая логика (`Spell`, `Balance`, `CombatRules`, `HudLayout`, `Progression`, `InvokerState`) скопирована из Forge-версии **без изменений** — она не зависит от загрузчика. Изменился только слой, который трогает Minecraft/NeoForge API: шина событий, сеть, регистры, рендер.

## Что внутри

Мод добавляет:

- **3 сферы** (Quas / Wex / Exort) и систему их комбинаций — 10 заклинаний: Cold Snap, Ghost Walk, Ice Wall, EMP, Tornado, Alacrity, Sun Strike, Forge Spirit, Chaos Meteor, Deafening Blast
- **Предметы**: Scythe of Vyse (накладывает Hex), Refresher Orb (сбрасывает все кулдауны), Essence (включает/выключает трансформацию Invoker)
- **Эффект** Hex — цель не может кастовать, а её модель подменяется на свинью
- **Пассивные бонусы от сфер**: Exort → урон, Wex → скорость передвижения/атаки и броня, Quas → максимум здоровья и регенерация
- **Прогрессию**: опыт тратится на ранги сфер (до 8), предметы и 4 апгрейда заклинаний
- HUD с орбами и кулдаунами, экран мода с вкладками **Orbs / Items / Upgrades**, 6 биндов клавиш
- Сущность-визуал `ArcaneVisual` с кастомным рендером (11 видов анимаций: торнадо, метеор, EMP, солнечный удар, ледяная стена, ударная волна, дух, аура, катаклизм, радиальный взрыв, выстрел)
- Кастомный тип урона `openinvoker:arcane` с тегами `bypasses_armor` и `bypasses_cooldown`
- Звуки и текстуры из оригинального мода, локализация **en_us** и **ru_ru**

## Сборка

Требования: **JDK 21**, доступ к интернету (ModDevGradle скачает зависимости).

```bash
./gradlew build
```

Готовый jar появится в `build/libs/openinvoker-1.0.0.jar`.

Для разработки и теста в dev-окружении:

```bash
./gradlew runClient     # клиент
./gradlew runServer     # выделенный сервер
```

Установка: брось jar в папку `mods` Minecraft **1.21.1** + **NeoForge 21.1.x**.

## Управление

Клавиши настраиваются в Options → Controls → Invoker:

| Клавиша | По умолчанию | Действие |
|---|---|---|
| Quas / Wex / Exort | `Q` / `W` / `E` | Добавление сферы соответствующего типа |
| Invoke | `R` | Каст текущей комбинации (попадает в первый/второй слот) |
| First / Second Cast | `G` / `V` | Каст первого/второго слота |
| Атака | ЛКМ | Дальний выстрел (только с пустой руки и включённой трансформацией) |

Кнопка **Invoker** в инвентаре открывает экран мода: там можно купить ранг сферы, предметы и апгрейды за опыт, а также включить/выключить трансформацию.

### Команды

| Команда | Что делает |
|---|---|
| `/openinvoker help` | Краткая справка |
| `/openinvoker resetcooldowns` | Сбросить все кулдауны (уровень доступа 2) |
| `/openinvoker practice on\|off` | Режим тренировки: кулдауны игнорируются (уровень доступа 2) |
| `/openinvoker transform` | Включить/выключить трансформацию (уровень доступа 2) |

### Конфиг

Файл `config/openinvoker-common.toml`:

| Параметр | По умолчанию | Диапазон | Смысл |
|---|---|---|---|
| `damageMultiplier` | `1.0` | `0.1 … 20.0` | Множитель урона заклинаний (2 пункта урона = полсердца) |
| `cooldownMultiplier` | `1.0` | `0.1 … 10.0` | Множитель кулдаунов; в режиме тренировки не действует |

## Что изменилось при порте на NeoForge

Портирование затронуло только интеграцию с загрузчиком и Minecraft API:

- `net.minecraftforge.*` → `net.neoforged.neoforge.*`; шина событий — конструктор `@Mod(IEventBus, ModContainer)`
- События с фазой (`LevelTickEvent`, `ClientTickEvent`, `ScreenEvent`) → вложенные `.Post` / `.Init.Post` / `.Render.Pre`
- Сеть: `SimpleChannel` + `NetworkRegistry` → `CustomPacketPayload` + `StreamCodec` и `RegisterPayloadHandlersEvent`
- Регистры: `DeferredRegister`/`RegistryObject.get()` → `DeferredHolder.value()`; `ResourceLocation` → `fromNamespaceAndPath(...)`
- Модификаторы атрибутов: `UUID` → `ResourceLocation` (требование 1.21)
- Поиск сущностей: `getEntitiesOfClass(...)` → `getEntities(EntityTypeTest.forClass(...), ...)`
- `hasChunkAt(...)` → `isLoaded(...)`; `getAttributeValue(...)` → `getAttribute(...).getValue()`
- Рендер: `vertex()/color()/uv()/normal()` → `addVertex()/setColor()/setUv()/setNormal()`, цвет — одним `int` ARGB
- Спавн-данные сущности: `IEntityAdditionalSpawnData` → `IEntityWithComplexSpawn`, `defineSynchedData(Builder)`
- HUD: `RegisterGuiOverlaysEvent` → `RegisterGuiLayersEvent`; экран рендерит контент через `addRenderableOnly`
- Конфиг: `ForgeConfigSpec` → `ModConfigSpec`, регистрируется через `ModContainer.registerConfig`

## Структура проекта

```
src/main/java/com/ericnorthwest/openinvoker/
├── OpenInvokerNeoforged.java  # мод-класс, регистрации (items/effects/entities/sounds)
├── InvokerLogic.java          # логика сфер, урона, баффов, команды
├── SpellEngine.java           # каст и эффекты заклинаний
├── Spell.java                 # enum заклинаний и их рецепты
├── Balance.java               # числовой баланс
├── Progression.java           # прогрессия/ранги/стоимость
├── CombatRules.java           # боевые правила (углы, траектории)
├── InvokerItems.java          # предметы (scythe/refresher), Hex
├── InvokerAttack.java         # дальняя атака и её снаряд
├── InvokerState.java          # состояние игрока (сферы, кулдауны, XP)
├── InvokerNetwork.java        # сетевые пакеты (Request/Snapshot/HexStatus)
├── InvokerSounds.java         # регистрация звуков
├── InvokerConfig.java         # конфиг мода
├── ArcaneVisual.java          # сущность-визуал
├── HudLayout.java             # раскладка HUD
└── client/                    # клиентские классы
    ├── InvokerClient.java     # бинды, HUD, рендер игрока, вкладка инвентаря
    ├── InvokerScreen.java     # экран мода (Orbs / Items / Upgrades)
    ├── InvokerModel.java      # модель заклинателя
    ├── ArcaneRenderer.java    # рендер ArcaneVisual
    └── HexRenderer.java       # подмена модели на свинью под Hex
src/main/resources/
├── assets/openinvoker/        # текстуры, модели предметов, звуки, lang (en_us, ru_ru)
└── data/openinvoker/          # damage_type/arcane + теги ванильных тегов
PORT_PLAN.md                   # план переноса Forge 1.20.1 → NeoForge 1.21.1
```

## Лицензия

[MIT](LICENSE) — см. файл LICENSE.

Оригинальный мод Invoker принадлежит его автору (**heercett**). Данный репозиторий — независимое восстановление исходного кода по декомпилированным классам для образовательных целей; все права на оригинальные ассеты (текстуры, звуки, модели) и идею mechanical design принадлежат их авторам.