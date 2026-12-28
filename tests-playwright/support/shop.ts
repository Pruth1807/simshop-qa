import { test as base, expect, type APIRequestContext, type Page } from '@playwright/test';
import { randomUUID } from 'node:crypto';

export const cards = {
  approved: '4242 4242 4242 4242',
  declined: '4000 0000 0000 0002',
};

export type Session = { token: string; email: string; role: string; expiresAt: string };
type Order = { id: number; status: string; payments: { status: string }[] };

export async function signInAsAdmin(request: APIRequestContext): Promise<Session> {
  const response = await request.post('/api/auth/login', {
    data: {
      email: process.env.ADMIN_EMAIL ?? 'admin@simshop.test',
      password: process.env.ADMIN_PASSWORD ?? 'local-admin-password',
    },
  });
  expect(response.status()).toBe(200);
  return response.json();
}

export async function startSignedIn(page: Page, session: Session) {
  await page.addInitScript(s => {
    // Only on the first load, so the app can still sign the user out.
    if (!sessionStorage.getItem('seeded')) {
      localStorage.setItem('session', s);
      sessionStorage.setItem('seeded', 'yes');
    }
  }, JSON.stringify(session));
}

/** A customer with their own API access. */
export class Customer {
  constructor(private readonly request: APIRequestContext, readonly session: Session) {}

  private get headers() {
    return { Authorization: `Bearer ${this.session.token}` };
  }

  async placeOrder(productId = 1, quantity = 1): Promise<Order> {
    const response = await this.request.post('/api/orders', {
      headers: this.headers, data: { items: [{ productId, quantity }] },
    });
    expect(response.status()).toBe(201);
    return response.json();
  }

  async pay(id: number) {
    const response = await this.request.post(`/api/orders/${id}/payments`, {
      headers: { ...this.headers, 'Idempotency-Key': randomUUID() },
      data: { cardNumber: cards.approved.replaceAll(' ', '') },
    });
    expect(response.status()).toBe(200);
  }

  async order(id: number): Promise<Order> {
    return (await this.request.get(`/api/orders/${id}`, { headers: this.headers })).json();
  }
}

export async function newCustomer(request: APIRequestContext): Promise<Customer> {
  const response = await request.post('/api/auth/register', {
    data: { email: `pw-${randomUUID()}@example.test`, password: 'long-enough' },
  });
  expect(response.status()).toBe(201);
  return new Customer(request, await response.json());
}

/** `customer` is a new customer, and the page starts signed in as them. */
export const test = base.extend<{ customer: Customer }>({
  customer: async ({ page, request }, use) => {
    const customer = await newCustomer(request);
    await startSignedIn(page, customer.session);
    await use(customer);
  },
});

export { expect };
