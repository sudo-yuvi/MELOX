const { app, BrowserWindow, Menu, Tray, ipcMain, shell, session } = require("electron");
const path = require("path");
const { shouldBlockUrl } = require("./shields");

let mainWindow = null;
let tray = null;
let isQuitting = false;

const HOME_FILE = path.join(__dirname, "home.html");
const YT_MUSIC_URL = "https://music.youtube.com/";
const YOUTUBE_URL = "https://www.youtube.com/";

function buildUrlFromInput(input) {
  const trimmed = (input || "").trim();
  if (!trimmed) return null;
  if (/^https?:\/\//i.test(trimmed)) return trimmed;
  if (trimmed.includes(".") && !trimmed.includes(" ")) return "https://" + trimmed;
  return "https://www.google.com/search?q=" + encodeURIComponent(trimmed);
}

function attachShields(ses) {
  ses.webRequest.onBeforeRequest({ urls: ["*://*/*"] }, (details, callback) => {
    const pageHost = details.referrer ? (() => {
      try { return new URL(details.referrer).hostname; } catch { return ""; }
    })() : "";
    const isMain = details.resourceType === "mainFrame";
    if (shouldBlockUrl(details.url, pageHost, isMain)) {
      callback({ cancel: true });
      return;
    }
    callback({});
  });
}

function createWindow(isPrivate = false, initialUrl = null) {
  const ses = isPrivate ? session.fromPartition("melox-private-" + Date.now(), { cache: false }) : session.defaultSession;
  if (isPrivate) {
    attachShields(ses);
  }

  const win = new BrowserWindow({
    width: 1220,
    height: 780,
    minWidth: 420,
    minHeight: 540,
    title: isPrivate ? "Melox Player (Private)" : "Melox Player",
    backgroundColor: "#09090B",
    icon: path.join(__dirname, "build", "icon.png"),
    webPreferences: {
      preload: path.join(__dirname, "preload.js"),
      contextIsolation: true,
      nodeIntegration: false,
      session: ses,
      backgroundThrottling: false
    }
  });

  win.webContents.setWindowOpenHandler(({ url }) => {
    if (!shouldBlockUrl(url, "", true)) {
      win.loadURL(url);
    }
    return { action: "deny" };
  });

  if (initialUrl) {
    win.loadURL(initialUrl);
  } else {
    win.loadFile(HOME_FILE);
  }

  if (!isPrivate) {
    win.on("close", (e) => {
      if (!isQuitting && tray) {
        e.preventDefault();
        win.hide();
      }
    });
  }
  return win;
}

function buildAppMenu() {
  const template = [
    {
      label: "Melox",
      submenu: [
        { label: "Home", accelerator: "Alt+Home", click: () => mainWindow && mainWindow.loadFile(HOME_FILE) },
        { label: "YT Music", click: () => mainWindow && mainWindow.loadURL(YT_MUSIC_URL) },
        { label: "YouTube", click: () => mainWindow && mainWindow.loadURL(YOUTUBE_URL) },
        { label: "New Private Window", accelerator: "Ctrl+Shift+N", click: () => createWindow(true, "https://www.google.com/") },
        { type: "separator" },
        { label: "Quit Melox Player", accelerator: "Ctrl+Q", click: () => { isQuitting = true; app.quit(); } }
      ]
    },
    {
      label: "Navigate",
      submenu: [
        { label: "Back", accelerator: "Alt+Left", click: () => mainWindow && mainWindow.webContents.canGoBack() && mainWindow.webContents.goBack() },
        { label: "Forward", accelerator: "Alt+Right", click: () => mainWindow && mainWindow.webContents.canGoForward() && mainWindow.webContents.goForward() },
        { label: "Reload", accelerator: "Ctrl+R", click: () => mainWindow && mainWindow.webContents.reload() }
      ]
    }
  ];
  Menu.setApplicationMenu(Menu.buildFromTemplate(template));
}

app.whenReady().then(() => {
  attachShields(session.defaultSession);
  buildAppMenu();
  mainWindow = createWindow(false);

  try {
    tray = new Tray(path.join(__dirname, "build", "icon.png"));
    tray.setToolTip("Melox Player — Playing in Background");
    tray.setContextMenu(
      Menu.buildFromTemplate([
        { label: "Open Melox Player", click: () => mainWindow && mainWindow.show() },
        { label: "YT Music", click: () => { if (mainWindow) { mainWindow.show(); mainWindow.loadURL(YT_MUSIC_URL); } } },
        { label: "YouTube", click: () => { if (mainWindow) { mainWindow.show(); mainWindow.loadURL(YOUTUBE_URL); } } },
        { type: "separator" },
        { label: "Quit", click: () => { isQuitting = true; app.quit(); } }
      ])
    );
    tray.on("click", () => mainWindow && mainWindow.show());
  } catch (_) {}

  ipcMain.on("melox:open-mode", (event, mode) => {
    const win = BrowserWindow.fromWebContents(event.sender) || mainWindow;
    if (!win) return;
    if (mode === "ytmusic") win.loadURL(YT_MUSIC_URL);
    else if (mode === "youtube") win.loadURL(YOUTUBE_URL);
    else if (mode === "browser") win.loadURL("https://www.google.com/");
    else if (mode === "private") createWindow(true, "https://www.google.com/");
  });

  ipcMain.on("melox:navigate", (event, query) => {
    const win = BrowserWindow.fromWebContents(event.sender) || mainWindow;
    const url = buildUrlFromInput(query);
    if (win && url) win.loadURL(url);
  });

  ipcMain.on("melox:open-external", (_, url) => {
    if (url && /^https?:\/\//i.test(url)) shell.openExternal(url);
  });
});

app.on("before-quit", () => {
  isQuitting = true;
});

app.on("window-all-closed", () => {
  if (process.platform !== "darwin") app.quit();
});
