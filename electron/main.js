const { app, BrowserWindow, ipcMain, shell } = require('electron');
const { spawn } = require('child_process');
const fs = require('fs');
const path = require('path');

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
      webviewTag: true,
    },
  });

  mainWindow.webContents.on('will-attach-webview', (event, webPreferences, params) => {
    delete webPreferences.preload;
    webPreferences.nodeIntegration = false;
    webPreferences.contextIsolation = true;

    try {
      const parsed = new URL(params.src || '');
      const allowedHosts = new Set(['www.youtube.com', 'music.youtube.com']);
      if (parsed.protocol !== 'https:' || !allowedHosts.has(parsed.hostname)) {
        event.preventDefault();
      }
    } catch {
      event.preventDefault();
    }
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
