/** A percentage a hub card shows at a glance, with the expected end next to it. */
export interface HubInsightProgress {
  /** 0 to 100. */
  readonly percent: number;
  /** Clock time of the expected end ("11:19 Uhr"); missing when unknown. */
  readonly finishTime?: string;
}

/**
 * Ein fertiger Hinweis fuer den Intelligence Hub. Strukturgleich zum dortigen
 * `IntelligenceItem`: Das Dashboard rendert die Meldung selbst, weil die Styles der
 * Hub-Eintraege in seinem eigenen SCSS liegen und Angulars Style-Kapselung sie nicht
 * an eine Kind-Komponente weiterreicht.
 */
export interface HubInsight {
  readonly icon: string;
  /** The icon turns continuously, e.g. while the washing machine runs. */
  readonly iconSpinning?: boolean;
  readonly tone: 'primary' | 'secondary' | 'muted' | 'tertiary' | 'error';
  readonly title: string;
  readonly text: string;
  /** Shown as a large percentage with a bar; `text` then only carries an optional extra note. */
  readonly progress?: HubInsightProgress;
  /**
   * Entity-ID eines manuellen Helfers, den ein Antippen der Karte ausschaltet.
   * Nur Karten mit diesem Feld sind antippbar; alle uebrigen Hub-Karten sind
   * reine Anzeige.
   */
  readonly dismissEntityId?: string;
  /**
   * Running helper of a machine (washing machine, dishwasher). A tap re-reads the plug
   * and switches this helper off only if the machine has really stopped.
   */
  readonly checkApplianceEntityId?: string;
  /** Interne Route, auf die ein Antippen der Karte fuehrt (nur in der Website-Ansicht). */
  readonly link?: string;
  /**
   * Aktion, die ein Antippen der Karte ausloest: Waesche als abgenommen melden,
   * die Trocknungskarte nur ausblenden, die Schnaeppchen oder die Blaulicht-Meldungen im Dialog zeigen,
   * die Trommelreinigung der Waschmaschine als erledigt melden.
   */
  readonly tapAction?: 'laundry-removed' | 'laundry-hide' | 'grocery-deals' | 'blaulicht' | 'drum-cleaned';
}
