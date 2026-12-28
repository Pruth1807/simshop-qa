import AxeBuilder from '@axe-core/playwright';
import type { Page } from '@playwright/test';
import { cards, expect, newCustomer, signInAsAdmin, startSignedIn, test } from '../support/shop.js';

async function expectNoViolations(page: Page) {
  const { violations } = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21aa', 'wcag22aa']).analyze();
  expect(violations.map(v => `${v.id}: ${v.nodes.map(n => n.target).join(', ')}`)).toEqual([]);
}

test('shop, cart and order pages meet WCAG AA rules', async ({ page, customer }) => {
  await page.goto('/');
  await page.getByRole('button', { name: 'Add Starter 10 GB to cart' }).click();
  await expectNoViolations(page);
  await page.goto('/#/cart');
  await expect(page.getByTestId('cart-subtotal')).toBeVisible();
  await expectNoViolations(page);

  const { id } = await customer.placeOrder();
  await page.goto(`/#/orders/${id}`);
  await page.getByRole('textbox', { name: 'Card number' }).fill(cards.declined);
  await page.getByRole('button', { name: /^Pay/ }).click();
  await expect(page.getByRole('alert')).toContainText('declined');
  await expectNoViolations(page);
});

test('sign-in page meets WCAG AA rules', async ({ page }) => {
  await page.goto('/#/login');
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  await expectNoViolations(page);
});

test('admin page meets WCAG AA rules', async ({ page, request }) => {
  const customer = await newCustomer(request);
  await customer.pay((await customer.placeOrder()).id); // a paid order shows the Ship and Refund buttons
  await startSignedIn(page, await signInAsAdmin(request));
  await page.goto('/#/admin');
  await expect(page.getByRole('heading', { name: 'Stock' })).toBeVisible();
  await expectNoViolations(page);
});

test('the keyboard alone can add to the cart and reach it', { tag: '@browsers' }, async ({ page }) => {
  await page.goto('/');
  await page.getByRole('button', { name: 'Add Starter 10 GB to cart' }).focus();
  await page.keyboard.press('Enter');
  await expect(page.getByRole('status')).toHaveText('Starter 10 GB added to cart');
  await page.getByRole('link', { name: 'Cart (1)' }).focus();
  await page.keyboard.press('Enter');
  await expect(page.getByRole('heading', { name: 'Your cart' })).toBeVisible();
  await expect(page.getByRole('main')).toBeFocused();
});
