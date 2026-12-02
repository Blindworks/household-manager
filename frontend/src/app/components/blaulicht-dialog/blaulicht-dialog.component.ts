import { Component, EventEmitter, Input, OnInit, Output, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Subscription } from 'rxjs';
import { BlaulichtBriefing, BlaulichtCategory, BlaulichtEvent } from '../../models/blaulicht.model';
import { BlaulichtService } from '../../services/blaulicht.service';
import {
  BLAULICHT_CATEGORIES, categoryIcon, categoryLabel, formatEventTime
} from '../../shared/blaulicht-view.util';
import {
  HiddenBlaulichtEvents, loadHiddenBlaulichtEvents, saveHiddenBlaulichtEvents
} from '../../shared/blaulicht-hidden.util';

/**
 * Dialog „Blaulicht Bad Vilbel“: Briefing oben, darunter die Meldungen der letzten 7 Tage mit
 * Kategoriefilter. Eigene Styles (die lumina-Dialogklassen sind im Dashboard gekapselt); Dialoge
 * sind in beiden Designs weiß.
 *
 * Links zur Quelle fehlen in der Tablet-Ansicht: das Wandtablet hätte von dort keinen Rückweg.
 *
 * Read events can be hidden per device (localStorage, by event id); the filter chips and the
 * list only count visible events.
 */
@Component({
  selector: 'app-blaulicht-dialog',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './blaulicht-dialog.component.html',
  styleUrls: ['./blaulicht-dialog.component.scss']
})
export class BlaulichtDialogComponent implements OnInit {
  private readonly service = inject(BlaulichtService);

  @Input() briefing: BlaulichtBriefing | null = null;
  @Input() showLinks = true;
  @Output() closed = new EventEmitter<void>();

  readonly categories = BLAULICHT_CATEGORIES;
  events: BlaulichtEvent[] = [];
  filter: BlaulichtCategory | null = null;
  loading = true;
  error = false;
  private hidden: HiddenBlaulichtEvents = loadHiddenBlaulichtEvents();
  private request?: Subscription;

  ngOnInit(): void {
    this.load();
  }

  /** Events not hidden on this device. */
  get shownEvents(): BlaulichtEvent[] {
    return this.events.filter(e => !this.isHidden(e));
  }

  get visibleEvents(): BlaulichtEvent[] {
    const shown = this.shownEvents;
    return this.filter ? shown.filter(e => e.category === this.filter) : shown;
  }

  get hiddenCount(): number {
    return this.events.filter(e => this.isHidden(e)).length;
  }

  /** Hides an event on this device; the dialog stays open so a mistake can be undone at once. */
  hide(event: BlaulichtEvent): void {
    this.setHidden({ ...this.hidden, [event.id]: Date.now() });
    if (this.filter && this.count(this.filter) === 0) {
      this.filter = null;
    }
  }

  /** Brings back all hidden events. */
  restoreHidden(): void {
    this.setHidden({});
  }

  get briefingText(): string | null {
    if (!this.briefing?.cardVisible) {
      return null;
    }
    return this.briefing.addendumVisible && this.briefing.addendumText
      ? `${this.briefing.text} ${this.briefing.addendumText}`
      : this.briefing.text;
  }

  setFilter(category: BlaulichtCategory | null): void {
    this.filter = this.filter === category ? null : category;
  }

  count(category: BlaulichtCategory): number {
    return this.shownEvents.filter(e => e.category === category).length;
  }

  icon(event: BlaulichtEvent): string {
    return categoryIcon(event.category);
  }

  label(event: BlaulichtEvent): string {
    return categoryLabel(event.category);
  }

  time(event: BlaulichtEvent): string {
    return formatEventTime(event);
  }

  trackEvent(_index: number, event: BlaulichtEvent): number {
    return event.id;
  }

  private isHidden(event: BlaulichtEvent): boolean {
    return String(event.id) in this.hidden;
  }

  private setHidden(hidden: HiddenBlaulichtEvents): void {
    this.hidden = hidden;
    saveHiddenBlaulichtEvents(hidden);
  }

  load(): void {
    this.request?.unsubscribe();
    this.loading = true;
    this.error = false;
    this.request = this.service.getEvents().subscribe({
      next: events => {
        this.events = events;
        this.loading = false;
      },
      error: () => {
        this.loading = false;
        this.error = true;
      }
    });
  }
}
