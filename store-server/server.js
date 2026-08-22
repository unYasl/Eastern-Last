/**
 * Eastern Store Server —— 零依赖 Node.js 商店服务端
 *
 * 用法（Node 18+）：
 *   node server.js                # 默认端口 33555
 *   PORT=8080 node server.js      # 自定义端口
 *   ADMIN_TOKEN=你的密码 node server.js
 *
 * 目录结构（自动创建）：
 *   store.json   —— 条目数据库
 *   files/       —— .ebp 模块包（Eastern Bundle Package = zip）
 *   icons/       —— 图标 png
 *
 * API：
 *   GET  /api/store/list                   商店列表
 *   GET  /api/store/download?id=xxx        下载 ebp（自动计数）
 *   GET  /api/store/icon?id=xxx            图标 png
 *   GET  /api/store/report?id=xxx          查询下载量
 *   POST /api/admin/upload?token=xxx       上传包（body=ebp 二进制，query 带
 *                                          id,name,version,author,description,type,iconBase64）
 *   POST /api/admin/register?token=xxx     注册元数据（body=JSON，文件已手动放 files/）
 *   POST /api/admin/remove?token=xxx&id=   删除条目（含文件）
 *
 * ebp 包内部结构（zip）：
 *   manifest.json   { id, name, version, type, entry }
 *   bundle.json     type=config 时的配置（ModuleConfig 同格式）
 *   files/*         type=resource 时的资源文件
 */
'use strict';

const http = require('http');
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const PORT = parseInt(process.env.PORT || '33555', 10);
const ADMIN_TOKEN = process.env.ADMIN_TOKEN || 'change-me';

const ROOT = __dirname;
const DB_FILE = path.join(ROOT, 'store.json');
const FILES_DIR = path.join(ROOT, 'files');
const ICONS_DIR = path.join(ROOT, 'icons');

// ---------- 初始化目录 ----------
for (const dir of [FILES_DIR, ICONS_DIR]) {
    if (!fs.existsSync(dir)) fs.mkdirSync(dir, { recursive: true });
}
if (!fs.existsSync(DB_FILE)) {
    fs.writeFileSync(DB_FILE, JSON.stringify({ bundles: [] }, null, 2));
}

// ---------- 数据库 ----------
function loadDb() {
    try {
        return JSON.parse(fs.readFileSync(DB_FILE, 'utf8'));
    } catch {
        return { bundles: [] };
    }
}

function saveDb(db) {
    fs.writeFileSync(DB_FILE, JSON.stringify(db, null, 2));
}

// ---------- 工具 ----------
function md5File(file) {
    return new Promise((resolve, reject) => {
        const hash = crypto.createHash('md5');
        const stream = fs.createReadStream(file);
        stream.on('data', d => hash.update(d));
        stream.on('end', () => resolve(hash.digest('hex')));
        stream.on('error', reject);
    });
}

function json(res, status, obj) {
    const body = JSON.stringify(obj);
    res.writeHead(status, {
        'Content-Type': 'application/json; charset=utf-8',
        'Access-Control-Allow-Origin': '*'
    });
    res.end(body);
}

function readBody(req, limit = 64 * 1024 * 1024) {
    return new Promise((resolve, reject) => {
        const chunks = [];
        let size = 0;
        req.on('data', c => {
            size += c.length;
            if (size > limit) {
                reject(new Error('body too large'));
                req.destroy();
                return;
            }
            chunks.push(c);
        });
        req.on('end', () => resolve(Buffer.concat(chunks)));
        req.on('error', reject);
    });
}

function safeName(name) {
    return String(name || '').replace(/[^a-zA-Z0-9._-]/g, '_').slice(0, 128);
}

// ---------- 处理器 ----------
async function handleList(res) {
    const db = loadDb();
    const bundles = db.bundles.map(b => ({
        id: b.id,
        name: b.name,
        version: b.version,
        author: b.author,
        description: b.description,
        type: b.type,
        md5: b.md5,
        size: b.size,
        downloads: b.downloads,
        hasIcon: !!b.icon,
        updateAt: b.updateAt || 0
    }));
    json(res, 200, { code: 0, data: { bundles } });
}

