import { Routes } from '@angular/router';
import { CustomersComponent } from './customers/customers.component';
import { AccountsComponent } from './accounts/accounts.component';
import { ChatComponent } from './chat/chat.component';
import { HomeComponent } from './home/home.component';
import { roleGuard } from './core/role.guard';
import { CreditComponent } from './credit/credit.component';
import { AdvisorComponent } from './advisor/advisor.component';
import { NotificationsComponent } from './notifications/notifications.component';
export const routes: Routes = [
  { path: '', component: HomeComponent },
  { path: 'credit', component: CreditComponent, canActivate: [roleGuard], data: { role: 'CLIENT' } },
  { path: 'advisor', component: AdvisorComponent, canActivate: [roleGuard], data: { role: 'CONSEILLER' } },
  { path: 'notifications', component: NotificationsComponent, canActivate: [roleGuard], data: { role: 'CLIENT' } },
  { path: 'customers', component: CustomersComponent, canActivate: [roleGuard], data: { role: 'CONSEILLER' } },
  { path: 'accounts', component: AccountsComponent, canActivate: [roleGuard], data: { role: 'CONSEILLER' } },
  { path: 'chat', component: ChatComponent, canActivate: [roleGuard], data: { role: 'CONSEILLER' } },
  { path: '**', redirectTo: '' }
];
