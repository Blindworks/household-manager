/**
 * Die Unteransichten des Wandtablets.
 *
 * In tablet mode the app hides the header, so the icon rail on the left is
 * the only way between the views (the label is its tooltip). Diese Liste ist ihre
 * einzige Definition - Dashboard und Tablet-Shell lesen dieselbe Konstante,
 * damit die Leiste ueberall gleich aussieht.
 */
export interface TabletView {
  readonly route: string;
  /** Name eines Material-Symbols. */
  readonly icon: string;
  readonly label: string;
}

export const TABLET_VIEWS: readonly TabletView[] = [
  { route: '/tablet/house', icon: 'home', label: 'Haus' },
  { route: '/tablet/temperatures', icon: 'thermostat', label: 'Temperaturen' },
  { route: '/tablet/air-quality', icon: 'air', label: 'Luftqualität' },
  { route: '/tablet/consumption', icon: 'electric_meter', label: 'Verbrauch' },
  { route: '/tablet/toni', icon: 'pets', label: 'Toni' },
  { route: '/tablet/network', icon: 'wifi', label: 'Netzwerk' },
  { route: '/tablet/cameras', icon: 'videocam', label: 'Kameras' },
  { route: '/tablet/charging', icon: 'ev_station', label: 'Laden' },
  // Nicht 'thermostat': dieses Symbol gehoert schon den Temperaturen.
  { route: '/tablet/heating', icon: 'mode_heat', label: 'Heizung' },
  { route: '/tablet/tesla', icon: 'electric_car', label: 'Tesla' }
];
