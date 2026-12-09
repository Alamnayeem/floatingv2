import express from 'express';
import Database from 'better-sqlite3';
import multer from 'multer';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '..');
const DATA = process.env.DATA_DIR || path.join(ROOT, 'data');
const MEDIA = path.join(DATA, 'media');
fs.mkdirSync(MEDIA, { recursive: true });

const ADMIN_PASSWORD = process.env.ADMIN_PASSWORD || '';
const PORT = Number(process.env.PORT || 8080);
if (!ADMIN_PASSWORD || ADMIN_PASSWORD.length < 10) {
  console.warn('ADMIN_PASSWORD must be set to at least 10 characters. Admin routes are disabled until it is.');
}
const db = new Database(path.join(DATA, 'app.db'));
db.pragma('journal_mode = WAL');
db.exec(`
CREATE TABLE IF NOT EXISTS users (id TEXT PRIMARY KEY, created_at INTEGER, last_seen INTEGER);
CREATE TABLE IF NOT EXISTS characters (
  id TEXT PRIMARY KEY, name TEXT, description TEXT, premium INTEGER DEFAULT 0,
  price INTEGER DEFAULT 0, price_label TEXT, version INTEGER DEFAULT 1,
  published INTEGER DEFAULT 1, archived INTEGER DEFAULT 0, sort INTEGER DEFAULT 100,
  sha256 TEXT, size_bytes INTEGER DEFAULT 0, pack_file TEXT, preview_file TEXT, updated_at INTEGER
);
CREATE TABLE IF NOT EXISTS orders (
  id TEXT PRIMARY KEY, user_id TEXT, item_id TEXT, item_type TEXT, amount INTEGER,
  trx TEXT, status TEXT DEFAULT 'pending', note TEXT, created_at INTEGER, reviewed_at INTEGER
);
CREATE TABLE IF NOT EXISTS entitlements (user_id TEXT, item_id TEXT, granted_at INTEGER, PRIMARY KEY (user_id, item_id));
CREATE TABLE IF NOT EXISTS settings (key TEXT PRIMARY KEY, value TEXT);
`);

const getSetting = (k, d = '') => {
  const row = db.prepare('SELECT value FROM settings WHERE key = ?').get(k);
  return row ? row.value : d;
};
const setSetting = (k, v) => db.prepare('INSERT INTO settings(key,value) VALUES(?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value').run(k, v);

const sessions = new Map();
const upload = multer({ dest: path.join(DATA, 'incoming'), limits: { fileSize: 40 * 1024 * 1024 } });

const app = express();
app.use(express.json({ limit: '200kb' }));
app.use('/media', express.static(MEDIA, { maxAge: '1h' }));
app.use(express.static(path.join(ROOT, 'admin-dashboard')));

const tokenOf = (req) => (req.headers.authorization || '').replace(/^Bearer /, '');
function requireAdmin(req, res, next) {
  const session = sessions.get(tokenOf(req));
  if (!session || session.expires < Date.now()) return res.status(401).json({ error: 'unauthorised' });
  next();
}

app.post('/api/admin/login', (req, res) => {
  if (!ADMIN_PASSWORD) return res.status(503).json({ error: 'admin disabled: ADMIN_PASSWORD not set' });
  const given = String(req.body.password || '');
  const a = Buffer.from(given), b = Buffer.from(ADMIN_PASSWORD);
  const ok = a.length === b.length && crypto.timingSafeEqual(a, b);
  if (!ok) return res.status(401).json({ error: 'wrong password' });
  const token = crypto.randomBytes(24).toString('hex');
  sessions.set(token, { expires: Date.now() + 12 * 3600 * 1000 });
  res.json({ token });
});

app.get('/api/config', (req, res) => {
  res.json({
    announcement: getSetting('announcement', ''),
    supportNumber: getSetting('supportNumber', ''),
    paymentInstructions: getSetting('paymentInstructions', ''),
    currency: getSetting('currency', 'BDT'),
    whatsappNote: getSetting('whatsappNote', '')
  });
});

