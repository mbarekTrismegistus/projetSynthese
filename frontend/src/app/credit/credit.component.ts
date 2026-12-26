import { CommonModule } from "@angular/common";
import { Component, inject, signal } from "@angular/core";
import { FormsModule } from "@angular/forms";
import { ApiService, CreditRequest, TelegramLinkCode } from "../core/api.service";

@Component({
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `<div class="d-flex justify-content-between align-items-center mb-4">
      <div>
        <h1 class="h3 mb-1">My credit applications</h1>
        <p class="text-secondary mb-0">Submit a request and follow its decision.</p>
      </div>
    </div>

    @if (error()) {
      <div class="alert alert-danger">{{ error() }}</div>
    }
    @if (reference()) {
      <div class="alert alert-success" role="status">
        Application submitted. Your reference is <strong>{{ reference() }}</strong>.
      </div>
    }

    <section class="card card-body mb-4">
      <h2 class="h5 mb-3">New application</h2>
      @if (!review()) {
        <form (ngSubmit)="reviewApplication()">
          <div class="row g-3 align-items-end">
            <div class="col-md-4">
              <label for="credit-amount" class="form-label">Amount</label>
              <input id="credit-amount" class="form-control" type="number" name="amount"
                min="0.01" step="0.01" [(ngModel)]="amount" required />
            </div>
            <div class="col-md-4">
              <label for="credit-duration" class="form-label">Duration (months)</label>
              <input id="credit-duration" class="form-control" type="number" name="duration"
                min="1" max="360" step="1" [(ngModel)]="durationMonths" required />
            </div>
            <div class="col-md-4">
              <button class="btn btn-primary" [disabled]="busy()">Review application</button>
            </div>
          </div>
        </form>
      } @else {
        <p class="mb-3">Confirm your request for <strong>{{ amount | number: "1.2-2" }}</strong>
          over <strong>{{ durationMonths }} months</strong>.</p>
        <div class="d-flex gap-2">
          <button type="button" class="btn btn-success" (click)="confirm()" [disabled]="busy()">
            {{ busy() ? "Submitting…" : "Confirm submission" }}
          </button>
          <button type="button" class="btn btn-outline-secondary" (click)="review.set(false)"
            [disabled]="busy()">Edit</button>
        </div>
      }
    </section>

    <section class="card card-body mb-4">
      <h2 class="h5 mb-2">Telegram credit requests</h2>
      <p class="text-secondary mb-2">Link your Telegram chat to this signed-in account. The code expires after 10 minutes and works once.</p>
      <p class="mb-2">Status: <strong>{{ telegramLinked() ? "Linked" : "Not linked" }}</strong></p>
      <div><button type="button" class="btn btn-outline-primary" (click)="createLinkCode()" [disabled]="linkBusy()">
        {{ linkBusy() ? "Generating…" : telegramLinked() ? "Generate a new link code" : "Link Telegram" }}
      </button></div>
      @if (linkCode(); as link) {
        <div class="alert alert-info mt-3 mb-0" role="status">
          Send <code>/link {{ link.code }}</code> to the Telegram bot before {{ link.expiresAt | date: "short" }}.
          Then send <code>/credit</code> to start a request. Your request is saved only after you reply <code>CONFIRM</code>.
          Use <code>/mine</code> or <code>/status REFERENCE</code> to check its status.
        </div>
      }
    </section>

    <section class="card">
      <div class="card-body border-bottom d-flex justify-content-between align-items-center">
        <h2 class="h5 mb-0">Application history</h2>
        <button type="button" class="btn btn-sm btn-outline-primary" (click)="load()">Refresh</button>
      </div>
      <div class="table-responsive">
        <table class="table table-hover align-middle mb-0">
          <thead><tr><th>Reference</th><th>Amount</th><th>Duration</th><th>Source</th>
            <th>Submitted</th><th>Status</th><th>Decision</th></tr></thead>
          <tbody>
            @for (request of requests(); track request.reference) {
              <tr>
                <td><code>{{ request.reference }}</code></td>
                <td>{{ request.amount | number: "1.2-2" }}</td>
                <td>{{ request.durationMonths }} months</td>
                <td>{{ request.channel === "TELEGRAM" ? "Telegram" : "Web" }}</td>
                <td>{{ request.submittedAt | date: "medium" }}</td>
                <td>{{ statusText(request.status) }}</td>
                <td>{{ request.decisionReason ?? "—" }}</td>
              </tr>
            } @empty {
              <tr><td colspan="7" class="text-center text-secondary py-4">No applications yet.</td></tr>
            }
          </tbody>
        </table>
      </div>
    </section>`,
})
export class CreditComponent {
  private readonly api = inject(ApiService);
  readonly requests = signal<CreditRequest[]>([]);
  readonly review = signal(false);
  readonly busy = signal(false);
  readonly error = signal("");
  readonly reference = signal("");
  readonly telegramLinked = signal(false);
  readonly linkCode = signal<TelegramLinkCode | null>(null);
  readonly linkBusy = signal(false);
  amount = 0;
  durationMonths = 12;

  constructor() {
    this.load();
    this.loadTelegramLink();
  }

  loadTelegramLink(): void {
    this.api.telegramLinkStatus().subscribe({
      next: (result) => this.telegramLinked.set(result.linked),
      error: () => this.error.set("Could not load Telegram link status."),
    });
  }

  createLinkCode(): void {
    this.linkBusy.set(true);
    this.api.issueTelegramLink().subscribe({
      next: (code) => {
        this.linkCode.set(code);
        this.error.set("");
        this.linkBusy.set(false);
      },
      error: () => {
        this.error.set("Could not create a Telegram link code. Try again.");
        this.linkBusy.set(false);
      },
    });
  }

  reviewApplication(): void {
    if (this.amount <= 0 || this.durationMonths < 1 || this.durationMonths > 360) return;
    this.error.set("");
    this.reference.set("");
    this.review.set(true);
  }

  confirm(): void {
    if (this.busy()) return;
    this.busy.set(true);
    this.api.submitCredit(this.amount, this.durationMonths).subscribe({
      next: (request) => {
        this.reference.set(request.reference);
        this.amount = 0;
        this.durationMonths = 12;
        this.review.set(false);
        this.busy.set(false);
        this.load();
      },
      error: () => {
        this.error.set("Could not submit this application. Check the amount and duration, then retry.");
        this.busy.set(false);
      },
    });
  }

  load(): void {
    this.api.myCreditRequests().subscribe({
      next: (rows) => {
        this.requests.set(rows);
        this.error.set("");
      },
      error: () => this.error.set("Could not load your applications."),
    });
  }

  statusText(status: CreditRequest["status"]): string {
    return { PENDING: "Pending", ACCEPTED: "Accepted", REJECTED: "Rejected" }[status];
  }
}
