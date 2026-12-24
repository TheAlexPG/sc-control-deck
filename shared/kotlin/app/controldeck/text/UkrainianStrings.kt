package app.controldeck.text

import app.controldeck.model.*
import kotlin.math.roundToLong

object UkrainianStrings : Strings {
    override val tag = "uk"

    override val deckName = "Панель керування"
    override val crime = "Рівень розшуку"
    override val flightData = "Параметри руху"
    override val pinned = "Клавіші польоту"
    override val pinHelp = "Натисни зірку, щоб додати або прибрати клавішу. Дев’ята замінить найстарішу."
    override val doorsUnlocked = "Двері відімкнені"
    override val currentStyle = "Поточний стиль"
    override val connection = "Підключення"

    override val navFlight = "Політ"
    override val navSystems = "Системи"
    override val navPilot = "Пілот"
    override val navActions = "Дії"
    override val navStyle = "Стиль"
    override val navLink = "Зв'язок"

    override val armistice = "зона перемир'я"

    override fun link(phase: LinkPhase) = when (phase) {
        LinkPhase.Live -> "Гра на зв'язку"
        LinkPhase.Demo -> "Демо"
        LinkPhase.Connecting -> "З'єднання"
        LinkPhase.Stale -> "Дані завмерли"
        LinkPhase.NeedsPassphrase -> "Потрібна фраза"
        LinkPhase.WrongPassphrase -> "Невірна фраза"
        LinkPhase.GameNotReachable -> "Гри немає"
        LinkPhase.PcNotReachable -> "Немає ПК"
        LinkPhase.KeyRefused -> "Ключ не діє"
    }

    override fun noShipTitle(phase: LinkPhase, hasPilot: Boolean) = when (phase) {
        LinkPhase.Live -> if (hasPilot) "Очікую на корабель" else "Гра в меню"
        LinkPhase.NeedsPassphrase -> "Потрібна фраза доступу"
        LinkPhase.WrongPassphrase -> "Гра не прийняла фразу"
        LinkPhase.GameNotReachable -> "Гра не відповідає"
        LinkPhase.PcNotReachable -> "ПК не відповідає"
        LinkPhase.KeyRefused -> "Цей ключ доступу вже не діє"
        LinkPhase.Stale -> "Дані завмерли"
        LinkPhase.Connecting, LinkPhase.Demo -> "З'єднуюсь із грою"
    }

    override fun noShipHelp(phase: LinkPhase, hasPilot: Boolean) = when (phase) {
        LinkPhase.Live -> if (hasPilot) "Сядь за штурвал, і прилади оживуть." else "Прилади оживуть, коли завантажиться світ."
        LinkPhase.NeedsPassphrase -> "Відкрий «Зв'язок» і введи фразу з налаштувань гри."
        LinkPhase.WrongPassphrase -> "Перевір фразу в налаштуваннях гри і введи її ще раз у «Зв'язку»."
        LinkPhase.GameNotReachable -> "Запусти гру, увімкни Game Telemetry і перевір USB-кабель."
        LinkPhase.PcNotReachable -> "Запусти на ПК Control Deck Link, увімкни доступ у мережі й будь у тій самій мережі."
        LinkPhase.KeyRefused -> "Ще раз скануй QR-код у Control Deck Link."
        LinkPhase.Stale -> "Гра перестала надсилати кадри."
        LinkPhase.Connecting, LinkPhase.Demo -> "Це займе кілька секунд."
    }

    override val showDemo = "Показати демо"
    override val notReported = "Для цієї машини гра не передає показників. Клавіші працюють."

    override val speed = "Швидкість"
    override val heading = "Курс"
    override val hull = "Корпус"
    override val shield = "Щит"
    override val shields = "Щити"
    override fun shieldFace(index: Int) = when (index) { 0 -> "Ніс"; 1 -> "Хвіст"; 2 -> "Лівий"; else -> "Правий" }
    override fun shieldFaceShort(index: Int) = when (index) { 0 -> "Н"; 1 -> "Х"; 2 -> "Л"; else -> "П" }
    override val north = "Пн"
    override val east = "Сх"
    override val south = "Пд"
    override val west = "Зх"
    override fun threat(kind: ThreatKind) = when (kind) {
        ThreatKind.Missile -> "Ракета"
        ThreatKind.Collision -> "Зіткнення"
        ThreatKind.HullCritical -> "Корпус у небезпеці"
        ThreatKind.Hit -> "Влучання"
        ThreatKind.ShieldDown -> "Щит пробито"
    }

    override val status = "Стан"
    override val allNormal = "Усі системи в нормі"

    override fun lamp(id: LampId) = when (id) {
        LampId.Power -> "Живлення"
        LampId.Weapons -> "Зброя"
        LampId.Thrusters -> "Рушії"
        LampId.Shields -> "Щити"
        LampId.Cooling -> "Охолодження"
        LampId.QuantumDrive -> "Квант. привід"
        LampId.Radar -> "Радар"
        LampId.Proximity -> "Зближення"
        LampId.Hit -> "Влучання"
        LampId.Missile -> "Ракета"
    }

