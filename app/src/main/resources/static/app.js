const main = document.getElementById('main');
const nav = document.getElementById('nav');
const notice = document.getElementById('notice');

const euro = cents => new Intl.NumberFormat('en-IE', { style: 'currency', currency: 'EUR' }).format(cents / 100);
const label = status => status.replace('_', ' ').toLowerCase().replace(/^./, c => c.toUpperCase());

/** Builds an element. Text is always set as text, never as HTML. */
function el(tag, props = {}, ...children) {
  const node = document.createElement(tag);
  for (const [key, value] of Object.entries(props)) {
    if (key.startsWith('on')) node.addEventListener(key.slice(2), value);
    else if (key === 'testid') node.dataset.testid = value;
    else if (key in node && key !== 'list') node[key] = value;
    else node.setAttribute(key, value);
  }
  node.append(...children.flat().filter(c => c !== null && c !== undefined));
  return node;
}

const store = {
  read: (key, fallback) => JSON.parse(localStorage.getItem(key)) ?? fallback,
  write: (key, value) => localStorage.setItem(key, JSON.stringify(value)),
};
const session = () => {
  const s = store.read('session', null);
  return s && new Date(s.expiresAt) > new Date() ? s : null;
};
const cart = () => store.read('cart', {});
const cartCount = () => Object.values(cart()).reduce((a, b) => a + b, 0);

let noticeTimer;
function say(message) {
  notice.textContent = message;
  clearTimeout(noticeTimer);
  noticeTimer = setTimeout(() => { notice.textContent = ''; }, 5000);
}

async function api(path, { method = 'GET', body, headers = {} } = {}) {
  const s = session();
  const response = await fetch(`/api${path}`, {
    method,
    headers: {
      ...(body && { 'Content-Type': 'application/json' }),
      ...(s && { Authorization: `Bearer ${s.token}` }),
      ...headers,
    },
    body: body && JSON.stringify(body),
  });
  const data = await response.json().catch(() => null);
  if (!response.ok) {
    if (response.status === 401 && s) signOut();
    const fields = Object.entries(data?.fields ?? {}).map(([f, m]) => `${f} ${m}`).join(', ');
    throw Object.assign(new Error(fields || data?.detail || 'Something went wrong. Please try again.'),
      { code: data?.code });
  }
  return data;
}

function signOut() {
  localStorage.removeItem('session');
  localStorage.removeItem('cart');
  location.hash = '#/login';
  drawNav();
}

function drawNav() {
  const s = session();
  nav.replaceChildren(
    el('a', { href: '#/' }, 'Shop'),
    el('a', { href: '#/cart', testid: 'nav-cart' }, `Cart (${cartCount()})`),
    ...(s ? [
      el('a', { href: '#/orders' }, 'My orders'),
      ...(s.role === 'ADMIN' ? [el('a', { href: '#/admin' }, 'Admin')] : []),
      el('button', { className: 'quiet', type: 'button', onclick: signOut }, 'Sign out'),
    ] : [el('a', { href: '#/login' }, 'Sign in')]));
}

/** Runs a form or button action once at a time and shows any error next to it. */
async function run(button, error, action) {
  button.disabled = true;
  error.textContent = '';
  try {
    await action();
  } catch (e) {
    error.textContent = e.message;
  } finally {
    button.disabled = false;
  }
}

const errorLine = () => el('p', { className: 'error', role: 'alert', testid: 'error' });

async function shopPage() {
  const search = el('input', { type: 'search', name: 'search' });
  const category = el('select', { name: 'category' },
    el('option', { value: '' }, 'All'), el('option', { value: 'PLAN' }, 'Plans'),
    el('option', { value: 'ACCESSORY' }, 'Accessories'));
  const grid = el('div', { className: 'grid', testid: 'products' });
  let latest = 0;
  const load = async () => {
    const mine = ++latest;
    const query = new URLSearchParams({ search: search.value });
    if (category.value) query.set('category', category.value);
    const products = await api(`/products?${query}`);
    if (mine !== latest) return; // a newer search has already started
    grid.replaceChildren(...(products.length ? products.map(productCard) : [el('p', {}, 'No products match.')]));
  };
  search.addEventListener('input', load);
  category.addEventListener('change', load);
  await load();
  return [el('h1', {}, 'Plans and accessories'),
    el('div', { className: 'filters' }, el('label', {}, 'Search', search), el('label', {}, 'Category', category)),
    grid];
}

function productCard(p) {
  return el('article', { className: 'card', testid: `product-${p.sku}` },
    el('h2', {}, p.name), el('p', { className: 'muted' }, p.description),
    el('p', { className: 'price' }, euro(p.priceCents)),
    el('button', {
      type: 'button', disabled: p.stock === 0, 'aria-label': `Add ${p.name} to cart`,
      onclick: () => {
        const c = cart();
        const wanted = (c[p.id] ?? 0) + 1;
        if (wanted > Math.min(5, p.stock)) return say(`You can order at most ${Math.min(5, p.stock)} of these`);
        store.write('cart', { ...c, [p.id]: wanted });
        drawNav();
        say(`${p.name} added to cart`);
      },
    }, p.stock === 0 ? 'Out of stock' : 'Add to cart'));
}

