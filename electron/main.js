const { app, BrowserWindow, ipcMain, shell } = require('electron');
const { spawn } = require('child_process');
const crypto = require('crypto');
const fs = require('fs');
const http = require('http');
const path = require('path');

function loadEnvFile() {
  const envPath = path.join(__dirname, '..', '.env');
  if (!fs.existsSync(envPath)) return {};
  const out = {};
  const lines = fs.readFileSync(envPath, 'utf8').split(/\r?\n/);
  for (const line of lines) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith('#')) continue;
    const eqIdx = trimmed.indexOf('=');
    if (eqIdx === -1) continue;
    const key = trimmed.slice(0, eqIdx).trim();
    const val = trimmed.slice(eqIdx + 1).trim();
    if (key) out[key] = val;
  }
  return out;
}

function base64UrlEncode(buf) {
  return buf.toString('base64').replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function findBraveExecutable(customPath) {
  const candidates = [];
  if (typeof customPath === 'string' && customPath.trim()) {
    candidates.push(customPath.trim());
  }
  if (process.platform === 'win32') {
    const localAppData = process.env.LOCALAPPDATA || '';
    const programFiles = process.env['ProgramFiles'] || 'C:\\Program Files';
    const programFilesX86 = process.env['ProgramFiles(x86)'] || 'C:\\Program Files (x86)';
    candidates.push(
      path.join(programFiles, 'BraveSoftware', 'Brave-Browser', 'Application', 'brave.exe'),
      path.join(programFilesX86, 'BraveSoftware', 'Brave-Browser', 'Application', 'brave.exe'),
      path.join(localAppData, 'BraveSoftware', 'Brave-Browser', 'Application', 'brave.exe')
    );
  }
  return candidates.find((p) => p && fs.existsSync(p)) || null;
}

let mainWindow = null;

function createWindow() {
  mainWindow = new BrowserWindow({
    width: 1280,
    height: 820,
    minWidth: 960,
    minHeight: 640,
    backgroundColor: '#09090b',
    title: 'MELOX',
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
    },
  });

  const startUrl = process.env.ELECTRON_START_URL;
  if (startUrl) {
    mainWindow.loadURL(startUrl);
  } else {
    mainWindow.loadFile(path.join(__dirname, '..', 'dist', 'index.html'));
  }

  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    if (url.startsWith('https://www.youtube.com/') || url.startsWith('https://youtu.be/')) {
      shell.openExternal(url);
    }
    return { action: 'deny' };
  });

  mainWindow.on('closed', () => {
    mainWindow = null;
  });
}

ipcMain.handle('app:get-info', () => {
  return {
    name: 'MELOX',
    version: app.getVersion(),
    platform: process.platform,
  };
});

ipcMain.handle('app:open-external-youtube', async (_event, videoId) => {
  if (typeof videoId !== 'string' || !/^[a-zA-Z0-9_-]{6,20}$/.test(videoId)) {
    return { ok: false, error: 'Invalid video ID' };
  }
  const url = `https://www.youtube.com/watch?v=${videoId}`;
  await shell.openExternal(url);
  return { ok: true };
});

ipcMain.handle('app:detect-brave', (_event, customPath) => {
  const found = findBraveExecutable(customPath);
  return { found: Boolean(found), path: found || '' };
});

ipcMain.handle('app:open-in-brave', async (_event, videoId, customPath) => {
  if (typeof videoId !== 'string' || !/^[a-zA-Z0-9_-]{6,20}$/.test(videoId)) {
    return { ok: false, error: 'Invalid video ID' };
  }
  const url = `https://www.youtube.com/watch?v=${videoId}`;
  const braveExe = findBraveExecutable(customPath);
  if (!braveExe) {
    await shell.openExternal(url);
    return { ok: true, usedFallback: true };
  }
  const child = spawn(braveExe, [url], { detached: true, stdio: 'ignore' });
  child.unref();
  return { ok: true, usedFallback: false, path: braveExe };
});

ipcMain.handle('app:open-url-in-brave', async (_event, targetUrl, customPath) => {
  try {
    const parsed = new URL(targetUrl);
    const allowedHosts = new Set(['www.youtube.com', 'music.youtube.com', 'youtu.be']);
    if (parsed.protocol !== 'https:' || !allowedHosts.has(parsed.hostname)) {
      return { ok: false, error: 'Only YouTube URLs are allowed' };
    }
    const braveExe = findBraveExecutable(customPath);
    if (!braveExe) {
      await shell.openExternal(parsed.toString());
      return { ok: true, usedFallback: true };
    }
    const child = spawn(braveExe, [parsed.toString()], { detached: true, stdio: 'ignore' });
    child.unref();
    return { ok: true, usedFallback: false, path: braveExe };
  } catch {
    return { ok: false, error: 'Invalid URL' };
  }
});

