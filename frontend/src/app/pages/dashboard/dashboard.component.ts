import { Component, HostListener, OnDestroy, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { AppearanceService } from '../../services/appearance.service';
import { RouterLink } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { EMPTY, Observable, Subscription, forkJoin, interval, merge, of, startWith, switchMap, timer } from 'rxjs';
import { catchError, finalize, map } from 'rxjs/operators';
import { NgxEchartsDirective, provideEchartsCore } from 'ngx-echarts';
import * as echarts from 'echarts/core';
import { LineChart, BarChart } from 'echarts/charts';
import { GridComponent, TooltipComponent, LegendComponent } from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import { WeatherService } from '../../services/weather.service';
import { EnergyLiveService } from '../../services/energy-live.service';
import { AnkerSolixService } from '../../services/ankersolix.service';
import { ViewModeService } from '../../services/view-mode.service';
import { TemperatureService } from '../../services/temperature.service';
import { EnergyLive } from '../../models/energy-live.model';
import { AnkerSolixLive } from '../../models/ankersolix.model';
import { WeatherOverview } from '../../models/weather.model';
import { CurrentTemperatureReading, TemperatureSensorSeries, TimeRange } from '../../models/temperature.model';
import { weatherSymbol, weatherMaterialSymbol } from '../../shared/weather-icon.util';
import { buildWeatherReport, WeatherReport } from '../../shared/weather-report.util';
import { TABLET_VIEWS } from '../../shared/tablet-views';
import {
  ClimateView,
  SensorDetail,
  buildClimateView,
  buildSensorDetail
} from '../../shared/temperature-comfort.util';
import { EnergyFlowComponent } from '../../components/energy-flow/energy-flow.component';
import { LaundryPromptComponent } from '../../components/laundry-prompt/laundry-prompt.component';
import { DogModeScreenComponent } from '../../components/dog-mode-screen/dog-mode-screen.component';
import {
  DOG_MODE_ENTITY_ID,
  DogModeClimate,
  EMPTY_DOG_MODE_CLIMATE,
  buildDogModeClimate,
  isDogModeActive
} from '../../shared/dog-mode.util';
import { WasteCollectionService } from '../../services/waste-collection.service';
import { buildWasteInsights, WASTE_DONE_HOUR } from '../../shared/waste-insight.util';
import { CalendarService } from '../../services/calendar.service';
import { buildCalendarInsights } from '../../shared/calendar-insight.util';
import { InsightService } from '../../services/insight.service';
import { buildVentilationInsight } from '../../shared/ventilation-insight.util';
import { buildRainRadarView, RainRadarView } from '../../shared/rain-radar-view.util';
import { buildRainRadarDetail, RainRadarDetail } from '../../shared/rain-radar-detail.util';
import { RainRadarService } from '../../services/rain-radar.service';
import { buildLockBatteryInsight, buildTrackerBatteryInsight } from '../../shared/battery-insight.util';
import { buildDoorInsights, buildWindowInsights } from '../../shared/door-insight.util';
import {
  BALCONY_DOOR_ENTITY_ID,
  BEDROOM_TEMPERATURE_ENTITY_ID,
  buildBalconyColdInsight
} from '../../shared/balcony-cold-insight.util';
import { buildApplianceInsights, checkApplianceRun } from '../../shared/appliance-insight.util';
import { buildReminderInsights } from '../../shared/reminder-insight.util';
import { buildAccountLoginInsights } from '../../shared/account-login-insight.util';
import { EntityStateService } from '../../services/entity-state.service';
import { EntityState, SWITCH_TILE_KEY, TileVisibility } from '../../models/entity-state.model';
import { VentilationAssessment } from '../../models/ventilation.model';
import { HubInsight } from '../../shared/hub-insight.model';
import { AgentService } from '../../services/agent.service';
import { AgentSummary } from '../../models/agent.model';
import { buildAgentInsight } from '../../shared/agent-insight.util';
import { GroceryService } from '../../services/grocery.service';
import { TeslaService } from '../../services/tesla.service';
import { TeslaStatus } from '../../models/tesla.model';
import { buildTeslaChargingInsight } from '../../shared/tesla-charging-insight.util';
import { BlaulichtService } from '../../services/blaulicht.service';
import { BlaulichtBriefing } from '../../models/blaulicht.model';
import { buildBlaulichtInsight } from '../../shared/blaulicht-view.util';
import { loadHiddenBlaulichtEvents } from '../../shared/blaulicht-hidden.util';
import { BlaulichtDialogComponent } from '../../components/blaulicht-dialog/blaulicht-dialog.component';
import { GrocerySummary, GrocerySummaryItem } from '../../models/grocery.model';
import { buildGroceryInsight, visibleGroceryItems } from '../../shared/grocery-insight.util';
import { groceryItemKey, HiddenGroceryDeals, loadHiddenGroceryDeals, saveHiddenGroceryDeals } from '../../shared/grocery-hidden.util';
import { formatBasePrice, formatReference, formatValidity } from '../../shared/grocery-format.util';
import { AuthService } from '../../services/auth.service';
import { SwitchService } from '../../services/switch.service';
import { SwitchEntity } from '../../models/switch.model';
import { ModeService } from '../../services/mode.service';
import { ModeQuickAccessService } from '../../services/mode-quick-access.service';
import { SystemService } from '../../services/system.service';
import { ModeEntity } from '../../models/mode.model';
import { SwitchListComponent } from '../../components/switch-list/switch-list.component';
import { NukiService } from '../../services/nuki.service';
import { LaundryService } from '../../services/laundry.service';
import { LaundryState } from '../../models/laundry.model';
import { buildLaundryInsight, loadHiddenDryingSession, saveHiddenDryingSession } from '../../shared/laundry-insight.util';
import { NukiLock, NukiLockActionType } from '../../models/nuki.model';
import { PowerConsumerService } from '../../services/power-consumer.service';
import { PowerConsumer, PowerHistory, PowerRange } from '../../models/power-consumer.model';
import { TractiveService } from '../../services/tractive.service';
import { TractivePet, TractiveWalk } from '../../models/tractive.model';
import { ZigbeeService } from '../../services/zigbee.service';
import { ZigbeeHealth } from '../../models/zigbee.model';
import { PetSupplyService } from '../../services/pet-supply.service';
import { PetSupply } from '../../models/pet-supply.model';
import { PresenceService } from '../../services/presence.service';
import { PresencePersonStatus, PresenceStatusResponse } from '../../models/presence.model';
import { formatDate, formatNumber } from '@angular/common';
import { iconOffVariant } from '../../shared/icon-off.util';
import { PetSupplyTone, petSupplyBarWidth as petSupplyLevelBarWidth, petSupplyIcon as petSupplyLevelIcon, petSupplyTone as petSupplyLevelTone, worstPetSupplyTone } from '../../shared/pet-supply-level.util';
import { PurchasePreset, correctionDelta, purchasePresets, stepAmount } from '../../shared/pet-supply-entry.util';
import {
  groupWalksByDay as groupWalks,
  walkDistance as formatWalkDistance,
  walkDuration as formatWalkDuration,
  walkTimeRange as formatWalkTimeRange
} from '../../shared/walk-format.util';
import {
  ActivationCheck,
  buildConsumerCheck,
  buildContactCheck,
  failedCheck,
  loadingCheck
} from '../../shared/mode-activation-check.util';

// LegendComponent: ohne Legende ist bei zwei Linien nicht erkennbar, welche welche ist.
echarts.use([LineChart, BarChart, GridComponent, TooltipComponent, LegendComponent, CanvasRenderer]);

/**
 * Dashboard component - "Lumina" Wand-Dashboard.
 * Vollflaechige Kommandozentrale im Kiosk-Stil: grosse Uhr, Wetter, Kacheln fuer
 * Schalter und Verbraucher, Szenen, Intelligence Hub, Live-Energie-Ring
 * und Modus-Schnellaktionen.
 *
 * Echte Daten: Uhr, Wetter (WeatherService), Live-Energie (EnergyLiveService),
 * Aussentemperaturen, Schalter, Verbraucher, Modi, Müllabfuhr, Türkontakte und
 * Türschloss.
 */
@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [CommonModule, RouterLink, FormsModule, EnergyFlowComponent, SwitchListComponent, NgxEchartsDirective, DogModeScreenComponent, LaundryPromptComponent, BlaulichtDialogComponent],
  providers: [provideEchartsCore({ echarts })],
  templateUrl: './dashboard.component.html',
  // Zweite Datei fuer den Vorrats-Dialog: das anyComponentStyle-Budget gilt pro
  // Datei, und dashboard.component.scss steht kurz vor der Fehlergrenze.
  styleUrls: ['./dashboard.component.scss', './dashboard-pet-supply-dialog.scss', './dashboard-grocery-dialog.scss', './dashboard-weather-dialog.scss']
})
export class DashboardComponent implements OnInit, OnDestroy {
  private readonly weatherService = inject(WeatherService);
  /** Hell/Dunkel gilt global (Admin -> Darstellung); das Wandtablet wechselt beim naechsten Abgleich mit. */
  readonly lightTheme$ = inject(AppearanceService).isLight$;
  private readonly energyLiveService = inject(EnergyLiveService);
  private readonly ankerSolixService = inject(AnkerSolixService);
  private readonly temperatureService = inject(TemperatureService);
  private readonly insightService = inject(InsightService);
  private readonly switchService = inject(SwitchService);
  private readonly modeService = inject(ModeService);
  private readonly modeQuickAccessService = inject(ModeQuickAccessService);
  private readonly systemService = inject(SystemService);
  private readonly wasteService = inject(WasteCollectionService);
  private readonly calendarService = inject(CalendarService);
  private readonly nukiService = inject(NukiService);
  private readonly laundryService = inject(LaundryService);
  private readonly powerConsumerService = inject(PowerConsumerService);
  private readonly tractiveService = inject(TractiveService);
  private readonly zigbeeService = inject(ZigbeeService);
  private readonly entityStateService = inject(EntityStateService);
  private readonly rainRadarService = inject(RainRadarService);
  private readonly petSupplyService = inject(PetSupplyService);
  private readonly presenceService = inject(PresenceService);
  private readonly agentService = inject(AgentService);
  private readonly groceryService = inject(GroceryService);
  private readonly teslaService = inject(TeslaService);
  private readonly blaulichtService = inject(BlaulichtService);
  private readonly authService = inject(AuthService);

  /**
   * Umschalter zwischen Website- und Tablet-Ansicht. Er blendet nur den Header
   * aus und ein - der Inhalt des Dashboards ist in beiden Ansichten derselbe
   * (Nutzerentscheidung 2026-09-27).
   */
  readonly viewMode = inject(ViewModeService);

  /**
   * Einstiege in die Tablet-Unteransichten. In der Tablet-Ansicht fehlt der
   * Header komplett, deshalb ist diese Leiste dort der einzige Weg weg vom
   * Dashboard – und jede verlinkte Seite braucht einen eigenen Zurueck-Knopf.
   * Sie steht in beiden Ansichten, weil sich deren Inhalt nicht unterscheidet.
   * Ein weiterer Eintrag kostet genau eine Zeile.
   */
  readonly tabletViews = TABLET_VIEWS;

  private clockSubscription?: Subscription;
  private weatherSubscription?: Subscription;
  private liveSubscription?: Subscription;
  private statusSubscription?: Subscription;
  private temperatureSubscription?: Subscription;
  private ventilationSubscription?: Subscription;
  private rainRadarSubscription?: Subscription;
  private rainRadarDetailSubscription?: Subscription;
  private ankerSubscription?: Subscription;
  private switchSubscription?: Subscription;
  private modeSubscription?: Subscription;
  private switchFollowUpSubscription?: Subscription;
  private quickAccessSubscription?: Subscription;
  private wasteSubscription?: Subscription;
  private calendarSubscription?: Subscription;
  private nukiSubscription?: Subscription;
  private consumerSubscription?: Subscription;
  private petSubscription?: Subscription;
  private zigbeeHealthSubscription?: Subscription;
  private doorSubscription?: Subscription;
  private applianceSubscription?: Subscription;
  private laundrySubscription?: Subscription;
  private petSupplySubscription?: Subscription;
  private presenceSubscription?: Subscription;
  private agentSubscription?: Subscription;
  private blaulichtSubscription?: Subscription;
  private grocerySubscription?: Subscription;
  private teslaChargingSubscription?: Subscription;

  /** Umfang des SVG-Rings (r = 40 -> 2*pi*40). */
  private static readonly RING_CIRCUMFERENCE = 251.2;
  /** Hausverbrauch, der den Verbrauchs-Ring komplett fuellt (5 kW). */
  private static readonly CONSUMPTION_MAX_WATT = 5000;
  /** PV-Erzeugung, die den PV-Ring komplett fuellt (2 kW). */
  private static readonly PV_MAX_WATT = 2000;
  /** Netzbezug, der den Bezugs-Ring komplett fuellt (5 kW). */
  private static readonly GRID_MAX_WATT = 5000;
  /** Aktualisierungsintervall der Temperaturmesswerte (60 s). */
  private static readonly CLIMATE_REFRESH_MS = 60000;
  /** Anzahl der Schalter auf der Kachel; alle weiteren stehen im Dialog. */
  private static readonly SWITCH_TILE_LIMIT = 12;
  /** Aktualisierungsintervall der Schalter-Kachel (30 s). */
  private static readonly SWITCH_REFRESH_MS = 30000;
  /** Aktualisierungsintervall der Modus-Leiste (30 s; Flows schalten Modi auch von aussen). */
  private static readonly MODE_REFRESH_MS = 30000;
  /**
   * Nachlade-Zeitpunkte der Schalter-Kachel nach einem Moduswechsel. Die Flows, die an
   * einem Modus haengen, laufen asynchron und schalten Funkgeraete — ein sofortiger
   * Abruf saehe noch den alten Stand, deshalb ein frueher und ein spaeter Nachzug.
   */
  private static readonly SWITCH_FOLLOW_UP_AFTER_MODE_MS = [1500, 5000] as const;
  /** Farbton je Modus-Position (bestehende lumina__mode-Varianten); error traegt der Reboot-Button. */
  private static readonly MODE_TONES = ['primary', 'tertiary', 'neutral', 'neutral'] as const;
  /** Wartezeit nach dem Reboot, bevor das Reload-Polling beginnt. */
  private static readonly REBOOT_POLL_DELAY_MS = 15000;
  /** Abstand der Erreichbarkeits-Checks waehrend des Neustarts. */
  private static readonly REBOOT_POLL_INTERVAL_MS = 5000;
  /** Haelt die Muell-Meldung ueber den Tag hinweg aktuell (z. B. bei geaenderten Einstellungen). */
  private static readonly WASTE_REFRESH_MS = 3600000;
  /** Kalender-Hub-Eintraege alle 5 Minuten auffrischen (Termine aendern sich haeufiger als Muell). */
  private static readonly CALENDAR_REFRESH_MS = 300000;
  /** Mindestdauer der Ladeanzeige im Hub-Kopf, damit ein Neuladen sichtbar ist. */
  static readonly HUB_RELOAD_MIN_INDICATOR_MS = 800;
  private static readonly DAY_MS = 86400000;
  /** Aktualisierungsintervall der Türschloss-Kachel (30 s). */
  private static readonly NUKI_REFRESH_MS = 30000;
  /** Aktualisierungsintervall der Tuer-offen-Hinweise im Hub (30 s). */
  private static readonly DOOR_REFRESH_MS = 30000;
  /** Wie die Tuerkarten: die Helfer aendern sich selten, 30 s reichen. */
  private static readonly APPLIANCE_REFRESH_MS = 30000;
  private static readonly LAUNDRY_REFRESH_MS = 30000;
  /** Anzahl der Verbraucher in der Energiefluss-Kachel; alle weiteren stehen im Dialog. */
  private static readonly CONSUMER_TILE_LIMIT = 3;
  /** Aktualisierungsintervall der Verbraucher-Kachel (30 s). */
  private static readonly CONSUMER_REFRESH_MS = 30000;
  private static readonly PETS_REFRESH_MS = 60000;
  /** Aktualisierungsintervall der Zigbee-Health-Kachel (60 s; das Wandtablet laedt die Seite nur einmal). */
  private static readonly ZIGBEE_HEALTH_REFRESH_MS = 60000;
  /** Aktualisierungsintervall der Vorrats-Kacheln (10 min; die Bestaende aendern sich zweimal am Tag). */
  private static readonly PET_SUPPLY_REFRESH_MS = 600000;
  /** Anwesenheits-Kachel: 30-s-Rhythmus wie der Backend-Poller. */
  private static readonly PRESENCE_REFRESH_MS = 30000;
  /** Offene Vorschlaege des Hausverstands. */
  private static readonly AGENT_REFRESH_MS = 60_000;
  private static readonly BLAULICHT_REFRESH_MS = 300_000;
  /** Supermarkt-Schnaeppchen: die Daten aendern sich nur nach dem naechtlichen Lauf. */
  private static readonly GROCERY_REFRESH_MS = 600_000;
  /** Reads the backend's last Tesla state (no request to the car). */
  private static readonly TESLA_CHARGING_REFRESH_MS = 60_000;

