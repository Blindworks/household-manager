import { Routes } from '@angular/router';
import { unsavedChangesGuard } from './pages/flows/unsaved-changes.guard';
import { authGuard, adminGuard } from './guards/auth.guard';

/**
 * Application routes configuration.
 * Uses lazy loading for better performance.
 */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () => import('./pages/dashboard/dashboard.component').then(m => m.DashboardComponent),
    canActivate: [authGuard],
    title: 'Dashboard - Household Manager'
  },
  {
    path: 'marketing',
    loadComponent: () => import('./pages/marketing/marketing.component').then(m => m.MarketingComponent),
    canActivate: [authGuard],
    title: 'Household Manager - Haushaltsverwaltung leicht gemacht'
  },
  {
    path: 'meter-readings',
    loadComponent: () => import('./pages/meter-readings/meter-readings.component').then(m => m.MeterReadingsComponent),
    canActivate: [authGuard],
    title: 'Zaehlerstaende - Household Manager'
  },
  {
    path: 'consumption',
    loadComponent: () => import('./pages/consumption-charts/consumption-charts.component').then(m => m.ConsumptionChartsComponent),
    canActivate: [authGuard],
    title: 'Verbrauch - Household Manager'
  },
  {
    path: 'energy',
    loadComponent: () => import('./pages/energy/energy.component').then(m => m.EnergyComponent),
    canActivate: [authGuard],
    title: 'Energie - Household Manager'
  },
  {
    path: 'energy/battery-control',
    loadComponent: () => import('./pages/battery-control/battery-control.component').then(m => m.BatteryControlComponent),
    canActivate: [authGuard],
    title: 'Akku Steuerung - Household Manager'
  },
  {
    path: 'energy/history',
    loadComponent: () => import('./pages/energy-history/energy-history.component').then(m => m.EnergyHistoryComponent),
    canActivate: [authGuard],
    title: 'Energieverlauf - Household Manager'
  },
  {
    path: 'air-quality',
    loadComponent: () => import('./pages/airrohr-charts/airrohr-charts.component').then(m => m.AirrohrChartsComponent),
    canActivate: [authGuard],
    title: 'Luftqualitaet - Household Manager'
  },
  {
    path: 'weather',
    loadComponent: () => import('./pages/weather/weather.component').then(m => m.WeatherComponent),
    canActivate: [authGuard],
    title: 'Wetter - Household Manager'
  },
  {
    path: 'temperatures',
    loadComponent: () => import('./pages/temperatures/temperatures.component').then(m => m.TemperaturesComponent),
    canActivate: [authGuard],
    title: 'Temperaturen - Household Manager'
  },
  {
    path: 'tablet/temperatures',
    loadComponent: () => import('./pages/tablet-temperatures/tablet-temperatures.component').then(m => m.TabletTemperaturesComponent),
    canActivate: [authGuard],
    title: 'Temperaturen - Household Manager'
  },
  {
    path: 'tablet/air-quality',
    loadComponent: () => import('./pages/tablet-air-quality/tablet-air-quality.component').then(m => m.TabletAirQualityComponent),
    canActivate: [authGuard],
    title: 'Luftqualitaet Tablet - Household Manager'
  },
  {
    path: 'tablet/consumption',
    loadComponent: () => import('./pages/tablet-consumption/tablet-consumption.component').then(m => m.TabletConsumptionComponent),
    canActivate: [authGuard],
    title: 'Verbrauch Tablet - Household Manager'
  },
  {
    path: 'tablet/toni',
    loadComponent: () => import('./pages/tablet-toni/tablet-toni.component').then(m => m.TabletToniComponent),
    canActivate: [authGuard],
    title: 'Toni Tablet - Household Manager'
  },
  {
    path: 'tablet/network',
    loadComponent: () => import('./pages/tablet-network/tablet-network.component').then(m => m.TabletNetworkComponent),
    canActivate: [authGuard],
    title: 'Netzwerk Tablet - Household Manager'
  },
  {
    path: 'tablet/cameras',
    loadComponent: () => import('./pages/tablet-cameras/tablet-cameras.component').then(m => m.TabletCamerasComponent),
    canActivate: [authGuard],
    title: 'Kameras Tablet - Household Manager'
  },
  {
    path: 'tablet/charging',
    loadComponent: () => import('./pages/tablet-charging/tablet-charging.component').then(m => m.TabletChargingComponent),
    canActivate: [authGuard],
    title: 'Laden Tablet - Household Manager'
  },
  {
    path: 'communicator',
    loadComponent: () => import('./pages/communicator/communicator.component').then(m => m.CommunicatorComponent),
    canActivate: [authGuard],
    title: 'Communicator - Household Manager'
  },
  {
    path: 'tablet/heating',
    loadComponent: () => import('./pages/tablet-heating/tablet-heating.component').then(m => m.TabletHeatingComponent),
    canActivate: [authGuard],
    title: 'Heizung Tablet - Household Manager'
  },
  {
    path: 'tesla',
    loadComponent: () => import('./pages/tesla/tesla.component').then(m => m.TeslaComponent),
    canActivate: [authGuard],
    title: 'Tesla - Household Manager'
  },
  {
    path: 'tablet/tesla',
    loadComponent: () => import('./pages/tablet-tesla/tablet-tesla.component').then(m => m.TabletTeslaComponent),
    canActivate: [authGuard],
    title: 'Tesla Tablet - Household Manager'
  },
  {
    path: 'tablet/house',
    loadComponent: () => import('./pages/tablet-house/tablet-house.component').then(m => m.TabletHouseComponent),
    canActivate: [authGuard],
    title: 'Haus Tablet - Household Manager'
  },
  {
    path: 'utility-prices',
    loadComponent: () => import('./pages/utility-prices/utility-prices.component').then(m => m.UtilityPricesComponent),
    canActivate: [adminGuard],
    title: 'Versorgerpreise - Household Manager'
  },
  {
    path: 'devices',
    loadComponent: () => import('./pages/devices/devices.component').then(m => m.DevicesComponent),
    canActivate: [authGuard],
    title: 'Geraete - Household Manager'
  },
  {
    path: 'entities',
    loadComponent: () => import('./pages/entities/entities.component').then(m => m.EntitiesComponent),
    canActivate: [authGuard],
    title: 'Entitaeten - Household Manager'
  },
  {
    path: 'flows',
    loadComponent: () => import('./pages/flows/flow-list.component').then(m => m.FlowListComponent),
    canActivate: [adminGuard],
    title: 'Automatisierungen - Household Manager'
  },
  {
    path: 'flows/:id',
    loadComponent: () => import('./pages/flows/flow-editor.component').then(m => m.FlowEditorComponent),
    canActivate: [adminGuard],
    canDeactivate: [unsavedChangesGuard],
    title: 'Flow-Editor - Household Manager'
  },
  {
    path: 'custom-entities',
    loadComponent: () => import('./pages/custom-entities/custom-entities.component').then(m => m.CustomEntitiesComponent),
    canActivate: [authGuard],
    title: 'Eigene Helfer - Household Manager'
  },
  {
    path: 'announcements',
    loadComponent: () => import('./pages/announcements/announcements.component').then(m => m.AnnouncementsComponent),
    canActivate: [authGuard],
    title: 'Ansagen - Household Manager'
  },
  {
    path: 'admin/users',
    loadComponent: () => import('./pages/admin-users/admin-users.component').then(m => m.AdminUsersComponent),
    canActivate: [adminGuard],
    title: 'Nutzer - Household Manager'
  },
  {
    path: 'admin/service-tokens',
    loadComponent: () => import('./pages/admin-service-tokens/admin-service-tokens.component').then(m => m.AdminServiceTokensComponent),
    canActivate: [adminGuard],
    title: 'API-Tokens - Household Manager'
  },
  {
    path: 'admin/door-keys',
    loadComponent: () => import('./pages/admin-door-keys/admin-door-keys.component').then(m => m.AdminDoorKeysComponent),
    canActivate: [adminGuard],
    title: 'Haustür per NFC - Household Manager'
  },
  {
    path: 'admin/calendar-categories',
    loadComponent: () => import('./pages/admin-calendar-categories/admin-calendar-categories.component')
      .then(m => m.AdminCalendarCategoriesComponent),
    canActivate: [adminGuard],
    title: 'Kalender-Kategorien - Household Manager'
  },
  {
    path: 'admin/tractive',
    loadComponent: () => import('./pages/admin-tractive/admin-tractive.component').then(m => m.AdminTractiveComponent),
    canActivate: [adminGuard],
    title: 'Hundetracker-Einstellungen - Household Manager'
  },
  {
    path: 'admin/network-devices',
    loadComponent: () => import('./pages/admin-network-devices/admin-network-devices.component')
      .then(m => m.AdminNetworkDevicesComponent),
    canActivate: [adminGuard],
    title: 'Netzwerk-Geräte - Household Manager'
  },
  {
    path: 'admin/charging',
    loadComponent: () => import('./pages/admin-charging/admin-charging.component').then(m => m.AdminChargingComponent),
    canActivate: [adminGuard],
    title: 'Ladesäulen-Einstellungen - Household Manager'
  },
  {
    path: 'admin/heating',
    loadComponent: () => import('./pages/admin-heating/admin-heating.component')
      .then(m => m.AdminHeatingComponent),
    canActivate: [adminGuard],
    title: 'Heizung - Household Manager'
  },
  {
    path: 'admin/tesla',
    loadComponent: () => import('./pages/admin-tesla/admin-tesla.component')
      .then(m => m.AdminTeslaComponent),
    canActivate: [adminGuard],
    title: 'Tesla - Household Manager'
  },
  {
    path: 'admin/blaulicht',
    loadComponent: () => import('./pages/admin-blaulicht/admin-blaulicht.component')
      .then(m => m.AdminBlaulichtComponent),
    canActivate: [adminGuard],
    title: 'Blaulicht - Household Manager'
  },
  {
    path: 'admin/groceries',
    loadComponent: () => import('./pages/admin-groceries/admin-groceries.component')
      .then(m => m.AdminGroceriesComponent),
    canActivate: [adminGuard],
    title: 'Supermärkte - Household Manager'
  },
  {
    path: 'admin/presence',
    loadComponent: () => import('./pages/admin-presence/admin-presence.component')
      .then(m => m.AdminPresenceComponent),
    canActivate: [adminGuard],
    title: 'Anwesenheit - Household Manager'
  },
  {
    path: 'admin/ble-sensors',
    loadComponent: () => import('./pages/admin-ble-sensors/admin-ble-sensors.component')
      .then(m => m.AdminBleSensorsComponent),
    canActivate: [adminGuard],
    title: 'Bluetooth-Thermometer - Household Manager'
  },
  {
    path: 'admin/dirigera',
    loadComponent: () => import('./pages/admin-dirigera/admin-dirigera.component')
      .then(m => m.AdminDirigeraComponent),
    canActivate: [adminGuard],
    title: 'IKEA Dirigera - Household Manager'
  },
  {
    path: 'admin/agent',
    loadComponent: () => import('./pages/admin-agent/admin-agent.component')
      .then(m => m.AdminAgentComponent),
    canActivate: [adminGuard],
    title: 'Hausverstand - Household Manager'
  },
  {
    path: 'admin/audit-log',
    loadComponent: () => import('./pages/admin-audit-log/admin-audit-log.component').then(m => m.AdminAuditLogComponent),
    canActivate: [adminGuard],
    title: 'Audit-Log - Household Manager'
  },
  {
    path: 'admin/communicator',
    loadComponent: () => import('./pages/admin-communicator/admin-communicator.component').then(m => m.AdminCommunicatorComponent),
    canActivate: [adminGuard],
    title: 'Communicator-Protokoll - Household Manager'
  },
  {
    path: 'admin/system-log',
    loadComponent: () => import('./pages/admin-system-log/admin-system-log.component').then(m => m.AdminSystemLogComponent),
    canActivate: [adminGuard],
    title: 'Systemprotokoll - Household Manager'
  },
  {
    path: 'admin/mode-quick-access',
    loadComponent: () => import('./pages/admin-mode-quick-access/admin-mode-quick-access.component')
      .then(m => m.AdminModeQuickAccessComponent),
    canActivate: [adminGuard],
    title: 'Modus-Schnellzugriff - Household Manager'
  },
  {
    path: 'admin/meter-readings',
    loadComponent: () => import('./pages/admin-meter-readings/admin-meter-readings.component')
      .then(m => m.AdminMeterReadingsComponent),
    canActivate: [adminGuard],
    title: 'Zählerstände - Household Manager'
  },
  {
    path: 'admin/doorbell',
    loadComponent: () => import('./pages/admin-doorbell/admin-doorbell.component')
      .then(m => m.AdminDoorbellComponent),
    canActivate: [adminGuard],
    title: 'Türklingel - Household Manager'
  },
  {
    path: 'admin/tablet-night',
    loadComponent: () => import('./pages/admin-tablet-night/admin-tablet-night.component')
      .then(m => m.AdminTabletNightComponent),
    canActivate: [adminGuard],
    title: 'Tablet-Nachtruhe - Household Manager'
  },
  {
    path: 'admin/washer-dryer',
    loadComponent: () => import('./pages/admin-washer-dryer/admin-washer-dryer.component')
      .then(m => m.AdminWasherDryerComponent),
    canActivate: [adminGuard],
    title: 'Waschmaschine/Trockner - Household Manager'
  },
  {
    path: 'admin/house-devices',
    loadComponent: () => import('./pages/admin-house-devices/admin-house-devices.component')
      .then(m => m.AdminHouseDevicesComponent),
    canActivate: [adminGuard],
    title: 'Geräteplätze - Household Manager'
  },
  {
    path: 'admin',
    loadComponent: () => import('./pages/admin/admin.component').then(m => m.AdminComponent),
    canActivate: [adminGuard],
    title: 'Admin - Household Manager'
  },
  {
    path: 'zigbee',
    loadComponent: () => import('./pages/zigbee/zigbee.component').then(m => m.ZigbeeComponent),
    canActivate: [authGuard],
    title: 'Zigbee-Sensoren - Household Manager'
  },
  {
    path: 'finance',
    loadComponent: () => import('./pages/finance-overview/finance-overview.component').then(m => m.FinanceOverviewComponent),
    canActivate: [authGuard],
    title: 'Ausgaben - Household Manager'
  },
  {
    path: 'finance/transactions',
    loadComponent: () => import('./pages/finance-transactions/finance-transactions.component').then(m => m.FinanceTransactionsComponent),
    canActivate: [authGuard],
    title: 'Transaktionen - Household Manager'
  },
  {
    path: 'finance/accounts',
    loadComponent: () => import('./pages/finance-accounts/finance-accounts.component').then(m => m.FinanceAccountsComponent),
    canActivate: [authGuard],
    title: 'Konten - Household Manager'
  },
  {
    path: 'finance/categories',
    loadComponent: () => import('./pages/finance-categories/finance-categories.component').then(m => m.FinanceCategoriesComponent),
    canActivate: [authGuard],
    title: 'Kategorien - Household Manager'
  },
  {
    path: 'finance/rules',
    loadComponent: () => import('./pages/finance-rules/finance-rules.component').then(m => m.FinanceRulesComponent),
    canActivate: [authGuard],
    title: 'Regeln - Household Manager'
  },
  {
    path: 'finance/budgets',
    loadComponent: () => import('./pages/finance-budgets/finance-budgets.component').then(m => m.FinanceBudgetsComponent),
    canActivate: [authGuard],
    title: 'Budgets - Household Manager'
  },
  {
    path: 'finance/recurring',
    loadComponent: () => import('./pages/finance-recurring/finance-recurring.component').then(m => m.FinanceRecurringComponent),
    canActivate: [authGuard],
    title: 'Wiederkehrende - Household Manager'
  },
  {
    path: 'finance/category-trend',
    loadComponent: () => import('./pages/finance-category-trend/finance-category-trend.component').then(m => m.FinanceCategoryTrendComponent),
    canActivate: [authGuard],
    title: 'Kategorien im Verlauf - Household Manager'
  },
  {
    path: 'waste-collection',
    loadComponent: () => import('./pages/waste-collection/waste-collection.component').then(m => m.WasteCollectionComponent),
    canActivate: [authGuard],
    title: 'Muellabfuhr - Household Manager'
  },
  {
    path: 'vision',
    loadComponent: () => import('./pages/vision/vision.component').then(m => m.VisionComponent),
    canActivate: [adminGuard],
    title: 'Gesichtserkennung - Household Manager'
  },
  {
    path: 'calendar',
    loadComponent: () => import('./pages/calendar/calendar.component').then(m => m.CalendarComponent),
    canActivate: [authGuard],
    title: 'Kalender - Household Manager'
  },
  {
    path: 'pets',
    loadComponent: () => import('./pages/pets/pets.component').then(m => m.PetsComponent),
    canActivate: [authGuard],
    title: 'Hundetracker - Household Manager'
  },
  {
    path: 'groceries',
    loadComponent: () => import('./pages/groceries/groceries.component').then(m => m.GroceriesComponent),
    canActivate: [authGuard],
    title: 'Angebote - Household Manager'
  },
  {
    path: 'pet-food',
    loadComponent: () => import('./pages/pet-food/pet-food.component').then(m => m.PetFoodComponent),
    canActivate: [authGuard],
    title: 'Futtervorrat - Household Manager'
  },
  {
    path: 'cameras',
    loadComponent: () => import('./pages/cameras/cameras.component').then(m => m.CamerasComponent),
    canActivate: [authGuard],
    title: 'Kameras - Household Manager'
  },
  {
    path: 'charging',
    loadComponent: () => import('./pages/charging/charging.component').then(m => m.ChargingComponent),
    canActivate: [authGuard],
    title: 'Ladesäulen - Household Manager'
  },
  {
    path: 'notifications',
    loadComponent: () => import('./pages/notifications/notifications.component').then(m => m.NotificationsComponent),
    canActivate: [authGuard],
    title: 'Benachrichtigungen - Household Manager'
  },
  {
    path: 'login',
    loadComponent: () => import('./pages/login/login.component').then(m => m.LoginComponent),
    title: 'Anmelden - Household Manager'
  },
  {
    path: 'change-password',
    loadComponent: () => import('./pages/change-password/change-password.component').then(m => m.ChangePasswordComponent),
    canActivate: [authGuard],
    title: 'Passwort ändern - Household Manager'
  },
  {
    path: '**',
    redirectTo: '',
    pathMatch: 'full'
  }
];
