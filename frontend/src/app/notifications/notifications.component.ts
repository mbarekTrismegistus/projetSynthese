import { CommonModule } from "@angular/common";
import { Component, inject, signal } from "@angular/core";
import { ApiService, CreditNotification } from "../core/api.service";

@Component({
  standalone: true,
  imports: [CommonModule],
  template: `<div class="d-flex justify-content-between align-items-center mb-4">
      <div>
        <h1 class="h3 mb-1">Notifications</h1>
        <p class="text-secondary mb-0">Decisions on your credit applications.</p>
      </div>
      <button type="button" class="btn btn-outline-primary" (click)="load()">Refresh</button>
    </div>
    @if (error()) {
      <div class="alert alert-danger">{{ error() }}</div>
    }
    <div class="d-flex flex-column gap-3">
      @for (notification of notifications(); track notification.eventId) {
        <article class="card card-body">
          <div class="d-flex justify-content-between flex-wrap gap-2">
            <div>
              <h2 class="h5 mb-1">
                {{ notification.status === "ACCEPTED" ? "Application accepted" : "Application rejected" }}
              </h2>
              <code>{{ notification.reference }}</code>
            </div>
            <small class="text-secondary">{{ notification.decidedAt | date: "medium" }}</small>
          </div>
          <p class="mb-0 mt-3">{{ notification.decisionReason }}</p>
        </article>
      } @empty {
        <div class="card card-body text-center text-secondary py-5">No decision notifications yet.</div>
      }
    </div>`,
})
export class NotificationsComponent {
  private readonly api = inject(ApiService);
  readonly notifications = signal<CreditNotification[]>([]);
  readonly error = signal("");

  constructor() {
    this.load();
  }

  load(): void {
    this.api.myNotifications().subscribe({
      next: (rows) => {
        this.notifications.set(rows);
        this.error.set("");
      },
      error: () => this.error.set("Could not load your notifications."),
    });
  }
}
