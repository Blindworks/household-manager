package com.household.manager.entitystate;

/**
 * Herkunftsintegration einer Entität.
 */
public enum EntitySource {
    KASA,
    TAPO,
    MEROSS,
    ZIGBEE,
    SHELLY,
    TASMOTA,
    AIRROHR,
    ALEXA,
    WEATHER,
    ANKER_SOLIX,
    /** Muellabfuhr-Termine aus dem Kalender-Abo. */
    WASTE,
    /** Wandtablet-App (Präsenzerkennung per Frontkamera). */
    TABLET,
    /** Nuki Smart Lock (Web API). */
    NUKI,
    /** Blink-Gesichtserkennung (blink-vision-Sidecar). */
    VISION,
    /** Tractive GPS-Haustiertracker (inoffizielle Cloud-API). */
    TRACTIVE,
    /** Haushaltskalender (interne Termine, event.calendar_reminder). */
    CALENDAR,
    /** Serverseitig berechnete Hinweise (z. B. Lüftungsempfehlung). */
    INSIGHT,
    /** Toni-Futtervorrat (interner Bestand, sensor.pet_food_toni_cans). */
    PET_FOOD,
    /** Vom Benutzer im UI angelegte Entität (kein externes Quellsystem). */
    MANUAL,
    /** Internet-Konnektivitäts- und Latenzmessung (interner Poller, kein externes Quellsystem). */
    NETWORK,
    /** Anwesenheitserkennung pro Person (TCP-Probe gegen Handy-IPs im WLAN). */
    PRESENCE,
    /** Blink-Kameras (Scharf-Status via blink-vision-Sidecar). */
    BLINK,
    /** Oeffentliche Ladesaeulen (inoffizielles EnBW-Backend), je Favorit sensor.charging_<stationId>_free. */
    CHARGING,
    /** Sonnenstand am Haushaltsstandort (sensor.sun; berechnet, keine externe Quelle). */
    SUN,
    /** Heizkoerperthermostate (Tapo KE100 am H100-Hub), je Thermostat drei Entitaeten. */
    THERMOSTAT,
    /** Bluetooth-Thermometer (ThermoBeacon/SensorBlue), empfangen ueber das Wandtablet; je Sensor Temperatur + Feuchte. */
    BLE,
    /** IKEA Dirigera-Hub (lokale API), je TIMMERFLOTTE-Sensor Temperatur + Feuchte. */
    DIRIGERA,
    /** Waeschetrocknung im Keller (berechnet aus Feuchte und Waschmaschine, keine externe Quelle). */
    LAUNDRY,
    /** Supermarkt-Angebote (berechnet aus Prospekten, je Person ein Schnäppchen-Zähler). */
    GROCERY,
    /** Regenradar am Haus (Bright Sky, DWD-Radarkomposit RV mit 2-h-Nowcast). */
    RAIN_RADAR,
    /** Blaulicht Bad Vilbel (Polizeimeldungen von Presseportal, Warnungen von NINA), Nacht-Briefing als Ereignisse. */
    BLAULICHT,
    /** Anmeldungen bei externen Diensten (Tractive, Blink, Alexa, Dirigera), je Dienst binary_sensor.account_login_<dienst>. */
    ACCOUNT_LOGIN,
    /** Tesla-Fahrzeug über Tessie (Akku, Reichweite, Laden, Schloss), Id hängt an der VIN. */
    TESLA,
    /** Washer and dryer on one plug, told apart from the power curve (sensor.washer_dryer). */
    WASHER_DRYER
}
