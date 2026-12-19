(() => {
  "use strict";

  const NATIVE_APP = "photosweep";
  const port = browser.runtime.connectNative(NATIVE_APP);
  let scanning = false;
  const thumbnailQueue = [];
  let activeThumbnails = 0;
  const MAX_THUMBNAILS = 4;
  const resolvedVideoUrls = new Map();

  const send = (type, payload = {}) => port.postMessage({ type, ...payload });
  const sleep = (ms) => new Promise(resolve => setTimeout(resolve, ms));

  function pageWindow() {
    return window.wrappedJSObject || window;
  }

  function globals() {
    const data = pageWindow().WIZ_global_data;
    if (!data) throw new Error("Google Photos todavía no ha inicializado la sesión");
    return {
      rapt: data.Dbw5Ud,
      sid: data.FdrFJe,
      build: data.cfb2h,
      path: data.eptZe,
      at: data.SNlM0e
    };
  }

  async function rpc(rpcId, requestData) {
    const g = globals();
    const wrapped = [[[rpcId, JSON.stringify(requestData), null, "generic"]]];
    const body = `f.req=${encodeURIComponent(JSON.stringify(wrapped))}&at=${encodeURIComponent(g.at)}&`;
    const params = new URLSearchParams({
      rpcids: rpcId,
      "source-path": location.pathname,
      "f.sid": g.sid,
      bl: g.build,
      pageId: "none",
      rt: "c"
    });
    if (typeof g.rapt === "string") params.set("rapt", g.rapt);
    const endpoint = `https://photos.google.com${g.path}data/batchexecute?${params}`;

    let lastError;
    for (let attempt = 1; attempt <= 3; attempt += 1) {
      const controller = new AbortController();
      const timeout = setTimeout(() => controller.abort(), 15000);
      try {
        const response = await fetch(endpoint, {
          method: "POST",
          credentials: "include",
          signal: controller.signal,
          headers: { "content-type": "application/x-www-form-urlencoded;charset=UTF-8" },
          body
        });
        if (!response.ok) throw new Error(`HTTP ${response.status}`);
        const text = await response.text();
        const envelope = text.split("\n").find(line => line.includes("wrb.fr"));
        if (!envelope) throw new Error("Respuesta interna sin envoltorio wrb.fr");
        const parsed = JSON.parse(envelope);
        if (!parsed?.[0]?.[2]) throw new Error("Respuesta interna incompleta");
        clearTimeout(timeout);
        return JSON.parse(parsed[0][2]);
      } catch (error) {
        clearTimeout(timeout);
        lastError = error;
        if (attempt < 3) await sleep(700 * attempt);
      }
    }
    throw lastError || new Error("La llamada interna ha fallado");
  }

  function parseItem(raw) {
    if (!raw?.[0] || !raw?.[3]) return null;
    const extensions = raw.at(-1) || {};
    return {
      mediaKey: raw[0],
      dedupKey: raw[3],
      thumbnailUrl: raw?.[1]?.[0] || "",
      width: Number(raw?.[1]?.[1] || 0),
      height: Number(raw?.[1]?.[2] || 0),
      timestamp: Number(raw?.[2] || raw?.[5] || 0),
      durationMs: Number(extensions?.[76647426]?.[0] || 0),
      isArchived: Boolean(raw?.[13]),
      isOwned: !(raw?.[7] || []).some(entry => Array.isArray(entry) && entry.includes(27))
    };
  }

  async function scanLibrary() {
    if (scanning) return;
    scanning = true;
    let nextPage = null;
    let count = 0;
    try {
      do {
        const data = await rpc("EzkLib", ["", [[4, "ra", 0, 0]], nextPage]);
        const items = (data?.[0] || []).map(parseItem).filter(Boolean);
        nextPage = data?.[1] || null;
        count += items.length;
        send("scanPage", { items, count, hasMore: Boolean(nextPage) });
        await sleep(180);
      } while (nextPage && scanning);
      if (scanning) {
        send("scanComplete", { count });
      } else {
        send("scanCanceled", { count });
      }
    } catch (error) {
      send("bridgeError", { operation: "scan", message: String(error?.message || error) });
    } finally {
      scanning = false;
    }
  }

  function findVideoUrl(node, depth = 0) {
    if (!node || depth > 8) return "";
    if (typeof node === "string") {
      if (
        node.startsWith("https://video-downloads.googleusercontent.com/") ||
        node.includes(".googlevideo.com/")
      ) {
        return node;
      }
      return "";
    }
    if (Array.isArray(node)) {
      for (const entry of node) {
        const found = findVideoUrl(entry, depth + 1);
        if (found) return found;
      }
    }
    return "";
  }

  function findBaseMediaUrl(node, depth = 0) {
    if (!node || depth > 6) return "";
    if (typeof node === "string") {
      if (
        node.startsWith("https://lh3.googleusercontent.com/") ||
        node.startsWith("https://photos.fife.usercontent.google.com/")
      ) {
        return node.split("=")[0];
      }
      return "";
    }
    if (Array.isArray(node)) {
      for (const entry of node) {
        const found = findBaseMediaUrl(entry, depth + 1);
        if (found) return found;
      }
    }
    return "";
  }

  function describeShape(data) {
    if (!Array.isArray(data)) return typeof data;
    return data.slice(0, 10).map((item, idx) => {
      if (item === null || item === undefined) return `${idx}:null`;
      if (typeof item === "string") {
        try {
          return `${idx}:url(${new URL(item).host})`;
        } catch {
          return `${idx}:str(${item.length})`;
        }
      }
      if (Array.isArray(item)) return `${idx}:arr(${item.length})`;
      return `${idx}:${typeof item}`;
    }).join(",");
  }

  function bytesToBase64(bytes) {
    let binary = "";
    const step = 0x8000;
    for (let i = 0; i < bytes.length; i += step) {
      binary += String.fromCharCode.apply(null, bytes.subarray(i, i + step));
    }
    return btoa(binary);
  }

  function parseTotalFromContentRange(header) {
    if (!header) return -1;
    const match = /\/(\d+)\s*$/.exec(header);
    return match ? Number(match[1]) : -1;
  }

  function cacheVideoUrl(mediaKey, url, totalLength) {
    if (!mediaKey || !url) return;
    resolvedVideoUrls.set(mediaKey, { url, totalLength });
    if (resolvedVideoUrls.size > 40) {
      const oldest = resolvedVideoUrls.keys().next().value;
      if (oldest) resolvedVideoUrls.delete(oldest);
    }
  }

  async function readSliceFromStream(response, skipBytes, maxLength) {
    const reader = response.body?.getReader();
    if (!reader) {
      const full = new Uint8Array(await response.arrayBuffer());
      return full.subarray(skipBytes, Math.min(full.length, skipBytes + maxLength));
    }
    const targetEnd = skipBytes + maxLength;
    const chunks = [];
    let readTotal = 0;
    try {
      while (readTotal < targetEnd) {
        const { done, value } = await reader.read();
        if (done) break;
        const chunkStart = readTotal;
        const chunkEnd = readTotal + value.byteLength;
        readTotal = chunkEnd;
        if (chunkEnd <= skipBytes) continue;
        const sliceStart = Math.max(0, skipBytes - chunkStart);
        const sliceEnd = Math.min(value.byteLength, targetEnd - chunkStart);
        if (sliceEnd > sliceStart) {
          chunks.push(value.subarray(sliceStart, sliceEnd));
        }
      }
    } finally {
      try { await reader.cancel(); } catch {}
    }
    const totalOut = chunks.reduce((sum, c) => sum + c.byteLength, 0);
    const merged = new Uint8Array(totalOut);
    let offset = 0;
    for (const c of chunks) {
      merged.set(c, offset);
      offset += c.byteLength;
    }
    return merged;
  }

  async function fetchRangeFromUrl(url, start, length) {
    const end = start + Math.max(1, length) - 1;
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 14000);
    try {
      const response = await fetch(url, {
        method: "GET",
        credentials: "include",
        redirect: "follow",
        signal: controller.signal,
        headers: { Range: `bytes=${start}-${end}` }
      });
      const contentType = (response.headers.get("content-type") || "").toLowerCase();
      if (response.status === 416) {
        clearTimeout(timeout);
        const total = parseTotalFromContentRange(response.headers.get("content-range"));
        return { ok: true, eof: true, bytes: new Uint8Array(0), totalLength: total, finalUrl: response.url || url };
      }
      if (!response.ok || contentType.includes("text/html")) {
        clearTimeout(timeout);
        try { await response.body?.cancel(); } catch {}
        return { ok: false, status: response.status };
      }
      if (response.status === 206) {
        const total = parseTotalFromContentRange(response.headers.get("content-range"));
        const bytes = new Uint8Array(await response.arrayBuffer());
        clearTimeout(timeout);
        return { ok: true, eof: bytes.length === 0, bytes, totalLength: total, finalUrl: response.url || url };
      }
      // 200 OK (server returned full stream): read only the requested window and cancel.
      const total = Number(response.headers.get("content-length") || -1);
      const bytes = await readSliceFromStream(response, start, length);
      clearTimeout(timeout);
      return { ok: true, eof: bytes.length === 0, bytes, totalLength: total, finalUrl: response.url || url };
    } catch (error) {
      clearTimeout(timeout);
      return { ok: false, error: String(error?.message || error) };
    }
  }

  async function handleVideoRange(requestId, mediaKey, baseUrl, start, length) {
    try {
      const cached = resolvedVideoUrls.get(mediaKey);
      if (cached) {
        if (cached.totalLength > 0 && start >= cached.totalLength) {
          send("videoRangeResult", {
            requestId,
            data: "",
            totalLength: cached.totalLength,
            eof: true
          });
          return;
        }
        const effectiveLength = cached.totalLength > 0
          ? Math.min(length, cached.totalLength - start)
          : length;
        const attempt = await fetchRangeFromUrl(cached.url, start, effectiveLength);
        if (attempt.ok) {
          const total = attempt.totalLength > 0 ? attempt.totalLength : cached.totalLength;
          cacheVideoUrl(mediaKey, attempt.finalUrl, total);
          send("videoRangeResult", {
            requestId,
            data: attempt.bytes.length > 0 ? bytesToBase64(attempt.bytes) : "",
            totalLength: total,
            eof: attempt.eof
          });
          return;
        }
        resolvedVideoUrls.delete(mediaKey);
      }

      let cleanBase = baseUrl && baseUrl.startsWith("https://") ? baseUrl.split("=")[0] : "";
      if (!cleanBase) {
        const data = await rpc("VrseUb", [mediaKey, null, null, null, null]);
        const found = findBaseMediaUrl(data);
        if (found) cleanBase = found.split("=")[0];
      }
      if (!cleanBase) {
        send("videoRangeResult", { requestId, error: "No se encontró el vídeo en Google Photos" });
        return;
      }

      for (const suffix of ["=m18", "=m22", "=dv"]) {
        const attempt = await fetchRangeFromUrl(`${cleanBase}${suffix}`, start, length);
        if (attempt.ok) {
          cacheVideoUrl(mediaKey, attempt.finalUrl, attempt.totalLength);
          send("videoRangeResult", {
            requestId,
            data: attempt.bytes.length > 0 ? bytesToBase64(attempt.bytes) : "",
            totalLength: attempt.totalLength,
            eof: attempt.eof
          });
          return;
        }
      }
      send("videoRangeResult", { requestId, error: "Google Photos rechazó la reproducción del vídeo" });
    } catch (error) {
      send("videoRangeResult", { requestId, error: String(error?.message || error) });
    }
  }

  async function preview(mediaKey) {
    send("preview", { mediaKey, streamUrl: `photosweep-video://stream?key=${encodeURIComponent(mediaKey)}` });
  }

  async function thumbnail(mediaKey, sourceUrl) {
    const url = sourceUrl.includes("=") ? sourceUrl : `${sourceUrl}=w900-h1400-no`;
    let lastError;
    for (let attempt = 1; attempt <= 3; attempt += 1) {
      try {
        const response = await fetch(url, { credentials: "include" });
        if (!response.ok) throw new Error(`Miniatura HTTP ${response.status}`);
        const blob = await response.blob();
        const dataUrl = await new Promise((resolve, reject) => {
          const reader = new FileReader();
          reader.onload = () => resolve(String(reader.result || ""));
          reader.onerror = () => reject(reader.error || new Error("No se pudo leer la miniatura"));
          reader.readAsDataURL(blob);
        });
        send("thumbnail", { mediaKey, dataUrl });
        return;
      } catch (error) {
        lastError = error;
        if (attempt < 3) await sleep(500 * attempt);
      }
    }
    send("bridgeError", {
      operation: "thumbnail",
      message: String(lastError?.message || lastError)
    });
  }

  function pumpThumbnails() {
    while (activeThumbnails < MAX_THUMBNAILS && thumbnailQueue.length > 0) {
      const request = thumbnailQueue.shift();
      activeThumbnails += 1;
      thumbnail(request.mediaKey, request.url).finally(() => {
        activeThumbnails -= 1;
        pumpThumbnails();
      });
    }
  }

  async function moveToTrash(requestId, keys) {
    const succeeded = [];
    const failed = [];
    for (let index = 0; index < keys.length; index += 25) {
      const chunk = keys.slice(index, index + 25);
      try {
        await rpc("XwAOJf", [null, 1, chunk.map(item => item.dedupKey), 3]);
        succeeded.push(...chunk.map(item => item.mediaKey));
      } catch (error) {
        failed.push(...chunk.map(item => item.mediaKey));
        send("bridgeError", {
          operation: "trash",
          message: `Falló un lote de ${chunk.length}: ${String(error?.message || error)}`
        });
      }
      send("trashProgress", { requestId, done: succeeded.length + failed.length, total: keys.length });
      await sleep(350);
    }
    send("trashResult", { requestId, succeeded, failed });
  }

  async function verifyAbsent(keys) {
    const wanted = new Set(keys);
    const present = new Set();
    let nextPage = null;
    let scanned = 0;
    try {
      do {
        const data = await rpc("EzkLib", ["", [[4, "ra", 0, 0]], nextPage]);
        const items = (data?.[0] || []).map(parseItem).filter(Boolean);
        items.forEach(item => {
          if (wanted.has(item.mediaKey)) present.add(item.mediaKey);
        });
        scanned += items.length;
        nextPage = data?.[1] || null;
      } while (nextPage && present.size < wanted.size);
      send("verifyAbsentResult", {
        checked: keys.length,
        scanned,
        present: Array.from(present)
      });
    } catch (error) {
      send("bridgeError", {
        operation: "verify",
        message: String(error?.message || error)
      });
    }
  }

  port.onMessage.addListener(message => {
    if (!message || typeof message.type !== "string") return;
    if (message.type === "scan") scanLibrary();
    if (message.type === "stopScan") scanning = false;
    if (message.type === "preview") {
      preview(String(message.mediaKey || ""));
    }
    if (message.type === "videoRange") {
      handleVideoRange(
        String(message.requestId || ""),
        String(message.mediaKey || ""),
        String(message.baseUrl || ""),
        Number(message.start || 0),
        Number(message.length || 524288)
      );
    }
    if (message.type === "thumbnail") {
      thumbnailQueue.push({
        mediaKey: String(message.mediaKey || ""),
        url: String(message.url || "")
      });
      pumpThumbnails();
    }
    if (message.type === "trash") moveToTrash(String(message.requestId || ""), message.items || []);
    if (message.type === "verifyAbsent") verifyAbsent(message.keys || []);
  });

  try {
    globals();
    send("ready", { path: location.pathname });
  } catch (error) {
    send("pageLoaded", { path: location.pathname, message: String(error?.message || error) });
  }
})();