async function cartPage() {
  const c = cart();
  const products = (await api('/products')).filter(p => c[p.id]);
  if (!products.length) return [el('h1', {}, 'Your cart'), el('p', {}, 'Your cart is empty.')];
  const change = (id, quantity) => {
    const next = cart();
    if (quantity) next[id] = quantity; else delete next[id];
    store.write('cart', next);
    route();
  };
  const subtotal = products.reduce((sum, p) => sum + p.priceCents * c[p.id], 0);
  const error = errorLine();
  const place = el('button', {
    type: 'button', onclick: () => {
      if (!session()) { location.hash = '#/login'; return; }
      run(place, error, async () => {
        const items = products.map(p => ({ productId: p.id, quantity: c[p.id] }));
        const order = await api('/orders', { method: 'POST', body: { items } });
        store.write('cart', {});
        location.hash = `#/orders/${order.id}`;
      });
    },
  }, session() ? 'Place order' : 'Sign in to order');
  return [el('h1', {}, 'Your cart'),
    el('div', { className: 'card' },
      el('div', { className: 'scroll' }, el('table', {},
        el('thead', {}, el('tr', {}, ...['Product', 'Price', 'Quantity', ''].map(h => el('th', {}, h)))),
        el('tbody', {}, products.map(p => el('tr', { testid: `cart-${p.sku}` },
          el('td', {}, p.name), el('td', {}, euro(p.priceCents)),
          el('td', {}, el('select', {
            'aria-label': `Quantity of ${p.name}`, onchange: e => change(p.id, Number(e.target.value)),
          }, [1, 2, 3, 4, 5].map(n => el('option', { value: n, selected: n === c[p.id] }, String(n))))),
          el('td', {}, el('button', {
            className: 'quiet', type: 'button', 'aria-label': `Remove ${p.name}`, onclick: () => change(p.id, 0),
          }, 'Remove'))))))),
      el('p', {}, 'Subtotal: ', el('strong', { testid: 'cart-subtotal' }, euro(subtotal))),
      el('p', { className: 'muted' }, 'Delivery is €4.99, or free from €50.'),
      error, place)];
}

function loginPage() {
  const email = el('input', { type: 'email', name: 'email', autocomplete: 'username', required: true });
  const password = el('input', { type: 'password', name: 'password', autocomplete: 'current-password', required: true });
  const error = errorLine();
  const enter = path => button => run(button, error, async () => {
    if (!form.reportValidity()) return;
    store.write('session', await api(path, { method: 'POST', body: { email: email.value, password: password.value } }));
    drawNav();
    location.hash = cartCount() ? '#/cart' : '#/';
  });
  const form = el('form', {
    className: 'card narrow', onsubmit: e => { e.preventDefault(); enter('/auth/login')(signIn); },
  });
  const signIn = el('button', { type: 'submit' }, 'Sign in');
  const register = el('button', {
    type: 'button', className: 'quiet', onclick: () => enter('/auth/register')(register),
  }, 'Create account');
  form.append(el('label', {}, 'Email', email), el('label', {}, 'Password', password),
    el('p', { className: 'muted' }, 'New accounts need a password of 8 to 64 characters.'),
    error, el('div', { className: 'actions' }, signIn, register));
  return [el('h1', {}, 'Sign in or create an account'), form];
}

async function ordersPage() {
  const orders = await api('/orders');
  return [el('h1', {}, 'My orders'), orders.length ? orderTable(orders,
    o => el('a', { href: `#/orders/${o.id}`, 'aria-label': `View order ${o.id}` }, 'View'))
    : el('p', {}, 'You have no orders yet.')];
}

function orderTable(orders, action) {
  return el('div', { className: 'card scroll' }, el('table', {},
    el('thead', {}, el('tr', {}, ...['Order', 'Placed', 'Status', 'Total', ''].map(h => el('th', {}, h)))),
    el('tbody', {}, orders.map(o => el('tr', { testid: `order-${o.id}` },
      el('td', {}, `#${o.id}`), el('td', {}, new Date(o.createdAt).toLocaleString('en-IE')),
      el('td', { testid: 'order-status' }, label(o.status)), el('td', {}, euro(o.totalCents)),
      el('td', {}, action(o)))))));
}

const DECLINES = { CARD_DECLINED: 'Your card was declined.', INSUFFICIENT_FUNDS: 'Your card has insufficient funds.' };

