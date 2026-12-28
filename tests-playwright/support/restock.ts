import { request, type FullConfig } from '@playwright/test';
import { signInAsAdmin } from './shop.js';

/** Gives every product plenty of stock, so earlier runs cannot make this one fail. */
export default async function restock(config: FullConfig) {
  const api = await request.newContext({ baseURL: config.projects[0].use.baseURL });
  const { token } = await signInAsAdmin(api);
  const products: { id: number }[] = await (await api.get('/api/products')).json();
  for (const { id } of products) {
    const response = await api.put(`/api/admin/products/${id}/stock`, {
      headers: { Authorization: `Bearer ${token}` }, data: { stock: 5000 },
    });
    if (!response.ok()) throw new Error(`Could not restock product ${id}: ${response.status()}`);
  }
  await api.dispose();
}