function handleDownload(req, res, id) {
    const db = loadDb();
    const bundle = db.bundles.find(b => b.id === id);
    if (!bundle) return json(res, 404, { code: 404, message: 'bundle not found' });

    const file = path.join(FILES_DIR, safeName(bundle.file));
    if (!fs.existsSync(file)) return json(res, 404, { code: 404, message: 'file missing' });

    // 下载计数（异步写回，失败无所谓）
    bundle.downloads = (bundle.downloads || 0) + 1;
    saveDb(db);

    const stat = fs.statSync(file);
    res.writeHead(200, {
        'Content-Type': 'application/octet-stream',
        'Content-Length': stat.size,
        'Content-Disposition': `attachment; filename="${bundle.file}"`,
        'Access-Control-Allow-Origin': '*'
    });
    fs.createReadStream(file).pipe(res);
}

function handleIcon(res, id) {
    const db = loadDb();
    const bundle = db.bundles.find(b => b.id === id);
    if (!bundle || !bundle.icon) return json(res, 404, { code: 404, message: 'no icon' });

    const file = path.join(ICONS_DIR, safeName(bundle.icon));
    if (!fs.existsSync(file)) return json(res, 404, { code: 404, message: 'icon missing' });

    const stat = fs.statSync(file);
    res.writeHead(200, {
        'Content-Type': 'image/png',
        'Content-Length': stat.size,
        'Cache-Control': 'max-age=300',
        'Access-Control-Allow-Origin': '*'
    });
    fs.createReadStream(file).pipe(res);
}

function handleReport(res, id) {
    const db = loadDb();
    const bundle = db.bundles.find(b => b.id === id);
    if (!bundle) return json(res, 404, { code: 404, message: 'bundle not found' });
    json(res, 200, { code: 0, data: { downloads: bundle.downloads || 0 } });
}

/** 上传：body = ebp 二进制；元数据在 query；iconBase64 可选 */
async function handleUpload(req, res, query) {
    if (query.get('token') !== ADMIN_TOKEN) return json(res, 403, { code: 403, message: 'bad token' });

    const id = safeName(query.get('id'));
    const name = String(query.get('name') || id).slice(0, 64);
    const version = safeName(query.get('version') || '1.0.0');
    const author = String(query.get('author') || 'unknown').slice(0, 32);
    const description = String(query.get('description') || '').slice(0, 256);
    const type = query.get('type') === 'resource' ? 'resource' : 'config';
    const iconBase64 = query.get('iconBase64');

    if (!id) return json(res, 400, { code: 400, message: 'missing id' });

    const body = await readBody(req);
    if (!body || body.length === 0) return json(res, 400, { code: 400, message: 'empty body' });

    // zip 魔数校验（PK\x03\x04）
    if (!(body[0] === 0x50 && body[1] === 0x4b)) {
        return json(res, 400, { code: 400, message: 'not a zip/ebp file' });
    }

    const file = `${id}-${version}.ebp`;
    fs.writeFileSync(path.join(FILES_DIR, file), body);
    const md5 = crypto.createHash('md5').update(body).digest('hex');

    // 可选图标
    let icon = null;
    if (iconBase64) {
        try {
            const iconBytes = Buffer.from(iconBase64, 'base64');
            icon = `${id}.png`;
            fs.writeFileSync(path.join(ICONS_DIR, icon), iconBytes);
        } catch { /* 图标解析失败忽略 */ }
    }

    const db = loadDb();
    const exist = db.bundles.findIndex(b => b.id === id);
    const entry = {
        id, name, version, author, description, type,
        file, md5, size: body.length,
        downloads: exist >= 0 ? db.bundles[exist].downloads || 0 : 0,
        icon: icon || (exist >= 0 ? db.bundles[exist].icon : null),
        updateAt: Date.now()
    };
    if (exist >= 0) db.bundles[exist] = entry;
    else db.bundles.push(entry);
    saveDb(db);

    json(res, 200, { code: 0, data: entry });
}

