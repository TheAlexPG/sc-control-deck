package app.controldeck.text

import app.controldeck.model.*
import kotlin.math.roundToLong

object RussianStrings : Strings {
    override val tag = "ru"

    override val deckName = "Панель управления"
    override val crime = "Уровень преступности"
    override val flightData = "Данные полёта"
    override val pinned = "Клавиши полёта"
    override val pinHelp = "Нажмите на звезду, чтобы добавить или убрать клавишу полёта. Девятая заменит самую старую."
    override val doorsUnlocked = "Двери разблокированы"
    override val currentStyle = "Текущий стиль"
    override val connection = "Подключение"

    override val navFlight = "Полёт"
    override val navSystems = "Системы"
    override val navPilot = "Пилот"
    override val navActions = "Действия"
    override val navStyle = "Стиль"
    override val navLink = "Связь"

    override val armistice = "зона перемирия"

    override fun link(phase: LinkPhase) = when (phase) {
        LinkPhase.Live -> "Игра на связи"
        LinkPhase.Demo -> "Демо"
        LinkPhase.Connecting -> "Подключение"
        LinkPhase.Stale -> "Данные заморожены"
        LinkPhase.NeedsPassphrase -> "Нужна фраза"
        LinkPhase.WrongPassphrase -> "Неверная фраза"
        LinkPhase.GameNotReachable -> "Нет игры"
        LinkPhase.PcNotReachable -> "Нет ПК"
        LinkPhase.KeyRefused -> "Ключ отклонён"
    }

    override fun noShipTitle(phase: LinkPhase, hasPilot: Boolean) = when (phase) {
        LinkPhase.Live -> if (hasPilot) "Ожидание корабля" else "Игра в меню"
        LinkPhase.NeedsPassphrase -> "Нужна фраза доступа"
        LinkPhase.WrongPassphrase -> "Игра отклонила фразу доступа"
        LinkPhase.GameNotReachable -> "Игра не отвечает"
        LinkPhase.PcNotReachable -> "ПК не отвечает"
        LinkPhase.KeyRefused -> "Этот ключ доступа больше не действует"
        LinkPhase.Stale -> "Данные заморожены"
        LinkPhase.Connecting, LinkPhase.Demo -> "Подключение к игре"
    }

    override fun noShipHelp(phase: LinkPhase, hasPilot: Boolean) = when (phase) {
        LinkPhase.Live -> if (hasPilot) "Займите кресло пилота, и приборы оживут." else "Приборы оживут, когда загрузится мир."
        LinkPhase.NeedsPassphrase -> "Откройте «Связь» и введите фразу доступа из настроек игры."
        LinkPhase.WrongPassphrase -> "Проверьте фразу доступа в настройках игры и введите её ещё раз в разделе «Связь»."
        LinkPhase.GameNotReachable -> "Запустите игру, включите Game Telemetry и проверьте USB-кабель."
        LinkPhase.PcNotReachable -> "Запустите Control Deck Link на ПК, включите общий доступ и подключитесь к той же сети."
        LinkPhase.KeyRefused -> "Снова отсканируйте QR-код в Control Deck Link."
        LinkPhase.Stale -> "Игра перестала отправлять кадры."
        LinkPhase.Connecting, LinkPhase.Demo -> "Это займёт несколько секунд."
    }

    override val showDemo = "Показать демо"
    override val notReported = "Для этого транспорта игра не передаёт данные приборов. Клавиши по-прежнему работают."

    override val speed = "Скорость"
    override val heading = "Курс"
    override val hull = "Корпус"
    override val shield = "Щит"
    override val shields = "Щиты"
    override fun shieldFace(index: Int) = when (index) { 0 -> "Нос"; 1 -> "Корма"; 2 -> "Левый"; else -> "Правый" }
    override fun shieldFaceShort(index: Int) = when (index) { 0 -> "Н"; 1 -> "К"; 2 -> "Л"; else -> "П" }
    override val north = "С"
    override val east = "В"
    override val south = "Ю"
    override val west = "З"
    override fun threat(kind: ThreatKind) = when (kind) {
        ThreatKind.Missile -> "Ракета"
        ThreatKind.Collision -> "Столкновение"
        ThreatKind.HullCritical -> "Корпус критически повреждён"
        ThreatKind.Hit -> "Попадание"
        ThreatKind.ShieldDown -> "Щит пробит"
    }

    override val status = "Статус"
    override val allNormal = "Все системы в норме"

    override fun lamp(id: LampId) = when (id) {
        LampId.Power -> "Питание"
        LampId.Weapons -> "Оружие"
        LampId.Thrusters -> "Маневровые"
        LampId.Shields -> "Щиты"
        LampId.Cooling -> "Охлаждение"
        LampId.QuantumDrive -> "Квантовый двигатель"
        LampId.Radar -> "Радар"
        LampId.Proximity -> "Сближение"
        LampId.Hit -> "Попадание"
        LampId.Missile -> "Ракета"
    }