    override fun level(level: LampLevel) = when (level) {
        LampLevel.Nominal -> "норма"
        LampLevel.Off -> "вимк."
        LampLevel.Minor -> "увага"
        LampLevel.Major -> "тривога"
        LampLevel.Unknown -> "немає даних"
    }

    override fun mode(mode: MasterMode) = when (mode) {
        MasterMode.Nav -> "NAV"
        MasterMode.Scm -> "SCM"
        MasterMode.Stealth -> "Stealth"
        MasterMode.Unknown -> "немає даних"
    }

    override val changingMode = "перехід"
    override val gear = "Шасі"
    override val vtol = "VTOL"

    override fun deploy(state: Deploy) = when (state) {
        Deploy.Deployed -> "випущено"
        Deploy.Retracted -> "прибрано"
        Deploy.Deploying -> "виходить"
        Deploy.Retracting -> "ховається"
        Deploy.Unknown -> "немає даних"
    }

    override val onSurface = "На поверхні"
    override val doorsOpen = "Двері відчинені"
    override val doorsClosed = "Двері зачинені"
    override val doorsLocked = "Двері замкнені"
    override val lightsOn = "Світло увімк."
    override val lightsOff = "Світло вимк."
    override val reserves = "Запас"
    override val hydrogen = "Водень"
    override val quantumFuel = "Квантове паливо"
    override val boost = "Форсаж"
    override val boostOn = "Форсаж увімкнено"
    override val altitude = "Висота"
    override val aboveGround = "Над поверхнею"
    override val verticalSpeed = "Вертикальна"
    override val gForce = "Перевантаження"
    override val peak = "пік"
    override val quantumDrive = "Квантовий стрибок"

    override fun quantum(phase: QuantumPhase) = when (phase) {
        QuantumPhase.Off -> "Привід вимкнено"
        QuantumPhase.Idle -> "Готовий"
        QuantumPhase.Aligning -> "Наведення"
        QuantumPhase.Traveling -> "У стрибку"
        QuantumPhase.Cooldown -> "Охолоджується"
        QuantumPhase.Unknown -> "Немає даних"
    }

    override val target = "Ціль"
    override val spooling = "Розкрутка"
    override val calibration = "Калібрування"
    override val timeLeft = "Прибуття через"

    override val power = "Живлення"
    override val flightAssists = "Керування польотом"
    override val weapons = "Зброя"
    override val weaponGroup = "Група"
    override val weaponReady = "готова"
    override val weaponNotReady = "не готова"
    override val weaponNoPower = "без живлення"
    override val decoys = "Теплові пастки"
    override val noise = "Радарні завади"
    override val gimbals = "Карданні підвіси"
    override val gimbalsLocked = "зафіксовані"
    override val gimbalsFree = "вільні"
    override val staggeredFire = "Почерговий вогонь"
    override val on = "увімк."
    override val off = "вимк."

    override fun system(id: SystemId) = when (id) {
        SystemId.PowerPlant -> "Реактор"
        SystemId.Engines -> "Двигуни"
        SystemId.Weapons -> "Зброя"
        SystemId.ShieldGenerators -> "Щити"
        SystemId.Coolers -> "Кулери"
        SystemId.Sensors -> "Радар"
        SystemId.LifeSupport -> "Життєзабезпечення"
        SystemId.Gravity -> "Гравітація"
        SystemId.ShieldEmitters -> "Емітери щита"
        SystemId.Coupled -> "Зв'язаний режим"
        SystemId.GSafe -> "G-Safe"
        SystemId.Esp -> "ESP"
        SystemId.GravityCompensation -> "Компенсація гравітації"
        SystemId.WindCompensation -> "Компенсація вітру"
        SystemId.CruiseControl -> "Круїз-контроль"
        SystemId.SpeedLimiter -> "Обмежувач швидкості"
        SystemId.ProximityAssist -> "Захист від зіткнень"
        SystemId.LandingAssist -> "Захист при посадці"
        SystemId.Stability -> "Стабілізація"
    }

    override val systemsEmpty = "Системи корабля видно, коли ти за штурвалом."

    override val vitals = "Самопочуття"
    override val health = "Здоров'я"
    override val oxygen = "Кисень"
    override val food = "Ситість"
    override val water = "Вода"
    override val pulse = "Пульс"
    override val bodyTemperature = "Температура тіла"
    override val surroundings = "Довкола"
    override val air = "Повітря"
    override val airBreathable = "придатне"
    override val airNeedsHelmet = "потрібен шолом"
    override val temperature = "Температура"
    override val pressure = "Тиск"
    override val gravity = "Гравітація"
    override val radiation = "Радіація"
    override val balance = "Баланс"
    override val now = "Зараз"

    override fun situation(s: Situation) = when (s) {
        Situation.OnFoot -> "Пішки"
        Situation.Eva -> "У відкритому космосі"
        Situation.Seated -> "У кріслі"
        Situation.Piloting -> "За штурвалом"
        Situation.Turret -> "У турелі"
        Situation.CrewSeat -> "На посту екіпажу"
        Situation.Unknown -> "Немає даних"
    }

