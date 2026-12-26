import { Injectable, signal } from "@angular/core";
import Keycloak from "keycloak-js";

@Injectable({ providedIn: "root" })
export class AuthService {
  private readonly keycloak = new Keycloak({
    url: "http://localhost:8080",
    realm: "ebank",
    clientId: "ebank-web",
  });

  readonly ready = signal(false);
  readonly authenticated = signal(false);
  readonly username = signal("");
  readonly error = signal("");

  constructor() {
    this.keycloak.onAuthLogout = () => this.setSignedOut();
    this.keycloak.onAuthRefreshError = () => this.setSignedOut();
  }

  async initialize(): Promise<void> {
    try {
      const authenticated = await this.keycloak.init({
        onLoad: "check-sso",
        pkceMethod: "S256",
        checkLoginIframe: false,
      });
      this.authenticated.set(authenticated);
      this.username.set(
        authenticated
          ? String(this.keycloak.tokenParsed?.["preferred_username"] ?? "")
          : "",
      );
      this.error.set("");
    } catch {
      this.error.set("Keycloak is unavailable. Start the local services and reload.");
      this.setSignedOut();
    } finally {
      this.ready.set(true);
    }
  }

  hasRole(role: "CLIENT" | "CONSEILLER"): boolean {
    return this.authenticated() && this.keycloak.hasRealmRole(role);
  }

  async login(): Promise<void> {
    await this.keycloak.login({ redirectUri: window.location.origin + "/" });
  }

  async logout(): Promise<void> {
    await this.keycloak.logout({ redirectUri: window.location.origin + "/" });
  }

  async accessToken(): Promise<string> {
    if (!this.authenticated()) {
      throw new Error("Login required");
    }
    try {
      await this.keycloak.updateToken(30);
    } catch {
      this.setSignedOut();
      throw new Error("Your session expired. Sign in again.");
    }
    if (!this.keycloak.token) {
      throw new Error("No access token available");
    }
    return this.keycloak.token;
  }

  private setSignedOut(): void {
    this.authenticated.set(false);
    this.username.set("");
  }
}
