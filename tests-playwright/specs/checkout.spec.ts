import { cards, expect, test } from '../support/shop.js';

test('a customer can buy a plan', { tag: ['@smoke', '@browsers'] }, async ({ page, customer }) => {
  await page.goto('/');
  await page.getByRole('button', { name: 'Add Starter 10 GB to cart' }).click();
  await page.getByRole('link', { name: 'Cart (1)' }).click();
  await page.getByRole('combobox', { name: 'Quantity of Starter 10 GB' }).selectOption('2');
  await expect(page.getByTestId('cart-subtotal')).toHaveText('€20.00');
  await page.getByRole('button', { name: 'Place order' }).click();

  await expect(page.getByTestId('order-status')).toHaveText('Pending payment');
  await expect(page.getByTestId('order-total')).toHaveText('€24.99');
  await page.getByRole('textbox', { name: 'Card number' }).fill(cards.approved);
  await page.getByRole('button', { name: 'Pay €24.99' }).click();
  await expect(page.getByTestId('order-status')).toHaveText('Paid');

  const id = Number(page.url().split('/').pop());
  expect((await customer.order(id)).status).toBe('PAID');
});

test('the catalogue can be searched and filtered', { tag: '@browsers' }, async ({ page }) => {
  await page.goto('/');
  await page.getByRole('searchbox', { name: 'Search' }).fill('usb');
  await expect(page.getByRole('article')).toHaveCount(2);
  await page.getByRole('combobox', { name: 'Category' }).selectOption('Plans');
  await expect(page.getByText('No products match.')).toBeVisible();
});

test('no page scrolls sideways', async ({ page, customer }) => {
  const { id } = await customer.placeOrder();
  for (const route of ['', 'cart', 'orders', `orders/${id}`]) {
    await page.goto(`/#/${route}`);
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
    const overflow = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth);
    expect(overflow, `#/${route}`).toBeLessThanOrEqual(0);
  }
});
