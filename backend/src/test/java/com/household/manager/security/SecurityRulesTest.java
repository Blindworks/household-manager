package com.household.manager.security;

import com.household.manager.agent.AgentController;
import com.household.manager.agent.AgentNoteService;
import com.household.manager.agent.AgentNotifier;
import com.household.manager.agent.AgentPolicyService;
import com.household.manager.agent.AgentProposalService;
import com.household.manager.agent.AgentRunRecorder;
import com.household.manager.agent.AgentSettingsService;
import com.household.manager.agent.AgentTokenBudget;
import com.household.manager.agent.AgentWakeService;
import com.household.manager.audit.AuditService;
import com.household.manager.blesensor.BleSensorAdminService;
import com.household.manager.blesensor.BleSensorController;
import com.household.manager.blesensor.BleSensorIngestService;
import com.household.manager.calendar.CalendarCategoryController;
import com.household.manager.calendar.CalendarCategoryService;
import com.household.manager.calendar.CalendarEventController;
import com.household.manager.calendar.CalendarEventService;
import com.household.manager.controller.SmartDeviceController;
import com.household.manager.controller.SwitchController;
import com.household.manager.controller.TabletNightController;
import com.household.manager.controller.TabletPresenceController;
import com.household.manager.dto.SmartDeviceResponse;
import com.household.manager.entitystate.SwitchCommandService;
import com.household.manager.entitystate.SwitchQueryService;
import com.household.manager.model.entity.AppUser;
import com.household.manager.model.entity.ServiceToken;
import com.household.manager.model.entity.UserRole;
import com.household.manager.nuki.NukiController;
import com.household.manager.nuki.NukiLockService;
import com.household.manager.petsupply.PetSupplyController;
import com.household.manager.petsupply.PetSupplyService;
import com.household.manager.push.PushController;
import com.household.manager.push.PushNotificationService;
import com.household.manager.push.PushSubscriptionService;
import com.household.manager.push.VapidKeyService;
import com.household.manager.repository.AppUserRepository;
import com.household.manager.repository.ZigbeeDeviceRepository;
import com.household.manager.repository.ZigbeeMeasurementRepository;
import com.household.manager.service.SmartDeviceService;
import com.household.manager.system.SystemController;
import com.household.manager.system.SystemRebootService;
import com.household.manager.tablet.TabletNightService;
import com.household.manager.tablet.TabletPresenceService;
import com.household.manager.zigbee.controller.ZigbeeController;
import com.household.manager.zigbee.controller.ZigbeeManagementController;
import com.household.manager.zigbee.dto.ZigbeeBridgeStatusResponse;
import com.household.manager.zigbee.service.ZigbeeDeviceManagementService;
import com.household.manager.zigbee.service.ZigbeeDevicePurgeService;
import com.household.manager.zigbee.service.ZigbeeDeviceQueryService;
import com.household.manager.zigbee.service.ZigbeeFlowReferenceService;
import com.household.manager.zigbee.service.ZigbeeLiveService;
import com.household.manager.zigbee.service.ZigbeeStreamMonitor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * WebMvc-Slice ueber drei repraesentative Controller + die echte SecurityConfig,
 * um die Rollenmatrix aus SecurityConfig gegen echte HTTP-Requests abzusichern.
 * URLs ohne Controller im Slice (z. B. /v1/flows, /v1/tractive/login) liefern bei
 * erlaubter Rolle 404 statt 403 — das reicht, um zu belegen, dass die
 * Autorisierungsregel durchlaesst (403 waere der Fehlerfall).
 *
 * <p>{@code GlobalExceptionHandler} wird aus dem Slice ausgeschlossen: sein
 * Exception.class-Catch-all faengt sonst Springs NoResourceFoundException fuer
 * Pfade ohne Controller ab und macht daraus einen 500 statt eines 404 — das
 * wuerde die "404 statt 403 belegt, dass die Regel durchlaesst"-Tests unten
 * verfaelschen. Betrifft nur diesen Test-Slice, nicht die echte Anwendung.
 */
@WebMvcTest(controllers = {com.household.manager.doorkey.DoorOpenController.class,
        com.household.manager.doorkey.DoorKeyAdminController.class, SwitchController.class, CalendarEventController.class,
        CalendarCategoryController.class, NukiController.class, TabletPresenceController.class, TabletNightController.class,
        HouseholdUserController.class, SystemController.class, PetSupplyController.class,
        PushController.class, SmartDeviceController.class, ZigbeeController.class,
        ZigbeeManagementController.class, AgentController.class, BleSensorController.class,
        com.household.manager.dirigera.DirigeraController.class,
        com.household.manager.systemlog.SystemLogController.class,
        com.household.manager.grocery.GroceryAdminController.class,
        com.household.manager.grocery.GroceryRunController.class,
        com.household.manager.blaulicht.settings.BlaulichtAdminController.class,
        com.household.manager.tesla.TeslaController.class,
        com.household.manager.tesla.TeslaAdminController.class,
        com.household.manager.tesla.tires.TeslaTiresController.class,
        com.household.manager.tesla.drive.TeslaDriveController.class,
        com.household.manager.tesla.charge.TeslaChargeController.class,
        com.household.manager.tesla.idle.TeslaIdleController.class,
        com.household.manager.tesla.sentry.TeslaSentryController.class,
        com.household.manager.tesla.software.TeslaSoftwareController.class,
        com.household.manager.tesla.commandlog.TeslaCommandLogController.class,
        com.household.manager.tesla.state.TeslaStateController.class,
        com.household.manager.tesla.activity.TeslaActivityController.class,
        com.household.manager.tesla.battery.TeslaBatteryController.class,
        com.household.manager.tesla.cost.TeslaCostController.class,
        com.household.manager.tesla.fuel.FuelComparisonController.class,
        com.household.manager.tesla.cost.TeslaChargeStationController.class,
        com.household.manager.tesla.place.TeslaPlaceController.class,
        com.household.manager.tesla.range.TeslaRealRangeController.class,
        com.household.manager.tesla.consumption.TeslaConsumptionController.class,
        com.household.manager.tesla.navigation.TeslaNavigationController.class,
        com.household.manager.tesla.nearby.TeslaNearbyChargingController.class,
        com.household.manager.tesla.weather.TeslaWeatherController.class,
        com.household.manager.mcp.McpController.class},
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                classes = com.household.manager.exception.GlobalExceptionHandler.class))
@Import({SecurityConfig.class, ServiceTokenAuthFilter.class, DisabledUserSessionFilter.class,
        SecurityRulesTest.FixedClock.class})
class SecurityRulesTest {

    /** {@code AgentController} braucht das Clock-Bean (Startzeit des manuellen Laufs). */
    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-10-12T10:00:00Z"), ZoneId.of("Europe/Berlin"));
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private com.household.manager.systemlog.SystemLogQueryService systemLogQueryService;
    @MockitoBean
    private com.household.manager.mcp.McpServer mcpServer;
    @MockitoBean
    private com.household.manager.doorkey.DoorKeyService doorKeyService;
    @MockitoBean
    private com.household.manager.doorkey.DoorOpenService doorOpenService;
    @MockitoBean
    private AgentSettingsService agentSettingsService;
    @MockitoBean
    private AgentPolicyService agentPolicyService;
    @MockitoBean
    private AgentNoteService agentNoteService;
    @MockitoBean
    private AgentProposalService agentProposalService;
    @MockitoBean
    private AgentRunRecorder agentRunRecorder;
    @MockitoBean
    private AgentWakeService agentWakeService;
    @MockitoBean
    private AgentTokenBudget agentTokenBudget;
    @MockitoBean
    private AgentNotifier agentNotifier;
    @MockitoBean
    private com.household.manager.agent.AgentActionDescriber agentActionDescriber;
    @MockitoBean
    private SwitchQueryService switchQueryService;
    @MockitoBean
    private SwitchCommandService switchCommandService;
    @MockitoBean
    private CalendarEventService calendarEventService;
    @MockitoBean
    private CalendarCategoryService calendarCategoryService;
    @MockitoBean
    private NukiLockService nukiLockService;
    @MockitoBean
    private TabletPresenceService tabletPresenceService;
    @MockitoBean
    private TabletNightService tabletNightService;
    @MockitoBean
    private BleSensorIngestService bleSensorIngestService;
    @MockitoBean
    private BleSensorAdminService bleSensorAdminService;
    @MockitoBean
    private com.household.manager.dirigera.DirigeraAdminService dirigeraAdminService;
    @MockitoBean
    private com.household.manager.dirigera.DirigeraPairingService dirigeraPairingService;
    @MockitoBean
    private com.household.manager.grocery.GrocerySettingsService grocerySettingsService;
    @MockitoBean
    private com.household.manager.tesla.TeslaSettingsService teslaSettingsService;
    @MockitoBean
    private com.household.manager.tesla.TeslaVehicleService teslaVehicleService;
    @MockitoBean
    private com.household.manager.tesla.TeslaVehicleImageService teslaVehicleImageService;
    @MockitoBean
    private com.household.manager.tesla.tires.TeslaTirePressureService teslaTirePressureService;
    @MockitoBean
    private com.household.manager.tesla.tires.TeslaTireSettingsService teslaTireSettingsService;
    @MockitoBean
    private com.household.manager.tesla.drive.TeslaDriveService teslaDriveService;
    @MockitoBean
    private com.household.manager.tesla.drive.TeslaDriveDetailService teslaDriveDetailService;
    @MockitoBean
    private com.household.manager.tesla.charge.TeslaChargeService teslaChargeService;
    @MockitoBean
    private com.household.manager.tesla.charge.TeslaChargeDetailService teslaChargeDetailService;
    @MockitoBean
    private com.household.manager.tesla.cost.TeslaChargeStationService teslaChargeStationService;
    @MockitoBean
    private com.household.manager.tesla.idle.TeslaIdleService teslaIdleService;
    @MockitoBean
    private com.household.manager.tesla.sentry.TeslaSentryService teslaSentryService;
    @MockitoBean
    private com.household.manager.tesla.software.TeslaSoftwareService teslaSoftwareService;
    @MockitoBean
    private com.household.manager.tesla.commandlog.TeslaCommandLogService teslaCommandLogService;
    @MockitoBean
    private com.household.manager.tesla.commandlog.TeslaCommandLogSettingsService teslaCommandLogSettingsService;
    @MockitoBean
    private com.household.manager.tesla.state.TeslaStateHistoryService teslaStateHistoryService;
    @MockitoBean
    private com.household.manager.tesla.activity.TeslaActivityService teslaActivityService;
    @MockitoBean
    private com.household.manager.tesla.battery.TeslaBatteryHealthService teslaBatteryHealthService;
    @MockitoBean
    private com.household.manager.tesla.battery.TeslaBatterySettingsService teslaBatterySettingsService;
    @MockitoBean
    private com.household.manager.tesla.cost.TeslaCostForecastService teslaCostForecastService;
    @MockitoBean
    private com.household.manager.tesla.cost.TeslaCostSettingsService teslaCostSettingsService;
    @MockitoBean
    private com.household.manager.tesla.fuel.FuelComparisonSettingsService fuelComparisonSettingsService;
    @MockitoBean
    private com.household.manager.tesla.fuel.FuelPriceService fuelPriceService;
    @MockitoBean
    private com.household.manager.tesla.cost.TeslaChargingCostService teslaChargingCostService;
    @MockitoBean
    private com.household.manager.tesla.place.TeslaPlaceService teslaPlaceService;
    @MockitoBean
    private com.household.manager.tesla.range.TeslaRealRangeService teslaRealRangeService;
    @MockitoBean
    private com.household.manager.tesla.consumption.TeslaConsumptionService teslaConsumptionService;
    @MockitoBean
    private com.household.manager.tesla.navigation.TeslaNavigationService teslaNavigationService;
    @MockitoBean
    private com.household.manager.tesla.navigation.TeslaAddressSearchService teslaAddressSearchService;
    @MockitoBean
    private com.household.manager.tesla.nearby.TeslaNearbyChargingService teslaNearbyChargingService;
    @MockitoBean
    private com.household.manager.tesla.weather.TeslaWeatherService teslaWeatherService;
    @MockitoBean
    private com.household.manager.tesla.weather.TeslaWeatherSettingsService teslaWeatherSettingsService;

