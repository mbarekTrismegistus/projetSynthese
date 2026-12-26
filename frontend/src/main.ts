import { bootstrapApplication } from "@angular/platform-browser";
import { inject, provideAppInitializer } from "@angular/core";
import { provideHttpClient, withInterceptors } from "@angular/common/http";
import { provideRouter } from "@angular/router";
import { AppComponent } from "./app/app.component";
import { routes } from "./app/app.routes";
import { AuthService } from "./app/core/auth.service";
import { authInterceptor } from "./app/core/auth.interceptor";
bootstrapApplication(AppComponent, {
  providers: [
    provideHttpClient(withInterceptors([authInterceptor])),
    provideRouter(routes),
    provideAppInitializer(() => inject(AuthService).initialize()),
  ],
}).catch(console.error);
