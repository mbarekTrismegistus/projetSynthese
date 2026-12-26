import { inject } from "@angular/core";
import { CanActivateFn, Router } from "@angular/router";
import { AuthService } from "./auth.service";

export const roleGuard: CanActivateFn = (route) => {
  const auth = inject(AuthService);
  const role = route.data["role"] as "CLIENT" | "CONSEILLER";
  return auth.hasRole(role) || inject(Router).parseUrl("/");
};