app.post('/api/identify', (req, res) => {
  const id = String(req.body.userId || '').slice(0, 40);
  if (!/^FF-[A-Z0-9]{8,}$/.test(id)) return res.status(400).json({ error: 'invalid id' });
  const now = Date.now();
  db.prepare('INSERT INTO users(id,created_at,last_seen) VALUES(?,?,?) ON CONFLICT(id) DO UPDATE SET last_seen=excluded.last_seen')
    .run(id, now, now);
  res.json({ ok: true });
});

app.get('/api/catalog', (req, res) => {
  const rows = db.prepare(`SELECT * FROM characters WHERE published=1 AND archived=0 ORDER BY premium, sort, name`).all();
  res.json({
    characters: rows.map((r) => ({
      id: r.id, name: r.name, description: r.description, premium: !!r.premium,
      priceLabel: r.price_label || (r.premium ? 'Premium' : 'Free'), version: r.version,
      packUrl: `/media/${r.pack_file}`, previewUrl: r.preview_file ? `/media/${r.preview_file}` : '',
      sha256: r.sha256 || '', sizeBytes: r.size_bytes || 0
    }))
  });
});

app.get('/api/entitlements', (req, res) => {
  const userId = String(req.query.userId || '');
  const rows = db.prepare('SELECT item_id FROM entitlements WHERE user_id = ?').all(userId);
  res.json({ entitlements: rows.map((r) => r.item_id) });
});

app.post('/api/orders', (req, res) => {
  const { userId, itemId, itemType, amount, transactionRef } = req.body || {};
  if (!/^FF-[A-Z0-9]{8,}$/.test(String(userId || ''))) return res.status(400).json({ error: 'invalid user id' });
  if (!itemId || !transactionRef || String(transactionRef).length < 4) return res.status(400).json({ error: 'transaction reference required' });
  const pending = db.prepare("SELECT COUNT(*) c FROM orders WHERE user_id=? AND status='pending'").get(userId).c;
  if (pending >= 5) return res.status(429).json({ error: 'too many pending orders' });
  const id = 'ORD-' + crypto.randomBytes(4).toString('hex').toUpperCase();
  db.prepare('INSERT INTO orders(id,user_id,item_id,item_type,amount,trx,status,created_at) VALUES(?,?,?,?,?,?,?,?)')
    .run(id, userId, String(itemId).slice(0, 60), String(itemType || 'character').slice(0, 20), Number(amount) || 0, String(transactionRef).slice(0, 80), 'pending', Date.now());
  res.json({ id, status: 'pending' });
});

app.get('/api/orders', (req, res) => {
  const userId = String(req.query.userId || '');
  const rows = db.prepare('SELECT id,item_id,item_type,amount,status,created_at,reviewed_at FROM orders WHERE user_id=? ORDER BY created_at DESC LIMIT 50').all(userId);
  res.json({ orders: rows });
});

// ---- admin ----
app.get('/api/admin/characters', requireAdmin, (req, res) => {
  res.json({ characters: db.prepare('SELECT * FROM characters ORDER BY sort, name').all() });
});

app.post('/api/admin/characters', requireAdmin, upload.fields([{ name: 'pack', maxCount: 1 }, { name: 'preview', maxCount: 1 }]), (req, res) => {
  const body = req.body;
  const id = String(body.id || '').toLowerCase();
  if (!/^[a-z0-9][a-z0-9_-]{1,40}$/.test(id)) return res.status(400).json({ error: 'id must be lowercase letters, numbers, - or _' });
  const pack = req.files?.pack?.[0];
  if (!pack) return res.status(400).json({ error: 'pack zip required' });
  const sha = crypto.createHash('sha256').update(fs.readFileSync(pack.path)).digest('hex');
  const packName = `${id}-v${Number(body.version) || 1}.zip`;
  fs.copyFileSync(pack.path, path.join(MEDIA, packName));
  fs.unlinkSync(pack.path);
  let previewName = '';
  const preview = req.files?.preview?.[0];
  if (preview) {
    previewName = `${id}-preview.png`;
    fs.copyFileSync(preview.path, path.join(MEDIA, previewName));
    fs.unlinkSync(preview.path);
  }
  db.prepare(`INSERT INTO characters(id,name,description,premium,price,price_label,version,published,archived,sort,sha256,size_bytes,pack_file,preview_file,updated_at)
    VALUES(?,?,?,?,?,?,?,?,0,?,?,?,?,?,?)
    ON CONFLICT(id) DO UPDATE SET name=excluded.name,description=excluded.description,premium=excluded.premium,price=excluded.price,
      price_label=excluded.price_label,version=excluded.version,published=excluded.published,sha256=excluded.sha256,
      size_bytes=excluded.size_bytes,pack_file=excluded.pack_file,preview_file=excluded.preview_file,updated_at=excluded.updated_at`)
    .run(id, String(body.name || id).slice(0, 60), String(body.description || '').slice(0, 300),
      body.premium === 'true' ? 1 : 0, Number(body.price) || 0, String(body.priceLabel || 'Free').slice(0, 24),
      Number(body.version) || 1, body.published === 'false' ? 0 : 1, Number(body.sort) || 100,
      sha, pack.size, packName, previewName, Date.now());
  res.json({ ok: true, id });
});

