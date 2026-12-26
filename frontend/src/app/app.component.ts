import { Component, inject } from "@angular/core";
import { RouterLink, RouterLinkActive, RouterOutlet } from "@angular/router";
import { AuthService } from "./core/auth.service";
@Component({
  selector: "app-root",
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: ` <nav class="navbar navbar-expand navbar-dark bg-primary">
      <div class="container">
        <a class="navbar-brand fw-bold" routerLink="/"
          ><i class="bi bi-bank me-2"></i>eBank</a
        >
        <div class="navbar-nav ms-auto align-items-center">
          @if (auth.hasRole("CLIENT")) {
            <a class="nav-link" routerLink="/credit" routerLinkActive="active">My credit</a>
            <a class="nav-link" routerLink="/notifications" routerLinkActive="active">Notifications</a>
          }
          @if (auth.hasRole("CONSEILLER")) {
            <a class="nav-link" routerLink="/advisor" routerLinkActive="active">Dashboard</a>
            <a class="nav-link" routerLink="/customers" routerLinkActive="active">Customers</a>
            <a class="nav-link" routerLink="/accounts" routerLinkActive="active">Accounts</a>
            <a class="nav-link" routerLink="/chat" routerLinkActive="active">AI Assistant</a>
          }
          @if (auth.authenticated()) {
            <span class="navbar-text ms-3">{{ auth.username() }}</span>
            <button type="button" class="btn btn-sm btn-outline-light ms-3" (click)="auth.logout()">Sign out</button>
          }
        </div>
      </div>
    </nav>
    <main class="container py-4 app-shell">
      @if (auth.error()) {
        <div class="alert alert-danger">{{ auth.error() }}</div>
      }
      @if (auth.authenticated()) {
        <router-outlet />
      } @else {
        <div class="card card-body mx-auto mt-5 text-center login-card">
          <h1 class="h4">Sign in to eBank</h1>
          <p class="text-secondary">Use your client or counselor account.</p>
          <button class="btn btn-primary" (click)="auth.login()" [disabled]="!!auth.error()">
            Sign in with Keycloak
          </button>
        </div>
      }
    </main>`,
})
export class AppComponent {
  readonly auth = inject(AuthService);
}