ipcMain.handle('auth:google-login', async () => {
  const env = { ...loadEnvFile(), ...process.env };
  const clientId = env.GOOGLE_CLIENT_ID || env.VITE_GOOGLE_CLIENT_ID;
  const clientSecret = env.GOOGLE_CLIENT_SECRET || '';

  if (!clientId || clientId === 'your_google_desktop_client_id_here') {
    return {
      ok: false,
      error: 'MISSING_GOOGLE_CLIENT_ID',
    };
  }

  const state = base64UrlEncode(crypto.randomBytes(16));
  const codeVerifier = base64UrlEncode(crypto.randomBytes(32));
  const codeChallenge = base64UrlEncode(
    crypto.createHash('sha256').update(codeVerifier).digest()
  );

  return new Promise((resolve) => {
    let settled = false;
    const finish = (payload) => {
      if (settled) return;
      settled = true;
      try {
        server.close();
      } catch {
        // Ignore close errors
      }
      resolve(payload);
    };

    const server = http.createServer(async (req, res) => {
      try {
        const reqUrl = new URL(req.url, 'http://127.0.0.1');
        if (reqUrl.pathname !== '/callback') {
          res.writeHead(404);
          res.end('Not found');
          return;
        }

        const errParam = reqUrl.searchParams.get('error');
        const code = reqUrl.searchParams.get('code');
        const returnedState = reqUrl.searchParams.get('state');

        if (errParam || !code || returnedState !== state) {
          res.writeHead(400, { 'Content-Type': 'text/html; charset=utf-8' });
          res.end('<h2>Sign-in cancelled or failed. You can close this tab and return to MELOX.</h2>');
          finish({ ok: false, error: errParam || 'Google sign-in was cancelled.' });
          return;
        }

        const redirectUri = `http://127.0.0.1:${server.address().port}/callback`;
        const tokenParams = new URLSearchParams({
          client_id: clientId,
          code,
          code_verifier: codeVerifier,
          grant_type: 'authorization_code',
          redirect_uri: redirectUri,
        });
        if (clientSecret && clientSecret !== 'your_google_client_secret_if_required') {
          tokenParams.set('client_secret', clientSecret);
        }

        const tokenRes = await fetch('https://oauth2.googleapis.com/token', {
          method: 'POST',
          headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
          body: tokenParams.toString(),
        });
        const tokenData = await tokenRes.json();

        if (!tokenRes.ok || !tokenData.access_token) {
          res.writeHead(400, { 'Content-Type': 'text/html; charset=utf-8' });
          res.end('<h2>Authentication failed. You can close this tab.</h2>');
          finish({
            ok: false,
            error: tokenData.error_description || tokenData.error || 'Token exchange failed.',
          });
          return;
        }

        const userRes = await fetch('https://www.googleapis.com/oauth2/v3/userinfo', {
          headers: { Authorization: `Bearer ${tokenData.access_token}` },
        });
        const profile = await userRes.json();

        if (!userRes.ok || !profile.sub) {
          res.writeHead(400, { 'Content-Type': 'text/html; charset=utf-8' });
          res.end('<h2>Could not load Google profile. You can close this tab.</h2>');
          finish({ ok: false, error: 'Failed to load Google profile.' });
          return;
        }

        res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
        res.end(
          '<body style="background:#09090b;color:#f4f4f5;font-family:sans-serif;display:flex;align-items:center;justify-content:center;height:100vh;margin:0"><div><h2>Signed in to MELOX</h2><p>You can close this browser tab and return to the app.</p></div></body>'
        );

        if (mainWindow) {
          if (mainWindow.isMinimized()) mainWindow.restore();
          mainWindow.focus();
        }

        finish({
          ok: true,
          user: {
            id: profile.sub,
            name: profile.name || profile.email || 'Google User',
            email: profile.email || '',
            picture: profile.picture || '',
          },
        });
      } catch (err) {
        res.writeHead(500);
        res.end('Internal error');
        finish({ ok: false, error: err.message || 'Sign-in error' });
      }
    });

    server.listen(0, '127.0.0.1', () => {
      const port = server.address().port;
      const redirectUri = `http://127.0.0.1:${port}/callback`;
      const authParams = new URLSearchParams({
        client_id: clientId,
        redirect_uri: redirectUri,
        response_type: 'code',
        scope: 'openid email profile',
        state,
        code_challenge: codeChallenge,
        code_challenge_method: 'S256',
        prompt: 'select_account',
      });
      shell.openExternal(`https://accounts.google.com/o/oauth2/v2/auth?${authParams}`);
    });

    setTimeout(() => {
      finish({ ok: false, error: 'Google sign-in timed out. Please try again.' });
    }, 120000);
  });
});

app.whenReady().then(() => {
  createWindow();

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) {
      createWindow();
    }
  });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') {
    app.quit();
  }
});