app.post('/api/admin/characters/:id/state', requireAdmin, (req, res) => {
  const { published, archived } = req.body;
  db.prepare('UPDATE characters SET published=?, archived=?, updated_at=? WHERE id=?')
    .run(published ? 1 : 0, archived ? 1 : 0, Date.now(), req.params.id);
  res.json({ ok: true });
});

app.get('/api/admin/orders', requireAdmin, (req, res) => {
  res.json({ orders: db.prepare('SELECT * FROM orders ORDER BY created_at DESC LIMIT 200').all() });
});

app.post('/api/admin/orders/:id', requireAdmin, (req, res) => {
  const order = db.prepare('SELECT * FROM orders WHERE id=?').get(req.params.id);
  if (!order) return res.status(404).json({ error: 'not found' });
  const status = req.body.status === 'approved' ? 'approved' : 'rejected';
  db.prepare('UPDATE orders SET status=?, reviewed_at=?, note=? WHERE id=?')
    .run(status, Date.now(), String(req.body.note || '').slice(0, 200), req.params.id);
  if (status === 'approved') {
    db.prepare('INSERT OR IGNORE INTO entitlements(user_id,item_id,granted_at) VALUES(?,?,?)')
      .run(order.user_id, order.item_id, Date.now());
    if (order.item_id === 'premium_friend') {
      db.prepare('INSERT OR IGNORE INTO entitlements(user_id,item_id,granted_at) VALUES(?,?,?)')
        .run(order.user_id, 'effects_pack', Date.now());
    }
  }
  res.json({ ok: true, status });
});

app.get('/api/admin/users', requireAdmin, (req, res) => {
  res.json({ users: db.prepare('SELECT * FROM users ORDER BY last_seen DESC LIMIT 200').all() });
});

app.get('/api/admin/stats', requireAdmin, (req, res) => {
  const orders = db.prepare('SELECT status, COUNT(*) c FROM orders GROUP BY status').all();
  const revenue = db.prepare("SELECT COALESCE(SUM(amount),0) s FROM orders WHERE status='approved'").get().s;
  const users = db.prepare('SELECT COUNT(*) c FROM users').get().c;
  const characters = db.prepare('SELECT COUNT(*) c FROM characters WHERE archived=0').get().c;
  res.json({ orders, revenue, users, characters });
});

app.get('/api/admin/settings', requireAdmin, (req, res) => {
  res.json({
    announcement: getSetting('announcement'), supportNumber: getSetting('supportNumber'),
    paymentInstructions: getSetting('paymentInstructions'), currency: getSetting('currency', 'BDT')
  });
});

app.post('/api/admin/settings', requireAdmin, (req, res) => {
  for (const key of ['announcement', 'supportNumber', 'paymentInstructions', 'currency']) {
    if (typeof req.body[key] === 'string') setSetting(key, req.body[key].slice(0, 2000));
  }
  res.json({ ok: true });
});

app.listen(PORT, () => console.log(`Floating Friends backend on http://localhost:${PORT}`));
