import { Injectable, inject } from "@angular/core";
import { HttpClient } from "@angular/common/http";
import { Observable } from "rxjs";
export interface Customer {
  id: number;
  name: string;
  email: string;
}
export interface BankAccount {
  id: string;
  createdAt: string;
  balance: number;
  type: string;
  customerId: number;
  customer?: Customer;
}
export interface CreditRequest {
  reference: string;
  customerSubject: string;
  amount: number;
  durationMonths: number;
  channel: "ANGULAR" | "TELEGRAM";
  status: "PENDING" | "ACCEPTED" | "REJECTED";
  submittedAt: string;
  decidedAt: string | null;
  decisionReason: string | null;
}

export interface CreditDashboard {
  pending: number;
  accepted: number;
  rejected: number;
  averageDecisionDelaySeconds: number | null;
}
export interface CreditNotification {
  eventId: string;
  reference: string;
  customerSubject: string;
  status: "ACCEPTED" | "REJECTED";
  decisionReason: string;
  decidedAt: string;
  createdAt: string;
}
export interface TelegramLinkCode {
  code: string;
  expiresAt: string;
  alreadyLinked: boolean;
}
@Injectable({ providedIn: "root" })
export class ApiService {
  private readonly http = inject(HttpClient);
  private readonly base = "http://localhost:9999";
  customers(): Observable<Customer[]> {
    return this.http.get<Customer[]>(`${this.base}/customers`);
  }
  createCustomer(data: Pick<Customer, "name" | "email">): Observable<Customer> {
    return this.http.post<Customer>(`${this.base}/customers`, data);
  }
  accounts(): Observable<BankAccount[]> {
    return this.http.get<BankAccount[]>(`${this.base}/accounts`);
  }
  createAccount(
    data: Pick<BankAccount, "balance" | "type" | "customerId">,
  ): Observable<BankAccount> {
    return this.http.post<BankAccount>(`${this.base}/accounts`, data);
  }
  chat(query: string): Observable<string> {
    return this.http.post(`${this.base}/chat`, query, { responseType: "text" });
  }
  submitCredit(amount: number, durationMonths: number): Observable<CreditRequest> {
    return this.http.post<CreditRequest>(`${this.base}/credit-requests`, {
      amount,
      durationMonths,
    });
  }
  myCreditRequests(): Observable<CreditRequest[]> {
    return this.http.get<CreditRequest[]>(`${this.base}/credit-requests/mine`);
  }
  telegramLinkStatus(): Observable<{ linked: boolean }> {
    return this.http.get<{ linked: boolean }>(`${this.base}/telegram-link`);
  }
  issueTelegramLink(): Observable<TelegramLinkCode> {
    return this.http.post<TelegramLinkCode>(`${this.base}/telegram-link`, {});
  }
  creditRequests(from = "", to = ""): Observable<CreditRequest[]> {
    const params: Record<string, string> = {};
    if (from) params["from"] = from;
    if (to) params["to"] = to;
    return this.http.get<CreditRequest[]>(`${this.base}/credit-requests`, { params });
  }
  creditDashboard(from = "", to = ""): Observable<CreditDashboard> {
    const params: Record<string, string> = {};
    if (from) params["from"] = from;
    if (to) params["to"] = to;
    return this.http.get<CreditDashboard>(`${this.base}/credit-requests/dashboard`, { params });
  }
  decideCredit(
    reference: string,
    decision: "ACCEPTED" | "REJECTED",
    reason: string,
  ): Observable<CreditRequest> {
    return this.http.post<CreditRequest>(
      `${this.base}/credit-requests/${encodeURIComponent(reference)}/decision`,
      { decision, reason },
    );
  }
  myNotifications(): Observable<CreditNotification[]> {
    return this.http.get<CreditNotification[]>(`${this.base}/notifications/mine`);
  }
}