    override val place = "Місце"
    override val placeUnknown = "Невідоме"
    override val contract = "Контракт"
    override val contractEmpty = "Познач контракт у mobiGlas, і він з'явиться тут."
    override val objectivesDone = "Виконано цілей"
    override fun progress(done: Int, total: Int) = "$done з $total"
    override val pilotEmpty = "Дані пілота з'являться, коли ти увійдеш у світ гри."

    override val actionsEmpty = "Гра ще не дала список дій. Увімкни Game Telemetry Actions в її налаштуваннях."
    override val holdToConfirm = "утримуй"
    override val pin = "Закріпити"
    override val unpin = "Відкріпити"

    override fun press(result: PressResult) = when (result) {
        PressResult.Done -> "Виконано"
        PressResult.DemoOnly -> "Демо, без гри"
        PressResult.HoldToConfirm -> "Утримуй, щоб підтвердити"
        PressResult.UnknownAction -> "Гра не знає такої дії"
        PressResult.NotAvailable -> "Зараз недоступно"
        PressResult.TooFast -> "Занадто часто, зачекай"
        PressResult.HoldNotAllowed -> "Не можна утримувати"
        PressResult.Blocked -> "Гра блокує дію"
        PressResult.WrongPassphrase -> "Невірна фраза"
        PressResult.NoConnection -> "Немає зв'язку з грою"
        PressResult.Failed -> "Не вдалося"
    }

    override val otherActions = "Інше"

    override val followShip = "За кораблем"
    override val followShipOn = "Стиль міняється сам, коли сідаєш у корабель іншого виробника."
    override val followShipOff = "Стиль зафіксовано. Натисни «За кораблем», щоб він знову мінявся сам."

    override val connectTitle = "Під'єднати гру"
    override val connectSteps = listOf(
        "На ПК запусти Control Deck Link.",
        "У грі: Options, Comms, FOIP, VR & Head Tracking.",
        "Увімкни Game Telemetry і Game Telemetry Actions.",
        "Встав фразу з того ж розділу в Control Deck Link або введи її тут.",
    )
    override val passphrase = "Фраза доступу"
    override val browserSteps = listOf(
        "На ПК запусти Control Deck Link і ввімкни доступ у мережі.",
        "У грі: Options, Comms, FOIP, VR & Head Tracking. Увімкни Game Telemetry і Game Telemetry Actions.",
        "Встав фразу доступу з гри в Control Deck Link.",
        "Скануй QR-код цим пристроєм. На iPad «Поширити» і «На Початковий екран» відкриють пульт на весь екран.",
    )
    override val notLoaded = "Не вдалося завантажити Control Deck з ПК. Перевір, чи ввімкнено доступ у мережі, і онови сторінку."
    override val allNominal = "Усі системи в нормі"
    override val quantumShort = "Квант"
    override val accessKey = "Ключ доступу"
    override val aboutBrowserData = "Дані йдуть домашньою мережею між ПК і цим пристроєм і більше нікуди. З'єднання не зашифроване. Фраза доступу з гри лишається на ПК."
    override val connect = "З'єднати"
    override val demo = "Демо"
    override val language = "Мова"
    override val gameLanguage = "Локалізація гри"
    override val gameLanguageMissing = "global.ini гри не знайдено. Скопіюйте його на планшет або виберіть файл."
    override val gameLanguageChoose = "Вибрати global.ini"
    override val gameLanguageChooseEnglish = "Вибрати англійський global.ini"
    override val gameLanguageClear = "Очистити"
    override fun gameLanguageReady(file: String, terms: Int) = "Використано {file}: {terms} ігрових рядків".replace("{file}", file).replace("{terms}", grouped(terms.toLong()))
    override val effects = "Ефекти дисплея"
    override val aboutTitle = "Про апку"
    override val aboutControl = "Control Deck читає стан гри через офіційний Telemetry API і надсилає дію лише тоді, коли ти натискаєш кнопку."
    override val aboutData = "Дані йдуть USB-кабелем між ПК і планшетом і нікуди більше. На планшеті зберігаються лише фраза доступу та налаштування."
    override val aboutUnofficial = "Неофіційний фанатський проєкт. Roberts Space Industries та Cloud Imperium Games його не підтримують і не схвалюють."

    override val metersPerSecond = "м/с"
    override val kilometersPerSecond = "км/с"
    override val beatsPerMinute = "уд/хв"
    override val atmospheres = "атм"

    override fun distance(meters: Double): String = when {
        meters >= 1e9 -> "${decimal((meters / 1e9).toFloat())} млн км"
        meters >= 1e6 -> "${(meters / 1e6).roundToLong()} тис. км"
        meters >= 1e3 -> "${decimal((meters / 1e3).toFloat())} км"
        else -> "${meters.roundToLong()} м"
    }

    override val demoPilot = "Демо-пілот"
    override val demoSeat = "Крісло пілота"
    override val demoWeaponGroup = "Усі гармати"
    override val demoContract = "Доставка медикаментів"
    override val demoObjective = "Забрати 3 ящики в Lorville"
}
