const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('melox', {
  getAppInfo: () => ipcRenderer.invoke('app:get-info'),
  openExternalYouTube: (videoId) => ipcRenderer.invoke('app:open-external-youtube', videoId),
  detectBrave: (customPath) => ipcRenderer.invoke('app:detect-brave', customPath),
  openInBrave: (videoId, customPath) => ipcRenderer.invoke('app:open-in-brave', videoId, customPath),
  openUrlInBrave: (targetUrl, customPath) =>
    ipcRenderer.invoke('app:open-url-in-brave', targetUrl, customPath),
  loginWithGoogle: () => ipcRenderer.invoke('auth:google-login'),
});