    @MockitoBean
    private com.household.manager.blaulicht.settings.BlaulichtSettingsService blaulichtSettingsService;

    @MockitoBean
    private com.household.manager.blaulicht.BlaulichtPollingService blaulichtPollingService;
    @MockitoBean
    private com.household.manager.grocery.GroceryMarketService groceryMarketService;
    @MockitoBean
    private com.household.manager.repository.GrocerySourceRunRepository grocerySourceRunRepository;
    @MockitoBean
    private com.household.manager.grocery.GroceryProperties groceryProperties;
    @MockitoBean
    private com.household.manager.grocery.GroceryRunService groceryRunService;
    @MockitoBean
    private com.household.manager.grocery.GroceryRunLogService groceryRunLogService;
    @MockitoBean
    private SystemRebootService systemRebootService;
    @MockitoBean
    private AppUserService appUserService;
    @MockitoBean
    private ServiceTokenService serviceTokenService;
    @MockitoBean
    private AppUserRepository appUserRepository;
    @MockitoBean
    private AppUserDetailsService appUserDetailsService;
    @MockitoBean
    private PetSupplyService petSupplyService;
    @MockitoBean
    private VapidKeyService vapidKeyService;
    @MockitoBean
    private PushSubscriptionService pushSubscriptionService;
    @MockitoBean
    private PushNotificationService pushNotificationService;
    @MockitoBean
    private CurrentUserService currentUserService;
    @MockitoBean
    private SmartDeviceService smartDeviceService;
    @MockitoBean
    private AuditService auditService;
    @MockitoBean
    private ZigbeeDeviceRepository zigbeeDeviceRepository;
    @MockitoBean
    private ZigbeeMeasurementRepository zigbeeMeasurementRepository;
    @MockitoBean
    private ZigbeeLiveService zigbeeLiveService;
    @MockitoBean
    private ZigbeeStreamMonitor zigbeeStreamMonitor;
    @MockitoBean
    private ZigbeeDeviceQueryService zigbeeDeviceQueryService;
    @MockitoBean
    private ZigbeeFlowReferenceService zigbeeFlowReferenceService;
    @MockitoBean
    private ZigbeeDeviceManagementService zigbeeDeviceManagementService;
    @MockitoBean
    private ZigbeeDevicePurgeService zigbeeDevicePurgeService;

    /**
     * DisabledUserSessionFilter fragt bei jedem Request mit einem UserDetails-Principal
     * (das setzt auch @WithMockUser) den AppUserRepository nach dem Enabled-Status.
     * Unbestubbt liefert der Mock Optional.empty() -> orElse(true) -> die Session wird
     * geloescht und jeder eigentlich erlaubte Request landet faelschlich bei 401. Ein
     * global aktivierter, immer-enabled Nutzer haelt den Filter aus dem Weg der
     * eigentlichen Rollenmatrix-Tests.
     */
    @BeforeEach
    void appUserIsAlwaysEnabled() {
        lenient().when(appUserRepository.findByUsername(anyString())).thenReturn(Optional.of(
                AppUser.builder().username("user").displayName("Test").passwordHash("x")
                        .role(UserRole.ADMIN).enabled(true).build()));
    }

    @Test
    void anonymBekommt401() throws Exception {
        mockMvc.perform(get("/v1/switches")).andExpect(status().isUnauthorized());
    }

    @Test
    void anonymDarfHealthAbfragen() throws Exception {
        // Kein HealthController im Slice: 404 statt 401/403 belegt, dass /v1/health oeffentlich bleibt
        mockMvc.perform(get("/v1/health")).andExpect(status().isNotFound());
    }

    @Test
    void anonymDarfReauthAufrufen() throws Exception {
        // AuthController is not in the slice: 404 instead of 401 shows the path is open
        mockMvc.perform(get("/v1/auth/reauth")).andExpect(status().isNotFound());
    }