    override fun level(level: LampLevel) = when (level) {
        LampLevel.Nominal -> "норма"
        LampLevel.Off -> "выкл."
        LampLevel.Minor -> "внимание"
        LampLevel.Major -> "тревога"
        LampLevel.Unknown -> "нет данных"
    }

    override fun mode(mode: MasterMode) = when (mode) {
        MasterMode.Nav -> "NAV"
        MasterMode.Scm -> "SCM"
        MasterMode.Stealth -> "Stealth"
        MasterMode.Unknown -> "нет данных"
    }

    override val changingMode = "переключение"
    override val gear = "Шасси"
    override val vtol = "VTOL"

    override fun deploy(state: Deploy) = when (state) {
        Deploy.Deployed -> "выпущено"
        Deploy.Retracted -> "убрано"
        Deploy.Deploying -> "выпускается"
        Deploy.Retracting -> "убирается"
        Deploy.Unknown -> "нет данных"
    }

    override val onSurface = "На поверхности"
    override val doorsOpen = "Двери открыты"
    override val doorsClosed = "Двери закрыты"
    override val doorsLocked = "Двери заблокированы"
    override val lightsOn = "Свет включён"
    override val lightsOff = "Свет выключен"
    override val reserves = "Запас"
    override val hydrogen = "Водород"
    override val quantumFuel = "Квантовое топливо"
    override val boost = "Ускорение"
    override val boostOn = "Ускорение включено"
    override val altitude = "Высота"
    override val aboveGround = "Над поверхностью"
    override val verticalSpeed = "Вертикальная"
    override val gForce = "Перегрузка"
    override val peak = "пик"
    override val quantumDrive = "Квантовый двигатель"

    override fun quantum(phase: QuantumPhase) = when (phase) {
        QuantumPhase.Off -> "Привод выключен"
        QuantumPhase.Idle -> "Готов"
        QuantumPhase.Aligning -> "Выравнивание"
        QuantumPhase.Traveling -> "В прыжке"
        QuantumPhase.Cooldown -> "Охлаждение"
        QuantumPhase.Unknown -> "Нет данных"
    }

    override val target = "Цель"
    override val spooling = "Раскрутка"
    override val calibration = "Калибровка"
    override val timeLeft = "Прибытие через"

    override val power = "Питание"
    override val flightAssists = "Помощники полёта"
    override val weapons = "Оружие"
    override val weaponGroup = "Группа"
    override val weaponReady = "готово"
    override val weaponNotReady = "не готово"
    override val weaponNoPower = "нет питания"
    override val decoys = "Тепловые ловушки"
    override val noise = "Радиопомехи"
    override val gimbals = "Карданные подвесы"
    override val gimbalsLocked = "зафиксированы"
    override val gimbalsFree = "свободны"
    override val staggeredFire = "Попеременный огонь"
    override val on = "вкл."
    override val off = "выкл."

    override fun system(id: SystemId) = when (id) {
        SystemId.PowerPlant -> "Силовая установка"
        SystemId.Engines -> "Двигатели"
        SystemId.Weapons -> "Оружие"
        SystemId.ShieldGenerators -> "Щиты"
        SystemId.Coolers -> "Охладители"
        SystemId.Sensors -> "Радар"
        SystemId.LifeSupport -> "Жизнеобеспечение"
        SystemId.Gravity -> "Гравитация"
        SystemId.ShieldEmitters -> "Эмиттеры щитов"
        SystemId.Coupled -> "Связанный режим"
        SystemId.GSafe -> "G-Safe"
        SystemId.Esp -> "ESP"
        SystemId.GravityCompensation -> "Компенсация гравитации"
        SystemId.WindCompensation -> "Компенсация ветра"
        SystemId.CruiseControl -> "Круиз-контроль"
        SystemId.SpeedLimiter -> "Ограничитель скорости"
        SystemId.ProximityAssist -> "Помощь при сближении"
        SystemId.LandingAssist -> "Помощь при посадке"
        SystemId.Stability -> "Стабилизация"
    }

    override val systemsEmpty = "Системы корабля появятся, когда вы займёте кресло пилота."

    override val vitals = "Жизненные показатели"
    override val health = "Здоровье"
    override val oxygen = "Кислород"
    override val food = "Сытость"
    override val water = "Вода"
    override val pulse = "Пульс"
    override val bodyTemperature = "Температура тела"
    override val surroundings = "Окружение"
    override val air = "Воздух"
    override val airBreathable = "пригоден для дыхания"
    override val airNeedsHelmet = "нужен шлем"
    override val temperature = "Температура"
    override val pressure = "Давление"
    override val gravity = "Гравитация"
    override val radiation = "Радиация"
    override val balance = "Баланс"
    override val now = "Сейчас"

    override fun situation(s: Situation) = when (s) {
        Situation.OnFoot -> "Пешком"
        Situation.Eva -> "В открытом космосе"
        Situation.Seated -> "В кресле"
        Situation.Piloting -> "За штурвалом"
        Situation.Turret -> "В турели"
        Situation.CrewSeat -> "На посту экипажа"
        Situation.Unknown -> "Нет данных"
    }

