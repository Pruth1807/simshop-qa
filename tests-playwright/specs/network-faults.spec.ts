import { cards, expect, test } from '../support/shop.js';

test('paying again after a lost reply charges once', async ({ page, customer }) => {
  const { id } = await customer.placeOrder();
  const keys: (string | undefined)[] = [];
  await page.route('**/payments', async route => {
    keys.push(route.request().headers()['idempotency-key']);
    if (keys.length === 1) {
      await route.fetch(); // the server takes the payment
      await route.abort(); // but the customer never hears back
    } else {
      await route.continue();
    }
  });

  await page.goto(`/#/orders/${id}`);
  await page.getByRole('textbox', { name: 'Card number' }).fill(cards.approved);
  const pay = page.getByRole('button', { name: /^Pay/ });
  await pay.click();
  await expect(page.getByTestId('error')).not.toBeEmpty();
  await pay.click();

  await expect(page.getByTestId('order-status')).toHaveText('Paid');
  expect(keys).toHaveLength(2);
  expect(keys[1]).toBe(keys[0]);
  expect((await customer.order(id)).payments).toHaveLength(1);
});

test('a double click on Pay sends one request', async ({ page, customer }) => {
  const { id } = await customer.placeOrder();
  let requests = 0;
  await page.route('**/payments', async route => {
    requests++;
    await route.continue();
  });
  await page.goto(`/#/orders/${id}`);
  await page.getByRole('textbox', { name: 'Card number' }).fill(cards.approved);
  await page.getByRole('button', { name: /^Pay/ }).dblclick();
  await expect(page.getByTestId('order-status')).toHaveText('Paid');
  expect(requests).toBe(1);
});

test('a slow old search never replaces a newer one', async ({ page }) => {
  let releaseOld = () => {};
  const oldMayFinish = new Promise<void>(resolve => { releaseOld = resolve; });
  await page.route('**/api/products?search=case', async route => {
    await oldMayFinish;
    await route.continue();
  });
  await page.goto('/');
  const search = page.getByRole('searchbox', { name: 'Search' });
  await search.fill('case');
  await search.fill('charger');
  await expect(page.getByRole('article')).toHaveCount(1);

  const oldReply = page.waitForResponse('**/api/products?search=case');
  releaseOld();
  await (await oldReply).finished();
  // Two frames give the page time to draw the old reply, if it were going to.
  await page.evaluate(() => new Promise(r => requestAnimationFrame(() => requestAnimationFrame(r))));
  await expect(page.getByRole('heading', { name: 'USB-C fast charger' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Clear phone case' })).toHaveCount(0);
});

test('a server fault shows a message, not a blank page', async ({ page }) => {
  await page.route('**/api/products?**', route => route.fulfill({ status: 500, body: 'oops' }));
  await page.goto('/');
  await expect(page.getByRole('alert')).toHaveText('Something went wrong. Please try again.');
});

test('a rejected session sends the customer to sign in', async ({ page, customer }) => {
  const { id } = await customer.placeOrder();
  await page.goto('/');
  await page.route('**/api/orders/*', route => route.fulfill({ status: 401 }));
  await page.goto(`/#/orders/${id}`);
  await expect(page.getByRole('heading', { name: 'Sign in or create an account' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Sign out' })).toHaveCount(0);
});

test('product text is never run as HTML', async ({ page }) => {
  const name = '<img src=x onerror="window.hacked = true">';
  await page.route('**/api/products?**', route => route.fulfill({
    json: [{ id: 1, sku: 'X', name, description: name, category: 'PLAN', priceCents: 100, stock: 1 }],
  }));
  await page.goto('/');
  await expect(page.getByRole('heading', { name })).toBeVisible();
  await expect(page.locator('main img')).toHaveCount(0);
  expect(await page.evaluate(() => 'hacked' in window)).toBe(false);
});