    @Test
    void loginBrauchtKeinCsrfToken() throws Exception {
        // AuthController is not in the slice: 404 instead of 403 shows CSRF does not block it
        mockMvc.perform(post("/v1/auth/login").contentType("application/json").content("{}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void anderePostsBrauchenWeiterCsrfToken() throws Exception {
        mockMvc.perform(post("/v1/auth/logout")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfRebootAusloesen() throws Exception {
        mockMvc.perform(post("/v1/system/reboot").with(csrf()))
                .andExpect(status().isAccepted());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfSchalterLesenUndSchalten() throws Exception {
        when(switchQueryService.listSwitches(null, false)).thenReturn(List.of());
        mockMvc.perform(get("/v1/switches")).andExpect(status().isOk());
        mockMvc.perform(post("/v1/switches/switch.x/toggle").with(csrf()))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfKeineKalenderTermineAnlegen() throws Exception {
        mockMvc.perform(post("/v1/calendar/events").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKalenderTermineAnlegen() throws Exception {
        mockMvc.perform(post("/v1/calendar/events").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isCreated());
    }

    /**
     * Die Kategorien sind Stammdaten der Kalenderansicht: das Wandtablet muss Namen und
     * Farben lesen duerfen, aendern darf sie nur ADMIN.
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfKategorienLesen() throws Exception {
        mockMvc.perform(get("/v1/calendar/categories")).andExpect(status().isOk());
    }

    /**
     * /v1/users braucht bewusst keine eigene Regel: das GET faellt auf die generische
     * Regel GET /v1/** -> KIOSK. Dieser Test haelt das fest, damit eine spaetere
     * Umsortierung der Matcher nicht unbemerkt den Zugriff des Wandtablets kappt.
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDieNutzerlisteLesen() throws Exception {
        when(appUserService.list()).thenReturn(List.of());
        mockMvc.perform(get("/v1/users")).andExpect(status().isOk());
    }

    /**
     * Anlegen, Aendern und Loeschen haengen an je einem eigenen methodenspezifischen
     * Matcher — jede der drei Zeilen braucht ihren eigenen Test, sonst faellt der
     * Wegfall einer davon niemandem auf.
     */
    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKategorienNichtAnlegen() throws Exception {
        mockMvc.perform(post("/v1/calendar/categories")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Test\",\"color\":\"#4caf50\",\"sortOrder\":1,\"active\":true}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKategorienNichtUmbenennen() throws Exception {
        mockMvc.perform(put("/v1/calendar/categories/1")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Test\",\"color\":\"#4caf50\",\"sortOrder\":1,\"active\":true}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKategorienNichtLoeschen() throws Exception {
        mockMvc.perform(delete("/v1/calendar/categories/1").with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKeineFlowsVerwalten() throws Exception {
        mockMvc.perform(get("/v1/flows")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminKommtAnFlowsVorbei() throws Exception {
        // Kein FlowController im Slice: 404 statt 403 belegt, dass die Regel durchlaesst
        mockMvc.perform(get("/v1/flows")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfNukiNurVerriegeln() throws Exception {
        mockMvc.perform(post("/v1/nuki/locks/1/actions").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"UNLATCH\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/v1/nuki/locks/1/actions").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"LOCK\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void postOhneCsrfTokenWirdAbgelehnt() throws Exception {
        mockMvc.perform(post("/v1/switches/switch.x/toggle"))
                .andExpect(status().isForbidden());
    }

    @Test
    void serviceTokenDarfTabletPresenceMelden() throws Exception {
        when(serviceTokenService.authenticate(anyString())).thenReturn(Optional.of(
                ServiceToken.builder().name("tablet").role(UserRole.KIOSK).enabled(true).build()));
        mockMvc.perform(post("/v1/tablet-presence/wandtablet")
                        .header("X-API-Token", "hm_ok")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"present\":true}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskMayReadAndPauseTheTabletNight() throws Exception {
        mockMvc.perform(get("/v1/tablet-night")).andExpect(status().isOk());
        mockMvc.perform(post("/v1/tablet-night/pause").with(csrf())).andExpect(status().isOk());
        mockMvc.perform(post("/v1/tablet-night/resume").with(csrf())).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberMayNotOpenTabletNightSettings() throws Exception {
        mockMvc.perform(get("/v1/admin/tablet-night/settings")).andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/admin/tablet-night/settings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void browserSessionOhneServiceAuthorityKommtNichtAnTabletPresence() throws Exception {
        mockMvc.perform(post("/v1/tablet-presence/wandtablet").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"present\":true}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void serviceTokenDarfMcpAufrufen() throws Exception {
        when(serviceTokenService.authenticate(anyString())).thenReturn(Optional.of(
                ServiceToken.builder().name("grok").role(UserRole.KIOSK).enabled(true).build()));
        mockMvc.perform(post("/v1/mcp")
                        .header("X-API-Token", "hm_ok")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}"))
                .andExpect(status().isAccepted());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void browserSessionOhneServiceAuthorityKommtNichtAnMcp() throws Exception {
        mockMvc.perform(post("/v1/mcp").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void doorKeyOpensWithoutLoginAndCsrf() throws Exception {
        var key = com.household.manager.model.entity.DoorKey.builder().id(1L).name("iPhone").build();
        when(doorKeyService.authenticate("door_ok")).thenReturn(Optional.of(key));
        mockMvc.perform(post("/v1/door-keys/open").header("X-Door-Key", "door_ok"))
                .andExpect(status().isNoContent());
        org.mockito.Mockito.verify(doorOpenService).open(key);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void openingNeedsAValidDoorKeyEvenForAnAdmin() throws Exception {
        mockMvc.perform(post("/v1/door-keys/open")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/v1/door-keys/open").header("X-Door-Key", "door_wrong"))
                .andExpect(status().isUnauthorized());
        org.mockito.Mockito.verifyNoInteractions(doorOpenService);
    }

    @Test
    void doorKeyGivesNoOtherAccess() throws Exception {
        when(doorKeyService.authenticate(anyString())).thenReturn(Optional.of(
                com.household.manager.model.entity.DoorKey.builder().id(1L).name("iPhone").build()));
        mockMvc.perform(get("/v1/switches").header("X-Door-Key", "door_ok")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/v1/admin/door-keys").header("X-Door-Key", "door_ok"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberMayNotManageDoorKeys() throws Exception {
        mockMvc.perform(get("/v1/admin/door-keys")).andExpect(status().isForbidden());
        mockMvc.perform(post("/v1/admin/door-keys").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"x\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/v1/admin/door-keys/1").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminMayListDoorKeys() throws Exception {
        mockMvc.perform(get("/v1/admin/door-keys")).andExpect(status().isOk());
    }

    @Test
    void mcpMitUngueltigemTokenWirdAbgelehnt() throws Exception {
        mockMvc.perform(post("/v1/mcp")
                        .header("X-API-Token", "hm_falsch")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void serviceTokenDarfBleSensorenMelden() throws Exception {
        when(serviceTokenService.authenticate(anyString())).thenReturn(Optional.of(
                ServiceToken.builder().name("tablet").role(UserRole.KIOSK).enabled(true).build()));
        mockMvc.perform(post("/v1/ble-sensors/readings")
                        .header("X-API-Token", "hm_ok")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tabletId\":\"wandtablet\",\"readings\":[]}"))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void browserSessionOhneServiceAuthorityKommtNichtAnBleReadings() throws Exception {
        mockMvc.perform(post("/v1/ble-sensors/readings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tabletId\":\"wandtablet\",\"readings\":[]}"))
                .andExpect(status().isForbidden());
    }

    /** Die Liste enthaelt MACs fremder Geraete in Funkreichweite - kein KIOSK-Lesen. */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskKommtNichtAnBleSensorliste() throws Exception {
        mockMvc.perform(get("/v1/ble-sensors")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberKommtNichtAnBleSensoren() throws Exception {
        mockMvc.perform(get("/v1/ble-sensors")).andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/ble-sensors/1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/v1/ble-sensors/1").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminKommtAnBleSensorenVorbei() throws Exception {
        // 200/204 statt 403: die Regel laesst durch, der gemockte Service antwortet. (Der Slice schliesst
        // den GlobalExceptionHandler aus, ein 404 per ResourceNotFoundException waere hier nicht abbildbar.)
        mockMvc.perform(get("/v1/ble-sensors")).andExpect(status().isOk());
        mockMvc.perform(put("/v1/ble-sensors/1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/v1/ble-sensors/1").with(csrf())).andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaFahrzeugGetIstFuerKioskErlaubt() throws Exception {
        when(teslaVehicleService.status())
                .thenReturn(new com.household.manager.tesla.dto.TeslaStatusResponse(false, null, null, null));
        when(teslaVehicleImageService.image()).thenReturn(java.util.Optional.empty());
        mockMvc.perform(get("/v1/tesla/vehicle")).andExpect(status().isOk());
        mockMvc.perform(get("/v1/tesla/vehicle/image")).andExpect(status().isNotFound());
    }

    @Test
    void anonymDarfTeslaPublicKeyLesen() throws Exception {
        // No TeslaPublicKeyController in the slice: 404 instead of 401 proves the path is public
        mockMvc.perform(get("/v1/tesla/fleet/public-key.pem")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void teslaFleetEinstellungenSindFuerMemberVerboten() throws Exception {
        mockMvc.perform(get("/v1/tesla/settings/fleet")).andExpect(status().isForbidden());
        mockMvc.perform(post("/v1/tesla/settings/fleet/oauth/start").with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(get("/v1/tesla/settings/fleet/oauth/callback")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaBefehlIstFuerKioskVerboten() throws Exception {
        mockMvc.perform(post("/v1/tesla/vehicle/commands").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"command\":\"UNLOCK\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void teslaBefehlIstFuerMemberErlaubt() throws Exception {
        mockMvc.perform(post("/v1/tesla/vehicle/commands").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"command\":\"UNLOCK\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaWakeIsForbiddenForKiosk() throws Exception {
        mockMvc.perform(post("/v1/tesla/vehicle/wake").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void teslaWakeIsAllowedForMember() throws Exception {
        mockMvc.perform(post("/v1/tesla/vehicle/wake").with(csrf())).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaZielSendenIstFuerKioskVerbotenOrteLesenErlaubt() throws Exception {
        mockMvc.perform(post("/v1/tesla/vehicle/navigation").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"address\":\"Berlin\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/v1/tesla/navigation/places")).andExpect(status().isOk());
        mockMvc.perform(get("/v1/tesla/navigation/search").param("q", "Hauptstr")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaLadenInDerNaeheIstFuerKioskVerboten() throws Exception {
        mockMvc.perform(post("/v1/tesla/vehicle/nearby-charging").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaLadepreisSetzenIstFuerKioskVerboten() throws Exception {
        mockMvc.perform(put("/v1/tesla/charges/1/price").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pricePerKwh\":0.59}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void teslaLadepreisSetzenIstFuerMemberErlaubt() throws Exception {
        mockMvc.perform(put("/v1/tesla/charges/1/price").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pricePerKwh\":0.59}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaLadestationLesenIstFuerKioskErlaubt() throws Exception {
        mockMvc.perform(get("/v1/tesla/charges/1/station")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void teslaLadenInDerNaeheIstFuerMemberErlaubt() throws Exception {
        mockMvc.perform(post("/v1/tesla/vehicle/nearby-charging").with(csrf())).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void teslaZielSendenIstFuerMemberErlaubt() throws Exception {
        mockMvc.perform(post("/v1/tesla/vehicle/navigation").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"address\":\"Berlin\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void teslaEinstellungenSindFuerMemberVerboten() throws Exception {
        mockMvc.perform(get("/v1/tesla/settings")).andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/tesla/settings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/v1/tesla/settings/vehicles").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void teslaEinstellungenSindFuerAdminErlaubt() throws Exception {
        when(teslaSettingsService.current())
                .thenReturn(new com.household.manager.tesla.TeslaSettings(null, null, 5));
        when(teslaSettingsService.activePolling())
                .thenReturn(new com.household.manager.tesla.TeslaActivePolling(2, 5));
        mockMvc.perform(get("/v1/tesla/settings")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaReifendruckIstFuerKioskLesbar() throws Exception {
        mockMvc.perform(get("/v1/tesla/vehicle/tires")).andExpect(status().isOk());
        mockMvc.perform(get("/v1/tesla/vehicle/tires/history")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaFahrtenSindFuerKioskLesbar() throws Exception {
        mockMvc.perform(get("/v1/tesla/drives")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaLadevorgaengeSindFuerKioskLesbar() throws Exception {
        mockMvc.perform(get("/v1/tesla/charges")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaLadedetailsSindFuerKioskLesbar() throws Exception {
        mockMvc.perform(get("/v1/tesla/charges/1")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaParkvorgaengeSindFuerKioskLesbar() throws Exception {
        mockMvc.perform(get("/v1/tesla/idles")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaWaechterVerlaufIstFuerKioskLesbar() throws Exception {
        mockMvc.perform(get("/v1/tesla/sentry")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaBefehlsprotokollIstFuerKioskLesbar() throws Exception {
        mockMvc.perform(get("/v1/tesla/commands")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void teslaBefehlsprotokollAufbewahrungIstFuerMemberVerboten() throws Exception {
        mockMvc.perform(get("/v1/tesla/settings/command-log")).andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/tesla/settings/command-log").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"retentionDays\":90}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void teslaBefehlsprotokollAufbewahrungIstFuerAdminErlaubt() throws Exception {
        when(teslaCommandLogSettingsService.update(90)).thenReturn(90);
        mockMvc.perform(get("/v1/tesla/settings/command-log")).andExpect(status().isOk());
        mockMvc.perform(put("/v1/tesla/settings/command-log").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"retentionDays\":90}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaSoftwareVerlaufIstFuerKioskLesbar() throws Exception {
        mockMvc.perform(get("/v1/tesla/software")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaZustandsverlaufIstFuerKioskLesbar() throws Exception {
        mockMvc.perform(get("/v1/tesla/states")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaAktivitaetIstFuerKioskLesbar() throws Exception {
        mockMvc.perform(get("/v1/tesla/activity")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaBatteriezustandIstFuerKioskLesbar() throws Exception {
        mockMvc.perform(get("/v1/tesla/battery")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaRealeReichweiteIstFuerKioskLesbar() throws Exception {
        mockMvc.perform(get("/v1/tesla/real-range")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaVerbrauchIstFuerKioskLesbar() throws Exception {
        mockMvc.perform(get("/v1/tesla/consumption")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void teslaBatterieNeuwerteSindFuerMemberVerboten() throws Exception {
        mockMvc.perform(get("/v1/tesla/settings/battery")).andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/tesla/settings/battery").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"originalCapacityKwh\":75}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void teslaBatterieNeuwerteSindFuerAdminErlaubt() throws Exception {
        var values = new com.household.manager.tesla.battery.TeslaBatterySettingsService.Values(75.0, null);
        when(teslaBatterySettingsService.current()).thenReturn(values);
        when(teslaBatterySettingsService.update(75.0, null)).thenReturn(values);
        mockMvc.perform(get("/v1/tesla/settings/battery")).andExpect(status().isOk());
        mockMvc.perform(put("/v1/tesla/settings/battery").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"originalCapacityKwh\":75}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaWetterAmAutoIstFuerKioskLesbar() throws Exception {
        mockMvc.perform(get("/v1/tesla/weather")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void teslaWetterEinstellungenSindFuerMemberVerboten() throws Exception {
        mockMvc.perform(get("/v1/tesla/settings/weather")).andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/tesla/settings/weather").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"frostThresholdC\":2}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void teslaWetterEinstellungenSindFuerAdminErlaubt() throws Exception {
        var values = new com.household.manager.tesla.weather.TeslaWeatherSettingsService.Values(true, 2.0);
        when(teslaWeatherSettingsService.current()).thenReturn(values);
        when(teslaWeatherSettingsService.update(null, 2.0)).thenReturn(values);
        mockMvc.perform(get("/v1/tesla/settings/weather")).andExpect(status().isOk());
        mockMvc.perform(put("/v1/tesla/settings/weather").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"frostThresholdC\":2}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaKostenprognoseIstFuerKioskLesbar() throws Exception {
        mockMvc.perform(get("/v1/tesla/cost-forecast")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void teslaLadekostenSindFuerKioskLesbar() throws Exception {
        mockMvc.perform(get("/v1/tesla/charging-costs")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void teslaStrompreiseSindFuerMemberVerboten() throws Exception {
        mockMvc.perform(get("/v1/tesla/settings/cost")).andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/tesla/settings/cost").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"homePricePerKwh\":0.3}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void teslaStrompreiseSindFuerAdminErlaubt() throws Exception {
        var values = new com.household.manager.tesla.cost.TeslaCostSettingsService.Values(0.3, null, null, 10, 12, null, null);
        when(teslaCostSettingsService.current()).thenReturn(values);
        when(teslaCostSettingsService.update(0.3, null, null, null, null, null, null)).thenReturn(values);
        mockMvc.perform(get("/v1/tesla/settings/cost")).andExpect(status().isOk());
        mockMvc.perform(put("/v1/tesla/settings/cost").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"homePricePerKwh\":0.3}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void teslaVergleichsautoIstFuerMemberVerboten() throws Exception {
        mockMvc.perform(get("/v1/tesla/settings/fuel")).andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/tesla/settings/fuel").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"carName\":\"A-Klasse\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void teslaVergleichsautoIstFuerAdminErlaubt() throws Exception {
        var values = new com.household.manager.tesla.fuel.FuelComparisonSettingsService.Values("A-Klasse", null, 5);
        when(fuelComparisonSettingsService.current()).thenReturn(values);
        when(fuelComparisonSettingsService.update("A-Klasse", null, null)).thenReturn(values);
        mockMvc.perform(get("/v1/tesla/settings/fuel")).andExpect(status().isOk());
        mockMvc.perform(put("/v1/tesla/settings/fuel").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"carName\":\"A-Klasse\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void teslaOrteSindFuerMemberVerboten() throws Exception {
        mockMvc.perform(get("/v1/tesla/settings/places")).andExpect(status().isForbidden());
        mockMvc.perform(post("/v1/tesla/settings/places").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Arbeit\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/v1/tesla/settings/places/1").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void teslaOrteSindFuerAdminErlaubt() throws Exception {
        mockMvc.perform(get("/v1/tesla/settings/places")).andExpect(status().isOk());
        mockMvc.perform(delete("/v1/tesla/settings/places/1").with(csrf())).andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void teslaReifendruckSchwelleIstFuerMemberVerboten() throws Exception {
        mockMvc.perform(get("/v1/tesla/settings/tires")).andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/tesla/settings/tires").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"lowPressureBar\":2.5}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void teslaReifendruckSchwelleIstFuerAdminErlaubt() throws Exception {
        when(teslaTireSettingsService.update(2.5)).thenReturn(2.5);
        mockMvc.perform(get("/v1/tesla/settings/tires")).andExpect(status().isOk());
        mockMvc.perform(put("/v1/tesla/settings/tires").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"lowPressureBar\":2.5}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void dirigeraHubGetIstFuerKioskVerboten() throws Exception {
        mockMvc.perform(get("/v1/dirigera/hub")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void dirigeraHubGetIstFuerMemberVerboten() throws Exception {
        mockMvc.perform(get("/v1/dirigera/hub")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void dirigeraPairingPostIstFuerMemberVerboten() throws Exception {
        mockMvc.perform(post("/v1/dirigera/pairing").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void dirigeraSensorsGetIstFuerAdminErlaubt() throws Exception {
        mockMvc.perform(get("/v1/dirigera/sensors")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void dirigeraButtonsGetIstFuerKioskVerboten() throws Exception {
        mockMvc.perform(get("/v1/dirigera/buttons")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void dirigeraButtonsGetIstFuerAdminErlaubt() throws Exception {
        mockMvc.perform(get("/v1/dirigera/buttons")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void blaulichtEinstellungenSindFuerAdminLesbar() throws Exception {
        org.mockito.Mockito.when(blaulichtSettingsService.current())
                .thenReturn(com.household.manager.blaulicht.settings.BlaulichtSettings.defaults());
        mockMvc.perform(get("/v1/admin/blaulicht/settings")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void blaulichtEinstellungenSindFuerMemberVerboten() throws Exception {
        mockMvc.perform(get("/v1/admin/blaulicht/settings")).andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/admin/blaulicht/settings").with(csrf())
                .contentType("application/json").content("{}")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void blaulichtEinstellungenSindFuerKioskVerboten() throws Exception {
        mockMvc.perform(get("/v1/admin/blaulicht/settings")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void groceriesMarketsGetIstFuerAdminErlaubt() throws Exception {
        mockMvc.perform(get("/v1/admin/groceries/markets")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void groceriesMarketsGetIstFuerMemberVerboten() throws Exception {
        mockMvc.perform(get("/v1/admin/groceries/markets")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void groceriesMarketsGetIstFuerKioskVerboten() throws Exception {
        mockMvc.perform(get("/v1/admin/groceries/markets")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void groceriesRunLogIstFuerAdminErlaubt() throws Exception {
        mockMvc.perform(get("/v1/admin/groceries/runs")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void groceriesRunLogIstFuerMemberVerboten() throws Exception {
        mockMvc.perform(get("/v1/admin/groceries/runs")).andExpect(status().isForbidden());
        mockMvc.perform(get("/v1/admin/groceries/runs/1")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void groceriesRunLogIstFuerKioskVerboten() throws Exception {
        mockMvc.perform(get("/v1/admin/groceries/runs")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void groceriesRunsSindFuerMemberErlaubt() throws Exception {
        when(groceryProperties.isEnabled()).thenReturn(true);
        mockMvc.perform(post("/v1/groceries/runs").with(csrf())).andExpect(status().isAccepted());
        mockMvc.perform(get("/v1/groceries/runs/status")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void groceriesRunsSindFuerKioskVerboten() throws Exception {
        mockMvc.perform(post("/v1/groceries/runs").with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(get("/v1/groceries/runs/status")).andExpect(status().isForbidden());
    }

    // Kein GroceryController im Slice: 404 statt 403 belegt, dass die Regel durchlaesst.
    @Test
    @WithMockUser(roles = "KIOSK")
    void groceriesSummaryIstFuerKioskErlaubt() throws Exception {
        mockMvc.perform(get("/v1/groceries/summary")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void groceriesDealsUndProdukteSindFuerKioskVerboten() throws Exception {
        mockMvc.perform(get("/v1/groceries/deals")).andExpect(status().isForbidden());
        mockMvc.perform(get("/v1/groceries/products")).andExpect(status().isForbidden());
        mockMvc.perform(post("/v1/groceries/products/1/verdicts").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void groceriesProdukteSindFuerMemberErlaubt() throws Exception {
        mockMvc.perform(post("/v1/groceries/products").with(csrf())).andExpect(status().isNotFound());
        mockMvc.perform(get("/v1/groceries/deals")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void systemLog_entries_admin_ok() throws Exception {
        mockMvc.perform(get("/v1/admin/system-log/entries")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void systemLog_entries_member_forbidden() throws Exception {
        mockMvc.perform(get("/v1/admin/system-log/entries")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void systemLog_entries_kiosk_forbidden() throws Exception {
        mockMvc.perform(get("/v1/admin/system-log/entries")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void systemLog_jobs_member_forbidden() throws Exception {
        mockMvc.perform(get("/v1/admin/system-log/jobs")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskKommtNichtAnFinanzdaten() throws Exception {
        mockMvc.perform(get("/v1/finance/transactions")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKeinTractiveLoginAusloesen() throws Exception {
        // Credential-Endpunkt ist ADMIN-only, auch fuer MEMBER gesperrt
        mockMvc.perform(post("/v1/tractive/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminKommtAnTractiveLoginVorbei() throws Exception {
        // Kein TractiveController im Slice: 404 statt 403 belegt, dass die Regel durchlaesst
        mockMvc.perform(post("/v1/tractive/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
    }

    /**
     * Die generische Regel GET /v1/** laesst KIOSK lesen. Nur weil der ADMIN-Block in
     * SecurityConfig davor steht, bleibt die Home-Definition dem Wandtablet verborgen –
     * dieser Test haelt genau diese Reihenfolge fest.
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDieHomeEinstellungenNichtLesen() throws Exception {
        mockMvc.perform(get("/v1/tractive/home-settings")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDarfDieHomeEinstellungenLesen() throws Exception {
        // Kein TractiveHomeSettingsController im Slice: 404 statt 403 belegt, dass die Regel durchlaesst.
        mockMvc.perform(get("/v1/tractive/home-settings")).andExpect(status().isNotFound());
    }

    /**
     * Der erzwungene Abruf schaltet nichts, er zieht nur Daten – ohne diese Regel waere der
     * Aktualisieren-Knopf auf dem Wandtablet tot (403 statt Abruf).
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDenAbrufErzwingen() throws Exception {
        // Kein TractiveController im Slice: 404 statt 403 belegt, dass die Regel durchlaesst.
        mockMvc.perform(post("/v1/tractive/pets/refresh").with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfVorraeteLesen() throws Exception {
        mockMvc.perform(get("/v1/pet-supplies")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfEinkaufBuchen() throws Exception {
        // Der Erfassungs-Dialog der Dashboard-Kachel laeuft auch auf dem Wandtablet.
        mockMvc.perform(post("/v1/pet-supplies/toni_cans/purchases").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 24}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfBestandKorrigieren() throws Exception {
        mockMvc.perform(post("/v1/pet-supplies/toni_vomisan/corrections").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amountRemaining\": 10}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfZielbestandNichtAendern() throws Exception {
        // Nur die zwei Dialog-Aktionen sind KIOSK; der Zielbestand bleibt MEMBER.
        mockMvc.perform(put("/v1/pet-supplies/toni_cans/target").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetAmount\": 60}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfEinkaufBuchen() throws Exception {
        mockMvc.perform(post("/v1/pet-supplies/toni_cans/purchases").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 24}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfTablettenKorrigieren() throws Exception {
        mockMvc.perform(post("/v1/pet-supplies/toni_vomisan/corrections").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amountRemaining\": 42}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfZielbestandAendern() throws Exception {
        mockMvc.perform(put("/v1/pet-supplies/toni_cans/target").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetAmount\": 60}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfVapidPublicKeyLesen() throws Exception {
        when(vapidKeyService.publicKey()).thenReturn("key");
        mockMvc.perform(get("/v1/push/vapid-public-key")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfKeinePushSubscriptionAnlegen() throws Exception {
        mockMvc.perform(post("/v1/push/subscriptions").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpoint\": \"https://x\", \"p256dh\": \"k\", \"auth\": \"a\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfPushSubscriptionAnlegen() throws Exception {
        when(currentUserService.requireUserId()).thenReturn(1L);
        mockMvc.perform(post("/v1/push/subscriptions").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpoint\": \"https://x\", \"p256dh\": \"k\", \"auth\": \"a\"}"))
                .andExpect(status().isOk());
    }

    /**
     * /devices/kasa faellt auf die generische anyRequest -> MEMBER-Regel (kein eigener
     * Matcher in SecurityConfig). Bisher war kein /devices-Pfad ueberhaupt gepinnt.
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfKeinKasaGeraetManuellHinzufuegen() throws Exception {
        mockMvc.perform(post("/devices/kasa").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ip\": \"192.168.1.116\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfLichtSetzen() throws Exception {
        when(smartDeviceService.setLightState(eq(1L), any())).thenReturn(
                SmartDeviceResponse.builder().id(1L).deviceType("TAPO").build());
        mockMvc.perform(put("/devices/1/light").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"brightness\": 40}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfAdresseNichtSetzen() throws Exception {
        mockMvc.perform(put("/devices/1/address").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ip\": \"192.168.1.5\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfGeraetNichtAendern() throws Exception {
        mockMvc.perform(put("/devices/1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKasaGeraetManuellHinzufuegen() throws Exception {
        when(smartDeviceService.addKasaDeviceByIp("192.168.1.116")).thenReturn(
                SmartDeviceResponse.builder().id(1L).deviceType("KASA").build());
        mockMvc.perform(post("/devices/kasa").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ip\": \"192.168.1.116\"}"))
                .andExpect(status().isCreated());
    }

    /**
     * /devices/{id}/address faellt wie /devices/kasa auf die generische anyRequest ->
     * MEMBER-Regel (kein eigener Matcher in SecurityConfig).
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfTapoAdresseNichtSetzen() throws Exception {
        mockMvc.perform(put("/devices/7/address").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ip\": \"192.168.1.114\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfTapoAdresseSetzen() throws Exception {
        when(smartDeviceService.setTapoDeviceAddress(7L, "192.168.1.114")).thenReturn(
                SmartDeviceResponse.builder().id(7L).deviceType("TAPO").build());
        mockMvc.perform(put("/devices/7/address").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ip\": \"192.168.1.114\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfLichtSetzen() throws Exception {
        when(smartDeviceService.setLightState(eq(7L), any())).thenReturn(
                SmartDeviceResponse.builder().id(7L).deviceType("TAPO").build());
        mockMvc.perform(put("/devices/7/light").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"brightness\": 70}"))
                .andExpect(status().isOk());
    }

    /**
     * Der Luftqualitaets-Serienendpunkt braucht bewusst keine eigene Regel: das GET faellt
     * auf die generische Regel GET /v1/** -> KIOSK. Ohne sie waere die Wandtablet-Ansicht
     * "Luftqualitaet" leer, und zwar ohne sichtbaren Fehler.
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDieLuftqualitaetsReihenLesen() throws Exception {
        mockMvc.perform(get("/v1/air-quality/series?range=WEEK")).andExpect(status().isNotFound());
    }

    /**
     * Die Verbrauchsreihe des Wandtablets braucht bewusst keine eigene Regel: das GET
     * faellt auf die generische Regel GET /v1/** -> KIOSK. 404 statt 403 belegt, dass
     * die Regel durchlaesst (der Controller steht nicht in diesem Slice).
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDieVerbrauchsreiheLesen() throws Exception {
        mockMvc.perform(get("/v1/meter-readings/series?range=WEEKS_26"))
                .andExpect(status().isNotFound());
    }

    /**
     * Schreiben bleibt MEMBER (anyRequest-Regel) - das Wandtablet darf Zaehlerstaende
     * lesen, aber keine erfassen.
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfKeineAblesungAnlegen() throws Exception {
        mockMvc.perform(post("/v1/meter-readings")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"meterType\":\"ELECTRICITY\",\"readingValue\":1,"
                                + "\"readingDate\":\"2026-08-21T00:00:00\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfKeineAblesungKorrigierenOderLoeschen() throws Exception {
        mockMvc.perform(put("/v1/meter-readings/1")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/v1/meter-readings/1").with(csrf()))
                .andExpect(status().isForbidden());
    }

    /**
     * Der Netzwerkstatus braucht bewusst keine eigene Regel: das GET faellt auf die
     * generische Regel GET /v1/** -> KIOSK. Kein NetworkController im Slice: 404 statt
     * 403 belegt, dass die Regel durchlaesst.
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDenNetzwerkstatusLesen() throws Exception {
        mockMvc.perform(get("/v1/network/status")).andExpect(status().isNotFound());
    }

    /**
     * Der Speedtest zieht nur Daten, er schaltet nichts — ohne die KIOSK-Whitelist-Zeile
     * waere der Speedtest-Knopf auf dem Wandtablet tot.
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDenSpeedtestAusloesen() throws Exception {
        mockMvc.perform(post("/v1/network/speedtest").with(csrf()))
                .andExpect(status().isNotFound());
    }

    /**
     * Netzwerkgeraete pflegen ist ADMIN-only. KIOSK und MEMBER duerfen nicht anlegen —
     * beide Rollen muessen es aus eigenem Test belegen, sonst faellt ein zu laxer
     * Matcher fuer die jeweils andere Rolle niemandem auf.
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfKeinNetzwerkgeraetAnlegen() throws Exception {
        mockMvc.perform(post("/v1/network/devices").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKeinNetzwerkgeraetAnlegen() throws Exception {
        mockMvc.perform(post("/v1/network/devices").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKeinNetzwerkgeraetAendern() throws Exception {
        mockMvc.perform(put("/v1/network/devices/1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKeinNetzwerkgeraetLoeschen() throws Exception {
        mockMvc.perform(delete("/v1/network/devices/1").with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminKommtAnNetzwerkgeraetePflegenVorbei() throws Exception {
        // Kein NetworkController im Slice: 404 statt 403 belegt, dass die Regeln durchlaessen.
        mockMvc.perform(post("/v1/network/devices").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/v1/network/devices/1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/v1/network/devices/1").with(csrf()))
                .andExpect(status().isNotFound());
    }

    /**
     * Der Anwesenheits-Status braucht bewusst keine eigene Regel: das GET faellt auf die
     * generische Regel GET /v1/** -> KIOSK (Dashboard-Kachel auf dem Wandtablet). Kein
     * PresenceController im Slice: 404 statt 403 belegt, dass die Regel durchlaesst.
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDenAnwesenheitsStatusLesen() throws Exception {
        mockMvc.perform(get("/v1/presence/status")).andExpect(status().isNotFound());
    }

    /**
     * Die Karenzzeit-Einstellung ist ADMIN-only, auch lesend — der Matcher ist methodenlos
     * und steht VOR der generischen GET-Regel (Muster tractive/home-settings).
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDieAnwesenheitsEinstellungenNichtLesen() throws Exception {
        mockMvc.perform(get("/v1/presence/settings")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDarfDieAnwesenheitsEinstellungenLesen() throws Exception {
        mockMvc.perform(get("/v1/presence/settings")).andExpect(status().isNotFound());
    }

    /**
     * Der Settings-Matcher ist methodenlos und deckt damit auch PUT ab (Muster
     * tractive/home-settings). Ohne diesen Test wuerde eine spaetere Verengung auf
     * {@code HttpMethod.GET} unbemerkt bleiben: PUT faellt dann auf die generische
     * {@code anyRequest().hasRole("MEMBER")} durch, und jedes Haushaltsmitglied koennte
     * die Karenzzeit umschreiben — genau die Einstellung, an der die Abwesend-Flows haengen.
     */
    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfDieKarenzzeitNichtSchreiben() throws Exception {
        mockMvc.perform(put("/v1/presence/settings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"awayGraceMinutes\": 20}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDarfDieKarenzzeitSchreiben() throws Exception {
        // Kein PresenceController im Slice: 404 statt 403 belegt, dass die Regel durchlaesst.
        mockMvc.perform(put("/v1/presence/settings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"awayGraceMinutes\": 20}"))
                .andExpect(status().isNotFound());
    }

    /**
     * /v1/utility-prices/settings liegt unter /v1/utility-prices/**, dessen GET fuer
     * KIOSK offen ist. Der methodenlose ADMIN-Matcher muss VOR dieser Zeile stehen,
     * sonst laese das Wandtablet den Gasfaktor mit.
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDenGasfaktorNichtLesen() throws Exception {
        mockMvc.perform(get("/v1/utility-prices/settings")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfDenGasfaktorNichtSchreiben() throws Exception {
        mockMvc.perform(put("/v1/utility-prices/settings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"gasKwhPerM3\": 10.5}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDarfDenGasfaktorLesenUndSchreiben() throws Exception {
        // Kein UtilityPriceController im Slice: 404 statt 403 belegt, dass die Regel durchlaesst.
        mockMvc.perform(get("/v1/utility-prices/settings")).andExpect(status().isNotFound());
        mockMvc.perform(put("/v1/utility-prices/settings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"gasKwhPerM3\": 10.5}"))
                .andExpect(status().isNotFound());
    }

    /** Das Wandtablet muss das Dashboard-Design lesen, um hell/dunkel mitzuwechseln. */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDasDashboardDesignLesen() throws Exception {
        mockMvc.perform(get("/v1/appearance")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfDasDashboardDesignNichtUmstellen() throws Exception {
        mockMvc.perform(put("/v1/appearance").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"dashboardTheme\": \"LIGHT\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDarfDasDashboardDesignUmstellen() throws Exception {
        // Kein AppearanceController im Slice: 404 statt 403 belegt, dass die Regel durchlaesst.
        mockMvc.perform(put("/v1/appearance").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"dashboardTheme\": \"LIGHT\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfGeraeteplaetzeLesen() throws Exception {
        mockMvc.perform(get("/v1/house/device-positions")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfGeraeteplatzNichtSetzen() throws Exception {
        mockMvc.perform(put("/v1/house/device-positions/wohnzimmer-climate").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"x\": 1, \"y\": 2}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfGeraeteplatzNichtLoeschen() throws Exception {
        mockMvc.perform(delete("/v1/house/device-positions/wohnzimmer-climate").with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDarfGeraeteplatzSetzen() throws Exception {
        // Kein Controller im Slice: 404 statt 403 belegt, dass die Regel durchlaesst.
        mockMvc.perform(put("/v1/house/device-positions/wohnzimmer-climate").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"x\": 1, \"y\": 2}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfGeraeteplatzNichtSetzen() throws Exception {
        mockMvc.perform(put("/v1/house/device-positions/wohnzimmer-climate").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"x\": 1, \"y\": 2}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfFensterUndTuerenLesen() throws Exception {
        mockMvc.perform(get("/v1/house/openings")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfOeffnungNichtAnlegen() throws Exception {
        mockMvc.perform(post("/v1/house/openings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfOeffnungenNichtSchreiben() throws Exception {
        mockMvc.perform(post("/v1/house/openings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/house/openings/1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/v1/house/openings/1").with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDarfOeffnungAnlegen() throws Exception {
        // Kein Controller im Slice: 404 statt 403 belegt, dass die Regel durchlaesst.
        mockMvc.perform(post("/v1/house/openings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
    }

    /** Die generische GET-Regel fuer Preise bleibt: das Wandtablet liest weiter Preise. */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfPreiseWeiterLesen() throws Exception {
        mockMvc.perform(get("/v1/utility-prices")).andExpect(status().isNotFound());
    }

    /**
     * Anwesenheits-Geraete pflegen ist ADMIN-only. KIOSK und MEMBER muessen es je aus
     * eigenem Test belegen (Muster Netzwerk-Geraete).
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfKeinAnwesenheitsGeraetAnlegen() throws Exception {
        mockMvc.perform(post("/v1/presence/devices").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    /**
     * Anders als bei /v1/network/devices (dort liest das Wandtablet die Geraeteliste fuer
     * die Netzwerkansicht) ist hier auch das Lesen ADMIN-only: die Zeilen tragen die
     * Handy-IPs der Haushaltsmitglieder, und keine Tablet-Ansicht braucht diese Liste
     * (die Dashboard-Kachel fragt nur GET /status). KIOSK und MEMBER muessen das je aus
     * eigenem Test belegen, sonst faellt ein zu laxer Matcher fuer die jeweils andere
     * Rolle niemandem auf.
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDieAnwesenheitsGeraeteNichtLesen() throws Exception {
        mockMvc.perform(get("/v1/presence/devices")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfDieAnwesenheitsGeraeteNichtLesen() throws Exception {
        mockMvc.perform(get("/v1/presence/devices")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDarfDieAnwesenheitsGeraeteLesen() throws Exception {
        // Kein PresenceController im Slice: 404 statt 403 belegt, dass die Regel durchlaesst.
        mockMvc.perform(get("/v1/presence/devices")).andExpect(status().isNotFound());
    }

    /**
     * Anlegen, Aendern und Loeschen haengen an je einem eigenen methodenspezifischen
     * Matcher (Muster Netzwerk-Geraete) — jede der drei Zeilen braucht ihren eigenen
     * Test, sonst faellt der Wegfall einer davon niemandem auf.
     */
    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKeinAnwesenheitsGeraetAnlegen() throws Exception {
        mockMvc.perform(post("/v1/presence/devices").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKeinAnwesenheitsGeraetAendern() throws Exception {
        mockMvc.perform(put("/v1/presence/devices/1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKeinAnwesenheitsGeraetLoeschen() throws Exception {
        mockMvc.perform(delete("/v1/presence/devices/1").with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminKommtAnAnwesenheitsGeraetePflegenVorbei() throws Exception {
        // Kein PresenceController im Slice: 404 statt 403 belegt, dass die Regeln durchlaessen.
        mockMvc.perform(post("/v1/presence/devices").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/v1/presence/devices/1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/v1/presence/devices/1").with(csrf()))
                .andExpect(status().isNotFound());
    }

    /**
     * Der manuelle Abruf lebt bewusst NICHT in der KIOSK-POST-Whitelist (anders als der
     * Tractive-Refresh und der Speedtest): er sitzt nur auf der Admin-Seite und kann einen
     * Request-Thread mehrere Sekunden belegen (sequentielles Proben aller aktiven Geraete).
     */
    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKeineManuelleAnwesenheitsAbfrageAusloesen() throws Exception {
        mockMvc.perform(post("/v1/presence/refresh").with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminKommtAnDerManuellenAnwesenheitsAbfrageVorbei() throws Exception {
        // Kein PresenceController im Slice: 404 statt 403 belegt, dass die Regel durchlaesst.
        mockMvc.perform(post("/v1/presence/refresh").with(csrf()))
                .andExpect(status().isNotFound());
    }

    /**
     * Der Schnappschuss zieht nur ein Bild, er schaltet nichts — ohne die
     * KIOSK-Whitelist-Zeile waere der Knopf auf dem Wandtablet tot
     * (Muster Speedtest/Tractive-Refresh).
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfBlinkSchnappschussAusloesen() throws Exception {
        mockMvc.perform(post("/v1/blink/cameras/123/snapshot").with(csrf()))
                .andExpect(status().isNotFound());
    }

    /**
     * REVISION 2026-08-27 (Spec blink-bewegung-und-tablet-schalten): Das
     * Wandtablet darf die Kameras jetzt in BEIDE Richtungen schalten — auf
     * ausdruecklichen Nutzerwunsch. Der Schutz gegen Versehen ist der
     * Bestaetigungsdialog beim Unscharfschalten in der Tablet-Ansicht
     * (UI-Schutz, Muster confirm_required); eine serverseitige Sperre gegen
     * Fremde vor dem frei zugaenglichen Tablet gibt es damit bewusst nicht mehr.
     * Vorher galt: KIOSK darf nicht schalten (Muster Nuki).
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfBlinkKamerasSchalten() throws Exception {
        mockMvc.perform(post("/v1/blink/cameras/123/arm").with(csrf()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/v1/blink/cameras/123/disarm").with(csrf()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/v1/blink/system/Zuhause/arm").with(csrf()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/v1/blink/system/Zuhause/disarm").with(csrf()))
                .andExpect(status().isNotFound());
    }

    /** Lesen laeuft ueber die generische GET-Regel — bewusst keine eigene Zeile. */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfBlinkKamerasLesen() throws Exception {
        mockMvc.perform(get("/v1/blink/cameras")).andExpect(status().isNotFound());
        mockMvc.perform(get("/v1/blink/cameras/123/clips")).andExpect(status().isNotFound());
    }

    /** Der Motion-Webhook ist ein Maschinen-Endpunkt (Sidecar mit Service-Token) —
     *  eine Browser-Session kommt nicht ran (Muster /v1/vision/recognitions). */
    @Test
    @WithMockUser(roles = "ADMIN")
    void selbstAdminSessionDarfKeineBewegungMelden() throws Exception {
        mockMvc.perform(post("/v1/blink/motion").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("[]"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = SecurityConfig.SERVICE_AUTHORITY)
    void serviceTokenDarfBewegungMelden() throws Exception {
        mockMvc.perform(post("/v1/blink/motion").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("[]"))
                .andExpect(status().isNotFound());
    }

    /** Only the sidecar reports a press; the wall tablet reads the ring and the live video. */
    @Test
    @WithMockUser(roles = "ADMIN")
    void adminSessionMayNotReportARing() throws Exception {
        mockMvc.perform(post("/v1/blink/ring").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = SecurityConfig.SERVICE_AUTHORITY)
    void serviceTokenMayReportARing() throws Exception {
        mockMvc.perform(post("/v1/blink/ring").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskMayReadRingAndLiveVideo() throws Exception {
        mockMvc.perform(get("/v1/blink/ring")).andExpect(status().isNotFound());
        mockMvc.perform(get("/v1/blink/cameras/123/live")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberMayNotOpenDoorbellSettings() throws Exception {
        mockMvc.perform(get("/v1/admin/doorbell/settings")).andExpect(status().isForbidden());
        mockMvc.perform(post("/v1/admin/doorbell/test").with(csrf())).andExpect(status().isForbidden());
    }

    /**
     * Die Zeitfenster der Modus-Schnellzugriffe sind ADMIN-only, auch lesend: das Wandtablet
     * braucht die Konfiguration nie — es bekommt die faelligen Helfer fertig ueber
     * GET /v1/mode-quick-access/due (eigener KIOSK-Matcher davor). Der Matcher steht deshalb VOR der generischen Regel GET /v1/** -> KIOSK;
     * genau das belegen diese Tests. KIOSK und MEMBER muessen es je aus eigenem Test belegen,
     * sonst faellt ein zu laxer Matcher fuer die jeweils andere Rolle niemandem auf.
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDieModusZeitfensterNichtLesen() throws Exception {
        mockMvc.perform(get("/v1/mode-quick-access")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfDieModusZeitfensterNichtLesen() throws Exception {
        mockMvc.perform(get("/v1/mode-quick-access")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKeinModusZeitfensterAnlegen() throws Exception {
        mockMvc.perform(post("/v1/mode-quick-access").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfKeinModusZeitfensterAnlegen() throws Exception {
        mockMvc.perform(post("/v1/mode-quick-access").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKeinModusZeitfensterAendernOderLoeschen() throws Exception {
        mockMvc.perform(put("/v1/mode-quick-access/1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/v1/mode-quick-access/1").with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminKommtAnDieModusZeitfensterVorbei() throws Exception {
        // Kein ModeQuickAccessController im Slice: 404 statt 403 belegt, dass die Regel durchlaesst.
        mockMvc.perform(get("/v1/mode-quick-access")).andExpect(status().isNotFound());
        mockMvc.perform(post("/v1/mode-quick-access").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/v1/mode-quick-access/1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/v1/mode-quick-access/1").with(csrf()))
                .andExpect(status().isNotFound());
    }

    /** Die Modus-Liste bleibt fuer das Wandtablet lesbar. */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDieModiWeiterhinLesen() throws Exception {
        mockMvc.perform(get("/v1/modes")).andExpect(status().isNotFound());
    }

    /**
     * Die faelligen Schnellzugriffe holt das Wandtablet ueber /due. Der Matcher steht VOR dem
     * ADMIN-Matcher auf /v1/mode-quick-access/** — rutscht er dahinter, ist der Knopf am
     * Tablet tot (403). Kein Controller im Slice: 404 belegt, dass die Regel durchlaesst.
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDieFaelligenSchnellzugriffeLesen() throws Exception {
        mockMvc.perform(get("/v1/mode-quick-access/due")).andExpect(status().isNotFound());
    }

    /** Die Freigabe von /due darf die Konfiguration nicht mit oeffnen. */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfTrotzDueDieZeitfensterNichtLesen() throws Exception {
        mockMvc.perform(get("/v1/mode-quick-access")).andExpect(status().isForbidden());
        mockMvc.perform(get("/v1/mode-quick-access/1")).andExpect(status().isForbidden());
    }

    // --- Zigbee-Geraeteverwaltung: jede ADMIN-Zeile hat ihren eigenen MEMBER-Verbotstest ---

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKeinAnlernfensterOeffnen() throws Exception {
        mockMvc.perform(post("/v1/zigbee/bridge/permit-join").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"seconds\":240}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKeinAnlernfensterSchliessen() throws Exception {
        mockMvc.perform(delete("/v1/zigbee/bridge/permit-join").with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfZigbeeGeraeteNichtUmbenennen() throws Exception {
        mockMvc.perform(put("/v1/zigbee/devices/0x1/name").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"friendlyName\":\"Neu\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfKeinInterviewUndKeinKonfigurierenAusloesen() throws Exception {
        mockMvc.perform(post("/v1/zigbee/devices/0x1/interview").with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/v1/zigbee/devices/0x1/configure").with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfZigbeeGeraeteNichtEntfernen() throws Exception {
        mockMvc.perform(delete("/v1/zigbee/devices/0x1").with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/v1/zigbee/devices/local/5").with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDarfZigbeeGeraeteVerwalten() throws Exception {
        mockMvc.perform(post("/v1/zigbee/bridge/permit-join").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"seconds\":240}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/v1/zigbee/devices/0x1").with(csrf()))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfZigbeeLesen() throws Exception {
        when(zigbeeDeviceQueryService.listDevices()).thenReturn(List.of());
        when(zigbeeDeviceQueryService.bridgeStatus()).thenReturn(ZigbeeBridgeStatusResponse.builder().build());
        when(zigbeeDeviceQueryService.bridgeEvents()).thenReturn(List.of());
        mockMvc.perform(get("/v1/zigbee/devices")).andExpect(status().isOk());
        mockMvc.perform(get("/v1/zigbee/bridge")).andExpect(status().isOk());
        mockMvc.perform(get("/v1/zigbee/bridge/events")).andExpect(status().isOk());
        // 404 = Regel laesst durch, das Geraet gibt es nur nicht (Repository-Mock leer)
        mockMvc.perform(get("/v1/zigbee/devices/Motion/measurements").param("type", "OCCUPANCY"))
                .andExpect(status().isNotFound());
    }

    /** Flow-Namen/-Ids sind Admin-Daten (wie /v1/flows/**); einziger Konsument ist der ADMIN-Dialog. */
    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfZigbeeFlowReferenzenNichtLesen() throws Exception {
        mockMvc.perform(get("/v1/zigbee/flow-references").param("friendlyName", "x"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDarfZigbeeFlowReferenzenLesen() throws Exception {
        when(zigbeeFlowReferenceService.references(anyString())).thenReturn(List.of());
        mockMvc.perform(get("/v1/zigbee/flow-references").param("friendlyName", "x"))
                .andExpect(status().isOk());
    }

    // ---- Ladesaeulen-Uebersicht ----

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDieLadesaeulenLesen() throws Exception {
        mockMvc.perform(get("/v1/charging/stations")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDieLadesaeulenVorhersageLesen() throws Exception {
        mockMvc.perform(get("/v1/charging/stations/x/forecast")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDieLadesaeulenBereichssucheLesen() throws Exception {
        mockMvc.perform(get("/v1/charging/search")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskMayReadTheMeterReadingReminder() throws Exception {
        mockMvc.perform(get("/v1/meter-readings/reminder")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void meterReadingScheduleSettingsAreForbiddenForMember() throws Exception {
        mockMvc.perform(get("/v1/admin/meter-reading-schedule/settings")).andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/admin/meter-reading-schedule/settings").with(csrf())
                .contentType("application/json").content("{}")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDenRegenradarVerlaufLesen() throws Exception {
        mockMvc.perform(get("/v1/rain-radar/forecast")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfBlaulichtMeldungenLesen() throws Exception {
        mockMvc.perform(get("/v1/blaulicht/briefing")).andExpect(status().isNotFound());
        mockMvc.perform(get("/v1/blaulicht")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDenLadesaeulenAbrufErzwingen() throws Exception {
        mockMvc.perform(post("/v1/charging/refresh").with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfFavoritenSetzenUndEntfernen() throws Exception {
        mockMvc.perform(put("/v1/charging/favorites/DE1").with(csrf())).andExpect(status().isNotFound());
        mockMvc.perform(delete("/v1/charging/favorites/DE1").with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfLadeWartenAnlegenUndAufheben() throws Exception {
        mockMvc.perform(put("/v1/charging/watches/DE1/1").with(csrf())).andExpect(status().isNotFound());
        mockMvc.perform(delete("/v1/charging/watches/DE1/1").with(csrf())).andExpect(status().isNotFound());
        mockMvc.perform(get("/v1/charging/watch-candidates")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDenLadesaeulenDirektpreisNichtSetzen() throws Exception {
        mockMvc.perform(put("/v1/charging/favorites/DE1/price").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfDenLadesaeulenDirektpreisSetzen() throws Exception {
        mockMvc.perform(put("/v1/charging/favorites/DE1/price").with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfFavoritenSetzenUndEntfernen() throws Exception {
        mockMvc.perform(put("/v1/charging/favorites/DE1").with(csrf())).andExpect(status().isNotFound());
        mockMvc.perform(delete("/v1/charging/favorites/DE1").with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDieLadesaeulenEinstellungenNichtLesen() throws Exception {
        mockMvc.perform(get("/v1/charging/settings")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfDieLadesaeulenEinstellungenNichtSchreiben() throws Exception {
        mockMvc.perform(put("/v1/charging/settings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"radiusKm\": 5, \"minPowerKw\": 50}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDarfDieLadesaeulenEinstellungenLesen() throws Exception {
        mockMvc.perform(get("/v1/charging/settings")).andExpect(status().isNotFound());
    }

    // --- Heizungssteuerung (Thermostate). Kein ThermostatController im Slice: 404 statt 403
    // belegt, dass die Regel durchlaesst.

    /**
     * Das Wandtablet bedient die Heizung (Nutzerentscheidung, Spec Heizungssteuerung): Sollwert,
     * Modus und Sammelaktion stehen in der KIOSK-Whitelist. Der Schutz ist die Bestaetigung der
     * Sammelaktion in der UI, keine serverseitige Sperre.
     */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfThermostateLesenUndBedienen() throws Exception {
        mockMvc.perform(get("/v1/thermostats")).andExpect(status().isNotFound());
        mockMvc.perform(get("/v1/thermostats/1/history")).andExpect(status().isNotFound());
        mockMvc.perform(put("/v1/thermostats/1/target").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"targetTemp\": 21.0}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/v1/thermostats/1/mode").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mode\": \"OFF\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/v1/thermostats/bulk").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"targetTemp\": 17.0}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDieHubPflegeNichtBenutzen() throws Exception {
        mockMvc.perform(put("/v1/thermostats/hub").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ip\": \"192.168.1.50\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/thermostats/1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"X\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/thermostats/1/room-sensor").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"sensorId\": \"ble:1\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/thermostats/1/group").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Wohnzimmer\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfDieHubPflegeNichtBenutzen() throws Exception {
        mockMvc.perform(put("/v1/thermostats/hub").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ip\": \"192.168.1.50\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/thermostats/1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"X\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/thermostats/1/room-sensor").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"sensorId\": \"ble:1\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/thermostats/1/group").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Wohnzimmer\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDarfDieHubPflegeBenutzen() throws Exception {
        mockMvc.perform(put("/v1/thermostats/hub").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ip\": \"192.168.1.50\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/v1/thermostats/1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"X\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/v1/thermostats/1/room-sensor").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"sensorId\": \"ble:1\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/v1/thermostats/1/group").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Wohnzimmer\"}"))
                .andExpect(status().isNotFound());
    }

    /** Die Hausverstand-Kachel am Wandtablet liest nur die Zusammenfassung; der Matcher steht vor dem ADMIN-Block. */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfAgentSummaryLesen() throws Exception {
        mockMvc.perform(get("/v1/agent/summary")).andExpect(status().isOk());
    }

    /** Notizen enthalten Gewohnheiten des Haushalts; die Summary-Freigabe darf sie nicht mit oeffnen. */
    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfAgentNotizenNichtLesen() throws Exception {
        mockMvc.perform(get("/v1/agent/notes")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfAgentNichtKonfigurieren() throws Exception {
        mockMvc.perform(get("/v1/agent/policies")).andExpect(status().isForbidden());
        mockMvc.perform(put("/v1/agent/settings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":true}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDarfAgentKonfigurieren() throws Exception {
        mockMvc.perform(get("/v1/agent/policies")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfWaescheFragenBeantworten() throws Exception {
        // Kein LaundryController im Slice: 404 statt 403 belegt, dass die Regel durchlaesst
        mockMvc.perform(post("/v1/laundry/answers/hung").with(csrf())).andExpect(status().isNotFound());
        mockMvc.perform(post("/v1/laundry/answers/dry").with(csrf())).andExpect(status().isNotFound());
        mockMvc.perform(post("/v1/laundry/removed").with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfWaescheNichtVonHandAlsAufgehaengtMelden() throws Exception {
        mockMvc.perform(post("/v1/laundry/hung").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfWaescheVonHandAlsAufgehaengtMelden() throws Exception {
        mockMvc.perform(post("/v1/laundry/hung").with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskMayReadWashCountAndConfirmDrumCleaningButNotChangeSettings() throws Exception {
        mockMvc.perform(get("/v1/washer/wash-count")).andExpect(status().isNotFound());
        mockMvc.perform(post("/v1/washer/drum-cleaned").with(csrf())).andExpect(status().isNotFound());
        mockMvc.perform(put("/v1/admin/washer-dryer/wash-count").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfWaescheZustandLesen() throws Exception {
        mockMvc.perform(get("/v1/laundry/state")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "KIOSK")
    void kioskDarfDenCommunicatorNichtFragen() throws Exception {
        mockMvc.perform(post("/v1/communicator/ask-text").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"hallo\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void communicatorProtokollIstFuerMemberVerboten() throws Exception {
        for (String path : List.of("summary", "requests", "requests/1", "health", "model")) {
            mockMvc.perform(get("/v1/admin/communicator/" + path)).andExpect(status().isForbidden());
        }
        mockMvc.perform(put("/v1/admin/communicator/model").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"model\":\"claude-opus-5-5\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MEMBER")
    void memberDarfDenCommunicatorFragen() throws Exception {
        // Kein CommunicatorController im Slice: 404 statt 403 belegt, dass die Regel durchlaesst
        mockMvc.perform(post("/v1/communicator/ask-text").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"hallo\"}"))
                .andExpect(status().isNotFound());
    }

    @Autowired
    private org.springframework.security.web.access.WebInvocationPrivilegeEvaluator privilegeEvaluator;

    /** Der Communicator leitet daraus ab, welche Aktion einen zweiten Tipp braucht. */
    @Test
    void rechtePruefungOhneAnfrageFolgtDenRegeln() {
        var member = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(
                "m", null, org.springframework.security.core.authority.AuthorityUtils
                        .createAuthorityList("ROLE_MEMBER"));
        for (String context : List.of("", "/api")) {
            org.assertj.core.api.Assertions.assertThat(privilegeEvaluator.isAllowed(
                    context, "/v1/flows/1", "PUT", member)).isFalse();
            org.assertj.core.api.Assertions.assertThat(privilegeEvaluator.isAllowed(
                    context, "/v1/appearance", "PUT", member)).isFalse();
            org.assertj.core.api.Assertions.assertThat(privilegeEvaluator.isAllowed(
                    context, "/v1/switches/switch.flur/toggle", "POST", member)).isTrue();
            org.assertj.core.api.Assertions.assertThat(privilegeEvaluator.isAllowed(
                    context, "/v1/calendar/events", "POST", member)).isTrue();
        }
    }
}