/** 注册元数据（文件手动放 files/ 后补登记） */
async function handleRegister(req, res, query) {
    if (query.get('token') !== ADMIN_TOKEN) return json(res, 403, { code: 403, message: 'bad token' });

    const body = await readBody(req, 1024 * 1024);
    let meta;
    try {
        meta = JSON.parse(body.toString('utf8'));
    } catch {
        return json(res, 400, { code: 400, message: 'invalid json' });
    }

    const id = safeName(meta.id);
    const file = safeName(meta.file);
    if (!id || !file) return json(res, 400, { code: 400, message: 'missing id/file' });

    const filePath = path.join(FILES_DIR, file);
    if (!fs.existsSync(filePath)) return json(res, 404, { code: 404, message: 'file not in files/' });

    const md5 = await md5File(filePath);
    const db = loadDb();
    const exist = db.bundles.findIndex(b => b.id === id);
    const entry = {
        id,
        name: String(meta.name || id).slice(0, 64),
        version: safeName(meta.version || '1.0.0'),
        author: String(meta.author || 'unknown').slice(0, 32),
        description: String(meta.description || '').slice(0, 256),
        type: meta.type === 'resource' ? 'resource' : 'config',
        file, md5,
        size: fs.statSync(filePath).size,
        downloads: exist >= 0 ? db.bundles[exist].downloads || 0 : 0,
        icon: meta.icon ? safeName(meta.icon) : null,
        updateAt: Date.now()
    };
    if (exist >= 0) db.bundles[exist] = entry;
    else db.bundles.push(entry);
    saveDb(db);

    json(res, 200, { code: 0, data: entry });
}

function handleRemove(res, query) {
    if (query.get('token') !== ADMIN_TOKEN) return json(res, 403, { code: 403, message: 'bad token' });
    const id = safeName(query.get('id'));
    const db = loadDb();
    const exist = db.bundles.findIndex(b => b.id === id);
    if (exist < 0) return json(res, 404, { code: 404, message: 'bundle not found' });

    const entry = db.bundles[exist];
    db.bundles.splice(exist, 1);
    saveDb(db);

    try { fs.unlinkSync(path.join(FILES_DIR, safeName(entry.file))); } catch { }
    if (entry.icon) {
        try { fs.unlinkSync(path.join(ICONS_DIR, safeName(entry.icon))); } catch { }
    }
    json(res, 200, { code: 0, data: { removed: id } });
}

// ---------- HTTP 服务 ----------
const server = http.createServer(async (req, res) => {
    const url = new URL(req.url, `http://localhost:${PORT}`);
    const pathname = url.pathname;
    const query = url.searchParams;

    try {
        if (req.method === 'GET' && pathname === '/api/store/list') return await handleList(res);
        if (req.method === 'GET' && pathname === '/api/store/download') return handleDownload(req, res, safeName(query.get('id')));
        if (req.method === 'GET' && pathname === '/api/store/icon') return handleIcon(res, safeName(query.get('id')));
        if (req.method === 'GET' && pathname === '/api/store/report') return handleReport(res, safeName(query.get('id')));

        if (req.method === 'POST' && pathname === '/api/admin/upload') return await handleUpload(req, res, query);
        if (req.method === 'POST' && pathname === '/api/admin/register') return await handleRegister(req, res, query);
        if (req.method === 'POST' && pathname === '/api/admin/remove') return handleRemove(res, query);

        if (req.method === 'GET' && pathname === '/') {
            return json(res, 200, { code: 0, data: { name: 'Eastern Store Server', api: ['/api/store/list'] } });
        }

        json(res, 404, { code: 404, message: 'not found' });
    } catch (err) {
        json(res, 500, { code: 500, message: String(err && err.message || err) });
    }
});

server.listen(PORT, '0.0.0.0', () => {
    console.log('====== Eastern Store Server ======');
    console.log(`  http://0.0.0.0:${PORT}`);
    console.log(`  admin token: ${ADMIN_TOKEN === 'change-me' ? '(默认 change-me，请用 ADMIN_TOKEN 环境变量修改!)' : '***'}`);
    console.log(`  data: ${DB_FILE}`);
    console.log('==================================');
});
