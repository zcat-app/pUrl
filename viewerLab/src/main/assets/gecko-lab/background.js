"use strict";

// Bundled lab-only privileged background. There are no page/content script bridges.
// Uninstall, not promise resolution, is the explicit loss-of-control experiment.
const port = browser.runtime.connectNative("purl_lab");
const pending = new Map();
const chains = new Map();
const MAX_PENDING = 512;
const MAX_CHAINS = 512;
const MAX_COOKIE_OPERATIONS = 16;
let cookieOperations = 0;
let cookieMode = null;
let protectiveStop = false;
let stopping = false;
let configured = false;
let paused = false;
let connected = true;
let sequence = 0;
let pageTabId = -1;
let proxy = { type: "socks", host: "127.0.0.1", port: 1, proxyDNS: true };
const filter = { urls: ["<all_urls>"] };

function send(message) {
  if (!connected) return;
  try { port.postMessage(message); }
  catch (error) {
    connected = false;
    if (protectiveStop) stopHolds();
  }
}

function status(text) {
  send({ type: "status", text });
}

function origin(url) {
  const parsed = new URL(url);
  if (parsed.protocol !== "http:" && parsed.protocol !== "https:") {
    throw new Error("Cookie probe accepts HTTP(S) channels only");
  }
  return parsed.origin; // URL normalizes host case and default port.
}

function rememberChain(details) {
  if (cookieMode !== "FILTER" || chains.has(details.requestId)) return;
  if (chains.size >= MAX_CHAINS) throw new Error("Cookie probe chain limit reached");
  chains.set(details.requestId, { initialOrigin: origin(details.url),
    mainFrame: details.type === "main_frame" });
}

function chainFor(details) {
  const chain = chains.get(details.requestId);
  if (!chain) throw new Error("Cookie probe lacks initial request authority");
  return chain;
}

function requestDecision(details) {
  if (!configured || stopping) return { cancel: true };
  if (cookieMode !== "FILTER") return {};
  try {
    const chain = chainFor(details);
    if (origin(details.url) === chain.initialOrigin) return {};
    const headers = details.requestHeaders || [];
    const filtered = headers.filter(header => header.name.toLowerCase() !== "cookie");
    status(`cookie probe removed ${headers.length - filtered.length} request Cookie header(s)`);
    // Retain native Referer and its policy. This probes hook timing, not full B-6:
    // original/destination-only same-origin cookie authority remains unimplemented.
    return { requestHeaders: filtered };
  } catch (error) {
    status(`cookie request probe blocked: ${String(error.message).slice(0, 256)}`);
    return { cancel: true };
  }
}

function responseDecision(details) {
  if (cookieMode !== "FILTER") return {};
  const chain = chainFor(details);
  if (chain.mainFrame && details.type === "main_frame" &&
      origin(details.url) === chain.initialOrigin) return {};
  const headers = details.responseHeaders || [];
  const filtered = headers.filter(header => header.name.toLowerCase() !== "set-cookie");
  status(`cookie probe removed ${headers.length - filtered.length} response Set-Cookie header(s)`);
  return { responseHeaders: filtered };
}

function bodyPreview(body) {
  if (!body) return null;
  if (body.error) return { error: String(body.error).slice(0, 256) };
  if (body.formData) return { formData: JSON.stringify(body.formData).slice(0, 8192) };
  if (body.raw) return { raw: body.raw.slice(0, 8).map(part => {
    if (part.bytes) {
      const bytes = new Uint8Array(part.bytes);
      return { byteLength: bytes.byteLength,
        utf8Preview: new TextDecoder().decode(bytes.subarray(0, 1024)),
        truncated: bytes.byteLength > 1024 };
    }
    return { file: part.file ? "[file upload]" : "[no bytes supplied]" };
  }) };
  return { unavailable: true };
}

function metadata(details) {
  return JSON.stringify({ requestId: details.requestId, type: details.type,
    tabId: details.tabId, frameId: details.frameId, statusCode: details.statusCode,
    statusLine: details.statusLine, fromCache: details.fromCache,
    requestBody: bodyPreview(details.requestBody),
    responseHeaders: details.responseHeaders && details.responseHeaders.slice(0, 40).map(h => ({
      name: String(h.name).slice(0, 128), value: String(h.value || "").slice(0, 256)
    })) }).slice(0, 12000);
}

