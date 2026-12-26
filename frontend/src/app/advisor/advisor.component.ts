import { CommonModule } from "@angular/common";
import { Component, inject, signal } from "@angular/core";
import { FormsModule } from "@angular/forms";
import { map, switchMap } from "rxjs";
import { ApiService, CreditDashboard, CreditRequest } from "../core/api.service";

@Component({
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `<div class="mb-4">
      <h1 class="h3 mb-1">Counselor dashboard</h1>
      <p class="text-secondary mb-0">Review and decide credit applications from every channel.</p>
    </div>

    @if (error()) {
      <div class="alert alert-danger">{{ error() }}</div>
    }

    <form class="card card-body mb-4" (ngSubmit)="load()">
      <div class="row g-3 align-items-end">
        <div class="col-md-4">
          <label for="period-from" class="form-label">Submitted from</label>
          <input id="period-from" class="form-control" type="date" name="from" [(ngModel)]="from" />
        </div>
        <div class="col-md-4">
          <label for="period-to" class="form-label">Submitted to</label>
          <input id="period-to" class="form-control" type="date" name="to" [(ngModel)]="to" />
        </div>
        <div class="col-md-4">
          <button class="btn btn-primary" [disabled]="busy()">Apply period</button>
        </div>
      </div>
    </form>

    <div class="row g-3 mb-4">
      <div class="col-md-3"><div class="card card-body">
        <div class="text-secondary">Pending</div><strong class="fs-3">{{ dashboard()?.pending ?? "—" }}</strong>
      </div></div>
      <div class="col-md-3"><div class="card card-body">
        <div class="text-secondary">Accepted</div><strong class="fs-3">{{ dashboard()?.accepted ?? "—" }}</strong>
      </div></div>
      <div class="col-md-3"><div class="card card-body">
        <div class="text-secondary">Rejected</div><strong class="fs-3">{{ dashboard()?.rejected ?? "—" }}</strong>
      </div></div>
      <div class="col-md-3"><div class="card card-body">
        <div class="text-secondary">Average decision time</div>
        <strong class="fs-3">{{ averageDelay() }}</strong>
      </div></div>
    </div>

    <section class="card">
      <div class="card-body border-bottom d-flex justify-content-between align-items-center">
        <h2 class="h5 mb-0">Applications</h2>
        <button type="button" class="btn btn-sm btn-outline-primary" (click)="load()" [disabled]="busy()">Refresh</button>
      </div>
      <div class="table-responsive">
        <table class="table table-hover align-middle mb-0">
          <thead><tr><th>Reference</th><th>Client subject</th><th>Amount</th><th>Duration</th>
            <th>Source</th><th>Submitted</th><th>Status</th><th>Decision</th><th>Action</th></tr></thead>
          <tbody>
            @for (request of requests(); track request.reference) {
              <tr>
                <td><code>{{ request.reference }}</code></td>
                <td><code>{{ request.customerSubject }}</code></td>
                <td>{{ request.amount | number: "1.2-2" }}</td>
                <td>{{ request.durationMonths }} months</td>
                <td>{{ request.channel === "TELEGRAM" ? "Telegram" : "Web" }}</td>
                <td>{{ request.submittedAt | date: "medium" }}</td>
                <td>{{ statusText(request.status) }}</td>
                <td>{{ request.decisionReason ?? "—" }}</td>
                <td>
                  @if (request.status === "PENDING") {
                    <button type="button" class="btn btn-sm btn-outline-primary"
                      (click)="select(request.reference)">Decide</button>
                  }
                </td>
              </tr>
              @if (selectedReference() === request.reference) {
                <tr><td colspan="9">
                  <div class="d-flex flex-wrap gap-2 align-items-end p-2">
                    <div class="flex-grow-1">
                      <label for="decision-reason" class="form-label">Decision reason</label>
                      <input id="decision-reason" class="form-control" name="reason" [(ngModel)]="reason"
                        maxlength="1000" placeholder="Required for acceptance or rejection" />
                    </div>
                    <button type="button" class="btn btn-success" (click)="decide('ACCEPTED')"
                      [disabled]="busy() || !reason.trim()">Accept</button>
                    <button type="button" class="btn btn-danger" (click)="decide('REJECTED')"
                      [disabled]="busy() || !reason.trim()">Reject</button>
                    <button type="button" class="btn btn-outline-secondary" (click)="selectedReference.set('')"
                      [disabled]="busy()">Cancel</button>
                  </div>
                </td></tr>
              }
            } @empty {
              <tr><td colspan="9" class="text-center text-secondary py-4">No applications in this period.</td></tr>
            }
          </tbody>
        </table>
      </div>
    </section>`,
})
export class AdvisorComponent {
  private readonly api = inject(ApiService);
  readonly requests = signal<CreditRequest[]>([]);
  readonly dashboard = signal<CreditDashboard | null>(null);
  readonly selectedReference = signal("");
  readonly error = signal("");
  readonly busy = signal(false);
  from = "";
  to = "";
  reason = "";

  constructor() {
    this.load();
  }

  load(): void {
    if (this.from && this.to && this.from > this.to) {
      this.error.set("The start date must be on or before the end date.");
      return;
    }
    this.busy.set(true);
    this.api.creditRequests(this.from, this.to).pipe(
      switchMap((rows) =>
        this.api.creditDashboard(this.from, this.to).pipe(map((dashboard) => ({ rows, dashboard }))),
      ),
    ).subscribe({
      next: ({ rows, dashboard }) => {
        this.requests.set(rows);
        this.dashboard.set(dashboard);
        this.error.set("");
        this.busy.set(false);
      },
      error: () => {
        this.error.set("Could not load credit applications and dashboard.");
        this.busy.set(false);
      },
    });
  }

  select(reference: string): void {
    this.selectedReference.set(reference);
    this.reason = "";
  }

  decide(decision: "ACCEPTED" | "REJECTED"): void {
    const reference = this.selectedReference();
    if (!reference || !this.reason.trim() || this.busy()) return;
    this.busy.set(true);
    this.api.decideCredit(reference, decision, this.reason.trim()).subscribe({
      next: () => {
        this.selectedReference.set("");
        this.reason = "";
        this.load();
      },
      error: () => {
        this.error.set("Could not save the decision. Refresh to check whether it was already processed.");
        this.busy.set(false);
      },
    });
  }

  averageDelay(): string {
    const seconds = this.dashboard()?.averageDecisionDelaySeconds;
    if (seconds == null) return "—";
    if (seconds < 60) return `${seconds} s`;
    if (seconds < 3600) return `${Math.floor(seconds / 60)} min ${seconds % 60} s`;
    return `${Math.floor(seconds / 3600)} h ${Math.floor((seconds % 3600) / 60)} min`;
  }

  statusText(status: CreditRequest["status"]): string {
    return { PENDING: "Pending", ACCEPTED: "Accepted", REJECTED: "Rejected" }[status];
  }
}