    override val place = "Местоположение"
    override val placeUnknown = "Неизвестно"
    override val contract = "Контракт"
    override val contractEmpty = "Отметьте контракт в mobiGlas, и он появится здесь."
    override val objectivesDone = "Выполнено целей"
    override fun progress(done: Int, total: Int) = "$done из $total"
    override val pilotEmpty = "Данные пилота появятся, когда вы войдёте в мир игры."

    override val actionsEmpty = "Игра ещё не передала список действий. Включите Game Telemetry Actions в её настройках."
    override val holdToConfirm = "удерживайте"
    override val pin = "Закрепить"
    override val unpin = "Открепить"

    override fun press(result: PressResult) = when (result) {
        PressResult.Done -> "Выполнено"
        PressResult.DemoOnly -> "Демо, без игры"
        PressResult.HoldToConfirm -> "Удерживайте для подтверждения"
        PressResult.UnknownAction -> "Игра не знает такого действия"
        PressResult.NotAvailable -> "Сейчас недоступно"
        PressResult.TooFast -> "Слишком часто, подождите"
        PressResult.HoldNotAllowed -> "Нельзя удерживать"
        PressResult.Blocked -> "Заблокировано игрой"
        PressResult.WrongPassphrase -> "Неверная фраза"
        PressResult.NoConnection -> "Нет связи с игрой"
        PressResult.Failed -> "Не удалось"
    }

    override val otherActions = "Прочее"

    override val followShip = "Следовать за кораблём"
    override val followShipOn = "Стиль меняется сам, когда вы садитесь в корабль другого производителя."
    override val followShipOff = "Стиль зафиксирован. Нажмите «Следовать за кораблём», чтобы он снова менялся сам."

    override val connectTitle = "Подключить игру"
    override val connectSteps = listOf(
        "На ПК запустите Control Deck Link.",
        "В игре: Options, Comms, FOIP, VR & Head Tracking.",
        "Включите Game Telemetry и Game Telemetry Actions.",
        "Вставьте фразу доступа из того же раздела в Control Deck Link или введите её здесь.",
    )
    override val passphrase = "Фраза доступа"
    override val browserSteps = listOf(
        "На ПК запустите Control Deck Link и включите общий доступ.",
        "В игре: Options, Comms, FOIP, VR & Head Tracking. Включите Game Telemetry и Game Telemetry Actions.",
        "Вставьте фразу доступа из игры в Control Deck Link.",
        "Отсканируйте QR-код этим устройством. На iPad выберите «Поделиться» → «На экран „Домой“», чтобы открыть панель на весь экран.",
    )
    override val notLoaded = "Не удалось загрузить Control Deck с ПК. Проверьте, включён ли общий доступ, и обновите страницу."
    override val allNominal = "Все системы в норме"
    override val quantumShort = "Квант"
    override val accessKey = "Ключ доступа"
    override val aboutBrowserData = "Данные передаются внутри вашей домашней сети между ПК и этим устройством и больше никуда не отправляются. Соединение не зашифровано. Фраза доступа от игры остаётся на ПК."
    override val connect = "Подключить"
    override val demo = "Демо"
    override val language = "Язык"
    override val gameLanguage = "Локализация игры"
    override val gameLanguageMissing = "global.ini игры не найден. Скопируйте его на планшет или выберите файл."
    override val gameLanguageChoose = "Выбрать global.ini"
    override val gameLanguageChooseEnglish = "Выбрать английский global.ini"
    override val gameLanguageClear = "Очистить"
    override fun gameLanguageReady(file: String, terms: Int) = "Используется {file}: {terms} игровых строк".replace("{file}", file).replace("{terms}", grouped(terms.toLong()))
    override val effects = "Эффекты экрана"
    override val aboutTitle = "О приложении"
    override val aboutControl = "Control Deck считывает данные игры через официальный Telemetry API и отправляет действие, только когда вы нажимаете кнопку."
    override val aboutData = "Данные передаются по USB-кабелю между ПК и планшетом и больше никуда не отправляются. На планшете хранятся только фраза доступа и ваши настройки."
    override val aboutUnofficial = "Неофициальный фанатский проект. Roberts Space Industries и Cloud Imperium Games не поддерживают его и не одобряют."

    override val metersPerSecond = "м/с"
    override val kilometersPerSecond = "км/с"
    override val beatsPerMinute = "уд/мин"
    override val atmospheres = "атм"

    override fun distance(meters: Double): String = when {
        meters >= 1e9 -> "${decimal((meters / 1e9).toFloat())} млн км"
        meters >= 1e6 -> "${(meters / 1e6).roundToLong()} тыс. км"
        meters >= 1e3 -> "${decimal((meters / 1e3).toFloat())} км"
        else -> "${meters.roundToLong()} м"
    }

    override val demoPilot = "Демо-пилот"
    override val demoSeat = "Кресло пилота"
    override val demoWeaponGroup = "Всё оружие"
    override val demoContract = "Доставка медикаментов"
    override val demoObjective = "Забрать 3 ящика в Lorville"
}