  /** Aktuelle Uhrzeit als Date, sekuendlich aktualisiert. */
  now = new Date();

  weather: WeatherOverview | null = null;
  weatherDialogOpen = false;
  /** Inhalt des Wetterberichts; `null`, solange noch nie Wetterdaten ankamen. */
  weatherReport: WeatherReport | null = null;
  weatherError = false;

  energyLive: EnergyLive | null = null;
  liveStatus: 'disconnected' | 'connecting' | 'connected' | 'error' = 'disconnected';

  /** Anker-Speicher-Live-Werte fuer den Energiefluss-Dialog (nur waehrend geoeffnet aktiv). */
  ankerLive: AnkerSolixLive | null = null;
  /** True, wenn der Energiefluss-Dialog geoeffnet ist. */
  flowDialogOpen = false;

  climate: ClimateView = { outdoor: [], weatherLabel: '--', rows: [] };
  /** Regenradar in der Kopfzeile; null = keine Aussage (Entität fehlt oder unavailable). */
  rainRadar: RainRadarView | null = null;
  /** Regenradar-Dialog offen; der Inhalt kommt nach, `rainRadarDetail` bleibt bis dahin `null`. */
  rainRadarDialogOpen = false;
  rainRadarDetail: RainRadarDetail | null = null;
  rainRadarDetailError: string | null = null;

  /** Zuletzt geladene Rohmesswerte; Quelle des Sensor-Detaildialogs. */
  private currentTemperatures: CurrentTemperatureReading[] = [];
  /** Sensor, dessen Detailwerte gerade angezeigt werden (null = Dialog zu). */
  sensorDetail: SensorDetail | null = null;
  /** Gewählter Zeitraum des Sensor-Verlaufs. */
  sensorHistoryRange: TimeRange = 'DAY';
  /** ECharts-Optionen des Sensor-Verlaufs. */
  sensorHistoryOptions: Record<string, unknown> | null = null;
  /** True, wenn im gewählten Zeitraum keine Messpunkte vorliegen. */
  sensorHistoryEmpty = false;
  sensorHistoryError: string | null = null;

  /** Auswählbare Zeiträume des Sensor-Verlaufs. */
  readonly sensorHistoryRanges: { value: TimeRange; label: string }[] = [
    { value: 'DAY', label: '24 Stunden' },
    { value: 'WEEK', label: '7 Tage' },
    { value: 'MONTH', label: '30 Tage' }
  ];

  /** Meistgenutzte Schalter fuer die Kachel. */
  topSwitches: SwitchEntity[] = [];
  /** Alle Schalter; nur geladen, solange der Schalter-Dialog offen ist. */
  allSwitches: SwitchEntity[] = [];
  /** True, wenn der Schalter-Dialog geoeffnet ist. */
  switchDialogOpen = false;
  /** Entity-IDs mit laufendem Schaltbefehl (verhindert Doppelklicks). */
  readonly pendingSwitchIds = new Set<string>();
  switchError: string | null = null;
  /** Entität, deren Schalten gerade auf Bestätigung wartet (null = Dialog zu). */
  confirmSwitch: SwitchEntity | null = null;
  /** Liste mit genau dem zu bestätigenden Schalter für app-switch-list. */
  confirmSwitchList: SwitchEntity[] = [];

  /** Größte Stromverbraucher für die Kachel. */
  topConsumers: PowerConsumer[] = [];
  /** Alle Verbraucher; nur gefüllt, solange der Verbraucher-Dialog offen ist. */
  allConsumers: PowerConsumer[] = [];
  /** True, wenn der Verbraucher-Dialog geöffnet ist. */
  consumerDialogOpen = false;
  /**
   * Klappzustand der Verbraucherzeilen in der Energiefluss-Kachel. Standardmäßig
   * zu, damit der Intelligence Hub darüber Platz behält; nicht gespeichert.
   */
  consumersExpanded = false;

  /** Verbraucher, dessen Verlauf gerade angezeigt wird (null = Dialog zu). */
  historyConsumer: PowerConsumer | null = null;
  /** Gewählter Zeitraum des Verlaufs. */
  historyRange: PowerRange = 'DAY';
  /** ECharts-Optionen des Verlaufs. */
  historyOptions: Record<string, unknown> | null = null;
  /** True, wenn für den Zeitraum noch keine Messpunkte vorliegen. */
  historyEmpty = false;
  historyError: string | null = null;

  /** Auswählbare Zeiträume des Verlaufs. */
  readonly historyRanges: { value: PowerRange; label: string }[] = [
    { value: 'DAY', label: '24 Stunden' },
    { value: 'WEEK', label: '7 Tage' },
    { value: 'MONTH', label: '30 Tage' }
  ];


  /**
   * Hinweise des Intelligence Hub; Komposition und Reihenfolge baut
   * {@link rebuildInsights}. Leer = keine Hinweise, der Hub zeigt eine Ruhemeldung.
   */
  insights: HubInsight[] = [];

  /** true, solange ein per Knopf ausgeloestes Neuladen des Hub laeuft. */
  hubReloading = false;
  private hubReloadSubscription?: Subscription;

  /** Zuletzt gebaute Muell-Meldungen, je Termin eine; leer = nichts steht an. */
  private wasteInsights: HubInsight[] = [];
  /** Karte "Hausverstand"; null = keine offenen Vorschlaege. */
  agentInsight: HubInsight | null = null;
  blaulichtInsight: HubInsight | null = null;
  blaulichtBriefing: BlaulichtBriefing | null = null;
  blaulichtDialogOpen = false;
  groceryInsight: HubInsight | null = null;
  /** Tesla charging or finished charging; null otherwise. */
  private teslaChargingInsight: HubInsight | null = null;
  /** Schnaeppchen der Hub-Karte; der Dialog zeigt genau diese Liste (auch nach einem Refresh). */
  groceryItems: GrocerySummaryItem[] = [];
  /** Davon auf diesem Geraet ausgeblendete, noch laufende Angebote. */
  hiddenGroceryItems: GrocerySummaryItem[] = [];
  groceryDialogOpen = false;
  private grocerySummary: GrocerySummary | null = null;
  private hiddenGroceryDeals: HiddenGroceryDeals = loadHiddenGroceryDeals();
  /** Zuletzt gebaute Kalender-Eintraege (max. 3). */
  private calendarInsights: HubInsight[] = [];
  /** Zuletzt gebaute Lueftungs-Karte; null = keine Empfehlung. */
  private ventilationInsight: HubInsight | null = null;
  /** Zuletzt gebaute Tracker-Akku-Warnung; null = alle Akkus ausreichend. */
  private trackerBatteryInsight: HubInsight | null = null;
  private lockBatteryInsight: HubInsight | null = null;
  /** Zuletzt gebaute Tuer-offen-Karten (Haustuer/Terrassentuer); leer = alles zu. */
  private doorInsights: HubInsight[] = [];
  /** Karten fuer fertige Maschinen; gesetzt von den Flows ueber Helfer-Entitaeten. */
  private applianceInsights: HubInsight[] = [];
  private laundryInsight: HubInsight | null = null;
  private laundryState: LaundryState | null = null;
  private hiddenDryingSession: string | null = loadHiddenDryingSession();

  /**
   * Letzter geladener Stand der manuellen Helfer. Wird beim Wegtippen gebraucht,
   * um das Ziel neu aufzuloesen, statt einer festgehaltenen Kopie zu vertrauen.
   */
  private applianceEntities: EntityState[] = [];
  /** Karten fuer abgelaufene Anmeldungen externer Dienste (Admin → Konten). */
  private accountLoginInsights: HubInsight[] = [];
  /** Meross-Leistungssensoren: zeigen auf der Lauf-Karte, ob die Steckdose erreichbar ist. */
  private appliancePowerSensors: EntityState[] = [];
  /** `sensor.washer_dryer`: tells the washer card whether the shared plug runs the dryer. */
  private washerDryerEntities: EntityState[] = [];

  /** Haus-Modi der Fussleiste, vom Backend geladen. */
  modes: ModeEntity[] = [];
  /**
   * Helfer mit gerade offenem Zeitfenster (Modi UND gewoehnliche Helfer), fertig vom
   * Backend (`GET /v1/mode-quick-access/due`). Eigene Liste neben `modes`, weil ein
   * gewoehnlicher Helfer in der Modus-Leiste nie auftaucht.
   */
  quickAccessEntities: ModeEntity[] = [];
  /** Entity-IDs mit laufendem Modus-Schaltbefehl (verhindert Doppelklicks). */
  readonly pendingModeIds = new Set<string>();
  modeError: string | null = null;
  /** Temperaturen fuer den Dog-Mode-Screen, mit jedem Klima-Refresh neu gebaut. */
  dogModeClimate: DogModeClimate = EMPTY_DOG_MODE_CLIMATE;

  /**
   * Modi mit Aktivierungs-Checks (Fenster/Türen, Großverbraucher): beim
   * Einschalten öffnet ein Dialog statt direkt zu schalten. Reiner UI-Schutz —
   * Telegram, Flows und API schalten unverändert direkt (Muster confirmRequired).
   */
  private static readonly CHECKED_MODE_IDS = new Set([
    'input_boolean.manual_toni_allein',
    'input_boolean.manual_abwesend'
  ]);

  /** Modus, für den der Aktivierungs-Check-Dialog offen ist; null = geschlossen. */
  modeCheckMode: ModeEntity | null = null;
  modeCheckContacts: ActivationCheck = loadingCheck();
  modeCheckConsumers: ActivationCheck = loadingCheck();

  /** True, solange der Reboot-Bestätigungsdialog offen ist. */
  rebootConfirm = false;
  /** True ab bestätigtem Reboot bis zum automatischen Neuladen der Seite. */
  rebootInProgress = false;
  /** Erreichbarkeits-Polling nach dem Reboot (lädt die Seite neu). */
  private rebootPollSubscription?: Subscription;

  /** Nuki-Schlösser für die Türschloss-Kachel. */
  nukiLocks: NukiLock[] = [];
  /** True, solange noch keine Nuki-Antwort vorliegt (unterscheidet "lädt" von "keine Schlösser"). */
  nukiLoading = true;
  nukiError: string | null = null;
  /** Smartlock-IDs mit laufender Aktion (verhindert Doppelklicks). */
  readonly pendingNukiIds = new Set<number>();
  /** Zu bestätigende Aktion (Entsperren/Tür öffnen); null = kein Dialog offen. */
  nukiConfirm: { lock: NukiLock; action: NukiLockActionType } | null = null;
  /**
   * True, solange die Türschloss-Kachel ausgefahren ist. Sie steht standardmäßig
   * zusammengeschrumpft (nur Symbol), fährt per Klick aus und klappt danach von
   * selbst wieder zu. Kein Timer beim Start: ein offener setTimeout aus ngOnInit
   * würde jeden fakeAsync-Test des Dashboards mit "timer still in the queue" brechen.
   */
  nukiExpanded = false;

  /**
   * True, wenn die Modus-Leiste ausgeklappt ist. Bewusst nur im Speicher und
   * eingeklappt startend - wie nukiExpanded: die Leiste soll auf dem Wandtablet
   * im Ruhezustand nur zeigen, WAS laeuft, nicht alle Schaltflaechen.
   */
  modesExpanded = false;
  private modesCollapseTimer: ReturnType<typeof setTimeout> | null = null;
  /** Wartezeit, bis eine ausgefahrene Fusszeilen-Kachel von selbst wieder zuklappt. */
  private static readonly CARD_COLLAPSE_DELAY_MS = 6000;
  private nukiCollapseTimer: ReturnType<typeof setTimeout> | null = null;

  /**
   * True, solange die Toni-Kachel ausgefahren ist. Sie fasst Hund und Vorraete
   * zusammen und verhaelt sich wie die Tuerschloss-Kachel: zusammengeschrumpft
   * nur das Symbol, per Klick aus, danach von selbst wieder zu. Kein Timer beim
   * Start - siehe nukiExpanded.
   */
  toniExpanded = false;
  private toniCollapseTimer: ReturnType<typeof setTimeout> | null = null;

  /** Haustiere fuer die Zu-Hause-Kachel; leer = Kachel wird nicht gerendert. */
  pets: TractivePet[] = [];
  /** True, solange der Spaziergänge-Dialog offen ist. */
  walksDialogOpen = false;
  /** Ein Abschnitt pro Hund im Spaziergänge-Dialog. */
  walkSections: PetWalkSection[] = [];
  /** Verwirft verspätete Antworten eines bereits geschlossenen Dialogs. */
  private walksRequestId = 0;

  /** Zustand der Zigbee-Anbindung; null = noch kein Ergebnis (vor dem ersten Abruf). */
  zigbeeHealth: ZigbeeHealth | null = null;