async function orderPage(id) {
  const o = await api(`/orders/${id}`);
  const page = [el('h1', {}, `Order #${o.id}`),
    el('div', { className: 'card' },
      el('p', {}, 'Status: ', el('strong', { testid: 'order-status' }, label(o.status))),
      el('ul', {}, o.items.map(i => el('li', {}, `${i.quantity} × ${i.productName}, ${euro(i.unitPriceCents)} each`))),
      el('p', { className: 'muted' }, `Subtotal ${euro(o.subtotalCents)}, delivery ${euro(o.deliveryCents)}`),
      el('p', { className: 'price' }, 'Total: ', el('span', { testid: 'order-total' }, euro(o.totalCents))))];
  if (o.status === 'PENDING_PAYMENT') page.push(paymentForm(o));
  return page;
}

function paymentForm(order) {
  const card = el('input', { name: 'cardNumber', inputMode: 'numeric', autocomplete: 'off', required: true });
  const error = errorLine();
  const pay = el('button', { type: 'submit' }, `Pay ${euro(order.totalCents)}`);
  const cancel = el('button', {
    type: 'button', className: 'quiet', onclick: () => run(cancel, error, async () => {
      await api(`/orders/${order.id}/cancel`, { method: 'POST' });
      say('Order cancelled');
      await route();
    }),
  }, 'Cancel order');
  // The key survives a network failure, so pressing Pay again cannot charge twice.
  let key = crypto.randomUUID();
  let keyCard = null;
  return el('form', {
    className: 'card narrow', onsubmit: e => {
      e.preventDefault();
      run(pay, error, async () => {
        const cardNumber = card.value.replace(/\s/g, '');
        if (keyCard !== null && keyCard !== cardNumber) key = crypto.randomUUID();
        keyCard = cardNumber;
        const payment = await api(`/orders/${order.id}/payments`,
          { method: 'POST', body: { cardNumber }, headers: { 'Idempotency-Key': key } });
        if (payment.status === 'DECLINED') {
          key = crypto.randomUUID();
          throw new Error(`${DECLINES[payment.declineReason]} Try another card.`);
        }
        say('Payment approved');
        await route();
      });
    },
  },
  el('h2', {}, 'Payment'), el('label', {}, 'Card number', card),
  el('p', { className: 'muted' }, 'Test cards: 4242 4242 4242 4242 is approved, 4000 0000 0000 0002 is declined, 4000 0000 0000 9995 has insufficient funds.'),
  error, el('div', { className: 'actions' }, pay, cancel));
}

async function adminPage() {
  const [orders, products] = await Promise.all([api('/admin/orders'), api('/products')]);
  const error = errorLine();
  const act = (o, verb, text) => {
    const button = el('button', {
      type: 'button', className: 'quiet', 'aria-label': `${text} order ${o.id}`,
      onclick: () => run(button, error, async () => {
        await api(`/admin/orders/${o.id}/${verb}`, { method: 'POST' });
        await route();
      }),
    }, text);
    return button;
  };
  return [el('h1', {}, 'Admin'), error, el('h2', {}, 'Latest orders'),
    orderTable(orders, o => o.status === 'PAID'
      ? el('div', { className: 'actions' }, act(o, 'ship', 'Ship'), act(o, 'refund', 'Refund')) : ''),
    el('h2', {}, 'Stock'),
    el('div', { className: 'card scroll' }, el('table', {}, el('tbody', {}, products.map(p => {
      const input = el('input', { type: 'number', min: 0, max: 10000, value: p.stock, 'aria-label': `Stock of ${p.name}` });
      const save = el('button', {
        type: 'button', className: 'quiet', 'aria-label': `Save stock of ${p.name}`,
        onclick: () => run(save, error, async () => {
          await api(`/admin/products/${p.id}/stock`, { method: 'PUT', body: { stock: input.valueAsNumber } });
          say(`Stock of ${p.name} saved`);
        }),
      }, 'Save');
      return el('tr', { testid: `stock-${p.sku}` }, el('td', {}, p.name), el('td', {}, input), el('td', {}, save));
    }))))];
}

let current = 0;
async function route() {
  const mine = ++current;
  const [page, id] = location.hash.replace(/^#\/?/, '').split('/');
  if (['orders', 'admin'].includes(page) && !session()) { location.hash = '#/login'; return; }
  let content;
  try {
    if (page === '') content = await shopPage();
    else if (page === 'cart') content = await cartPage();
    else if (page === 'login') content = loginPage();
    else if (page === 'orders') content = id ? await orderPage(encodeURIComponent(id)) : await ordersPage();
    else if (page === 'admin') content = await adminPage();
    else content = [el('h1', {}, 'Page not found')];
  } catch (e) {
    content = [el('h1', {}, 'Sorry'), el('p', { className: 'error', role: 'alert', testid: 'error' }, e.message)];
  }
  if (mine !== current) return; // the visitor has already moved on
  main.replaceChildren(...content);
  drawNav();
}

window.addEventListener('hashchange', async () => { await route(); main.focus(); });
drawNav();
route();
