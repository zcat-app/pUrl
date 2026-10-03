"use strict";

// Bundled lab-only privileged background. There are no page/content script bridges.
// Uninstall, not promise resolution, is the explicit loss-of-control experiment.
const port = browser.runtime.connectNative("purl_lab");
const pending = new Map();
let configured = false;
let paused = false;
let connected = true;
let sequence = 0;
let pageTabId = -1;
let proxy = { type: "socks", host: "127.0.0.1", port: 1, proxyDNS: true };
const filter = { urls: ["<all_urls>"] };

function send(message) {
  if (connected) port.postMessage(message);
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

function checkpoint(stage, details) {
  if (!configured) return { cancel: true };
  if (details.type === "main_frame" && details.tabId >= 0) pageTabId = details.tabId;
  const id = `${details.requestId}:${stage}:${++sequence}`;
  const event = { type: "checkpoint", id, stage, method: details.method,
    url: details.url.slice(0, 8192), details: metadata(details) };
  if (!paused) {
    send(event);
    send({ type: "resolved", id });
    return {};
  }
  return new Promise(resolve => {
    pending.set(id, { resolve, requestId: details.requestId });
    send(event);
  });
}

function resolveOne(id, allow) {
  const hold = pending.get(id);
  if (!hold) return;
  pending.delete(id);
  hold.resolve(allow ? {} : { cancel: true });
  send({ type: "resolved", id });
}

browser.webRequest.onBeforeRequest.addListener(
  details => checkpoint("REQUEST", details), filter, ["blocking", "requestBody"]);
browser.webRequest.onHeadersReceived.addListener(
  details => checkpoint("RESPONSE", details), filter, ["blocking", "responseHeaders"]);
browser.webRequest.onErrorOccurred.addListener(details => {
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

port.onMessage.addListener(message => {
  if (!message || typeof message !== "object") return;
  if (message.type === "configure" && !configured) {
    const p = message.proxyPort;
    if (!Number.isInteger(p) || p < 0 || p > 65535 ||
        typeof message.proxyHost !== "string" || message.proxyHost.length > 253) {
      send({ type: "status", text: "Invalid proxy configuration; navigation remains blocked" });
      return;
    }
    proxy = p > 0 ? { type: "socks", host: message.proxyHost, port: p, proxyDNS: true,
      failoverTimeout: 5 } : { type: "direct" };
    paused = message.paused === true;
    configured = true;
    send({ type: "ready" });
  } else if (message.type === "pause" && configured) {
    paused = message.paused === true;
    if (!paused) for (const id of Array.from(pending.keys())) resolveOne(id, true);
  } else if (message.type === "decide" && typeof message.id === "string" &&
             typeof message.allow === "boolean") {
    resolveOne(message.id, message.allow);
  } else if (message.type === "evaluate" && typeof message.script === "string" &&
             message.script.length <= 16384 && pageTabId >= 0) {
    browser.tabs.executeScript(pageTabId, { code: message.script }).catch(error => {
      send({ type: "status", text: `fixture script failed: ${String(error.message).slice(0, 256)}` });
    });
  }
});
port.onDisconnect.addListener(() => {
  connected = false;
  // Do not fabricate a DROP/RUN policy here. Java uninstalls this controller so Gecko's
  // actual outstanding webRequest-promise teardown semantics can be measured.
});
send({ type: "hello" });