  /** Toni-Futtervorrat; null = Kachel wird nicht gerendert. */
  petSupplies: PetSupply[] = [];

  /** Erfassungs-Dialog der Vorrats-Kacheln (Einkauf zubuchen, Bestand korrigieren). */
  /**
   * Der Dialog haelt nur den SCHLUESSEL, nicht das Vorratsobjekt: der
   * 10-Minuten-Refresh laeuft weiter, waehrend der Dialog offen ist, und eine
   * festgehaltene Kopie waere danach veraltet (Regel aus confirmToggle).
   */
  petSupplyDialogKey: string | null = null;
  petSupplyPurchaseAmount: number | null = null;
  petSupplyPurchaseNote = '';
  petSupplyCorrectionAmount: number | null = null;
  petSupplyCorrectionNote = '';
  petSupplySaving = false;
  petSupplyError: string | null = null;
  petSupplySuccess: string | null = null;

  /** Anwesenheits-Status; null = Kachel wird nicht gerendert. */
  presence: PresenceStatusResponse | null = null;

  ngOnInit(): void {
    this.startClock();
    this.loadWeather();
    this.startLiveStream();
    this.startClimateRefresh();
    this.startSwitchRefresh();
    this.startConsumerRefresh();
    this.startModeRefresh();
    this.startQuickAccessRefresh();
    this.startWasteRefresh();
    this.startCalendarRefresh();
    this.startVentilationRefresh();
    this.startRainRadarRefresh();
    this.startNukiRefresh();
    this.startPetRefresh();
    this.startZigbeeHealthRefresh();
    this.startDoorRefresh();
    this.startApplianceRefresh();
    this.startLaundryRefresh();
    this.startPetSupplyRefresh();
    this.startPresenceRefresh();
    this.startAgentRefresh();
    this.startBlaulichtRefresh();
    this.startGroceryRefresh();
    this.startTeslaChargingRefresh();
  }

  ngOnDestroy(): void {
    this.clearNukiCollapseTimer();
    this.clearToniCollapseTimer();
    this.clearModesCollapseTimer();
    this.clockSubscription?.unsubscribe();
    this.weatherSubscription?.unsubscribe();
    this.liveSubscription?.unsubscribe();
    this.statusSubscription?.unsubscribe();
    this.temperatureSubscription?.unsubscribe();
    this.ventilationSubscription?.unsubscribe();
    this.rainRadarSubscription?.unsubscribe();
    this.rainRadarDetailSubscription?.unsubscribe();
    this.switchSubscription?.unsubscribe();
    this.modeSubscription?.unsubscribe();
    this.switchFollowUpSubscription?.unsubscribe();
    this.quickAccessSubscription?.unsubscribe();
    this.wasteSubscription?.unsubscribe();
    this.calendarSubscription?.unsubscribe();
    this.nukiSubscription?.unsubscribe();
    this.consumerSubscription?.unsubscribe();
    this.petSubscription?.unsubscribe();
    this.zigbeeHealthSubscription?.unsubscribe();
    this.doorSubscription?.unsubscribe();
    this.applianceSubscription?.unsubscribe();
    this.laundrySubscription?.unsubscribe();
    this.petSupplySubscription?.unsubscribe();
    this.presenceSubscription?.unsubscribe();
    this.agentSubscription?.unsubscribe();
    this.blaulichtSubscription?.unsubscribe();
    this.grocerySubscription?.unsubscribe();
    this.teslaChargingSubscription?.unsubscribe();
    this.rebootPollSubscription?.unsubscribe();
    this.hubReloadSubscription?.unsubscribe();
    this.clearNukiCollapseTimer();
    this.clearToniCollapseTimer();
    this.closeFlowDialog();
    this.energyLiveService.disconnect();
  }

  /**
   * Oeffnet den Energiefluss-Dialog und abonniert dafuer den Anker-Live-Stream.
   * Der EnergyLive-Stream laeuft bereits fuer die Gauges und wird an den Dialog
   * durchgereicht, sodass pro Seite nur ein Abonnent je Live-Service existiert.
   */
  openFlowDialog(): void {
    if (this.flowDialogOpen) {
      return;
    }
    this.flowDialogOpen = true;
    this.ankerSubscription = this.ankerSolixService.getLiveStream().subscribe({
      next: reading => (this.ankerLive = reading),
      error: err => console.error('Anker SSE-Fehler:', err)
    });
  }

