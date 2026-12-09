(() => {
  const STORAGE_KEY = "memorylog_web_settings_v1";
  const IDB_NAME = "memorylog_web_db";
  const IDB_STORE = "kv";
  const DEFAULT_REPO = "kkubunge/MemoryLog-Data";
  const DEFAULT_BRANCH = "main";
  const CATEGORY_PRESETS = ["업무", "개인", "아이디어", "링크/자료", "쇼핑/할일", "일기"];
  const UNCATEGORIZED_LABEL = "미분류";

  const els = {
    syncStatusText: document.getElementById("syncStatusText"),
    autoSyncCheckbox: document.getElementById("autoSyncCheckbox"),
    syncBtn: document.getElementById("syncBtn"),
    newMemoBtn: document.getElementById("newMemoBtn"),
    bookmarkLoginBtn: document.getElementById("bookmarkLoginBtn"),
    phoneConnectBtn: document.getElementById("phoneConnectBtn"),
    settingsBtn: document.getElementById("settingsBtn"),
    themeBtn: document.getElementById("themeBtn"),
    searchInput: document.getElementById("searchInput"),
    filterBar: document.getElementById("filterBar"),
    categoryBar: document.getElementById("categoryBar"),
    groupByCategoryCheckbox: document.getElementById("groupByCategoryCheckbox"),
    tagBar: document.getElementById("tagBar"),
    memoList: document.getElementById("memoList"),
    emptyNotice: document.getElementById("emptyNotice"),
    openSettingsFromNotice: document.getElementById("openSettingsFromNotice"),
    memoDeviceBadge: document.getElementById("memoDeviceBadge"),
    memoTimeText: document.getElementById("memoTimeText"),
    pinnedInput: document.getElementById("pinnedInput"),
    copyAllBtn: document.getElementById("copyAllBtn"),
    deleteMemoBtn: document.getElementById("deleteMemoBtn"),
    categorySelect: document.getElementById("categorySelect"),
    addCategoryBtn: document.getElementById("addCategoryBtn"),
    formatSelect: document.getElementById("formatSelect"),
    mdModeGroup: document.getElementById("mdModeGroup"),
    mdToolbar: document.getElementById("mdToolbar"),
    editorBodyWrap: document.getElementById("editorBodyWrap"),
    mdPreview: document.getElementById("mdPreview"),
    titleInput: document.getElementById("titleInput"),
    contentInput: document.getElementById("contentInput"),
    tagsInput: document.getElementById("tagsInput"),
    dropZone: document.getElementById("dropZone"),
    imageFileInput: document.getElementById("imageFileInput"),
    imageGallery: document.getElementById("imageGallery"),
    saveMemoBtn: document.getElementById("saveMemoBtn"),
    settingsModal: document.getElementById("settingsModal"),
    cfgQuickCode: document.getElementById("cfgQuickCode"),
    applyQuickCodeBtn: document.getElementById("applyQuickCodeBtn"),
    cfgRepo: document.getElementById("cfgRepo"),
    cfgBranch: document.getElementById("cfgBranch"),
    cfgDeviceName: document.getElementById("cfgDeviceName"),
    cfgToken: document.getElementById("cfgToken"),
    cfgStatus: document.getElementById("cfgStatus"),
    testConnBtn: document.getElementById("testConnBtn"),
    saveSettingsBtn: document.getElementById("saveSettingsBtn"),
    phoneModal: document.getElementById("phoneModal"),
    bookmarkUrlOutput: document.getElementById("bookmarkUrlOutput"),
    applyHashBtn: document.getElementById("applyHashBtn"),
    copyBookmarkUrlBtn: document.getElementById("copyBookmarkUrlBtn"),
    setupCodeOutput: document.getElementById("setupCodeOutput"),
    copySetupCodeBtn: document.getElementById("copySetupCodeBtn"),
    openDeepLinkBtn: document.getElementById("openDeepLinkBtn"),
    lightboxModal: document.getElementById("lightboxModal"),
    lightboxTitle: document.getElementById("lightboxTitle"),
    lightboxImg: document.getElementById("lightboxImg"),
    lightboxDownload: document.getElementById("lightboxDownload"),
    toast: document.getElementById("toast"),
  };

  // UTF-8 안전 Base64 / Base64URL 인코더·디코더
  function bytesToBase64(bytes) {
    let binary = "";
    const chunk = 0x8000;
    for (let i = 0; i < bytes.length; i += chunk) {
      binary += String.fromCharCode(...bytes.subarray(i, i + chunk));
    }
    return btoa(binary);
  }

  function textToBase64(text) {
    return bytesToBase64(new TextEncoder().encode(text));
  }

  function base64ToText(b64) {
    const clean = b64.replace(/\s+/g, "");
    const binary = atob(clean);
    const bytes = new Uint8Array(binary.length);
    for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
    return new TextDecoder("utf-8").decode(bytes);
  }

  function toBase64Url(str) {
    return textToBase64(str).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
  }

  function decodeSetupCode(rawInput) {
    const trimmed = String(rawInput || "").trim();
    if (!trimmed) return null;

    let candidate = trimmed;
    if (/^memorylog:\/\//i.test(trimmed)) {
      const qIdx = trimmed.indexOf("?");
      if (qIdx < 0) return null;
      const params = new URLSearchParams(trimmed.slice(qIdx + 1));
      candidate = params.get("data") || "";
    } else if (trimmed.includes("#")) {
      const hashPart = trimmed.slice(trimmed.indexOf("#") + 1);
      const hashParams = new URLSearchParams(hashPart);
      candidate = hashParams.get("setup") || hashParams.get("data") || candidate;
    } else if (/^(setup|data)=/i.test(trimmed)) {
      const hashParams = new URLSearchParams(trimmed);
      candidate = hashParams.get("setup") || hashParams.get("data") || "";
    }

    if (!candidate) return null;
    try {
      candidate = decodeURIComponent(candidate).trim();
    } catch (_) {}

    if (candidate.startsWith("{")) {
      try {
        const obj = JSON.parse(candidate);
        if (obj.repo && obj.token) {
          return {
            repo: String(obj.repo).trim(),
            branch: String(obj.branch || DEFAULT_BRANCH).trim() || DEFAULT_BRANCH,
            token: String(obj.token).trim(),
          };
        }
      } catch (_) {}
      return null;
    }

    try {
      let norm = candidate.replace(/-/g, "+").replace(/_/g, "/");
      const mod = norm.length % 4;
      if (mod) norm += "=".repeat(4 - mod);
      const jsonStr = base64ToText(norm);
      const obj = JSON.parse(jsonStr);
      if (obj.repo && obj.token) {
        return {
          repo: String(obj.repo).trim(),
          branch: String(obj.branch || DEFAULT_BRANCH).trim() || DEFAULT_BRANCH,
          token: String(obj.token).trim(),
        };
      }
    } catch (_) {}
    return null;
  }

  function readSetupFromUrlHash() {
    const hash = window.location.hash || "";
    if (!hash) return null;
    return decodeSetupCode(hash);
  }

  // IndexedDB 백업 저장소 (localStorage 초기화 환경 대비)
  function openSettingsDb() {
    return new Promise((resolve, reject) => {
      if (!window.indexedDB) {
        reject(new Error("IndexedDB unavailable"));
        return;
      }
      const req = indexedDB.open(IDB_NAME, 1);
      req.onupgradeneeded = () => {
        const db = req.result;
        if (!db.objectStoreNames.contains(IDB_STORE)) {
          db.createObjectStore(IDB_STORE);
        }
      };
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => reject(req.error);
    });
  }

  async function idbGetSettings() {
    try {
      const db = await openSettingsDb();
      return await new Promise((resolve) => {
        const tx = db.transaction(IDB_STORE, "readonly");
        const req = tx.objectStore(IDB_STORE).get(STORAGE_KEY);
        req.onsuccess = () => resolve(req.result || null);
        req.onerror = () => resolve(null);
      });
    } catch (_) {
      return null;
    }
  }

  async function idbSetSettings(settings) {
    try {
      const db = await openSettingsDb();
      await new Promise((resolve) => {
        const tx = db.transaction(IDB_STORE, "readwrite");
        tx.objectStore(IDB_STORE).put(settings, STORAGE_KEY);
        tx.oncomplete = () => resolve();
        tx.onerror = () => resolve();
      });
    } catch (_) {}
  }

  function loadSettings() {
    const hashCfg = readSetupFromUrlHash();
    const localCfg = window.MEMORYLOG_LOCAL_CONFIG || {};
    let saved = {};
    try {
      saved = JSON.parse(localStorage.getItem(STORAGE_KEY) || "{}");
    } catch (_) {}

    const merged = {
      repo: hashCfg?.repo || saved.repo || localCfg.repo || DEFAULT_REPO,
      branch: hashCfg?.branch || saved.branch || localCfg.branch || DEFAULT_BRANCH,
      token: hashCfg?.token || saved.token || localCfg.token || "",
      deviceName: saved.deviceName || localCfg.deviceName || "내 PC",
      dark: Boolean(saved.dark),
    };

    if (hashCfg?.token) {
      try {
        localStorage.setItem(STORAGE_KEY, JSON.stringify(merged));
      } catch (_) {}
      idbSetSettings(merged);
    }
    return merged;
  }

  const state = {
    settings: loadSettings(),
    memos: [],
    memoShaById: new Map(),
    imageBlobUrls: new Map(),
    selectedMemoId: null,
    filter: "ALL",
    selectedCategory: null, // null = 전체, "" = 미분류, string = 해당 카테고리
    groupByCategory: false,
    customCategories: [],
    mdMode: "split",
    selectedTag: null,
    searchQuery: "",
    keptImages: [],
    removedImages: [],
    newImages: [], // { id, fileName, mimeType, sizeBytes, bytes, previewUrl }
    isSyncing: false,
  };

  function saveSettings(next) {
    state.settings = { ...state.settings, ...next };
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(state.settings));
    } catch (_) {}
    idbSetSettings(state.settings);
  }

  function showToast(msg) {
    els.toast.textContent = msg;
    els.toast.classList.remove("hidden");
    clearTimeout(showToast._timer);
    showToast._timer = setTimeout(() => els.toast.classList.add("hidden"), 2600);
  }

  function normalizeRepo(repo) {
    return String(repo || "")
      .trim()
      .replace(/^https?:\/\/github\.com\//i, "")
      .replace(/\.git$/i, "")
      .replace(/^\/+|\/+$/g, "");
  }

  function encodePath(path) {
    return path
      .replace(/^\/+/, "")
      .split("/")
      .map((seg) => encodeURIComponent(seg))
      .join("/");
  }

  async function ghFetch(url, options = {}) {
    const token = state.settings.token.trim();
    const headers = {
      Authorization: `Bearer ${token}`,
      Accept: options.accept || "application/vnd.github+json",
      "X-GitHub-Api-Version": "2022-11-28",
      ...(options.headers || {}),
    };
    const resp = await fetch(url, { cache: "no-store", ...options, headers });
    if (!resp.ok) {
      let msg = `HTTP ${resp.status}`;
      try {
        const errJson = await resp.json();
        if (errJson.message) msg += `: ${errJson.message}`;
      } catch (_) {}
      throw new Error(msg);
    }
    return resp;
  }

  async function fetchFileSha(repo, branch, path) {
    try {
      const url = `https://api.github.com/repos/${repo}/contents/${encodePath(path)}?ref=${encodeURIComponent(branch)}`;
      const resp = await ghFetch(url);
      const data = await resp.json();
      return data.sha || null;
    } catch (_) {
      return null;
    }
  }

  async function putRepoFile(path, bytes, message, existingSha = null) {
    const repo = normalizeRepo(state.settings.repo);
    const branch = state.settings.branch.trim() || "main";
    const url = `https://api.github.com/repos/${repo}/contents/${encodePath(path)}`;
    const sha = existingSha || (await fetchFileSha(repo, branch, path));
    const body = {
      message,
      content: bytesToBase64(bytes),
      branch,
      ...(sha ? { sha } : {}),
    };
    const resp = await ghFetch(url, {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body),
    });
    const json = await resp.json();
    return json.content?.sha || "";
  }

  async function deleteRepoFile(path, knownSha, message) {
    const repo = normalizeRepo(state.settings.repo);
    const branch = state.settings.branch.trim() || "main";
    let sha = knownSha || (await fetchFileSha(repo, branch, path));
    if (!sha) return;

    const url = `https://api.github.com/repos/${repo}/contents/${encodePath(path)}`;
    const token = state.settings.token.trim();
    const sendDelete = (targetSha) =>
      fetch(url, {
        method: "DELETE",
        cache: "no-store",
        headers: {
          Authorization: `Bearer ${token}`,
          Accept: "application/vnd.github+json",
          "X-GitHub-Api-Version": "2022-11-28",
          "Content-Type": "application/json",
        },
        body: JSON.stringify({ message, sha: targetSha, branch }),
      });

    let resp = await sendDelete(sha);
    if (resp.status === 404) {
      // 이미 원격에서 삭제된 파일은 성공으로 간주
      return;
    }
    if (resp.status === 409 || resp.status === 422) {
      const freshSha = await fetchFileSha(repo, branch, path);
      if (!freshSha) return;
      resp = await sendDelete(freshSha);
      if (resp.status === 404) return;
    }
    if (!resp.ok) {
      let msg = `HTTP ${resp.status}`;
      try {
        const errJson = await resp.json();
        if (errJson.message) msg += `: ${errJson.message}`;
      } catch (_) {}
      throw new Error(msg);
    }
  }

  async function syncNow(silent = false) {
    if (state.isSyncing) return;
    if (!state.settings.token.trim()) {
      els.emptyNotice.classList.remove("hidden");
      els.syncStatusText.textContent = "GitHub 연결 설정 필요";
      return;
    }

    els.emptyNotice.classList.add("hidden");
    state.isSyncing = true;
    els.syncBtn.disabled = true;
    els.syncStatusText.textContent = "동기화 중...";

    try {
      const repo = normalizeRepo(state.settings.repo);
      const branch = state.settings.branch.trim() || "main";
      const refResp = await ghFetch(`https://api.github.com/repos/${repo}/git/ref/heads/${encodeURIComponent(branch)}`);
      const refData = await refResp.json();
      const commitSha = refData.object?.sha;
      if (!commitSha) throw new Error("브랜치 커밋을 찾을 수 없습니다.");

      const treeResp = await ghFetch(`https://api.github.com/repos/${repo}/git/trees/${commitSha}?recursive=1`);
      const treeData = await treeResp.json();
      const entries = treeData.tree || [];

      const memoEntries = entries.filter((e) => e.type === "blob" && e.path.startsWith("memos/") && e.path.endsWith(".json"));
      const imageShaMap = new Map();
      entries
        .filter((e) => e.type === "blob" && e.path.startsWith("images/"))
        .forEach((e) => imageShaMap.set(e.path, e.sha));

      const nextMemos = [];
      const nextShaMap = new Map();

      await Promise.all(
        memoEntries.map(async (entry) => {
          const id = entry.path.replace(/^memos\//, "").replace(/\.json$/, "");
          const existingMemo = state.memos.find((m) => m.id === id);
          if (existingMemo && state.memoShaById.get(id) === entry.sha) {
            nextMemos.push(existingMemo);
            nextShaMap.set(id, entry.sha);
            return;
          }
          const blobResp = await ghFetch(`https://api.github.com/repos/${repo}/git/blobs/${entry.sha}`);
          const blobData = await blobResp.json();
          const memo = JSON.parse(base64ToText(blobData.content || ""));
          if (Array.isArray(memo.images)) {
            memo.images = memo.images.map((img) => ({
              ...img,
              sha: imageShaMap.get(img.path) || img.sha || "",
            }));
          }
          nextMemos.push(memo);
          nextShaMap.set(id, entry.sha);
        })
      );

      nextMemos.sort((a, b) => Number(b.pinned) - Number(a.pinned) || (b.updatedAt || 0) - (a.updatedAt || 0));
      state.memos = nextMemos;
      state.memoShaById = nextShaMap;

      const nowStr = new Date().toLocaleTimeString("ko-KR", { hour: "2-digit", minute: "2-digit" });
      els.syncStatusText.textContent = `최근 동기화: ${nowStr} · ${nextMemos.length}건`;

      const editorIsBlank =
        !state.selectedMemoId &&
        !els.titleInput.value.trim() &&
        !els.contentInput.value.trim() &&
        !state.newImages.length;

      if (editorIsBlank && nextMemos.length > 0) {
        const preferred = nextMemos.find((m) => m.id !== "welcome_memo") || nextMemos[0];
        loadMemoIntoEditor(preferred);
      } else {
        renderMemoList();
      }

      if (!silent) showToast(`동기화 완료 (${nextMemos.length}건)`);
    } catch (err) {
      els.syncStatusText.textContent = `동기화 오류: ${err.message}`;
      if (!silent) showToast(`동기화 실패: ${err.message}`);
    } finally {
      state.isSyncing = false;
      els.syncBtn.disabled = false;
    }
  }

  async function fetchImageBlobUrl(imgRef) {
    const cacheKey = `${imgRef.path}:${imgRef.sha || ""}`;
    if (state.imageBlobUrls.has(cacheKey)) {
      return state.imageBlobUrls.get(cacheKey);
    }
    const repo = normalizeRepo(state.settings.repo);
    const branch = state.settings.branch.trim() || "main";
    const url = imgRef.sha
      ? `https://api.github.com/repos/${repo}/git/blobs/${imgRef.sha}`
      : `https://api.github.com/repos/${repo}/contents/${encodePath(imgRef.path)}?ref=${encodeURIComponent(branch)}`;
    const resp = await ghFetch(url, { accept: "application/vnd.github.raw+json" });
    const blob = await resp.blob();
    const objUrl = URL.createObjectURL(blob);
    state.imageBlobUrls.set(cacheKey, objUrl);
    return objUrl;
  }

  async function resizeImageFile(file) {
    const bitmap = await createImageBitmap(file);
    const maxDim = 1600;
    const scale = Math.min(1, maxDim / Math.max(bitmap.width, bitmap.height));
    const width = Math.max(1, Math.round(bitmap.width * scale));
    const height = Math.max(1, Math.round(bitmap.height * scale));

    const canvas = document.createElement("canvas");
    canvas.width = width;
    canvas.height = height;
    const ctx = canvas.getContext("2d");
    ctx.drawImage(bitmap, 0, 0, width, height);
    bitmap.close();

    const blob = await new Promise((resolve) => canvas.toBlob(resolve, "image/jpeg", 0.82));
    const buffer = await blob.arrayBuffer();
    const bytes = new Uint8Array(buffer);
    const baseName = (file.name || "pasted_image").replace(/\.[^.]+$/, "") + ".jpg";
    const id = `img_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;
    return {
      id,
      fileName: baseName,
      mimeType: "image/jpeg",
      sizeBytes: bytes.length,
      bytes,
      previewUrl: URL.createObjectURL(blob),
    };
  }

  async function addFilesToEditor(files) {
    const imageFiles = Array.from(files).filter((f) => f.type.startsWith("image/"));
    if (!imageFiles.length) return;
    for (const file of imageFiles) {
      try {
        const resized = await resizeImageFile(file);
        state.newImages.push(resized);
      } catch (err) {
        showToast(`이미지 처리 실패: ${err.message}`);
      }
    }
    renderEditorImages();
  }

  function getAllCategories() {
    const set = new Set([...CATEGORY_PRESETS, ...state.customCategories]);
    state.memos.forEach((m) => {
      const cat = (m.category || "").trim();
      if (cat) set.add(cat);
    });
    return [...set];
  }

  function renderCategorySelect(selectedValue = "") {
    const currentVal = selectedValue.trim();
    const cats = getAllCategories();
    if (currentVal && !cats.includes(currentVal)) cats.push(currentVal);

    els.categorySelect.innerHTML = "";
    const noneOpt = document.createElement("option");
    noneOpt.value = "";
    noneOpt.textContent = UNCATEGORIZED_LABEL;
    els.categorySelect.appendChild(noneOpt);

    cats.forEach((cat) => {
      const opt = document.createElement("option");
      opt.value = cat;
      opt.textContent = cat;
      els.categorySelect.appendChild(opt);
    });
    els.categorySelect.value = currentVal;
  }

  function renderMemoList() {
    const q = state.searchQuery.trim().toLowerCase();
    const allTags = [...new Set(state.memos.flatMap((m) => m.tags || []))].sort();

    // 카테고리 바 렌더링 (메모가 있는 카테고리 + 건수)
    const catCounts = new Map();
    state.memos.forEach((m) => {
      const c = (m.category || "").trim();
      catCounts.set(c, (catCounts.get(c) || 0) + 1);
    });
    const sortedCats = [...catCounts.keys()].sort((a, b) => {
      if (!a && b) return 1;
      if (a && !b) return -1;
      const idxA = CATEGORY_PRESETS.indexOf(a);
      const idxB = CATEGORY_PRESETS.indexOf(b);
      if (idxA !== -1 && idxB !== -1) return idxA - idxB;
      if (idxA !== -1) return -1;
      if (idxB !== -1) return 1;
      return a.localeCompare(b, "ko");
    });

    els.categoryBar.innerHTML = "";
    const allCatBtn = document.createElement("button");
    allCatBtn.className = `chip ${state.selectedCategory === null ? "active" : ""}`;
    allCatBtn.textContent = `전체 (${state.memos.length})`;
    allCatBtn.onclick = () => {
      state.selectedCategory = null;
      renderMemoList();
    };
    els.categoryBar.appendChild(allCatBtn);

    sortedCats.forEach((catKey) => {
      const btn = document.createElement("button");
      btn.className = `chip ${state.selectedCategory === catKey ? "active" : ""}`;
      btn.textContent = `📁 ${catKey || UNCATEGORIZED_LABEL} (${catCounts.get(catKey)})`;
      btn.onclick = () => {
        state.selectedCategory = state.selectedCategory === catKey ? null : catKey;
        renderMemoList();
      };
      els.categoryBar.appendChild(btn);
    });

    els.tagBar.innerHTML = "";
    allTags.forEach((tag) => {
      const btn = document.createElement("button");
      btn.className = `chip ${state.selectedTag === tag ? "active" : ""}`;
      btn.textContent = `#${tag}`;
      btn.onclick = () => {
        state.selectedTag = state.selectedTag === tag ? null : tag;
        renderMemoList();
      };
      els.tagBar.appendChild(btn);
    });

    const filtered = state.memos.filter((m) => {
      if (state.filter === "PINNED" && !m.pinned) return false;
      if (state.filter === "WITH_IMAGE" && !(m.images && m.images.length)) return false;
      if (state.filter === "MOBILE" && (m.deviceType || "").toUpperCase() !== "MOBILE") return false;
      if (state.filter === "PC" && (m.deviceType || "").toUpperCase() !== "PC") return false;
      if (state.selectedCategory !== null) {
        const mc = (m.category || "").trim();
        if (mc !== state.selectedCategory) return false;
      }
      if (state.selectedTag && !(m.tags || []).includes(state.selectedTag)) return false;
      if (q) {
        const hay = `${m.title || ""} ${m.content || ""} ${m.category || ""} ${m.deviceName || ""} ${(m.tags || []).join(" ")}`.toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });

    els.memoList.innerHTML = "";
    if (!filtered.length) {
      const empty = document.createElement("div");
      empty.className = "muted";
      empty.style.padding = "24px 8px";
      empty.style.textAlign = "center";
      empty.textContent = "표시할 메모가 없습니다.";
      els.memoList.appendChild(empty);
      return;
    }

    function appendMemoCard(memo) {
      const item = document.createElement("div");
      item.className = `memo-item ${state.selectedMemoId === memo.id ? "selected" : ""}`;
      const devIcon = (memo.deviceType || "").toUpperCase() === "PC" ? "💻" : "📱";
      const pinMark = memo.pinned ? "📌 " : "";
      const mdBadge = (memo.format || "TEXT").toUpperCase() === "MARKDOWN" ? `<span class="md-badge">MD</span>` : "";
      const catBadge = memo.category ? `<span class="cat-badge">${escapeHtml(memo.category)}</span>` : "";
      const imgCount = memo.images?.length ? ` · 🖼 ${memo.images.length}` : "";
      const previewSource = (memo.format || "TEXT").toUpperCase() === "MARKDOWN"
        ? stripMarkdownPreview(memo.content || "")
        : (memo.content || "");
      const timeStr = new Date(memo.updatedAt || memo.createdAt || Date.now()).toLocaleString("ko-KR", {
        month: "2-digit",
        day: "2-digit",
        hour: "2-digit",
        minute: "2-digit",
      });

      item.innerHTML = `
        <div class="memo-item-top">
          <span>${pinMark}${devIcon} ${escapeHtml(memo.deviceName || memo.deviceType || "Device")}${mdBadge}${catBadge}${imgCount}</span>
          <span>${timeStr}</span>
        </div>
        <div class="memo-item-title">${escapeHtml(memo.title || "(제목 없음)")}</div>
        <div class="memo-item-preview">${escapeHtml(previewSource)}</div>
      `;
      item.onclick = () => loadMemoIntoEditor(memo);
      els.memoList.appendChild(item);
    }

    if (state.groupByCategory) {
      const groups = new Map();
      filtered.forEach((m) => {
        const key = (m.category || "").trim();
        if (!groups.has(key)) groups.set(key, []);
        groups.get(key).push(m);
      });
      const keys = [...groups.keys()].sort((a, b) => {
        if (!a && b) return 1;
        if (a && !b) return -1;
        const idxA = CATEGORY_PRESETS.indexOf(a);
        const idxB = CATEGORY_PRESETS.indexOf(b);
        if (idxA !== -1 && idxB !== -1) return idxA - idxB;
        if (idxA !== -1) return -1;
        if (idxB !== -1) return 1;
        return a.localeCompare(b, "ko");
      });
      keys.forEach((key) => {
        const list = groups.get(key);
        const header = document.createElement("div");
        header.className = "category-section-header";
        header.innerHTML = `<span>📁 ${escapeHtml(key || UNCATEGORIZED_LABEL)}</span><span class="muted">${list.length}건</span>`;
        els.memoList.appendChild(header);
        list.forEach(appendMemoCard);
      });
    } else {
      filtered.forEach(appendMemoCard);
    }
  }

  function loadMemoIntoEditor(memo) {
    if (!memo) {
      state.selectedMemoId = null;
      state.keptImages = [];
      state.removedImages = [];
      state.newImages = [];
      els.memoDeviceBadge.textContent = `💻 ${state.settings.deviceName || "내 PC"}`;
      els.memoTimeText.textContent = "새 메모 작성";
      renderCategorySelect(state.selectedCategory || "");
      els.formatSelect.value = "TEXT";
      els.titleInput.value = "";
      els.contentInput.value = "";
      els.tagsInput.value = "";
      els.pinnedInput.checked = false;
      els.deleteMemoBtn.classList.add("hidden");
    } else {
      state.selectedMemoId = memo.id;
      state.keptImages = [...(memo.images || [])];
      state.removedImages = [];
      state.newImages = [];
      const devIcon = (memo.deviceType || "").toUpperCase() === "PC" ? "💻" : "📱";
      els.memoDeviceBadge.textContent = `${devIcon} ${memo.deviceName || memo.deviceType}`;
      els.memoTimeText.textContent = new Date(memo.updatedAt || memo.createdAt).toLocaleString("ko-KR");
      renderCategorySelect(memo.category || "");
      els.formatSelect.value = (memo.format || "TEXT").toUpperCase() === "MARKDOWN" ? "MARKDOWN" : "TEXT";
      els.titleInput.value = memo.title || "";
      els.contentInput.value = memo.content || "";
      els.tagsInput.value = (memo.tags || []).join(", ");
      els.pinnedInput.checked = Boolean(memo.pinned);
      els.deleteMemoBtn.classList.remove("hidden");
    }
    syncMarkdownEditorUi();
    renderMemoList();
    renderEditorImages();
  }

  function renderEditorImages() {
    els.imageGallery.innerHTML = "";
    state.keptImages.forEach((imgRef, idx) => {
      const box = document.createElement("div");
      box.className = "thumb-box";
      const imgEl = document.createElement("img");
      imgEl.alt = imgRef.fileName;
      box.appendChild(imgEl);

      fetchImageBlobUrl(imgRef)
        .then((url) => {
          imgEl.src = url;
          imgEl.onclick = () => openLightbox(imgRef.fileName, url);
        })
        .catch(() => {});

      const rmBtn = document.createElement("button");
      rmBtn.className = "thumb-remove";
      rmBtn.textContent = "✕";
      rmBtn.onclick = () => {
        state.keptImages.splice(idx, 1);
        state.removedImages.push(imgRef);
        renderEditorImages();
      };
      box.appendChild(rmBtn);
      els.imageGallery.appendChild(box);
    });

    state.newImages.forEach((att, idx) => {
      const box = document.createElement("div");
      box.className = "thumb-box";
      const imgEl = document.createElement("img");
      imgEl.src = att.previewUrl;
      imgEl.alt = att.fileName;
      imgEl.onclick = () => openLightbox(att.fileName, att.previewUrl);
      box.appendChild(imgEl);

      const rmBtn = document.createElement("button");
      rmBtn.className = "thumb-remove";
      rmBtn.textContent = "✕";
      rmBtn.onclick = () => {
        state.newImages.splice(idx, 1);
        renderEditorImages();
      };
      box.appendChild(rmBtn);
      els.imageGallery.appendChild(box);
    });
  }

  function openLightbox(title, url) {
    els.lightboxTitle.textContent = title || "이미지";
    els.lightboxImg.src = url;
    els.lightboxDownload.href = url;
    els.lightboxDownload.download = title || "memorylog_image.jpg";
    els.lightboxModal.classList.remove("hidden");
  }

  async function saveCurrentMemo() {
    if (!state.settings.token.trim()) {
      openSettingsModal();
      showToast("먼저 GitHub 연결 설정을 완료하세요.");
      return;
    }

    const title = els.titleInput.value.trim();
    const content = els.contentInput.value.trim();
    if (!title && !content && !state.keptImages.length && !state.newImages.length) {
      showToast("저장할 내용을 입력해 주세요.");
      return;
    }

    els.saveMemoBtn.disabled = true;
    els.saveMemoBtn.textContent = "저장 중...";

    try {
      const existing = state.memos.find((m) => m.id === state.selectedMemoId);
      const now = Date.now();
      const memoId = existing?.id || `memo_${now}_${Math.random().toString(36).slice(2, 7)}`;

      const uploadedImages = [...state.keptImages];
      for (const att of state.newImages) {
        const path = `images/${memoId}/${att.id}.jpg`;
        const sha = await putRepoFile(path, att.bytes, `Upload image ${att.fileName} for ${memoId}`);
        uploadedImages.push({
          id: att.id,
          path,
          fileName: att.fileName,
          mimeType: att.mimeType,
          sizeBytes: att.sizeBytes,
          sha,
        });
      }

      for (const rem of state.removedImages) {
        await deleteRepoFile(rem.path, rem.sha, `Remove image ${rem.fileName} from ${memoId}`).catch(() => {});
      }

      const tags = els.tagsInput.value
        .split(/[,#]/)
        .map((t) => t.trim())
        .filter(Boolean);

      const memoObj = {
        id: memoId,
        title,
        content,
        format: els.formatSelect.value === "MARKDOWN" ? "MARKDOWN" : "TEXT",
        category: (els.categorySelect.value || "").trim(),
        deviceName: existing ? existing.deviceName : state.settings.deviceName || "내 PC",
        deviceType: existing ? existing.deviceType : "PC",
        pinned: els.pinnedInput.checked,
        tags: [...new Set(tags)],
        images: uploadedImages,
        createdAt: existing?.createdAt || now,
        updatedAt: now,
      };

      const memoBytes = new TextEncoder().encode(JSON.stringify(memoObj, null, 2));
      const newSha = await putRepoFile(
        `memos/${memoId}.json`,
        memoBytes,
        existing ? `Update memo ${memoId}` : `Create memo ${memoId}`,
        state.memoShaById.get(memoId) || null
      );

      state.memoShaById.set(memoId, newSha);
      const idx = state.memos.findIndex((m) => m.id === memoId);
      if (idx >= 0) state.memos[idx] = memoObj;
      else state.memos.unshift(memoObj);

      state.memos.sort((a, b) => Number(b.pinned) - Number(a.pinned) || (b.updatedAt || 0) - (a.updatedAt || 0));
      loadMemoIntoEditor(memoObj);
      showToast("저장 및 동기화 완료!");
    } catch (err) {
      showToast(`저장 실패: ${err.message}`);
    } finally {
      els.saveMemoBtn.disabled = false;
      els.saveMemoBtn.textContent = "저장 및 동기화";
    }
  }

  async function deleteCurrentMemo() {
    const memo = state.memos.find((m) => m.id === state.selectedMemoId);
    if (!memo || els.deleteMemoBtn.disabled) return;
    if (!confirm("이 메모와 첨부된 이미지를 모두 삭제할까요?")) return;

    els.deleteMemoBtn.disabled = true;
    els.deleteMemoBtn.textContent = "삭제 중...";
    try {
      for (const img of memo.images || []) {
        await deleteRepoFile(img.path, img.sha, `Delete image ${img.fileName}`).catch(() => {});
      }
      await deleteRepoFile(`memos/${memo.id}.json`, state.memoShaById.get(memo.id), `Delete memo ${memo.id}`);
      state.memos = state.memos.filter((m) => m.id !== memo.id);
      state.memoShaById.delete(memo.id);
      loadMemoIntoEditor(null);
      showToast("메모를 삭제했습니다.");
    } catch (err) {
      showToast(`삭제 실패: ${err.message}`);
    } finally {
      els.deleteMemoBtn.disabled = false;
      els.deleteMemoBtn.textContent = "삭제";
    }
  }

  function buildSetupCode() {
    const payload = {
      repo: normalizeRepo(state.settings.repo),
      branch: state.settings.branch.trim() || "main",
      token: state.settings.token.trim(),
    };
    return toBase64Url(JSON.stringify(payload));
  }

  function buildBookmarkUrl(code) {
    const base = window.location.href.split("#")[0];
    return `${base}#setup=${encodeURIComponent(code)}`;
  }

  function openSettingsModal() {
    els.cfgQuickCode.value = "";
    els.cfgRepo.value = state.settings.repo;
    els.cfgBranch.value = state.settings.branch;
    els.cfgDeviceName.value = state.settings.deviceName;
    els.cfgToken.value = state.settings.token;
    els.cfgStatus.textContent = "";
    els.settingsModal.classList.remove("hidden");
  }

  function openPhoneModal() {
    if (!state.settings.token.trim()) {
      showToast("먼저 GitHub 연결 설정을 저장해 주세요.");
      openSettingsModal();
      return;
    }
    const code = buildSetupCode();
    const deepLink = `memorylog://setup?data=${encodeURIComponent(code)}`;
    els.bookmarkUrlOutput.value = buildBookmarkUrl(code);
    els.setupCodeOutput.value = deepLink;
    els.openDeepLinkBtn.href = deepLink;
    els.phoneModal.classList.remove("hidden");
  }

  function escapeHtml(str) {
    return String(str)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");
  }

  function stripMarkdownPreview(md) {
    return String(md || "")
      .replace(/\r\n/g, "\n")
      .replace(/```[\s\S]*?```/g, "[코드 블록]")
      .replace(/\[([^\]]+)\]\(([^)]+)\)/g, "$1")
      .replace(/^#{1,6}\s+/gm, "")
      .replace(/^>\s?/gm, "")
      .replace(/^[-*]\s+\[[ xX]\]\s*/gm, "☑ ")
      .replace(/\*\*([^*]+)\*\*/g, "$1")
      .replace(/~~([^~]+)~~/g, "$1")
      .replace(/`/g, "")
      .trim();
  }

  function renderInlineMarkdown(raw) {
    let out = escapeHtml(raw);
    out = out.replace(/&lt;br\s*\/?&gt;/gi, "<br />");
    out = out.replace(/`([^`]+)`/g, (_, code) => `<code>${code}</code>`);
    out = out.replace(/\[([^\]]+)\]\((https?:\/\/[^)\s]+)\)/g, (_, label, url) => {
      return `<a href="${url}" target="_blank" rel="noopener noreferrer">${label}</a>`;
    });
    out = out.replace(/(^|[^"'>])(https?:\/\/[^\s<]+)/g, (_, lead, url) => {
      return `${lead}<a href="${url}" target="_blank" rel="noopener noreferrer">${url}</a>`;
    });
    out = out.replace(/\*\*([^*]+)\*\*/g, "<strong>$1</strong>");
    out = out.replace(/~~([^~]+)~~/g, "<del>$1</del>");
    out = out.replace(/\*([^*\n]+)\*/g, "<em>$1</em>");
    return out;
  }

  function renderMarkdownHtml(markdown) {
    const lines = String(markdown || "").replace(/\r\n/g, "\n").split("\n");
    const html = [];
    let i = 0;

    while (i < lines.length) {
      const line = lines[i];
      const trimmed = line.trim();
      if (!trimmed) {
        i++;
        continue;
      }

      if (trimmed.startsWith("```")) {
        const codeLines = [];
        i++;
        while (i < lines.length && !lines[i].trim().startsWith("```")) {
          codeLines.push(escapeHtml(lines[i]));
          i++;
        }
        if (i < lines.length) i++;
        html.push(`<pre><code>${codeLines.join("\n")}</code></pre>`);
        continue;
      }

      if (/^([-*_])\1{2,}\s*$/.test(trimmed)) {
        html.push("<hr />");
        i++;
        continue;
      }

      const hMatch = trimmed.match(/^(#{1,3})\s+(.+)$/);
      if (hMatch) {
        const lvl = hMatch[1].length;
        html.push(`<h${lvl}>${renderInlineMarkdown(hMatch[2])}</h${lvl}>`);
        i++;
        continue;
      }

      if (trimmed.includes("|") && i + 1 < lines.length && /^\|?(\s*:?-{3,}:?\s*\|)+\s*:?-{3,}:?\s*\|?$/.test(lines[i + 1].trim())) {
        const parseRow = (r) => r.trim().replace(/^\|/, "").replace(/\|$/, "").split("|").map((c) => c.trim());
        const headers = parseRow(trimmed);
        i += 2;
        const rows = [];
        while (i < lines.length && lines[i].trim().includes("|")) {
          rows.push(parseRow(lines[i]));
          i++;
        }
        const ths = headers.map((h) => `<th>${renderInlineMarkdown(h)}</th>`).join("");
        const trs = rows
          .map((r) => `<tr>${headers.map((_, idx) => `<td>${renderInlineMarkdown(r[idx] || "")}</td>`).join("")}</tr>`)
          .join("");
        html.push(`<table><thead><tr>${ths}</tr></thead><tbody>${trs}</tbody></table>`);
        continue;
      }

      if (trimmed.startsWith(">")) {
        const qLines = [];
        while (i < lines.length && lines[i].trim().startsWith(">")) {
          qLines.push(renderInlineMarkdown(lines[i].trim().replace(/^>\s?/, "")));
          i++;
        }
        html.push(`<blockquote>${qLines.join("<br />")}</blockquote>`);
        continue;
      }

      if (/^[-*]\s+\[([ xX])\]\s*(.*)$/.test(trimmed) || /^[-*+]\s+(.+)$/.test(trimmed)) {
        const items = [];
        while (i < lines.length) {
          const t = lines[i].trim();
          const cm = t.match(/^[-*]\s+\[([ xX])\]\s*(.*)$/);
          if (cm) {
            const done = cm[1].toLowerCase() === "x";
            items.push(
              `<li class="md-check-item ${done ? "done" : ""}"><input type="checkbox" data-line="${i}" ${done ? "checked" : ""} /><span>${renderInlineMarkdown(cm[2])}</span></li>`
            );
            i++;
            continue;
          }
          const bm = t.match(/^[-*+]\s+(.+)$/);
          if (bm) {
            items.push(`<li>${renderInlineMarkdown(bm[1])}</li>`);
            i++;
            continue;
          }
          break;
        }
        html.push(`<ul>${items.join("")}</ul>`);
        continue;
      }

      if (/^\d+\.\s+(.+)$/.test(trimmed)) {
        const items = [];
        while (i < lines.length) {
          const nm = lines[i].trim().match(/^\d+\.\s+(.+)$/);
          if (!nm) break;
          items.push(`<li>${renderInlineMarkdown(nm[1])}</li>`);
          i++;
        }
        html.push(`<ol>${items.join("")}</ol>`);
        continue;
      }

      const pLines = [];
      while (i < lines.length) {
        const cur = lines[i].trim();
        if (!cur || cur.startsWith("```") || cur.startsWith(">") || /^#{1,3}\s+/.test(cur) || /^[-*+]\s+/.test(cur) || /^\d+\.\s+/.test(cur) || /^([-*_])\1{2,}\s*$/.test(cur)) {
          break;
        }
        pLines.push(renderInlineMarkdown(lines[i]));
        i++;
      }
      html.push(`<p>${pLines.join("<br />")}</p>`);
    }

    return html.join("") || `<p class="muted">(미리보기 내용이 없습니다)</p>`;
  }

  function updateMarkdownPreview() {
    if (els.formatSelect.value !== "MARKDOWN") return;
    els.mdPreview.innerHTML = renderMarkdownHtml(els.contentInput.value);
    els.mdPreview.querySelectorAll('input[type="checkbox"][data-line]').forEach((cb) => {
      cb.onchange = () => {
        const lineIdx = Number(cb.dataset.line);
        const lines = els.contentInput.value.replace(/\r\n/g, "\n").split("\n");
        if (lineIdx >= 0 && lineIdx < lines.length) {
          lines[lineIdx] = cb.checked
            ? lines[lineIdx].replace("[ ]", "[x]")
            : lines[lineIdx].replace(/\[[xX]\]/, "[ ]");
          els.contentInput.value = lines.join("\n");
          updateMarkdownPreview();
        }
      };
    });
  }

  function syncMarkdownEditorUi() {
    const isMd = els.formatSelect.value === "MARKDOWN";
    els.mdModeGroup.classList.toggle("hidden", !isMd);
    els.mdToolbar.classList.toggle("hidden", !isMd || state.mdMode === "preview");
    els.editorBodyWrap.classList.toggle("split", isMd && state.mdMode === "split");

    if (!isMd) {
      els.contentInput.classList.remove("hidden");
      els.mdPreview.classList.add("hidden");
      els.contentInput.placeholder = "여기에 메모를 입력하거나, Ctrl+V로 이미지(스크린샷)를 바로 붙여넣으세요...";
      return;
    }

    els.contentInput.placeholder = "# 제목, **굵게**, - [ ] 체크리스트, ```코드``` 형식으로 작성하세요...";
    els.contentInput.classList.toggle("hidden", state.mdMode === "preview");
    els.mdPreview.classList.toggle("hidden", state.mdMode === "edit");
    updateMarkdownPreview();
  }

  function applyMarkdownToolbarAction(action) {
    const ta = els.contentInput;
    const val = ta.value;
    const start = ta.selectionStart || 0;
    const end = ta.selectionEnd || 0;
    const sel = val.slice(start, end);

    const wrap = (pre, suf, ph) => {
      const inner = sel || ph;
      ta.value = val.slice(0, start) + pre + inner + suf + val.slice(end);
      ta.focus();
      ta.setSelectionRange(start + pre.length, start + pre.length + inner.length);
    };
    const prefixLine = (pre) => {
      const lineStart = val.lastIndexOf("\n", Math.max(0, start - 1)) + 1;
      ta.value = val.slice(0, lineStart) + pre + val.slice(lineStart);
      ta.focus();
      ta.setSelectionRange(start + pre.length, start + pre.length);
    };

    switch (action) {
      case "h1": prefixLine("# "); break;
      case "h2": prefixLine("## "); break;
      case "bold": wrap("**", "**", "텍스트"); break;
      case "italic": wrap("*", "*", "텍스트"); break;
      case "strike": wrap("~~", "~~", "텍스트"); break;
      case "bullet": prefixLine("- "); break;
      case "check": prefixLine("- [ ] "); break;
      case "quote": prefixLine("> "); break;
      case "code": wrap("`", "`", "code"); break;
      case "codeblock": wrap("\n```\n", "\n```\n", "code"); break;
      case "table": wrap("\n| 항목 | 내용 |\n| --- | --- |\n| ", " | 값 |\n", "키"); break;
      case "link": wrap("[", "](https://)", "링크 텍스트"); break;
      case "hr": prefixLine("\n---\n"); break;
    }
    updateMarkdownPreview();
  }

  // 이벤트 바인딩
  els.syncBtn.onclick = () => syncNow(false);
  els.newMemoBtn.onclick = () => loadMemoIntoEditor(null);
  els.saveMemoBtn.onclick = saveCurrentMemo;
  els.deleteMemoBtn.onclick = deleteCurrentMemo;
  els.settingsBtn.onclick = openSettingsModal;
  els.openSettingsFromNotice.onclick = openSettingsModal;
  els.phoneConnectBtn.onclick = openPhoneModal;
  els.bookmarkLoginBtn.onclick = openPhoneModal;

  els.groupByCategoryCheckbox.onchange = (e) => {
    state.groupByCategory = e.target.checked;
    renderMemoList();
  };

  els.addCategoryBtn.onclick = () => {
    const name = prompt("새 카테고리 이름을 입력하세요:");
    const trimmed = (name || "").trim();
    if (!trimmed) return;
    if (!state.customCategories.includes(trimmed)) {
      state.customCategories.push(trimmed);
    }
    renderCategorySelect(trimmed);
  };

  els.formatSelect.onchange = syncMarkdownEditorUi;
  els.contentInput.addEventListener("input", updateMarkdownPreview);

  els.mdModeGroup.querySelectorAll("[data-md-mode]").forEach((btn) => {
    btn.onclick = () => {
      els.mdModeGroup.querySelectorAll("[data-md-mode]").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      state.mdMode = btn.dataset.mdMode;
      syncMarkdownEditorUi();
    };
  });

  els.mdToolbar.querySelectorAll("[data-md-action]").forEach((btn) => {
    btn.onclick = () => applyMarkdownToolbarAction(btn.dataset.mdAction);
  });

  els.applyQuickCodeBtn.onclick = () => {
    const decoded = decodeSetupCode(els.cfgQuickCode.value);
    if (!decoded) {
      els.cfgStatus.textContent = "올바른 설정 코드(memorylog://setup?data=...)가 아닙니다.";
      return;
    }
    els.cfgRepo.value = decoded.repo;
    els.cfgBranch.value = decoded.branch;
    els.cfgToken.value = decoded.token;
    els.cfgStatus.textContent = "설정 코드를 불러왔습니다. [저장 후 동기화]를 눌러주세요.";
  };

  els.applyHashBtn.onclick = () => {
    const code = buildSetupCode();
    window.location.hash = `setup=${encodeURIComponent(code)}`;
    showToast("주소창에 적용되었습니다! 지금 Ctrl+D로 북마크하세요.");
  };

  els.copyBookmarkUrlBtn.onclick = async () => {
    await navigator.clipboard.writeText(els.bookmarkUrlOutput.value);
    showToast("자동 로그인 북마크 URL을 복사했습니다.");
  };

  els.copyAllBtn.onclick = async () => {
    const text = [els.titleInput.value.trim(), els.contentInput.value.trim()].filter(Boolean).join("\n\n");
    if (!text) return;
    await navigator.clipboard.writeText(text);
    showToast("메모 내용을 복사했습니다.");
  };

  els.copySetupCodeBtn.onclick = async () => {
    await navigator.clipboard.writeText(els.setupCodeOutput.value);
    showToast("폰 연결 코드를 복사했습니다.");
  };

  els.testConnBtn.onclick = async () => {
    const repo = normalizeRepo(els.cfgRepo.value);
    const token = els.cfgToken.value.trim();
    if (!repo || !token) {
      els.cfgStatus.textContent = "저장소와 토큰을 모두 입력하세요.";
      return;
    }
    els.cfgStatus.textContent = "연결 확인 중...";
    try {
      const resp = await fetch(`https://api.github.com/repos/${repo}`, {
        headers: { Authorization: `Bearer ${token}`, Accept: "application/vnd.github+json" },
      });
      if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
      const data = await resp.json();
      els.cfgStatus.textContent = `연결 성공: ${data.full_name} (${data.private ? "비공개" : "공개"})`;
    } catch (err) {
      els.cfgStatus.textContent = `연결 실패: ${err.message}`;
    }
  };

  els.saveSettingsBtn.onclick = () => {
    saveSettings({
      repo: normalizeRepo(els.cfgRepo.value) || DEFAULT_REPO,
      branch: els.cfgBranch.value.trim() || DEFAULT_BRANCH,
      deviceName: els.cfgDeviceName.value.trim() || "내 PC",
      token: els.cfgToken.value.trim(),
    });
    els.settingsModal.classList.add("hidden");
    syncNow(false);
  };

  els.searchInput.oninput = (e) => {
    state.searchQuery = e.target.value;
    renderMemoList();
  };

  els.filterBar.querySelectorAll(".chip").forEach((btn) => {
    btn.onclick = () => {
      els.filterBar.querySelectorAll(".chip").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      state.filter = btn.dataset.filter;
      renderMemoList();
    };
  });

  els.imageFileInput.onchange = (e) => {
    addFilesToEditor(e.target.files);
    e.target.value = "";
  };

  // Ctrl+V 클립보드 이미지 붙여넣기
  document.addEventListener("paste", (e) => {
    const items = e.clipboardData?.items;
    if (!items) return;
    const files = [];
    for (const item of items) {
      if (item.type.startsWith("image/")) {
        const f = item.getAsFile();
        if (f) files.push(f);
      }
    }
    if (files.length) {
      e.preventDefault();
      addFilesToEditor(files);
      showToast(`이미지 ${files.length}장을 첨부했습니다.`);
    }
  });

  // 드래그 & 드롭
  els.dropZone.ondragover = (e) => {
    e.preventDefault();
    els.dropZone.classList.add("dragover");
  };
  els.dropZone.ondragleave = () => els.dropZone.classList.remove("dragover");
  els.dropZone.ondrop = (e) => {
    e.preventDefault();
    els.dropZone.classList.remove("dragover");
    if (e.dataTransfer?.files?.length) addFilesToEditor(e.dataTransfer.files);
  };

  // 모달 닫기
  document.querySelectorAll("[data-close]").forEach((btn) => {
    btn.onclick = () => document.getElementById(btn.dataset.close).classList.add("hidden");
  });

  // 해시 변경 감지 (북마크로 전환 시)
  window.addEventListener("hashchange", () => {
    const hashCfg = readSetupFromUrlHash();
    if (hashCfg?.token) {
      saveSettings(hashCfg);
      syncNow(false);
    }
  });

  // 테마 토글
  if (state.settings.dark) document.body.classList.add("dark");
  els.themeBtn.onclick = () => {
    const nextDark = !document.body.classList.contains("dark");
    document.body.classList.toggle("dark", nextDark);
    saveSettings({ dark: nextDark });
  };

  // 자동 동기화 타이머 & 포커스 복귀 동기화
  setInterval(() => {
    if (els.autoSyncCheckbox.checked && state.settings.token.trim() && !document.hidden) {
      syncNow(true);
    }
  }, 30000);

  window.addEventListener("focus", () => {
    if (els.autoSyncCheckbox.checked && state.settings.token.trim()) {
      syncNow(true);
    }
  });

  // 초기화: localStorage에 없으면 IndexedDB에서 비동기 복구 시도
  loadMemoIntoEditor(null);
  if (state.settings.token.trim()) {
    syncNow(true);
  } else {
    idbGetSettings().then((restored) => {
      if (restored && restored.token) {
        saveSettings(restored);
        syncNow(true);
      } else {
        syncNow(true);
      }
    });
  }
})();
