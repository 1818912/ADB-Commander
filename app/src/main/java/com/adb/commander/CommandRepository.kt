package com.adb.commander

data class AdbPreset(
    val title: String,
    val subtitle: String,
    val command: String,
    val requiresPackage: Boolean = false
)

data class CommandCategory(
    val name: String,
    val icon: String,
    val description: String,
    val items: List<AdbPreset>
)

object CommandRepository {
    val categories = listOf(
        CommandCategory(
            name = "Оптимизация и скорость",
            icon = "⚡",
            description = "Компиляция ART, очистка кэша, анимации, Doze и TRIM",
            items = listOf(
                AdbPreset("Быстрая компиляция всех приложений (Speed)", "Максимальный отклик и запуск без лагов", "cmd package compile -m speed -a"),
                AdbPreset("Профильная компиляция (Speed-Profile)", "Оптимальный баланс скорости и памяти", "cmd package compile -m speed-profile -a"),
                AdbPreset("Компиляция только одного пакета (Speed)", "Ускорить конкретное тяжёлое приложение", "cmd package compile -m speed -f {pkg}", requiresPackage = true),
                AdbPreset("Оптимизация флеш-памяти (fstrim)", "Ускорение чтения/записи NAND-памяти", "sm fstrim"),
                AdbPreset("Ускорить анимации в 2 раза (0.5x)", "Мгновенные переходы окон и шторок", "settings put global window_animation_scale 0.5 && settings put global transition_animation_scale 0.5 && settings put global animator_duration_scale 0.5"),
                AdbPreset("Полностью отключить анимации (0x)", "Максимальная резкость интерфейса", "settings put global window_animation_scale 0 && settings put global transition_animation_scale 0 && settings put global animator_duration_scale 0"),
                AdbPreset("Вернуть стандартные анимации (1.0x)", "Сброс скорости анимаций к заводским", "settings put global window_animation_scale 1 && settings put global transition_animation_scale 1 && settings put global animator_duration_scale 1"),
                AdbPreset("Очистить кэш всех приложений (до 10 ГБ)", "Освобождение временных файлов системы", "pm trim-caches 10000M"),
                AdbPreset("Очистить лог-буферы системы (logcat -c)", "Сброс накопленных системных журналов", "logcat -c")
            )
        ),
        CommandCategory(
            name = "Управление приложениями",
            icon = "📦",
            description = "Удаление bloatware, заморозка, права, фоновый режим",
            items = listOf(
                AdbPreset("Удалить для текущего пользователя", "Безопасное удаление системного мусора (--user 0)", "pm uninstall -k --user 0 {pkg}", requiresPackage = true),
                AdbPreset("Восстановить удалённый системный пакет", "Вернуть ранее удалённое системное приложение", "cmd package install-existing {pkg}", requiresPackage = true),
                AdbPreset("Заморозить приложение (Disable)", "Полностью отключить пакет без удаления данных", "pm disable-user --user 0 {pkg}", requiresPackage = true),
                AdbPreset("Разморозить приложение (Enable)", "Включить обратно замороженный пакет", "pm enable {pkg}", requiresPackage = true),
                AdbPreset("Принудительно остановить (Force Stop)", "Выгрузить процесс из оперативной памяти", "am force-stop {pkg}", requiresPackage = true),
                AdbPreset("Очистить данные и кэш пакета", "Полный сброс приложения до первого запуска", "pm clear {pkg}", requiresPackage = true),
                AdbPreset("Запретить работу в фоне (RUN_IN_BACKGROUND)", "Экономия батареи для прожорливых программ", "cmd appops set {pkg} RUN_IN_BACKGROUND ignore", requiresPackage = true),
                AdbPreset("Разрешить работу в фоне (Allow)", "Вернуть стандартный фоновый режим", "cmd appops set {pkg} RUN_IN_BACKGROUND allow", requiresPackage = true),
                AdbPreset("Запретить автозапуск / WakeLock", "Запретить приложению будить процессор", "cmd appops set {pkg} WAKE_LOCK ignore", requiresPackage = true),
                AdbPreset("Узнать путь к APK выбранного пакета", "Показать расположение файла на диске", "pm path {pkg}", requiresPackage = true),
                AdbPreset("Список всех установленных пакетов", "Вывести полные имена всех пакетов", "pm list packages"),
                AdbPreset("Список только отключённых пакетов", "Показать замороженные приложения", "pm list packages -d"),
                AdbPreset("Список сторонних (пользовательских) пакетов", "Показать только установленные вручную", "pm list packages -3")
            )
        ),
        CommandCategory(
            name = "Экран, герцовка и DPI",
            icon = "🖥️",
            description = "Плотность пикселей, разрешение, частота кадров и панели",
            items = listOf(
                AdbPreset("Узнать текущее разрешение экрана", "Показать физический и текущий размер", "wm size"),
                AdbPreset("Узнать текущий DPI (плотность)", "Показать значение density", "wm density"),
                AdbPreset("Компактный режим (DPI 420)", "Больше текста и элементов на экране", "wm density 420"),
                AdbPreset("Ультра-компактный режим (DPI 460)", "Мелкий интерфейс как на планшете", "wm density 460"),
                AdbPreset("Сбросить DPI на заводской", "Вернуть стандартный масштаб интерфейса", "wm density reset"),
                AdbPreset("Сбросить разрешение на заводское", "Вернуть стандартное разрешение экрана", "wm size reset"),
                AdbPreset("Форсировать 120 Гц (Peak Refresh Rate)", "Зафиксировать максимальную плавность", "settings put system peak_refresh_rate 120.0 && settings put system min_refresh_rate 120.0"),
                AdbPreset("Форсировать 90 Гц", "Баланс плавности и автономности", "settings put system peak_refresh_rate 90.0 && settings put system min_refresh_rate 90.0"),
                AdbPreset("Включить режим 60 Гц (Экономия)", "Снизить герцовку для продления работы АКБ", "settings put system peak_refresh_rate 60.0 && settings put system min_refresh_rate 60.0"),
                AdbPreset("Скрыть строку состояния (Status Bar)", "Полноэкранный режим без верхней шторки", "settings put global policy_control immersive.status=*"),
                AdbPreset("Скрыть нижнюю панель навигации", "Спрятать кнопки/полоску снизу", "settings put global policy_control immersive.navigation=*"),
                AdbPreset("Полный Immersive-режим (всё скрыто)", "Скрыть и верхнюю, и нижнюю панели", "settings put global policy_control immersive.full=*"),
                AdbPreset("Вернуть обычные панели (Сброс)", "Показать строку состояния и навигацию", "settings put global policy_control null*")
            )
        ),
        CommandCategory(
            name = "Батарея, питание и Doze",
            icon = "🔋",
            description = "Состояние АКБ, вольтаж, глубокий сон и энергосбережение",
            items = listOf(
                AdbPreset("Статус батареи, вольтаж и температура", "Подробный отчёт контроллера питания", "dumpsys battery"),
                AdbPreset("Принудительно включить глубокий сон (Doze)", "Перевести систему в режим максимального покоя", "dumpsys deviceidle force-idle"),
                AdbPreset("Вывести систему из режима Doze", "Вернуть обычный режим работы", "dumpsys deviceidle unforce"),
                AdbPreset("Проверить текущий статус Doze", "Узнать, спит ли устройство в фоне", "dumpsys deviceidle get deep"),
                AdbPreset("Включить системное энергосбережение", "Активировать режим Battery Saver", "settings put global low_power 1"),
                AdbPreset("Выключить системное энергосбережение", "Вернуть стандартный профиль питания", "settings put global low_power 0"),
                AdbPreset("Запретить зарядку (Тест / Блокировка АКБ)", "Остановить подачу тока на батарею", "dumpsys battery unplug"),
                AdbPreset("Сбросить симуляцию батареи", "Вернуть реальные показатели контроллера", "dumpsys battery reset")
            )
        ),
        CommandCategory(
            name = "Сеть, DNS и Wi-Fi",
            icon = "🌐",
            description = "Частный DNS без VPN, сетевые интерфейсы и пинг",
            items = listOf(
                AdbPreset("Включить AdGuard DNS (Блокировка рекламы)", "Private DNS без сторонних VPN-приложений", "settings put global private_dns_mode hostname && settings put global private_dns_specifier dns.adguard-dns.com"),
                AdbPreset("Включить Cloudflare DNS (1.1.1.1)", "Быстрый и приватный DNS-резолвер", "settings put global private_dns_mode hostname && settings put global private_dns_specifier one.one.one.one"),
                AdbPreset("Включить Google DNS (dns.google)", "Публичный DNS от Google", "settings put global private_dns_mode hostname && settings put global private_dns_specifier dns.google"),
                AdbPreset("Отключить Private DNS (Авто)", "Вернуть стандартный DNS провайдера", "settings put global private_dns_mode opportunistic"),
                AdbPreset("Проверить пинг до 8.8.8.8 (4 пакета)", "Проверка задержки и доступности интернета", "ping -c 4 8.8.8.8"),
                AdbPreset("IP-адрес Wi-Fi интерфейса (wlan0)", "Показать локальные IPv4/IPv6 адреса", "ip addr show wlan0"),
                AdbPreset("Таблица маршрутизации сети", "Показать шлюзы и сетевые маршруты", "ip route"),
                AdbPreset("Открыть ADB по Wi-Fi (порт 5555)", "Для подключения с ПК без провода", "setprop service.adb.tcp.port 5555 && stop adbd && start adbd")
            )
        ),
        CommandCategory(
            name = "Диагностика и железо",
            icon = "🔍",
            description = "Память RAM, процессор, датчики, разделы и свойства",
            items = listOf(
                AdbPreset("Использование оперативной памяти (RAM)", "Топ процессов по потреблению памяти", "dumpsys meminfo | head -n 45"),
                AdbPreset("Свободное место на разделах (df -h)", "Показать заполненность памяти устройства", "df -h"),
                AdbPreset("Температура процессора и датчиков", "Показания термальных зон устройства", "dumpsys thermalservice"),
                AdbPreset("Нагрузка на CPU (top -n 1)", "Моментальный снимок активных процессов", "top -n 1 -b | head -n 30"),
                AdbPreset("Версия Android, сборка и ядро", "Системные свойства прошивки и Linux-ядра", "getprop ro.build.display.id && uname -a"),
                AdbPreset("Модель устройства, бренд и процессор", "Аппаратные идентификаторы смартфона", "getprop ro.product.brand && getprop ro.product.model && getprop ro.board.platform"),
                AdbPreset("Список всех датчиков (сенсоров)", "Акселерометр, гироскоп, освещённость и др.", "dumpsys sensorservice | head -n 40"),
                AdbPreset("Текущий активный экран (Activity)", "Узнать, какое окно сейчас открыто поверх", "dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'")
            )
        ),
        CommandCategory(
            name = "Система и перезагрузка",
            icon = "⚙️",
            description = "Режимы перезагрузки, SELinux, вибрация и настройки",
            items = listOf(
                AdbPreset("Проверить статус SELinux", "Enforcing или Permissive", "getenforce"),
                AdbPreset("Текущий ID пользователя (whoami / id)", "Проверка от чьего имени идут команды", "id"),
                AdbPreset("Перезагрузить смартфон", "Обычная системная перезагрузка", "reboot"),
                AdbPreset("Перезагрузить в Recovery", "Вход в режим восстановления", "reboot recovery"),
                AdbPreset("Перезагрузить в Bootloader / Fastboot", "Вход в загрузчик для прошивки", "reboot bootloader"),
                AdbPreset("Перезагрузить системный интерфейс (SystemUI)", "Помогает при зависании шторки (нужен Root)", "pkill -f com.android.systemui")
            )
        )
    )
}