  /** Schliesst die geoeffneten Dialoge per Escape-Taste. */
  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.groceryDialogOpen) {
      this.closeGroceryDialog();
      return;
    }
    if (this.blaulichtDialogOpen) {
      this.closeBlaulichtDialog();
      return;
    }
    if (this.petSupplyDialogKey !== null) {
      this.closePetSupplyDialog();
      return;
    }
    if (this.walksDialogOpen) {
      this.closeWalksDialog();
      return;
    }
    if (this.historyConsumer) {
      this.closeHistoryDialog();
      return;
    }
    if (this.sensorDetail) {
      this.closeSensorDialog();
      return;
    }
    this.closeFlowDialog();
    this.closeSwitchDialog();
    this.closeConfirmDialog();
    this.closeConsumerDialog();
    this.closeModeCheckDialog();
    this.nukiConfirm = null;
    this.rebootConfirm = false;
  }

  /** Schliesst den Dialog und trennt den nur dafuer benoetigten Anker-Live-Stream. */
  closeFlowDialog(): void {
    if (!this.flowDialogOpen) {
      return;
    }
    this.flowDialogOpen = false;
    this.ankerSubscription?.unsubscribe();
    this.ankerSubscription = undefined;
    this.ankerSolixService.disconnectLive();
    this.ankerLive = null;
  }

  /**
   * Schaltet einen Schalter. Geschuetzte Schalter oeffnen beim AUSschalten den
   * Bestaetigungsdialog; erst der Klick auf den Schalter im Dialog fuehrt den Toggle
   * aus. Einschalten laeuft immer direkt - ein versehentliches Einschalten ist
   * harmlos, ein versehentliches Ausschalten (Kuehlschrank, Router) nicht.
   *
   * Die Richtung wird aus dem zuletzt geladenen Client-Zustand abgeleitet und
   * spiegelt damit die Regel des Backends (alles ausser "on" schaltet ein,
   * SwitchCommandService.toggleDevice) - beide Seiten muessen zusammen geaendert
   * werden. Da die Kacheln nur alle 30 s nachladen, kann ein anderswo
   * eingeschalteter Schalter in diesem Fenster ohne Rueckfrage ausgeschaltet
   * werden; bewusst akzeptiert, der Schutz ist ausdruecklich UI-seitig.
   */
  toggleSwitch(entity: SwitchEntity): void {
    if (this.pendingSwitchIds.has(entity.entityId)) {
      return;
    }
    if (entity.confirmRequired && entity.state === 'on') {
      this.confirmSwitch = entity;
      this.confirmSwitchList = [entity];
      return;
    }
    this.executeToggle(entity);
  }

  /**
   * Bestätigung im Dialog: schließt ihn und führt den eigentlichen Toggle aus. Löst den
   * Schalter über seine entityId in `allSwitches`/`topSwitches` neu auf statt die im Dialog
   * gehaltene Referenz weiterzuverwenden - ein während offenem Dialog eintreffender
   * Hintergrund-Refresh könnte ihn bereits ausgeschaltet haben (Muster wie
   * `SmartDeviceListComponent.confirmTurnOff`); ohne Neu-Aufloesung würde `executeToggle`
   * ihn dann ausgerechnet über den "Ausschalten"-Bestätigungsdialog wieder einschalten.
   *
   * Beide Listen können beim Aufloesen leer sein - `loadTopSwitches` leert `topSwitches`
   * bei einem fehlgeschlagenen 30s-Refresh (WLAN-Aussetzer auf dem Wandtablet ist
   * Alltag, kein Sonderfall), und `SWITCH_TILE_LIMIT` kann einen weiterhin an
   * geschuetzten Schalter aus den Top 12 verdraengen, waehrend der Dialog offen ist.
   * "Nicht gefunden" ist dabei KEIN Beleg dafuer, dass der Schalter aus ist - toggleSwitch
   * oeffnet den Dialog ueberhaupt nur, wenn state === 'on' war, die gehaltene Referenz ist
   * also per Konstruktion "an". Deshalb faellt die Aufloesung zuletzt auf sie zurueck,
   * statt bei einer leeren Liste stillschweigend gar nicht zu schalten.
   */
  confirmToggle(entity: SwitchEntity): void {
    this.closeConfirmDialog();
    const current = this.allSwitches.find(s => s.entityId === entity.entityId)
      ?? this.topSwitches.find(s => s.entityId === entity.entityId)
      ?? entity;
    if (current.state === 'on') {
      this.executeToggle(current);
    }
  }

  closeConfirmDialog(): void {
    this.confirmSwitch = null;
    this.confirmSwitchList = [];
  }

  /**
   * Führt den Schaltbefehl aus. Der Zustand wird optimistisch umgeschaltet und
   * bei einem Fehler zurueckgesetzt, damit die Kachel sofort reagiert.
   */
  private executeToggle(entity: SwitchEntity): void {
    const previousState = entity.state;
    this.pendingSwitchIds.add(entity.entityId);
    this.switchError = null;
    this.applySwitchState(entity.entityId, entity.state === 'on' ? 'off' : 'on');

    this.switchService.toggle(entity.entityId).subscribe({
      next: updated => {
        this.pendingSwitchIds.delete(entity.entityId);
        this.applySwitchState(updated.entityId, updated.state);
      },
      error: () => {
        this.pendingSwitchIds.delete(entity.entityId);
        this.applySwitchState(entity.entityId, previousState);
        this.switchError = `${entity.displayName} konnte nicht geschaltet werden.`;
      }
    });
  }

  /**
   * Setzt den Zustand in Kachel- und Dialogliste. Die Zuordnung laeuft ueber die
   * entityId, damit sie auch nach einem zwischenzeitlichen Neuladen greift.
   */
  private applySwitchState(entityId: string, state: string): void {
    for (const list of [this.topSwitches, this.allSwitches]) {
      const match = list.find(item => item.entityId === entityId);
      if (match) {
        match.state = state;
      }
    }
  }

  /** Farbton eines Modus-Knopfs anhand seiner Position; ueberzaehlige werden neutral. */
  modeTone(index: number): string {
    return DashboardComponent.MODE_TONES[index] ?? 'neutral';
  }

  /** Die gerade eingeschalteten Modi - eingeklappt tragen sie die Aussage der Leiste. */
  get activeModes(): ModeEntity[] {
    return this.modes.filter(mode => mode.state === 'on');
  }

  /**
   * Helfer, die gerade per Schnellzugriff neben der eingeklappten Leiste stehen.
   *
   * Nur bei eingeklappter Leiste (ausgeklappt stuende ein Modus doppelt) - in beiden
   * Ansichten, weil sich deren Inhalt seit 2026-09-27 nicht mehr unterscheidet.
   * Ob ein Fenster offen ist, entscheidet allein das Backend — `quickAccessEntities`
   * enthaelt nur faellige Helfer; hier wird keine Uhrzeit ausgewertet.
   *
   * Der Zustand spielt keine Rolle: eingeschaltet bleibt der Knopf stehen und ist blau
   * hervorgehoben, damit sich der Helfer ueber denselben Weg wieder ausschalten laesst
   * (Nutzerentscheidung 2026-09-15; die erste Fassung blendete ihn bei „an" aus).
   */
  get quickAccessModes(): ModeEntity[] {
    return this.modesExpanded ? [] : this.quickAccessEntities;
  }

  /**
   * Beschriftung des Umschalt-Knopfs fuer Screenreader. Eingeklappt zeigt er nur
   * Symbole - ohne diese Auszeichnung waere nicht zu erfahren, welche Modi
   * laufen.
   */
  get modesToggleLabel(): string {
    if (this.modesExpanded) {
      return 'Modi ausblenden';
    }
    const active = this.activeModes;
    return active.length === 0
      ? 'Modi anzeigen, kein Modus aktiv'
      : `Modi anzeigen, aktiv: ${active.map(mode => mode.displayName).join(', ')}`;
  }

  /** Klappt die Modus-Leiste auf oder zu (Muster toggleNukiCard). */
  toggleModesBar(): void {
    this.modesExpanded = !this.modesExpanded;
    if (this.modesExpanded) {
      this.scheduleModesCollapse();
    } else {
      this.clearModesCollapseTimer();
    }
  }

  /** Startet die Wartezeit bis zum automatischen Zusammenklappen der Leiste neu. */
  private scheduleModesCollapse(): void {
    this.clearModesCollapseTimer();
    this.modesCollapseTimer = setTimeout(() => {
      this.modesCollapseTimer = null;
      this.modesExpanded = false;
    }, DashboardComponent.CARD_COLLAPSE_DELAY_MS);
  }

  private clearModesCollapseTimer(): void {
    if (this.modesCollapseTimer !== null) {
      clearTimeout(this.modesCollapseTimer);
      this.modesCollapseTimer = null;
    }
  }

  /** Icon eines Modus: im Aus-Zustand die durchgestrichene Variante, falls es eine gibt. */
  modeIcon(mode: ModeEntity): string {
    return mode.state === 'on' ? mode.icon : iconOffVariant(mode.icon);
  }

  /**
   * Schaltet einen Haus-Modus. Beim Einschalten eines bewachten Modus
   * ("Toni allein", "Abwesend") öffnet stattdessen der Check-Dialog —
   * Ausschalten bleibt immer direkt.
   */
  toggleMode(mode: ModeEntity): void {
    // Wer gerade schaltet, soll das Ergebnis noch sehen: Wartezeit neu starten.
    if (this.modesExpanded) {
      this.scheduleModesCollapse();
    }
    if (mode.state !== 'on' && DashboardComponent.CHECKED_MODE_IDS.has(mode.entityId)) {
      this.openModeCheckDialog(mode);
      return;
    }
    this.performModeToggle(mode);
  }

  /**
   * Führt den Toggle aus. Der Zustand wird optimistisch umgeschaltet und
   * bei einem Fehler zurueckgesetzt (gleiches Muster wie {@link toggleSwitch}).
   */
  private performModeToggle(mode: ModeEntity): void {
    if (this.pendingModeIds.has(mode.entityId)) {
      return;
    }
    const previousState = mode.state;
    this.pendingModeIds.add(mode.entityId);
    this.modeError = null;
    this.applyModeState(mode.entityId, previousState === 'on' ? 'off' : 'on');

    this.modeService.toggle(mode.entityId).subscribe({
      next: updated => {
        this.pendingModeIds.delete(mode.entityId);
        this.applyModeState(updated.entityId, updated.state);
        this.scheduleSwitchFollowUp();
      },
      error: () => {
        this.pendingModeIds.delete(mode.entityId);
        this.applyModeState(mode.entityId, previousState);
        this.modeError = `${mode.displayName} konnte nicht geschaltet werden.`;
      }
    });
  }

  /**
   * Laedt die Schalter-Kachel kurz nach einem Moduswechsel nach, damit die vom Modus
   * ausgeloesten Flow-Schaltungen nicht erst mit dem 30-s-Refresh sichtbar werden.
   * Ein erneuter Moduswechsel startet den Nachzug neu. Ein Ladefehler behaelt den
   * letzten Stand — anders als der Kachel-Refresh leert er die Kachel nicht.
   */
  private scheduleSwitchFollowUp(): void {
    this.switchFollowUpSubscription?.unsubscribe();
    this.switchFollowUpSubscription = merge(
      ...DashboardComponent.SWITCH_FOLLOW_UP_AFTER_MODE_MS.map(delayMs => timer(delayMs))
    )
      .pipe(
        switchMap(() => this.switchService.getSwitches(DashboardComponent.SWITCH_TILE_LIMIT, 'tile')
          .pipe(catchError(() => of<SwitchEntity[] | null>(null))))
      )
      .subscribe(switches => {
        if (switches) {
          this.topSwitches = switches;
        }
      });
  }

  /** Öffnet den Check-Dialog und startet beide Prüfungen parallel. */
  private openModeCheckDialog(mode: ModeEntity): void {
    this.modeCheckMode = mode;
    this.modeCheckContacts = loadingCheck();
    this.modeCheckConsumers = loadingCheck();

    this.loadContactEntities().subscribe({
      next: entities => this.modeCheckContacts = buildContactCheck(entities),
      error: () => this.modeCheckContacts = failedCheck()
    });
    this.powerConsumerService.getConsumers().subscribe({
      next: consumers => this.modeCheckConsumers = buildConsumerCheck(consumers),
      error: () => this.modeCheckConsumers = failedCheck()
    });
  }

  /**
   * Aktiviert den Modus aus dem Check-Dialog. Der Modus wird aus der aktuellen
   * Liste re-resolved (Muster confirmToggle): ist er inzwischen an — z. B. per
   * Telegram oder Flow, die Liste wird alle 30 s aufgefrischt — würde der Toggle
   * ihn ausgerechnet wieder ausschalten, also passiert dann nichts.
   */
  confirmModeActivation(): void {
    const dialogMode = this.modeCheckMode;
    this.closeModeCheckDialog();
    if (!dialogMode) {
      return;
    }
    const current = this.findModeOrQuickAccess(dialogMode.entityId);
    if (!current || current.state === 'on') {
      return;
    }
    this.performModeToggle(current);
  }

  /** Dog-Mode-Screen (Muster Tesla): nur am Wandtablet und nur solange „Toni allein" an ist. */
  get dogModeVisible(): boolean {
    return this.viewMode.showWallTabletOverlays() && isDogModeActive(this.modes);
  }

  get dogModeBusy(): boolean {
    return this.pendingModeIds.has(DOG_MODE_ENTITY_ID);
  }

  /**
   * Beendet „Toni allein" vom Dog-Mode-Screen aus. Der Modus wird aus der aktuellen
   * Liste re-resolved (Muster confirmToggle): ist er dort schon aus, wuerde der Toggle
   * ihn ausgerechnet wieder einschalten — dann passiert nichts. Ausschalten ist direkt,
   * die Aktivierungs-Checks gelten nur beim Einschalten.
   */
  endDogMode(): void {
    const current = this.modes.find(mode => mode.entityId === DOG_MODE_ENTITY_ID);
    if (!current || current.state !== 'on') {
      return;
    }
    this.performModeToggle(current);
  }

  /** Sucht in der Modus-Leiste und im Schnellzugriff — ein Helfer steht nur in Letzterem. */
  private findModeOrQuickAccess(entityId: string): ModeEntity | undefined {
    return this.modes.find(item => item.entityId === entityId)
      ?? this.quickAccessEntities.find(item => item.entityId === entityId);
  }

  closeModeCheckDialog(): void {
    this.modeCheckMode = null;
  }

  /** Material-Symbol für den Anzeige-Zustand eines Checks. */
  modeCheckIcon(check: ActivationCheck): string {
    if (check.status === 'ok') {
      return 'check_circle';
    }
    return check.status === 'warning' ? 'warning' : 'hourglass_empty';
  }

  /**
   * Schreibt den neuen Zustand in BEIDE Listen: ein Modus steht in der Leiste und —
   * bei offenem Fenster — zusaetzlich im Schnellzugriff; die Knoepfe muessen gemeinsam
   * umspringen, sonst zeigte einer von beiden bis zum naechsten Refresh das Falsche.
   */
  private applyModeState(entityId: string, state: string): void {
    for (const list of [this.modes, this.quickAccessEntities]) {
      const match = list.find(item => item.entityId === entityId);
      if (match) {
        match.state = state;
      }
    }
  }

  /** Öffnet den Reboot-Bestätigungsdialog (der Neustart selbst folgt erst nach Bestätigung). */
  openRebootDialog(): void {
    if (this.rebootInProgress) {
      return;
    }
    this.rebootConfirm = true;
  }

  cancelReboot(): void {
    this.rebootConfirm = false;
  }

  /**
   * Löst den System-Neustart aus. Danach pollt das Dashboard das Backend und
   * lädt die Seite automatisch neu, sobald es wieder antwortet.
   */
  confirmReboot(): void {
    this.rebootConfirm = false;
    this.rebootInProgress = true;
    this.modeError = null;
    this.systemService.reboot().subscribe({
      next: () => this.startRebootReloadPolling(),
      error: (err: Error) => {
        this.rebootInProgress = false;
        this.modeError = err.message;
      }
    });
  }

  private startRebootReloadPolling(): void {
    this.rebootPollSubscription = timer(
      DashboardComponent.REBOOT_POLL_DELAY_MS,
      DashboardComponent.REBOOT_POLL_INTERVAL_MS
    )
      .pipe(switchMap(() => this.systemService.ping().pipe(catchError(() => of(null)))))
      .subscribe(result => {
        if (result !== null) {
          this.rebootPollSubscription?.unsubscribe();
          this.reloadPage();
        }
      });
  }

  /** Als eigene Methode gekapselt, damit Tests den harten Reload stubben können. */
  reloadPage(): void {
    window.location.reload();
  }

  /** Oeffnet den Schalter-Dialog und laedt dafuer die vollstaendige Liste. */
  openSwitchDialog(): void {
    if (this.switchDialogOpen) {
      return;
    }
    this.switchDialogOpen = true;
    this.switchService.getSwitches().subscribe({
      next: switches => (this.allSwitches = switches),
      error: () => (this.switchError = 'Schalter konnten nicht geladen werden.')
    });
  }

  /** Only members may change tile rules; the backend answers KIOSK with 403. */
  readonly canEditTileVisibility = this.authService.isMember;

  /** Saves when a switch appears on the switch tile, as on the entities admin page. */
  onTileVisibilityChanged(change: { entity: SwitchEntity; visibility: TileVisibility }): void {
    const { entity, visibility } = change;
    this.switchError = null;
    this.pendingSwitchIds.add(entity.entityId);
    this.entityStateService.setTileVisibility(entity.entityId, SWITCH_TILE_KEY, visibility).subscribe({
      next: () => {
        this.pendingSwitchIds.delete(entity.entityId);
        this.allSwitches = this.allSwitches.map(item =>
          item.entityId === entity.entityId ? { ...item, tileVisibility: visibility } : item
        );
        this.loadTopSwitches();
      },
      error: () => {
        this.pendingSwitchIds.delete(entity.entityId);
        this.switchError = `${entity.displayName}: Einstellung konnte nicht gespeichert werden.`;
      }
    });
  }

  /** Schliesst den Dialog und laedt die Kachel neu (die Reihenfolge kann sich geaendert haben). */
  closeSwitchDialog(): void {
    if (!this.switchDialogOpen) {
      return;
    }
    this.switchDialogOpen = false;
    this.allSwitches = [];
    this.switchError = null;
    this.loadTopSwitches();
  }

  /** Öffnet den Detaildialog eines Temperatursensors (Temperatur + Luftfeuchte). */
  openSensorDialog(sensorId: string): void {
    this.sensorDetail = buildSensorDetail(this.currentTemperatures, sensorId, Date.now());
    this.sensorHistoryRange = 'DAY';
    this.sensorHistoryOptions = null;
    this.sensorHistoryEmpty = false;
    this.sensorHistoryError = null;
    if (this.sensorDetail) {
      this.loadSensorHistory();
    }
  }

  closeSensorDialog(): void {
    this.sensorDetail = null;
    this.sensorHistoryRange = 'DAY';
    this.sensorHistoryOptions = null;
    this.sensorHistoryEmpty = false;
    this.sensorHistoryError = null;
  }

  setSensorHistoryRange(range: TimeRange): void {
    if (range === this.sensorHistoryRange) {
      return;
    }
    this.sensorHistoryRange = range;
    this.sensorHistoryOptions = null;
    this.loadSensorHistory();
  }

  private loadSensorHistory(): void {
    const detail = this.sensorDetail;
    if (!detail) {
      return;
    }
    const requestedId = detail.sensorId;
    const requestedRange = this.sensorHistoryRange;
    this.sensorHistoryError = null;
    this.sensorHistoryEmpty = false;
    this.temperatureService.getSensorSeries(requestedId, requestedRange).subscribe({
      next: series => {
        // Verworfen, wenn der Dialog inzwischen geschlossen, auf einen anderen Sensor
        // gewechselt oder auf einen anderen Zeitraum gestellt wurde: sonst ueberschreibt
        // eine spaet eintreffende 30-Tage-Antwort die schon geladene 24-Stunden-Sicht.
        if (this.sensorDetail?.sensorId !== requestedId
            || this.sensorHistoryRange !== requestedRange) {
          return;
        }
        this.sensorHistoryEmpty = series.temperature.length === 0;
        this.sensorHistoryOptions = this.buildSensorHistoryOptions(series);
      },
      error: () => {
        // Derselbe Schutz: ein fehlgeschlagener alter Request darf nicht die Fehlermeldung
        // ueber einen inzwischen erfolgreich geladenen Verlauf legen.
        if (this.sensorDetail?.sensorId !== requestedId
            || this.sensorHistoryRange !== requestedRange) {
          return;
        }
        this.sensorHistoryOptions = null;
        this.sensorHistoryError = 'Verlauf konnte nicht geladen werden.';
      }
    });
  }

  /**
   * Liniendiagramm des Sensor-Verlaufs. Temperatur links, Luftfeuchte rechts auf eigener
   * Achse. Fehlen Feuchtewerte, entfallen Serie und rechte Achse: eine leere zweite Achse
   * suggeriert fehlende Daten, wo es nie welche gab.
   *
   * Kein connectNulls-Abriss wie beim Leistungsverlauf — Temperatursensoren melden nur bei
   * Wertaenderung, eine Funkpause ist dort der Normalfall und kein Messausfall.
   */
  private buildSensorHistoryOptions(series: TemperatureSensorSeries): Record<string, unknown> {
    const hasHumidity = series.humidity.length > 0;
    const yAxis: Record<string, unknown>[] = [
      {
        type: 'value',
        scale: true,
        axisLabel: { color: '#94a3b8', formatter: '{value} °C' },
        splitLine: { lineStyle: { color: '#e2e8f0', type: 'dashed' } }
      }
    ];
    const chartSeries: Record<string, unknown>[] = [
      {
        name: 'Temperatur',
        type: 'line',
        smooth: true,
        showSymbol: false,
        yAxisIndex: 0,
        data: series.temperature.map(point => [point.time, point.value]),
        lineStyle: { width: 2.5, color: '#ef4444' },
        itemStyle: { color: '#ef4444' },
        areaStyle: { color: 'rgba(239, 68, 68, 0.12)' }
      }
    ];

    if (hasHumidity) {
      yAxis.push({
        type: 'value',
        scale: true,
        axisLabel: { color: '#94a3b8', formatter: '{value} %' },
        splitLine: { show: false }
      });
      chartSeries.push({
        name: 'Luftfeuchte',
        type: 'line',
        smooth: true,
        showSymbol: false,
        yAxisIndex: 1,
        data: series.humidity.map(point => [point.time, point.value]),
        lineStyle: { width: 2, color: '#3b82f6' },
        itemStyle: { color: '#3b82f6' }
      });
    }

    return {
      grid: { left: 56, right: hasHumidity ? 56 : 16, top: 40, bottom: 32, containLabel: false },
      tooltip: { trigger: 'axis' },
      legend: { top: 0, textStyle: { color: '#94a3b8', fontSize: 11 } },
      xAxis: {
        type: 'time',
        axisLabel: { color: '#94a3b8', fontSize: 11 }
      },
      yAxis,
      series: chartSeries
    };
  }

  /**
   * Zieht den offenen Detaildialog auf die frisch geladenen Messwerte nach.
   * Fehlt der Sensor in der neuen Antwort (Abruffehler liefert eine leere Liste),
   * bleiben die zuletzt gezeigten Werte stehen statt den Dialog wegzureissen —
   * ihr Alter ist im Dialog am Zeitstempel ablesbar.
   */
  private refreshSensorDetail(): void {
    const open = this.sensorDetail;
    if (!open) {
      return;
    }
    const updated = buildSensorDetail(this.currentTemperatures, open.sensorId, Date.now());
    if (updated) {
      this.sensorDetail = updated;
    }
  }

  /** Klappt die größten Verbraucher in der Energiefluss-Kachel auf oder zu. */
  toggleConsumers(): void {
    this.consumersExpanded = !this.consumersExpanded;
  }

  /** Öffnet den Verbraucher-Dialog und lädt dafür die vollständige Liste. */
  openConsumerDialog(): void {
    if (this.consumerDialogOpen) {
      return;
    }
    this.consumerDialogOpen = true;
    this.loadAllConsumers();
  }

  closeConsumerDialog(): void {
    if (!this.consumerDialogOpen) {
      return;
    }
    this.consumerDialogOpen = false;
    this.allConsumers = [];
  }

  /** Öffnet den Verlaufs-Dialog für einen Verbraucher (immer mit 24-Stunden-Sicht). */
  openHistoryDialog(consumer: PowerConsumer): void {
    this.historyConsumer = consumer;
    this.historyRange = 'DAY';
    this.loadHistory();
  }

  closeHistoryDialog(): void {
    this.historyConsumer = null;
    this.historyRange = 'DAY';
    this.historyOptions = null;
    this.historyEmpty = false;
    this.historyError = null;
  }

  setHistoryRange(range: PowerRange): void {
    if (range === this.historyRange) {
      return;
    }
    this.historyRange = range;
    this.loadHistory();
  }

  private loadHistory(): void {
    const consumer = this.historyConsumer;
    if (!consumer) {
      return;
    }
    const requestedRange = this.historyRange;
    this.historyError = null;
    this.historyEmpty = false;
    this.powerConsumerService.getHistory(consumer.entityId, requestedRange).subscribe({
      next: history => {
        // Verworfen, wenn der Dialog inzwischen geschlossen, gewechselt oder auf einen
        // anderen Zeitraum gestellt wurde: sonst gewinnt eine spaet eintreffende Antwort.
        if (this.historyConsumer?.entityId !== history.entityId
            || this.historyRange !== requestedRange) {
          return;
        }
        this.historyEmpty = history.points.length === 0;
        this.historyOptions = this.buildHistoryOptions(history);
      },
      error: () => {
        // Derselbe Schutz: ein fehlgeschlagener alter Request darf nicht die Fehlermeldung
        // ueber einen inzwischen erfolgreich geladenen neuen Verlauf legen.
        if (this.historyConsumer?.entityId !== consumer.entityId
            || this.historyRange !== requestedRange) {
          return;
        }
        this.historyOptions = null;
        this.historyError = 'Verlauf konnte nicht geladen werden.';
      }
    });
  }

  /** Liniendiagramm des Leistungsverlaufs; null-Werte lassen die Linie bewusst abreißen. */
  private buildHistoryOptions(history: PowerHistory): Record<string, unknown> {
    return {
      grid: { left: 56, right: 16, top: 24, bottom: 32, containLabel: false },
      tooltip: { trigger: 'axis' },
      xAxis: {
        type: 'time',
        axisLabel: { color: '#94a3b8', fontSize: 11 }
      },
      yAxis: {
        type: 'value',
        scale: true,
        axisLabel: { color: '#94a3b8', formatter: '{value} W' },
        splitLine: { lineStyle: { color: '#e2e8f0', type: 'dashed' } }
      },
      series: [
        {
          name: 'Leistung',
          type: 'line',
          smooth: true,
          showSymbol: false,
          connectNulls: false,
          data: history.points.map(point => [point.time, point.value]),
          lineStyle: { width: 2.5, color: '#f59e0b' },
          itemStyle: { color: '#f59e0b' },
          areaStyle: { color: 'rgba(245, 158, 11, 0.15)' }
        }
      ]
    };
  }

  /** Leistung als "1.250 W"; unavailable-Geräte zeigen einen Strich. */
  powerLabel(consumer: PowerConsumer): string {
    if (consumer.unreachable) {
      return 'offline';
    }
    if (consumer.powerWatts == null) {
      return '–';
    }
    return `${Math.round(consumer.powerWatts).toLocaleString('de-DE')} W`;
  }

  /**
   * Klappt die Türschloss-Kachel auf oder zu. Ausgefahren läuft ein Timer, der sie
   * wieder zusammenklappt; zugeklappt gibt es nichts zu warten.
   */
  toggleNukiCard(): void {
    this.nukiExpanded = !this.nukiExpanded;
    if (this.nukiExpanded) {
      this.scheduleNukiCollapse();
    } else {
      this.clearNukiCollapseTimer();
    }
  }

  /** Startet die Wartezeit bis zum automatischen Zusammenklappen neu. */
  private scheduleNukiCollapse(): void {
    this.clearNukiCollapseTimer();
    this.nukiCollapseTimer = setTimeout(() => {
      this.nukiCollapseTimer = null;
      this.nukiExpanded = false;
    }, DashboardComponent.CARD_COLLAPSE_DELAY_MS);
  }

  private clearNukiCollapseTimer(): void {
    if (this.nukiCollapseTimer !== null) {
      clearTimeout(this.nukiCollapseTimer);
      this.nukiCollapseTimer = null;
    }
  }

  /** True, sobald es etwas zu zeigen gibt; sonst entfaellt die Toni-Kachel ganz. */
  get hasToniCard(): boolean {
    return this.petsWithVerdict.length > 0 || this.petSupplies.length > 0;
  }

  /**
   * Schlechtester Vorratston - er faerbt das Pfoten-Symbol, damit die
   * EINGEKLAPPTE Kachel den Stand ueberhaupt verraet. Ohne Vorraete bleibt es
   * beim neutralen "ok": eine leere Liste ist kein Notstand.
   */
  get toniTone(): PetSupplyTone {
    return worstPetSupplyTone(this.petSupplies);
  }

  /** Klappt die Toni-Kachel auf oder zu (Gegenstueck zu toggleNukiCard). */
  toggleToniCard(): void {
    this.toniExpanded = !this.toniExpanded;
    if (this.toniExpanded) {
      this.scheduleToniCollapse();
    } else {
      this.clearToniCollapseTimer();
    }
  }

  private scheduleToniCollapse(): void {
    this.clearToniCollapseTimer();
    this.toniCollapseTimer = setTimeout(() => {
      this.toniCollapseTimer = null;
      this.toniExpanded = false;
    }, DashboardComponent.CARD_COLLAPSE_DELAY_MS);
  }

  private clearToniCollapseTimer(): void {
    if (this.toniCollapseTimer !== null) {
      clearTimeout(this.toniCollapseTimer);
      this.toniCollapseTimer = null;
    }
  }

  /**
   * Verriegeln läuft ohne Rückfrage; Entsperren/Tür öffnen erst nach Bestätigung.
   */
  onNukiAction(lock: NukiLock, action: NukiLockActionType): void {
    // Wer gerade schaltet, soll das Ergebnis noch sehen: Wartezeit neu starten.
    if (this.nukiExpanded) {
      this.scheduleNukiCollapse();
    }
    if (this.pendingNukiIds.has(lock.smartlockId)) {
      return;
    }
    if (action === 'LOCK') {
      this.executeNukiAction(lock, action);
    } else {
      this.nukiConfirm = { lock, action };
    }
  }

  confirmNukiAction(): void {
    if (!this.nukiConfirm) {
      return;
    }
    const { lock, action } = this.nukiConfirm;
    this.nukiConfirm = null;
    this.executeNukiAction(lock, action);
  }

  cancelNukiAction(): void {
    this.nukiConfirm = null;
  }

  /** Anzeigetext des Schlosszustands. */
  nukiStateLabel(lock: NukiLock): string {
    switch (lock.state) {
      case 'locked':
        return 'Verriegelt';
      case 'unlocked':
        return 'Aufgesperrt';
      case 'unlatched':
        return 'Tür geöffnet';
      case 'locking':
        return 'Verriegelt…';
      case 'unlocking':
        return 'Sperrt auf…';
      case 'unlatching':
        return 'Öffnet…';
      case 'jammed':
        return 'Blockiert!';
      case 'uncalibrated':
        return 'Nicht kalibriert';
      case 'unavailable':
        return 'Nicht erreichbar';
      default:
        return 'Unbekannt';
    }
  }

  /** Material-Symbol zum Schlosszustand. */
  nukiStateIcon(lock: NukiLock): string {
    switch (lock.state) {
      case 'locked':
        return 'lock';
      case 'jammed':
        return 'lock_reset';
      case 'unavailable':
        return 'lock_clock';
      default:
        return 'lock_open';
    }
  }

  /** True, wenn Aktionen für dieses Schloss möglich sind. */
  nukiActionable(lock: NukiLock): boolean {
    return lock.state !== 'unavailable' && !this.pendingNukiIds.has(lock.smartlockId);
  }

  /** Beschriftung der zu bestätigenden Aktion im Dialog. */
  get nukiConfirmLabel(): string {
    if (!this.nukiConfirm) {
      return '';
    }
    return this.nukiConfirm.action === 'UNLATCH' ? 'Tür öffnen' : 'Aufsperren';
  }

  /** Uhrzeit im Format HH:MM (24h). */
  get clockTime(): string {
    return this.now.toLocaleTimeString('de-DE', { hour: '2-digit', minute: '2-digit' });
  }

  /** Wochentag ausgeschrieben, z. B. "Montag". */
  get weekday(): string {
    return this.now.toLocaleDateString('de-DE', { weekday: 'long' });
  }

  /** Datum, z. B. "14. Juli". */
  get calendarDate(): string {
    return this.now.toLocaleDateString('de-DE', { day: 'numeric', month: 'long' });
  }

  /** Aktuelle Aussentemperatur, gerundet auf Ganzzahl. */
  get temperature(): string {
    const value = this.weather?.current?.temperature;
    if (value == null) {
      return '--';
    }
    return `${Math.round(value)}`;
  }

  /** Kurzbeschreibung des Wetters, z. B. "Wolkig". */
  get weatherLabel(): string {
    if (this.weatherError) {
      return 'Nicht verfügbar';
    }
    return weatherSymbol(this.weather?.current?.icon).label;
  }

  /** Material-Symbol passend zum aktuellen Wetter. */
  get weatherIcon(): string {
    return weatherMaterialSymbol(this.weather?.current?.icon);
  }

  get ringCircumference(): number {
    return DashboardComponent.RING_CIRCUMFERENCE;
  }

  /**
   * Drei Live-Gauges des Energieflusses: PV-Erzeugung, Hausverbrauch und Netzbezug.
   * Jeder Gauge liefert Anzeigewert (kW), Ring-Offset und Farbton fuer das Template.
   */
  get energyGauges(): EnergyGauge[] {
    const live = this.energyLive;
    const pvWatt = live?.pvTotalW ?? 0;
    const consumptionWatt = live?.hausverbrauchW ?? 0;
    const gridWatt = Math.abs(live?.gridW ?? 0);
    // Einspeisung: Netz exportiert (nicht importierend) mit tatsaechlichem Fluss.
    const exporting = !!live && !live.gridImporting && gridWatt > 0;

    return [
      {
        key: 'pv',
        tone: 'pv',
        label: 'PV-Erzeugung',
        icon: 'solar_power',
        value: this.formatWatt(live ? pvWatt : null),
        offset: this.gaugeOffset(pvWatt, DashboardComponent.PV_MAX_WATT)
      },
      {
        key: 'consumption',
        tone: 'consumption',
        label: 'Verbrauch',
        icon: 'bolt',
        value: this.formatWatt(live ? consumptionWatt : null),
        offset: this.gaugeOffset(consumptionWatt, DashboardComponent.CONSUMPTION_MAX_WATT)
      },
      {
        key: 'grid',
        tone: exporting ? 'export' : 'grid',
        label: exporting ? 'Einspeisung' : 'Bezug',
        icon: exporting ? 'solar_power' : 'power',
        value: this.formatWatt(live ? gridWatt : null),
        offset: this.gaugeOffset(gridWatt, DashboardComponent.GRID_MAX_WATT)
      }
    ];
  }

  /** Ring-Offset fuer einen Wert relativ zu seinem Maximum (voller Ring = 0). */
  private gaugeOffset(watt: number, maxWatt: number): number {
    const fraction = Math.min(Math.max(watt / maxWatt, 0), 1);
    return DashboardComponent.RING_CIRCUMFERENCE * (1 - fraction);
  }

  /** Formatiert Watt als ganzzahligen W-String mit Tausendertrennung ("--" bei fehlenden Daten). */
  private formatWatt(watt: number | null): string {
    if (watt == null) {
      return '--';
    }
    return Math.round(watt).toLocaleString('de-DE', { maximumFractionDigits: 0 });
  }

  /** True, wenn der Live-Energie-Stream verbunden ist. */
  get energyConnected(): boolean {
    return this.liveStatus === 'connected';
  }

  /** Betrag des Netzflusses in Watt (Bezug oder Einspeisung). */
  get gridAbsW(): number {
    return this.energyLive ? Math.abs(this.energyLive.gridW) : 0;
  }

  /** Beschriftung der Netz-Kennzahl je nach Flussrichtung. */
  get gridFlowLabel(): string {
    if (!this.energyLive || this.gridAbsW === 0) {
      return 'Netz';
    }
    return this.energyLive.gridImporting ? 'Netzbezug' : 'Einspeisung';
  }

  /** Farbton der Netz-Kennzahl: Bezug (schlecht) vs. Einspeisung (gut). */
  get gridFlowTone(): 'import' | 'export' | 'neutral' {
    if (!this.energyLive || this.gridAbsW === 0) {
      return 'neutral';
    }
    return this.energyLive.gridImporting ? 'import' : 'export';
  }

  private startClock(): void {
    this.clockSubscription = interval(1000)
      .pipe(startWith(0))
      .subscribe(() => (this.now = new Date()));
  }

  /** Oeffnet den Wetterbericht mit dem letzten Stand und laedt ihn frisch nach (auch die Kopfzeile). */
  openWeatherDialog(): void {
    this.weatherDialogOpen = true;
    this.loadWeather();
  }

  closeWeatherDialog(): void {
    this.weatherDialogOpen = false;
  }

  private loadWeather(): void {
    this.weatherSubscription?.unsubscribe();
    this.weatherError = false;
    this.weatherSubscription = this.weatherService.getOverview().subscribe({
      next: overview => {
        this.weather = overview;
        this.weatherReport = overview ? buildWeatherReport(overview, new Date()) : null;
        this.weatherError = false;
      },
      error: () => {
        this.weatherError = true;
      }
    });
  }

  private startLiveStream(): void {
    this.liveSubscription = this.energyLiveService.getLiveStream().subscribe({
      next: reading => (this.energyLive = reading),
      error: () => (this.liveStatus = 'error')
    });
    this.statusSubscription = this.energyLiveService.getStatusStream().subscribe({
      next: status => (this.liveStatus = status)
    });
  }

  private startClimateRefresh(): void {
    this.temperatureSubscription = interval(DashboardComponent.CLIMATE_REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() =>
          this.temperatureService.getCurrent().pipe(
            catchError(() => of<CurrentTemperatureReading[] | null>(null))
          )
        )
      )
      .subscribe(readings => {
        const current = readings ?? [];
        this.currentTemperatures = current;
        this.climate = buildClimateView(current, Date.now());
        // Dog-Screen behaelt bei Ladefehler den letzten Stand, die Kachel verhaelt sich wie bisher.
        if (readings) {
          this.dogModeClimate = buildDogModeClimate(readings, Date.now());
        }
        this.refreshSensorDetail();
      });
  }

  /** Haelt die Lueftungs-Karte im Hub aktuell (gleicher Takt wie die Messwerte). */
  /**
   * Regenradar in der Kopfzeile, gleicher Takt wie die Klimawerte (das Backend pollt alle 5 Min.).
   * Ein Fehlabruf behaelt den letzten Stand; die Minuten bis zum Regen rechnet jeder Takt neu.
   */
  private startRainRadarRefresh(): void {
    this.rainRadarSubscription = interval(DashboardComponent.CLIMATE_REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() => this.entityStateService.getEntities('SENSOR', 'RAIN_RADAR').pipe(
          catchError(() => of<EntityState[] | null>(null))
        ))
      )
      .subscribe(entities => {
        if (entities) {
          this.rainRadar = buildRainRadarView(entities, Date.now());
        }
        if (this.rainRadarDialogOpen) {
          this.loadRainRadarDetail();
        }
      });
  }

  /** Oeffnet den Regenradar-Dialog mit Verlauf und 2-h-Vorhersage; laedt bei jedem Takt nach, solange er offen ist. */
  openRainRadarDialog(): void {
    this.rainRadarDialogOpen = true;
    this.rainRadarDetail = null;
    this.rainRadarDetailError = null;
    this.loadRainRadarDetail();
  }

  closeRainRadarDialog(): void {
    this.rainRadarDialogOpen = false;
    this.rainRadarDetailSubscription?.unsubscribe();
  }

  /** Ein Fehler beim Nachladen behaelt den gezeigten Stand; nur ohne jeden Stand erscheint die Meldung. */
  private loadRainRadarDetail(): void {
    this.rainRadarDetailSubscription?.unsubscribe();
    this.rainRadarDetailSubscription = this.rainRadarService.getForecast().subscribe({
      next: forecast => {
        if (this.rainRadarDialogOpen) {
          this.rainRadarDetail = buildRainRadarDetail(forecast, Date.now());
          this.rainRadarDetailError = null;
        }
      },
      error: () => {
        if (this.rainRadarDialogOpen && !this.rainRadarDetail) {
          this.rainRadarDetailError = 'Radardaten konnten nicht geladen werden.';
        }
      }
    });
  }

  private startVentilationRefresh(): void {
    this.ventilationSubscription = interval(DashboardComponent.CLIMATE_REFRESH_MS)
      .pipe(startWith(0), switchMap(() => this.loadVentilationInsight()))
      .subscribe();
  }

  private loadVentilationInsight(): Observable<void> {
    return this.insightService.getVentilation().pipe(
      catchError(() => of<VentilationAssessment | null>(null)),
      map(assessment => {
        this.ventilationInsight = buildVentilationInsight(assessment);
        this.rebuildInsights();
      })
    );
  }

  private startSwitchRefresh(): void {
    this.switchSubscription = interval(DashboardComponent.SWITCH_REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() => this.topSwitchRequest())
      )
      .subscribe(switches => {
        this.topSwitches = switches;
        // Der Hinweis gehoert zum letzten Schaltversuch: mit frischen Daten ist er ueberholt.
        this.switchError = null;
      });
  }

  private startConsumerRefresh(): void {
    this.consumerSubscription = interval(DashboardComponent.CONSUMER_REFRESH_MS)
      .pipe(
        startWith(0),
        // Ladefehler behalten die zuletzt bekannte Liste (null = kein Update).
        switchMap(() => this.powerConsumerService
          .getConsumers(DashboardComponent.CONSUMER_TILE_LIMIT)
          .pipe(catchError(() => of<PowerConsumer[] | null>(null))))
      )
      .subscribe(consumers => {
        if (consumers) {
          this.topConsumers = consumers;
        }
        // Der offene Dialog soll dieselbe Aktualität haben wie die Kachel.
        if (this.consumerDialogOpen) {
          this.loadAllConsumers();
        }
      });
  }

  private loadAllConsumers(): void {
    this.powerConsumerService.getConsumers()
      .pipe(catchError(() => of<PowerConsumer[] | null>(null)))
      .subscribe(consumers => {
        if (consumers) {
          this.allConsumers = consumers;
        }
      });
  }

  private startModeRefresh(): void {
    this.modeSubscription = interval(DashboardComponent.MODE_REFRESH_MS)
      .pipe(
        startWith(0),
        // Ladefehler behalten die zuletzt bekannten Modi (null = kein Update).
        switchMap(() => this.modeService.getModes().pipe(catchError(() => of<ModeEntity[] | null>(null))))
      )
      .subscribe(modes => {
        if (modes) {
          this.modes = modes;
          this.modeError = null;
        }
      });
  }

  /**
   * Haelt die faelligen Schnellzugriffe aktuell — gleicher Takt wie die Modi, damit ein
   * geoeffnetes oder geschlossenes Fenster am Tablet in derselben Frist sichtbar wird.
   * Ladefehler behalten den letzten Stand (null = kein Update).
   */
  private startQuickAccessRefresh(): void {
    this.quickAccessSubscription = interval(DashboardComponent.MODE_REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() => this.modeQuickAccessService.due().pipe(catchError(() => of<ModeEntity[] | null>(null))))
      )
      .subscribe(entities => {
        if (entities) {
          this.quickAccessEntities = entities;
        }
      });
  }

  /**
   * Haelt die Muell-Meldungen im Hub aktuell. Neben dem stuendlichen Takt zusaetzlich kurz
   * nach Mitternacht (`daysUntil` wird serverseitig zum Abrufzeitpunkt berechnet, ein rein
   * stuendlicher Takt liesse "Morgen" bis zu eine Stunde ueber den Tageswechsel stehen) und
   * kurz nach 10 Uhr, damit die heutige Abfuhr dann sofort verschwindet.
   */
  private startWasteRefresh(): void {
    this.wasteSubscription = merge(
      interval(DashboardComponent.WASTE_REFRESH_MS),
      timer(this.msUntilNextMidnight(), DashboardComponent.DAY_MS),
      timer(this.msUntilNextHour(WASTE_DONE_HOUR), DashboardComponent.DAY_MS)
    )
      .pipe(startWith(0), switchMap(() => this.loadWasteInsight()))
      .subscribe();
  }

  private loadWasteInsight(): Observable<void> {
    return this.wasteService.getUpcoming().pipe(
      catchError(() => of([])),
      map(events => {
        this.wasteInsights = buildWasteInsights(events);
        this.rebuildInsights();
      })
    );
  }

  /** Haelt die Termin-Eintraege im Hub aktuell (gleiches Mitternachts-Muster wie der Muell). */
  private startCalendarRefresh(): void {
    this.calendarSubscription = merge(
      interval(DashboardComponent.CALENDAR_REFRESH_MS),
      timer(this.msUntilNextMidnight(), DashboardComponent.DAY_MS)
    )
      .pipe(startWith(0), switchMap(() => this.loadCalendarInsights()))
      .subscribe();
  }

  private loadCalendarInsights(): Observable<void> {
    return this.calendarService.getUpcoming(3).pipe(
      catchError(() => of([])),
      map(occurrences => {
        this.calendarInsights = buildCalendarInsights(occurrences);
        this.rebuildInsights();
      })
    );
  }

  /**
   * Hub-Kopf-Knopf: laedt alle Quellen des Hub sofort neu, statt auf ihren jeweiligen
   * Takt (30 s bis 1 h) zu warten. Die Taktung selbst laeuft unveraendert weiter. Jede
   * Quelle faengt ihre Fehler selbst ab (gleiche Regeln wie im Takt), forkJoin laeuft
   * also immer zu Ende und der Knopf bleibt nie im Ladezustand haengen.
   */
  reloadHub(): void {
    if (this.hubReloading) {
      return;
    }
    this.hubReloading = true;
    this.hubReloadSubscription = forkJoin([
      this.loadDoorInsights(),
      this.loadApplianceInsights(),
      this.loadWasteInsight(),
      this.loadCalendarInsights(),
      this.loadVentilationInsight(),
      this.loadPets(),
      // Im LAN antworten alle Quellen in Millisekunden — ohne Mindestdauer blitzte
      // der Spinner nur auf, und der Klick saehe wirkungslos aus.
      timer(DashboardComponent.HUB_RELOAD_MIN_INDICATOR_MS)
    ])
      .pipe(finalize(() => (this.hubReloading = false)))
      .subscribe();
  }

  /**
   * trackBy fuer die Hub-Karten: jeder 30s-Refresh erzeugt frische Objekte, ohne
   * stabile Identitaet wuerde Angular alle Karten-Knoten neu erzeugen und ein per
   * Tastatur fokussiertes Element verlöre im Takt den Fokus.
   */
  trackByInsight(_index: number, item: HubInsight): string {
    return item.dismissEntityId ?? item.checkApplianceEntityId ?? item.tapAction ?? item.title;
  }

  /** Klick/Tastatur auf eine Hub-Karte; nur antippbare Karten tun etwas. */
  activateInsight(item: HubInsight): void {
    if (item.dismissEntityId) {
      this.dismissInsight(item.dismissEntityId);
    } else if (item.checkApplianceEntityId) {
      this.checkRunningAppliance(item.checkApplianceEntityId);
    } else if (item.tapAction === 'laundry-removed') {
      this.markLaundryRemoved();
    } else if (item.tapAction === 'laundry-hide') {
      this.hideLaundryDrying();
    } else if (item.tapAction === 'grocery-deals') {
      this.groceryDialogOpen = true;
    } else if (item.tapAction === 'blaulicht') {
      this.blaulichtDialogOpen = true;
    }
  }

  /** Symbol rechts an einer antippbaren Hub-Karte. */
  insightTapIcon(item: HubInsight): string {
    if (item.tapAction === 'grocery-deals' || item.tapAction === 'blaulicht') {
      return 'chevron_right';
    }
    if (item.checkApplianceEntityId) {
      return 'sync';
    }
    return item.tapAction === 'laundry-hide' ? 'close' : 'done';
  }

  /** Bildschirmleser-Text einer antippbaren Hub-Karte. */
  insightAriaLabel(item: HubInsight): string | null {
    if (item.dismissEntityId) {
      return item.title + ' als erledigt markieren';
    }
    if (item.checkApplianceEntityId) {
      return item.title + ' prüfen';
    }
    switch (item.tapAction) {
      case 'laundry-hide': return item.title + ' ausblenden';
      case 'laundry-removed': return item.title + ' als abgenommen markieren';
      case 'grocery-deals':
      case 'blaulicht': return item.title + ' anzeigen';
      default: return null;
    }
  }

  closeGroceryDialog(): void {
    this.groceryDialogOpen = false;
  }

  /**
   * Blendet ein Angebot auf diesem Geraet aus. Der Dialog bleibt auch nach dem letzten
   * offen, damit sich ein Versehen sofort zuruecknehmen laesst.
   */
  hideGroceryItem(item: GrocerySummaryItem): void {
    this.setHiddenGroceryDeals({ ...this.hiddenGroceryDeals, [groceryItemKey(item)]: Date.now() });
  }

  /** Holt alle ausgeblendeten Angebote zurueck. */
  restoreGroceryItems(): void {
    this.setHiddenGroceryDeals({});
  }

  private setHiddenGroceryDeals(hidden: HiddenGroceryDeals): void {
    this.hiddenGroceryDeals = hidden;
    saveHiddenGroceryDeals(hidden);
    this.applyGroceryItems();
  }

  trackGroceryItem(_index: number, item: GrocerySummaryItem): string {
    return item.deal?.fingerprint ?? `${item.productName}|${item.chain}|${item.basePrice}`;
  }

  groceryBasePrice(item: GrocerySummaryItem): string {
    return formatBasePrice(item.basePrice, item.baseUnit);
  }

  groceryReference(item: GrocerySummaryItem): string {
    return item.deal ? formatReference(item.deal) : '';
  }

  groceryValidity(item: GrocerySummaryItem): string {
    return item.deal ? formatValidity(item.deal.validFrom, item.deal.validTo) : '';
  }

  /**
   * Meldet die Waesche als abgenommen. Wie beim Wegtippen der Maschinenkarten wird der
   * Stand vorher frisch geladen: endete die Trocknung inzwischen anderweitig, wird
   * nichts gemeldet (der Server wuerde mit 409 antworten).
   */
  private markLaundryRemoved(): void {
    this.laundryService.getState().subscribe({
      next: state => {
        if (state.status !== 'drying' && state.status !== 'maybe_dry') {
          this.applyLaundryState(state);
          return;
        }
        this.laundryService.markRemoved().subscribe({
          next: updated => this.applyLaundryState(updated),
          error: () => { /* Karte bleibt stehen, bis der naechste Abruf die Wahrheit bringt. */ }
        });
      },
      error: () => { /* Frischer Stand nicht verfuegbar: nicht melden. */ }
    });
  }

  /**
   * Blendet die Trocknungskarte des laufenden Waschgangs auf diesem Geraet aus. Der
   * Waschgang laeuft weiter: wird die Waesche „vielleicht trocken“, erscheint die Karte
   * dafuer wieder (und der Push-Flow meldet sich).
   */
  private hideLaundryDrying(): void {
    const startedAt = this.laundryState?.startedAt;
    if (!startedAt) {
      return;
    }
    this.hiddenDryingSession = startedAt;
    saveHiddenDryingSession(startedAt);
    this.applyLaundryState(this.laundryState);
  }

  applyLaundryState(state: LaundryState | null): void {
    this.laundryState = state;
    this.laundryInsight = buildLaundryInsight(state, new Date(), this.hiddenDryingSession);
    this.rebuildInsights();
  }

  /** Waesche-Karte: 30-s-Abruf, ein Fehler behaelt den letzten Stand. */
  private startLaundryRefresh(): void {
    this.laundrySubscription = interval(DashboardComponent.LAUNDRY_REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() => this.laundryService.getState().pipe(catchError(() => EMPTY)))
      )
      .subscribe(state => this.applyLaundryState(state));
  }

  /**
   * Raeumt eine antippbare Hub-Karte weg, indem der zugehoerige Helfer ausgeschaltet
   * wird.
   *
   * <p>Eine Pruefung gegen den lokal gehaltenen {@link applianceEntities}-Stand waere
   * wirkungslos: die Karte existiert genau dann, wenn diese Liste bereits "on" sagt
   * (beide werden ausschliesslich gemeinsam gesetzt) — der Guard liesse also jeden
   * Klick durch, selbst wenn der Helfer laengst woanders abgeraeumt wurde (Helfer-
   * Seite, oder der Flow-Trigger "Maschine laeuft wieder"). Der Endpunkt ist ein
   * *Toggle*, ein solcher Klick schaltete ihn also wieder EIN.
   *
   * <p>Deshalb wird der Stand hier vor dem Schalten frisch geladen (Preis: ein
   * zusaetzlicher Abruf je Antippen) und nur geschaltet, wenn der Helfer dort noch
   * "on" ist — die Grundidee ist dieselbe wie bei {@link confirmToggle} (gegen einen
   * aktuellen Stand pruefen statt gegen einen veralteten), der Mechanismus aber ein
   * anderer: dort eine festgehaltene Dialog-Kopie, hier ein echter Refetch. Schlaegt
   * der frische Abruf oder das Schalten fehl, bleibt die Karte stehen — sie ist die
   * ehrliche Anzeige des Serverzustands.
   */
  dismissInsight(entityId: string): void {
    this.entityStateService.getEntities('INPUT_BOOLEAN', 'MANUAL').subscribe({
      next: entities => {
        this.applianceEntities = entities;
        const current = entities.find(entity => entity.entityId === entityId);
        if (current?.state !== 'on') {
          this.refreshApplianceInsights();
          return;
        }
        this.switchService.toggle(entityId).subscribe({
          next: updated => {
            this.applianceEntities = this.applianceEntities.map(entity =>
              entity.entityId === entityId ? { ...entity, state: updated.state } : entity);
            this.refreshApplianceInsights();
          },
          error: () => { /* Karte bleibt stehen, bis der naechste Refresh die Wahrheit bringt. */ }
        });
      },
      error: () => { /* Frischer Stand nicht verfuegbar: nicht schalten, Karte bleibt stehen. */ }
    });
  }

  /**
   * Tap on a "machine running" card: reloads the helpers and the plug readings and
   * switches the running helper off only if the fresh reading says the machine draws
   * less than the flows' threshold. A running machine, an unreachable plug or a failed
   * request leaves the card as it is (the refreshed card then shows the current watts).
   * Like {@link dismissInsight}, the helper is toggled only while the fresh state is
   * still "on" — the endpoint is a toggle.
   */
  checkRunningAppliance(runningHelperId: string): void {
    forkJoin({
      helpers: this.entityStateService.getEntities('INPUT_BOOLEAN', 'MANUAL'),
      sensors: this.entityStateService.getEntities('SENSOR', 'MEROSS')
    }).subscribe({
      next: ({ helpers, sensors }) => {
        this.applianceEntities = helpers;
        this.appliancePowerSensors = sensors;
        const helperOn = helpers.find(entity => entity.entityId === runningHelperId)?.state === 'on';
        if (!helperOn || checkApplianceRun(runningHelperId, sensors, Date.now()) !== 'stopped') {
          this.refreshApplianceInsights();
          return;
        }
        this.switchService.toggle(runningHelperId).subscribe({
          next: updated => {
            this.applianceEntities = this.applianceEntities.map(entity =>
              entity.entityId === runningHelperId ? { ...entity, state: updated.state } : entity);
            this.refreshApplianceInsights();
          },
          error: () => this.refreshApplianceInsights()
        });
      },
      error: () => { /* No fresh state: do not switch, the card stays. */ }
    });
  }

  private refreshApplianceInsights(): void {
    const now = Date.now();
    this.applianceInsights = [
      ...buildApplianceInsights([...this.applianceEntities, ...this.appliancePowerSensors, ...this.washerDryerEntities], now),
      ...buildReminderInsights(this.applianceEntities, now)
    ];
    this.rebuildInsights();
  }

  /** Komponiert den Hub: offene Tueren und Fenster voran, dann fertige Maschinen, Muell, Termine, Lueften, Schloss- und Tracker-Akku. */
  private rebuildInsights(): void {
    this.insights = [
      ...this.doorInsights,
      ...this.applianceInsights,
      ...(this.teslaChargingInsight ? [this.teslaChargingInsight] : []),
      ...this.accountLoginInsights,
      ...(this.laundryInsight ? [this.laundryInsight] : []),
      ...(this.agentInsight ? [this.agentInsight] : []),
      ...(this.blaulichtInsight ? [this.blaulichtInsight] : []),
      ...(this.groceryInsight ? [this.groceryInsight] : []),
      ...this.wasteInsights,
      ...this.calendarInsights,
      ...(this.ventilationInsight ? [this.ventilationInsight] : []),
      ...(this.lockBatteryInsight ? [this.lockBatteryInsight] : []),
      ...(this.trackerBatteryInsight ? [this.trackerBatteryInsight] : [])
    ];
  }

  /**
   * Haelt die Tuer- und Fenster-offen-Karten im Hub aktuell. Ein Ladefehler leert die Karten
   * bewusst (Muster Lueftung): eine veraltete "Tuer offen"-Meldung waere schlimmer
   * als eine kurz fehlende — bei einem Zigbee-Ausfall werden die Kontakte ohnehin
   * `unavailable` und zaehlen dann nicht als offen.
   */
  private startDoorRefresh(): void {
    this.doorSubscription = interval(DashboardComponent.DOOR_REFRESH_MS)
      .pipe(startWith(0), switchMap(() => this.loadDoorInsights()))
      .subscribe();
  }

  /**
   * Fenster-/Tuerkontakte aus Zigbee und vom Dirigera-Hub. Gefiltert wird bewusst nach
   * Quelle: die Nuki-Haustuer traegt ebenfalls deviceClass "door" und bliebe sonst nicht
   * draussen (siehe Modus-Aktivierungs-Checks).
   */
  private loadContactEntities(): Observable<EntityState[]> {
    return forkJoin([
      this.entityStateService.getEntities('BINARY_SENSOR', 'ZIGBEE'),
      this.entityStateService.getEntities('BINARY_SENSOR', 'DIRIGERA')
    ]).pipe(map(([zigbee, dirigera]) => [...zigbee, ...dirigera]));
  }

  /**
   * Tuer-/Fensterkarten plus die Vorwarnung „Schlafzimmer kuehlt aus“. Steht diese,
   * ersetzt sie die normale Fensterkarte der Balkontuer. Ein Fehler beim Temperaturabruf
   * laesst nur die Vorwarnung weg, nie die Tuer- und Fensterkarten.
   */
  private loadDoorInsights(): Observable<void> {
    return forkJoin([
      this.loadContactEntities().pipe(catchError(() => of<EntityState[]>([]))),
      this.entityStateService.getEntities('SENSOR', 'ALEXA').pipe(catchError(() => of<EntityState[]>([])))
    ]).pipe(
      map(([contacts, alexaSensors]) => {
        const now = Date.now();
        const bedroom = alexaSensors.find(entity => entity.entityId === BEDROOM_TEMPERATURE_ENTITY_ID);
        const coldWarning = buildBalconyColdInsight(contacts, bedroom, now);
        const windowContacts = coldWarning
          ? contacts.filter(entity => entity.entityId !== BALCONY_DOOR_ENTITY_ID)
          : contacts;
        this.doorInsights = [
          ...(coldWarning ? [coldWarning] : []),
          ...buildDoorInsights(contacts, now),
          ...buildWindowInsights(windowContacts, now)
        ];
        this.rebuildInsights();
      })
    );
  }

  /**
   * Haelt die Karten fertiger Maschinen aktuell. Quelle sind die Helfer, die die
   * Flows "Waschmaschine/Spuelmaschine fertig" setzen. Ein Ladefehler leert die
   * Karten bewusst (Muster Tueren): eine Karte ohne bekannten Serverzustand liesse
   * sich auch nicht mehr sinnvoll wegtippen.
   */
  private startApplianceRefresh(): void {
    this.applianceSubscription = interval(DashboardComponent.APPLIANCE_REFRESH_MS)
      .pipe(startWith(0), switchMap(() => forkJoin([this.loadApplianceInsights(), this.loadAccountLoginInsights()])))
      .subscribe();
  }

  private loadApplianceInsights(): Observable<void> {
    return forkJoin({
      helpers: this.entityStateService.getEntities('INPUT_BOOLEAN', 'MANUAL').pipe(catchError(() => of([]))),
      // Ein Fehler hier behaelt den letzten Stand: die Karten haengen an den Helfern.
      sensors: this.entityStateService.getEntities('SENSOR', 'MEROSS')
        .pipe(catchError(() => of(this.appliancePowerSensors))),
      washerDryer: this.entityStateService.getEntities('SENSOR', 'WASHER_DRYER')
        .pipe(catchError(() => of(this.washerDryerEntities)))
    }).pipe(
      map(({ helpers, sensors, washerDryer }) => {
        this.applianceEntities = helpers;
        this.appliancePowerSensors = sensors;
        this.washerDryerEntities = washerDryer;
        this.refreshApplianceInsights();
      })
    );
  }

  /** Abgelaufene Anmeldungen; ein Ladefehler behaelt die letzten Karten (nie ein geratenes „alles gut“). */
  private loadAccountLoginInsights(): Observable<void> {
    return this.entityStateService.getEntities('BINARY_SENSOR', 'ACCOUNT_LOGIN').pipe(
      map(entities => {
        this.accountLoginInsights = buildAccountLoginInsights(entities);
        this.rebuildInsights();
      }),
      catchError(() => of(undefined))
    );
  }

  /**
   * Millisekunden bis kurz nach dem naechsten lokalen Mitternachtswechsel.
   * Der kleine Versatz (5s) ist bewusst: bei exakt 00:00:00 koennte der Server bei
   * minimal abweichender Uhr noch "gestern" liefern.
   */
  private msUntilNextMidnight(): number {
    const now = new Date();
    const midnight = new Date(now.getFullYear(), now.getMonth(), now.getDate() + 1, 0, 0, 5);
    return midnight.getTime() - now.getTime();
  }

  /** Millisekunden bis kurz nach der naechsten lokalen Stunde `hour` (heute oder morgen). */
  private msUntilNextHour(hour: number): number {
    const now = new Date();
    const next = new Date(now.getFullYear(), now.getMonth(), now.getDate(), hour, 0, 5);
    if (next.getTime() <= now.getTime()) {
      next.setDate(next.getDate() + 1);
    }
    return next.getTime() - now.getTime();
  }

  private startNukiRefresh(): void {
    this.nukiSubscription = interval(DashboardComponent.NUKI_REFRESH_MS)
      .pipe(
        startWith(0),
        // Ladefehler behalten die zuletzt bekannten Schlösser (null = kein Update).
        switchMap(() => this.nukiService.getLocks().pipe(catchError(() => of<NukiLock[] | null>(null))))
      )
      .subscribe(locks => {
        this.nukiLoading = false;
        if (locks) {
          this.applyNukiLocks(locks);
          this.nukiError = null;
        } else if (this.nukiLocks.length === 0) {
          this.nukiError = 'Schloss nicht erreichbar.';
        } else {
          // Alte Schlossdaten bleiben sichtbar, aber als evtl. veraltet gekennzeichnet.
          this.nukiError = 'Verbindung unterbrochen – Anzeige evtl. veraltet.';
        }
      });
  }

  private startPetRefresh(): void {
    this.petSubscription = interval(DashboardComponent.PETS_REFRESH_MS)
      .pipe(startWith(0), switchMap(() => this.loadPets()))
      .subscribe();
  }

  /** Versorgt die Hund-Kachel und die Tracker-Akku-Karte im Hub. */
  private loadPets(): Observable<void> {
    return this.tractiveService.getPets().pipe(
      // Ladefehler behalten die zuletzt bekannten Tiere (null = kein Update).
      catchError(() => of<TractivePet[] | null>(null)),
      map(pets => {
        if (pets) {
          this.pets = pets;
          this.trackerBatteryInsight = buildTrackerBatteryInsight(pets);
          this.rebuildInsights();
        }
      })
    );
  }

  /**
   * Haelt den Zustand der Zigbee-Anbindung fuer den Fussleisten-Hinweis aktuell. Das
   * Wandtablet laedt die Seite genau einmal und nie wieder, deshalb dasselbe Polling-Muster
   * wie bei den Nachbar-Kacheln (z. B. {@link startPetRefresh}). Ein fehlgeschlagener Abruf
   * loescht den zuletzt bekannten Wert bewusst nicht (null = kein Update) – sonst wuerde ein
   * einzelner Netzwerkfehler die Kachel verschwinden lassen, obwohl Zigbee gesund ist.
   */
  private startZigbeeHealthRefresh(): void {
    this.zigbeeHealthSubscription = interval(DashboardComponent.ZIGBEE_HEALTH_REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() => this.zigbeeService.getHealth().pipe(catchError(() => of<ZigbeeHealth | null>(null))))
      )
      .subscribe(health => {
        if (health) {
          this.zigbeeHealth = health;
        }
      });
  }

  /**
   * Haelt die Vorrats-Kacheln aktuell (Muster {@link startPetRefresh}; startWith(0)
   * uebernimmt den initialen Load). Das Wandtablet laedt die Seite genau einmal — ohne
   * Polling bliebe die Kachel wochenlang auf dem Stand des Seitenladens. 10 Minuten
   * reichen, der Bestand aendert sich nur zweimal am Tag. Ein fehlgeschlagener Abruf
   * behaelt den letzten Stand (null = kein Update) statt die Kacheln verschwinden zu lassen.
   */
  private startPetSupplyRefresh(): void {
    this.petSupplySubscription = interval(DashboardComponent.PET_SUPPLY_REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() => this.petSupplyService.getSupplies().pipe(catchError(() => of<PetSupply[] | null>(null))))
      )
      .subscribe(supplies => {
        if (supplies) {
          this.petSupplies = supplies;
        }
      });
  }

  /** Nur Tiere mit einer Aussage; ohne sie bleibt die Kachel leer statt zu raten. */
  get petsWithVerdict(): TractivePet[] {
    return this.pets.filter(pet => pet.atHome != null);
  }

  petStatusLabel(pet: TractivePet): string {
    return pet.atHome ? 'Zu Hause' : 'Unterwegs';
  }

  petStatusIcon(pet: TractivePet): string {
    return pet.atHome ? 'home' : 'pets';
  }

  /** Symbol der Vorrats-Kachel; siehe petSupplyIcon fuer die Zuordnung. */
  petSupplyIcon(supply: PetSupply): string {
    return petSupplyLevelIcon(supply);
  }

  petSupplyTone(supply: PetSupply): PetSupplyTone {
    return petSupplyLevelTone(supply);
  }

  /**
   * Der Vorrat des offenen Dialogs, JEDES MAL frisch aus der aktuellen Liste
   * aufgeloest — ein Hintergrund-Refresh bei offenem Dialog darf nicht dazu
   * fuehren, dass auf einem veralteten Stand gebucht wird.
   */
  get petSupplyDialogSupply(): PetSupply | null {
    if (this.petSupplyDialogKey === null) {
      return null;
    }
    return this.petSupplies.find(supply => supply.key === this.petSupplyDialogKey) ?? null;
  }

  /** Öffnet den Erfassungs-Dialog; die Korrektur ist mit dem aktuellen Bestand vorbelegt. */
  openPetSupplyDialog(supply: PetSupply): void {
    this.petSupplyDialogKey = supply.key;
    this.petSupplyError = null;
    this.petSupplySuccess = null;
    this.petSupplyPurchaseAmount = null;
    this.petSupplyPurchaseNote = '';
    this.petSupplyCorrectionAmount = supply.amountRemaining;
    this.petSupplyCorrectionNote = '';
  }

  closePetSupplyDialog(): void {
    this.petSupplyDialogKey = null;
  }

  submitPetSupplyPurchase(): void {
    const supply = this.petSupplyDialogSupply;
    const amount = this.petSupplyPurchaseAmount;
    if (supply === null || amount == null || amount <= 0) {
      return;
    }
    this.mutatePetSupply(
      this.petSupplyService.recordPurchase(supply.key, amount, this.petSupplyPurchaseNote),
      updated => {
        this.petSupplySuccess = `+${formatNumber(amount, 'de', '1.0-2')} ${updated.unit} gebucht`;
        this.petSupplyPurchaseAmount = null;
        this.petSupplyPurchaseNote = '';
      });
  }

  submitPetSupplyCorrection(): void {
    const supply = this.petSupplyDialogSupply;
    if (supply === null || this.petSupplyCorrectionAmount == null || this.petSupplyCorrectionAmount < 0) {
      return;
    }
    this.mutatePetSupply(
      this.petSupplyService.correctStock(supply.key, this.petSupplyCorrectionAmount, this.petSupplyCorrectionNote),
      updated => {
        this.petSupplySuccess = `Bestand auf ${formatNumber(updated.amountRemaining, 'de', '1.0-2')} ${updated.unit} gesetzt`;
        this.petSupplyCorrectionNote = '';
      });
  }

  /** Schnellwahl-Chips des Einkaufs, aus Ziel und Bestand des offenen Vorrats. */
  get petSupplyPurchasePresets(): PurchasePreset[] {
    const supply = this.petSupplyDialogSupply;
    return supply ? purchasePresets(supply) : [];
  }

  /**
   * trackBy fuer die Schnellwahl-Chips: der Getter oben baut bei jedem Change-
   * Detection-Lauf frische Objekte, ohne stabile Identitaet wuerde Angular die
   * Chips staendig neu erzeugen - ein gerade angeklickter Chip verlöre dabei
   * seinen eigenen aktiv-Zustand-Uebergang (und jeden Tastaturfokus).
   */
  trackByPetSupplyPreset(_index: number, preset: PurchasePreset): number {
    return preset.amount;
  }

  /** Stepper des Einkaufs: Untergrenze ein Rasterschritt (0 Dosen kauft niemand). */
  stepPetSupplyPurchase(direction: 1 | -1): void {
    const supply = this.petSupplyDialogSupply;
    if (supply) {
      this.petSupplyPurchaseAmount = stepAmount(this.petSupplyPurchaseAmount, supply.step, direction, supply.step);
    }
  }

  /** Stepper der Korrektur: Untergrenze 0 (leerer Vorrat ist ein gueltiger Stand). */
  stepPetSupplyCorrection(direction: 1 | -1): void {
    const supply = this.petSupplyDialogSupply;
    if (supply) {
      this.petSupplyCorrectionAmount = stepAmount(this.petSupplyCorrectionAmount, supply.step, direction, 0);
    }
  }

  applyPetSupplyPreset(amount: number): void {
    this.petSupplyPurchaseAmount = amount;
  }

  /** Vorschauzeile der Korrektur: was aendert der eingegebene Bestand gegenueber jetzt? */
  petSupplyCorrectionPreview(supply: PetSupply): string {
    const delta = correctionDelta(this.petSupplyCorrectionAmount, supply.amountRemaining);
    if (delta === null) {
      return 'Bestand eingeben';
    }
    if (delta === 0) {
      return 'Unverändert gegenüber jetzt';
    }
    const sign = delta > 0 ? '+' : '−';
    return `${sign}${formatNumber(Math.abs(delta), 'de', '1.0-2')} ${supply.unit} gegenüber jetzt`;
  }

  petSupplyBarWidth(percent: number): number {
    return petSupplyLevelBarWidth(percent);
  }

  private mutatePetSupply(request: Observable<PetSupply>, onSuccess: (updated: PetSupply) => void): void {
    this.petSupplySaving = true;
    this.petSupplyError = null;
    this.petSupplySuccess = null;
    request.subscribe({
      next: updated => {
        this.petSupplySaving = false;
        this.petSupplies = this.petSupplies.map(supply => supply.key === updated.key ? updated : supply);
        this.petSupplyCorrectionAmount = updated.amountRemaining;
        onSuccess(updated);
      },
      error: (err: Error) => {
        this.petSupplySaving = false;
        this.petSupplyError = err.message;
      }
    });
  }

  /**
   * Anwesenheitsanzeige in der Kopfzeile. Ein fehlgeschlagener Refresh
   * behaelt den letzten Stand (null = kein Update) statt die Anzeige
   * verschwinden zu lassen.
   */
  /** Ein Fehler laesst die letzte Karte stehen (Muster Anwesenheit). */
  private startAgentRefresh(): void {
    this.agentSubscription = interval(DashboardComponent.AGENT_REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() => this.agentService.getSummary()
          .pipe(catchError(() => of<AgentSummary | null>(null))))
      )
      .subscribe(summary => {
        if (summary) {
          this.agentInsight = buildAgentInsight(summary);
          this.rebuildInsights();
        }
      });
  }

  /** Card text leaves out events hidden on this device (the dialog may have just hidden some). */
  rebuildBlaulichtInsight(): void {
    this.blaulichtInsight = buildBlaulichtInsight(this.blaulichtBriefing, loadHiddenBlaulichtEvents());
    this.rebuildInsights();
  }

  closeBlaulichtDialog(): void {
    this.blaulichtDialogOpen = false;
    this.rebuildBlaulichtInsight();
  }

  /** Blaulicht-Karte: ein Fehler laesst die Karte weg (nie ein veraltetes „ruhig“ behaupten). */
  private startBlaulichtRefresh(): void {
    this.blaulichtSubscription = interval(DashboardComponent.BLAULICHT_REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() => this.blaulichtService.getBriefing()
          .pipe(catchError(() => of<BlaulichtBriefing | null>(null))))
      )
      .subscribe(briefing => {
        this.blaulichtBriefing = briefing;
        this.rebuildBlaulichtInsight();
      });
  }

  /** Schnaeppchen-Karte: ein Fehler laesst die Karte weg (nie eine veraltete Zahl behaupten). */
  /**
   * Tesla charging card in the hub. A failed read keeps the last card (the backend holds
   * the car's state; unconfigured Tesla simply yields no card).
   */
  private startTeslaChargingRefresh(): void {
    this.teslaChargingSubscription = interval(DashboardComponent.TESLA_CHARGING_REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() => this.teslaService.getStatus()
          .pipe(catchError(() => of<TeslaStatus | null>(null))))
      )
      .subscribe(status => {
        if (status) {
          this.teslaChargingInsight = buildTeslaChargingInsight(status, new Date());
          this.rebuildInsights();
        }
      });
  }

  private startGroceryRefresh(): void {
    this.grocerySubscription = interval(DashboardComponent.GROCERY_REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() => this.groceryService.getSummary()
          .pipe(catchError(() => of<GrocerySummary | null>(null))))
      )
      .subscribe(summary => {
        this.grocerySummary = summary;
        this.applyGroceryItems();
        if (this.groceryItems.length === 0 && this.hiddenGroceryItems.length === 0) {
          this.groceryDialogOpen = false;
        }
      });
  }

  /** Baut Hub-Karte und Dialogliste aus dem letzten Stand, ohne die ausgeblendeten Angebote. */
  private applyGroceryItems(): void {
    const viewerId = this.authService.currentUser()?.id ?? null;
    const tabletMode = this.viewMode.isTabletView();
    const items = this.grocerySummary ? visibleGroceryItems(this.grocerySummary, viewerId, tabletMode) : [];
    const isHidden = (item: GrocerySummaryItem) => groceryItemKey(item) in this.hiddenGroceryDeals;
    this.groceryItems = items.filter(item => !isHidden(item));
    this.hiddenGroceryItems = items.filter(isHidden);
    this.groceryInsight = buildGroceryInsight({ items: this.groceryItems }, viewerId, tabletMode);
    this.rebuildInsights();
  }

  private startPresenceRefresh(): void {
    this.presenceSubscription = interval(DashboardComponent.PRESENCE_REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() => this.presenceService.getStatus()
          .pipe(catchError(() => of<PresenceStatusResponse | null>(null))))
      )
      .subscribe(status => {
        if (status) {
          this.presence = status;
        }
      });
  }

  /** Nur Personen mit erfassten Geraeten; ohne sie bleibt die Anzeige weg. */
  get presencePersons(): PresencePersonStatus[] {
    return this.presence?.persons ?? [];
  }

  /** `trackBy` fuer die Personenkreise: Objekte kommen alle 30 s frisch vom
   *  Refresh, ohne Identitaet ueber `userId` risse Angular auf dem dauerhaft
   *  laufenden Wandtablet bei jedem Poll alle Kreise ab und baute sie neu. */
  trackByPersonId(_index: number, person: PresencePersonStatus): number {
    return person.userId;
  }

  /**
   * `unknown` bekommt einen eigenen (neutralen) Ring und darf NICHT wie
   * „abwesend" aussehen: nach jedem Backend-Neustart steht jede Person bis
   * zum Ablauf der Karenzzeit auf `unknown` (die Messwerte leben nur im
   * Speicher). Faltete man das in „abwesend", zeigte das Wandtablet nach
   * jedem Deploy minutenlang einen leeren Haushalt als komplett rot an.
   * `unavailable` (keine aktiven Geraete) ist ebenfalls keine Aussage ueber
   * Anwesenheit und bekommt deshalb denselben neutralen Ring wie `unknown`.
   *
   * Beide Abbildungen (diese und `presenceLabel`) zaehlen jeden Zustand
   * einzeln auf und haben bewusst KEIN `default` — mit `noImplicitReturns`
   * wird eine kuenftige fuenfte Auspraegung von `PresencePersonState` dadurch
   * zum Compilerfehler statt still auf dem falschen Ring zu landen
   * (Gegenstueck zu `PresenceEvaluator.entityState` im Backend, das aus
   * demselben Grund ohne `default` geschrieben ist).
   */
  presenceRingClass(person: PresencePersonStatus): string {
    switch (person.state) {
      case 'on':
        return 'lumina__presence-circle--on';
      case 'off':
        return 'lumina__presence-circle--off';
      case 'unavailable':
      case 'unknown':
        return 'lumina__presence-circle--neutral';
    }
  }

  presenceLabel(person: PresencePersonStatus): string {
    switch (person.state) {
      case 'on':
        return 'Zu Hause';
      case 'off':
        return person.lastSeenAt
          ? `Abwesend seit ${formatDate(person.lastSeenAt, 'HH:mm', 'de')}`
          : 'Abwesend';
      case 'unavailable':
        return 'Keine aktiven Geräte';
      case 'unknown':
        return 'Unbekannt';
    }
  }

  /** Voller Name + Zustand auf Deutsch, fuer `aria-label`/`title` der Kreise. */
  presenceAriaLabel(person: PresencePersonStatus): string {
    return `${person.displayName} • ${this.presenceLabel(person)}`;
  }

  /**
   * Material-Symbol je Zustand fuer die Personenkreise, statt einer Initiale.
   * `unavailable` und `unknown` teilen weiterhin den neutralen Ring
   * (`presenceRingClass`), bekommen hier aber bewusst UNTERSCHIEDLICHE
   * Glyphen: das war vorher nur ueber den fuer das KIOSK-Wandtablet
   * unerreichbaren Tooltip unterscheidbar, jetzt auch auf einen Blick.
   * Exhaustiver `switch` ohne `default` — mit `noImplicitReturns` wird eine
   * kuenftige fuenfte Auspraegung von `PresencePersonState` dadurch zum
   * Compilerfehler statt still auf dem falschen Symbol zu landen (gleiche
   * Absicherung wie `presenceRingClass`/`presenceLabel`).
   */
  presenceIcon(person: PresencePersonStatus): string {
    switch (person.state) {
      case 'on':
        return 'home';
      case 'off':
        return 'directions_walk';
      case 'unavailable':
        return 'signal_disconnected';
      case 'unknown':
        return 'help';
    }
  }

  /** Öffnet den Spaziergänge-Dialog und lädt die letzten 7 Tage pro Hund. */
  openWalksDialog(): void {
    if (this.petsWithVerdict.length === 0) {
      return;
    }
    this.walksDialogOpen = true;
    const requestId = ++this.walksRequestId;
    this.walkSections = this.petsWithVerdict.map(pet => ({
      pet, dayGroups: [], loading: true, error: null, empty: false
    }));
    for (const section of this.walkSections) {
      this.tractiveService.getWalks(section.pet.trackerId).subscribe({
        next: walks => {
          if (requestId !== this.walksRequestId) {
            return;
          }
          section.loading = false;
          section.empty = walks.length === 0;
          section.dayGroups = this.groupWalksByDay(walks);
        },
        error: err => {
          if (requestId !== this.walksRequestId) {
            return;
          }
          section.loading = false;
          section.error = err?.error?.message ?? 'Spaziergänge konnten nicht geladen werden.';
        }
      });
    }
  }

  closeWalksDialog(): void {
    this.walksDialogOpen = false;
    this.walksRequestId++;
    this.walkSections = [];
  }

  /** Gruppiert nach Kalendertag; einzige Definition in shared/walk-format.util.ts. */
  private groupWalksByDay(walks: TractiveWalk[]): { label: string; walks: TractiveWalk[] }[] {
    return groupWalks(walks);
  }

  walkTimeRange(walk: TractiveWalk): string {
    return formatWalkTimeRange(walk);
  }

  walkDuration(walk: TractiveWalk): string {
    return formatWalkDuration(walk);
  }

  walkDistance(walk: TractiveWalk): string {
    return formatWalkDistance(walk);
  }

  private executeNukiAction(lock: NukiLock, action: NukiLockActionType): void {
    this.pendingNukiIds.add(lock.smartlockId);
    this.nukiError = null;
    this.nukiService.sendAction(lock.smartlockId, action).subscribe({
      next: () => {
        this.pendingNukiIds.delete(lock.smartlockId);
        this.refreshNukiLocks();
      },
      error: () => {
        this.pendingNukiIds.delete(lock.smartlockId);
        this.nukiError = `${lock.name}: Aktion fehlgeschlagen.`;
      }
    });
  }

  private refreshNukiLocks(): void {
    this.nukiService.getLocks().pipe(catchError(() => of<NukiLock[]>([]))).subscribe(locks => {
      if (locks.length > 0) {
        this.applyNukiLocks(locks);
      }
    });
  }

  /** Uebernimmt die Schloesser und haelt die Akku-Karte im Hub dazu aktuell. */
  private applyNukiLocks(locks: NukiLock[]): void {
    this.nukiLocks = locks;
    this.lockBatteryInsight = buildLockBatteryInsight(locks);
    this.rebuildInsights();
  }

  private loadTopSwitches(): void {
    this.topSwitchRequest().subscribe(switches => (this.topSwitches = switches));
  }

  private topSwitchRequest() {
    return this.switchService.getSwitches(DashboardComponent.SWITCH_TILE_LIMIT, 'tile').pipe(
      catchError(() => of<SwitchEntity[]>([]))
    );
  }

}

/** Live-Gauge des Energieflusses (PV, Verbrauch, Bezug/Einspeisung). */
interface EnergyGauge {
  readonly key: 'pv' | 'consumption' | 'grid';
  /** Farbton-Modifier: 'grid' = Bezug (rot), 'export' = Einspeisung (gruen). */
  readonly tone: 'pv' | 'consumption' | 'grid' | 'export';
  readonly label: string;
  readonly icon: string;
  readonly value: string;
  readonly offset: number;
}

/** Spaziergänge eines Hundes, gruppiert nach Tag. */
interface PetWalkSection {
  pet: TractivePet;
  dayGroups: { label: string; walks: TractiveWalk[] }[];
  loading: boolean;
  error: string | null;
  empty: boolean;
}

