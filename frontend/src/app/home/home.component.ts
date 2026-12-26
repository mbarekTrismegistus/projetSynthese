import { Component, inject } from "@angular/core";
import { RouterLink } from "@angular/router";
import { AuthService } from "../core/auth.service";

@Component({
  standalone: true,
  imports: [RouterLink],
  template: `<h1 class="h3 mb-3">Welcome to eBank</h1>
    @if (auth.hasRole("CLIENT")) {
      <p>Use your client space to submit a credit application and follow its decision.</p>
      <a class="btn btn-primary" routerLink="/credit">My credit applications</a>
    }
    @if (auth.hasRole("CONSEILLER")) {
      <p>Review credit applications and manage banking records.</p>
      <a class="btn btn-primary" routerLink="/advisor">Counselor dashboard</a>
    }
    @if (!auth.hasRole("CLIENT") && !auth.hasRole("CONSEILLER")) {
      <p class="text-secondary">Your account has no eBank role. Ask an administrator for access.</p>
    }`,
})
export class HomeComponent {
  readonly auth = inject(AuthService);
}
