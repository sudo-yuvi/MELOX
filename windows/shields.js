const BLOCKED_HOSTS = new Set([
  "doubleclick.net", "googlesyndication.com", "googleadservices.com",
  "google-analytics.com", "googletagmanager.com", "adservice.google.com",
  "pagead2.googlesyndication.com", "adnxs.com", "adsrvr.org",
  "amazon-adsystem.com", "taboola.com", "outbrain.com", "criteo.com",
  "pubmatic.com", "rubiconproject.com", "openx.net", "moatads.com",
  "scorecardresearch.com", "quantserve.com", "hotjar.com", "mixpanel.com",
  "segment.io", "amplitude.com", "appsflyer.com", "branch.io", "adjust.com",
  "facebook.net", "connect.facebook.net", "pixel.facebook.com",
  "ads.twitter.com", "analytics.tiktok.com", "ads.tiktok.com",
  "popads.net", "popcash.net", "propellerads.com", "propu.sh",
  "adsterra.com", "adsterra.net", "highcpmgate.com", "topcreativeformat.com",
  "effectivegatecpm.com", "profitablegatecpm.com", "highrevenuegate.com",
  "effectiveperformanceformat.com", "profitabledisplaynetwork.com",
  "profitableratecpm.com", "admaven.com", "exoclick.com", "realsrv.com",
  "trafficjunky.net", "juicyads.com", "mgid.com", "revcontent.com",
  "adblade.com", "adcash.com", "hilltopads.net", "clickadu.com",
  "monetag.com", "alwingulla.com", "onclickalgo.com", "a-ads.com",
  "coinzilla.com", "bidvertiser.com", "infolinks.com", "media.net",
  "advertising.com", "mc.yandex.ru", "syndication.realsrv.com",
  "tsyndicate.com", "acscdn.com", "onclkds.com", "clksite.com",
  "clickaine.com", "trafficstars.com", "exosrv.com", "adskeeper.com",
  "galaksion.com", "glksn.com", "trafficforce.com", "twinrdsrv.com",
  "magsrv.com", "exdynsrv.com", "dolohen.com", "whoursie.com",
  "thaudray.com", "glizauaf.net", "o333o.com", "acint.net",
  "richpush.co", "richads.com", "evadav.com", "pushground.com",
  "rollerads.com", "push.house", "megapu.sh", "zeropark.com",
  "popmyads.com", "popvertiser.com", "onesignal.com", "pushengage.com",
  "webpushs.com", "izooto.com", "gravitec.net"
]);

const BLOCKED_HOST_KEYWORDS = [
  "1xbet", "1xpartners", "betway", "melbet", "parimatch", "dafabet",
  "fairplay", "lotus365", "reddyanna", "teenpatti", "rummy", "casino",
  "popads", "propeller", "adsterra", "adserver", "adsystem", "adservice",
  "doubleclick", "googlesyndication", "adskeeper", "clickadu", "monetag",
  "admaven", "ad-maven", "galaksion", "rollerads", "evadav", "richads",
  "richpush", "hilltopads", "mostbet", "4rabet", "1win", "linebet",
  "megapari", "rajabets", "khelo24", "jungleerummy", "adda52",
  "pokerbaazi", "winzo", "popcash", "popmyads", "bet365", "popunder",
  "adnetwork", "adtrack"
];

const SPAM_AD_TLDS = [
  ".cfd", ".icu", ".rest", ".sbs", ".monster", ".quest",
  ".buzz", ".click", ".bet", ".casino", ".win", ".loan",
  ".xxx", ".porn", ".cam"
];

const BLOCKED_PATH_KEYWORDS = [
  "/pagead/", "/api/stats/ads", "/api/stats/atr", "/ptracking",
  "/pcs/activeview", "/youtubei/v1/player/ad_break", "/get_midroll_info",
  "/ad_data_204", "/generate_204?ad", "/adserver", "/adunit", "/adframe",
  "/adbanner", "/popunder", "/interstitial", "/vast.", "/vmap",
  "/ads/", "/adv/", "banner_ad", "sponsor_ad", "1xbet", "1xgames",
  "aviator", "crashgame", "pop.js", "punder", "inpage-push",
  "social-bar", "native-banner", "/afu.php", "/apu.php", "/pfe/current/",
  "zoneid=", "zone_id=", "bannerid=", "adzone="
];

const TRUSTED_MEDIA_CDNS = [
  "youtube.com", "googlevideo.com", "ytimg.com", "ggpht.com",
  "googleusercontent.com", "googleapis.com", "gstatic.com", "google.com"
];

function isHostBlocked(host) {
  if (BLOCKED_HOSTS.has(host)) return true;
  let idx = host.indexOf(".");
  while (idx !== -1 && idx + 1 < host.length) {
    const parent = host.substring(idx + 1);
    if (BLOCKED_HOSTS.has(parent)) return true;
    idx = host.indexOf(".", idx + 1);
  }
  return false;
}

function shouldBlockUrl(rawUrl, pageHost, isMainFrame) {
  try {
    const parsed = new URL(rawUrl);
    if (parsed.protocol !== "http:" && parsed.protocol !== "https:") return false;
    const host = parsed.hostname.toLowerCase();
    const full = rawUrl.toLowerCase();

    if (isHostBlocked(host) || BLOCKED_HOST_KEYWORDS.some((k) => host.includes(k))) {
      return true;
    }
    if (BLOCKED_PATH_KEYWORDS.some((k) => full.includes(k))) {
      return true;
    }
    if (
      host.endsWith("googlevideo.com") &&
      (full.includes("&oad=") || full.includes("?oad=") || full.includes("adformat="))
    ) {
      return true;
    }
    const isTrusted = TRUSTED_MEDIA_CDNS.some((d) => host === d || host.endsWith("." + d));
    if (!isMainFrame && !isTrusted && pageHost) {
      const basePage = pageHost.toLowerCase().replace(/^www\./, "");
      const isThirdParty = host !== basePage && !host.endsWith("." + basePage);
      if (isThirdParty && SPAM_AD_TLDS.some((tld) => host.endsWith(tld))) {
        return true;
      }
    }
    return false;
  } catch {
    return false;
  }
}

module.exports = { shouldBlockUrl };