function checkpoint(stage, details, allowDecision = {}) {
  if (!configured || stopping) return { cancel: true };
  if (details.type === "main_frame" && details.tabId >= 0) pageTabId = details.tabId;
  const id = `${details.requestId}:${stage}:${++sequence}`;
  const event = { type: "checkpoint", id, stage, method: details.method,
    url: details.url.slice(0, 8192), details: metadata(details) };
  if (!paused) {
    send(event);
    send({ type: "resolved", id });
    return allowDecision;
  }
  if (pending.size >= MAX_PENDING) {
    status("Checkpoint limit reached; request cancelled");
    return { cancel: true };
  }
  return new Promise(resolve => {
    pending.set(id, { resolve, requestId: details.requestId, allowDecision });
    send(event);
  });
}

function resolveOne(id, allow) {
  const hold = pending.get(id);
  if (!hold) return;
  pending.delete(id);
  hold.resolve(allow && !stopping ? hold.allowDecision : { cancel: true });
  send({ type: "resolved", id });
}

function stopHolds() {
  stopping = true;
  paused = true;
  for (const id of Array.from(pending.keys())) resolveOne(id, false);
  chains.clear();
}

browser.webRequest.onBeforeRequest.addListener(details => {
  if (!configured || stopping) return { cancel: true };
  try {
    rememberChain(details);
    return checkpoint("REQUEST", details);
  } catch (error) {
    status(`cookie chain probe blocked: ${String(error.message).slice(0, 256)}`);
    return { cancel: true };
  }
}, filter, ["blocking", "requestBody"]);
browser.webRequest.onBeforeSendHeaders.addListener(requestDecision,
  filter, ["blocking", "requestHeaders"]);
browser.webRequest.onHeadersReceived.addListener(details => {
  if (!configured || stopping) return { cancel: true };
  try {
    return checkpoint("RESPONSE", details, responseDecision(details));
  } catch (error) {
    status(`cookie response probe blocked: ${String(error.message).slice(0, 256)}`);
    return { cancel: true };
  }
}, filter, ["blocking", "responseHeaders"]);
browser.webRequest.onCompleted.addListener(details => {
  chains.delete(details.requestId);
}, filter);
browser.webRequest.onErrorOccurred.addListener(details => {
  chains.delete(details.requestId);
  send({ type: "status", text: `request ${details.requestId} failed: ${details.error}` });
  // These holds have been cancelled by the browser, e.g. stop/reload; do not retain UI rows.
  for (const [id, hold] of pending) {
    if (hold.requestId === details.requestId) resolveOne(id, false);
  }
}, filter);

browser.proxy.onRequest.addListener(details => {
  send({ type: "status", text: `proxy callback ${details.requestId}: ${proxy.type}` });
  // A single SOCKSv5 result has no DIRECT fallback. Proxy loss/unload is measured separately.
  return proxy;
}, filter);
browser.proxy.onError.addListener(error => {
  send({ type: "status", text: `proxy API error: ${String(error.message).slice(0, 256)}` });
});

function fixtureCookieUrl(rawUrl) {
  if (typeof rawUrl !== "string" || rawUrl.length > 8192) {
    throw new Error("Invalid fixture cookie URL");
  }
  const parsed = new URL(rawUrl);
  if (!["http:", "https:"].includes(parsed.protocol) ||
      !["lab.invalid", "other.invalid", "127.0.0.1", "localhost"].includes(parsed.hostname) ||
      parsed.username || parsed.password) throw new Error("Cookie RPC is fixture-only");
  return parsed.href;
}

