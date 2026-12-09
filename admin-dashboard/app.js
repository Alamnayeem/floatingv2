const API = location.origin;
let token = sessionStorage.getItem('ff_token') || '';

const $ = (sel) => document.querySelector(sel);
const el = (tag, cls, text) => { const n = document.createElement(tag); if (cls) n.className = cls; if (text) n.textContent = text; return n; };

async function call(path, options = {}) {
  const headers = Object.assign({}, options.headers || {});
  if (token) headers.Authorization = `Bearer ${token}`;
  if (options.body && !(options.body instanceof FormData)) {
    headers['Content-Type'] = 'application/json';
    options.body = JSON.stringify(options.body);
  }
  const res = await fetch(API + path, { ...options, headers });
  const text = await res.text();
  const data = text ? JSON.parse(text) : {};
  if (!res.ok) throw new Error(data.error || `Request failed (${res.status})`);
  return data;
}

function showApp(loggedIn) {
  $('#login').classList.toggle('hidden', loggedIn);
  $('#app').classList.toggle('hidden', !loggedIn);
  $('#logout').classList.toggle('hidden', !loggedIn);
}

$('#login-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  $('#login-error').textContent = '';
  try {
    const data = await call('/api/admin/login', { method: 'POST', body: { password: $('#password').value } });
    token = data.token;
    sessionStorage.setItem('ff_token', token);
    showApp(true);
    loadAll();
  } catch (error) {
    $('#login-error').textContent = error.message;
  }
});

$('#logout').addEventListener('click', () => {
  token = '';
  sessionStorage.removeItem('ff_token');
  showApp(false);
});

document.querySelectorAll('.tabs button').forEach((button) => {
  button.addEventListener('click', () => {
    document.querySelectorAll('.tabs button').forEach((b) => b.classList.toggle('active', b === button));
    document.querySelectorAll('.tab').forEach((tab) => tab.classList.add('hidden'));
    $(`#tab-${button.dataset.tab}`).classList.remove('hidden');
  });
});

async function loadAll() {
  await Promise.allSettled([loadStats(), loadCharacters(), loadOrders(), loadUsers(), loadSettings()]);
}

async function loadStats() {
  try {
    const data = await call('/api/admin/stats');
    const box = $('#stats');
    box.innerHTML = '';
    const cards = [
      ['Users', data.users], ['Characters', data.characters],
      ['Approved', data.revenue], ['Orders', (data.orders || []).map((o) => `${o.c}:${o.status}`).join(' · ') || '0']
    ];
    cards.forEach(([label, value]) => {
      const stat = el('div', 'stat');
      stat.append(el('b', null, String(value)), el('span', 'muted', label));
      box.append(stat);
    });
  } catch (error) { console.warn(error); }
}

async function loadCharacters() {
  const list = $('#characters');
  list.innerHTML = '';
  try {
    const { characters } = await call('/api/admin/characters');
    if (!characters.length) { list.append(el('p', 'muted', 'No characters yet. Add your first pack.')); return; }
    characters.forEach((c) => {
      const item = el('div', 'item');
      const left = el('div');
      const title = el('div');
      title.append(el('strong', null, c.name + ' '), el('span', 'pill', c.id));
      left.append(title, el('div', 'muted', `v${c.version} · ${c.premium ? 'premium' : 'free'} · ${c.published ? 'live' : 'draft'}`));
      const actions = el('div');
      const toggle = el('button', 'small ghost', c.published ? 'Unpublish' : 'Publish');
      toggle.onclick = async () => {
        await call(`/api/admin/characters/${c.id}/state`, { method: 'POST', body: { published: !c.published, archived: false } });
        loadCharacters();
      };
      actions.append(toggle);
      item.append(left, actions);
      list.append(item);
    });
  } catch (error) {
    list.append(el('p', 'error', error.message));
  }
}

$('#character-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const form = new FormData(event.target);
  if (!form.get('premium')) form.set('premium', 'false'); else form.set('premium', 'true');
  try {
    await call('/api/admin/characters', { method: 'POST', body: form });
    event.target.reset();
    loadCharacters();
    loadStats();
  } catch (error) {
    alert(error.message);
  }
});

async function loadOrders() {
  const list = $('#orders');
  list.innerHTML = '';
  try {
    const { orders } = await call('/api/admin/orders');
    if (!orders.length) { list.append(el('p', 'muted', 'No orders yet.')); return; }
    orders.forEach((o) => {
      const item = el('div', 'item');
      const left = el('div');
      left.append(
        el('strong', null, `${o.item_id} · ${o.amount}`),
        el('div', 'muted', `${o.user_id} · trx ${o.trx}`),
        el('div', 'muted', new Date(o.created_at).toLocaleString())
      );
      const right = el('div');
      right.append(el('span', `pill ${o.status === 'approved' ? 'ok' : ''}`, o.status));
      if (o.status === 'pending') {
        const approve = el('button', 'small', 'Approve');
        approve.onclick = async () => {
          await call(`/api/admin/orders/${o.id}`, { method: 'POST', body: { status: 'approved' } });
          loadOrders(); loadStats();
        };
        const reject = el('button', 'small danger', 'Reject');
        reject.onclick = async () => {
          await call(`/api/admin/orders/${o.id}`, { method: 'POST', body: { status: 'rejected' } });
          loadOrders(); loadStats();
        };
        right.append(approve, reject);
      }
      item.append(left, right);
      list.append(item);
    });
  } catch (error) { list.append(el('p', 'error', error.message)); }
}

async function loadUsers() {
  const list = $('#users');
  list.innerHTML = '';
  try {
    const { users } = await call('/api/admin/users');
    if (!users.length) { list.append(el('p', 'muted', 'No users yet.')); return; }
    users.forEach((u) => {
      const item = el('div', 'item');
      item.append(el('code', null, u.id), el('span', 'muted', new Date(u.last_seen).toLocaleDateString()));
      list.append(item);
    });
  } catch (error) { list.append(el('p', 'error', error.message)); }
}

async function loadSettings() {
  try {
    const data = await call('/api/admin/settings');
    const form = $('#settings-form');
    for (const key of ['announcement', 'supportNumber', 'paymentInstructions', 'currency']) {
      if (form.elements[key]) form.elements[key].value = data[key] || '';
    }
  } catch (error) { console.warn(error); }
}

$('#settings-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const form = new FormData(event.target);
  const body = Object.fromEntries(form.entries());
  try {
    await call('/api/admin/settings', { method: 'POST', body });
    alert('Saved');
  } catch (error) { alert(error.message); }
});

if (token) { showApp(true); loadAll(); } else { showApp(false); }