async function cookieProbe(message) {
  // Native-only diagnostic RPC. It stays independent of held response Promises,
  // so tests can observe HttpOnly cookies before granting a response decision.
  if (typeof message.id !== "string" || message.id.length > 128) return;
  if (!configured || cookieMode === null || cookieOperations >= MAX_COOKIE_OPERATIONS) {
    send({ type: "cookieResult", id: message.id, result: null,
      error: "Cookie probe unavailable or operation limit reached" });
    return;
  }
  cookieOperations++;
  try {
    let result;
    if (message.operation === "clear") {
      const all = await browser.cookies.getAll({});
      if (all.length > 512) throw new Error("Fixture cookie limit reached");
      const fixtures = all.filter(cookie =>
        ["lab.invalid", "other.invalid", "127.0.0.1", "localhost"].includes(
          cookie.domain.replace(/^\./, "")));
      let removed = 0;
      for (const cookie of fixtures) {
        const url = `${cookie.secure ? "https" : "http"}://${cookie.domain.replace(/^\./, "")}${cookie.path}`;
        if (await browser.cookies.remove({ url, name: cookie.name, storeId: cookie.storeId })) removed++;
      }
      result = { removed };
    } else if (message.operation === "get") {
      const query = { url: fixtureCookieUrl(message.url) };
      if (message.name !== undefined) {
        if (typeof message.name !== "string" || message.name.length > 256) throw new Error("Invalid cookie name");
        query.name = message.name;
      }
      result = await browser.cookies.getAll(query);
      if (result.length > 512) throw new Error("Fixture cookie result limit reached");
    } else if (message.operation === "set") {
      const cookie = message.cookie;
      if (!cookie || typeof cookie.name !== "string" || cookie.name.length > 256 ||
          typeof cookie.value !== "string" || cookie.value.length > 4096 ||
          typeof cookie.path !== "string" || !cookie.path.startsWith("/") || cookie.path.length > 1024 ||
          !["no_restriction", "lax", "strict", "unspecified"].includes(cookie.sameSite)) {
        throw new Error("Invalid fixture cookie");
      }
      result = await browser.cookies.set({ url: fixtureCookieUrl(message.url),
        name: cookie.name, value: cookie.value, path: cookie.path,
        httpOnly: cookie.httpOnly === true, sameSite: cookie.sameSite });
    } else throw new Error("Unknown cookie probe operation");
    send({ type: "cookieResult", id: message.id, result });
  } catch (error) {
    send({ type: "cookieResult", id: message.id, result: null,
      error: String(error.message).slice(0, 256) });
  } finally { cookieOperations--; }
}

port.onMessage.addListener(message => {
  if (!message || typeof message !== "object") return;
  if (message.type === "configure" && !configured) {
    const p = message.proxyPort;
    if (!Number.isInteger(p) || p < 0 || p > 65535 ||
        typeof message.proxyHost !== "string" || message.proxyHost.length > 253) {
      send({ type: "status", text: "Invalid proxy configuration; navigation remains blocked" });
      return;
    }
    if (message.cookieMode !== undefined && message.cookieMode !== null &&
        !["", "NATIVE_CONTROL", "FILTER"].includes(message.cookieMode)) {
      status("Invalid cookie probe mode; navigation remains blocked");
      return;
    }
    cookieMode = message.cookieMode || null;
    protectiveStop = message.protectiveStop === true;
    proxy = p > 0 ? { type: "socks", host: message.proxyHost, port: p, proxyDNS: true,
      failoverTimeout: 5 } : { type: "direct" };
    paused = message.paused === true;
    configured = true;
    send({ type: "ready" });
  } else if (message.type === "cookieProbe") {
    void cookieProbe(message);
  } else if (message.type === "stop" && protectiveStop && configured) {
    stopHolds();
    // Resolving the webRequest Promises is not an engine cancellation ACK.
    // Java must still close the session before uninstalling the extension.
    Promise.resolve().then(() => send({ type: "stopped" }));
  } else if (message.type === "pause" && configured && !stopping) {
    paused = message.paused === true;
    if (!paused) for (const id of Array.from(pending.keys())) resolveOne(id, true);
  } else if (message.type === "decide" && typeof message.id === "string" &&
             typeof message.allow === "boolean") {
    resolveOne(message.id, message.allow);
  } else if (message.type === "evaluate" && !stopping && typeof message.script === "string" &&
             message.script.length <= 16384 && pageTabId >= 0) {
    browser.tabs.executeScript(pageTabId, { code: message.script }).catch(error => {
      send({ type: "status", text: `fixture script failed: ${String(error.message).slice(0, 256)}` });
    });
  }
});
port.onDisconnect.addListener(() => {
  connected = false;
  if (protectiveStop) {
    stopHolds();
    // Keep the extension's request and proxy hooks installed. This protects only
    // native-port loss while the background survives, not extension/process loss.
  }
  // Default P-018 keeps its actual extension-uninstall teardown experiment.
});
send({ type: "hello" });
