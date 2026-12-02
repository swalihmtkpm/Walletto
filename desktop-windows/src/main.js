// Wallettoᵐᵗ Desktop Main Controller — Tauri SQLite + Google Sign-In + Bidirectional Cloud Sync
(() => {
  const V = window.WallettoViews;
  const I18N = window.WallettoI18n;
  const SYNC = window.WallettoSync;

  const isTauri = () => Boolean(window.__TAURI__?.core?.invoke);
  const invoke = (cmd, args = {}) => window.__TAURI__.core.invoke(cmd, args);

  // Browser preview fallback (only used if opened directly in a normal browser outside the Tauri EXE)
  const BROWSER_STORE_KEY = "walletto_desktop_preview_v2";
  function loadBrowserWorkspace() {
    try {
      const raw = localStorage.getItem(BROWSER_STORE_KEY);
      if (raw) return JSON.parse(raw);
    } catch (_) {}
    const now = Date.now();
    return {
      activeUserId: "guest",
      session: {
        userId: "guest",
        isGoogleSignedIn: false,
        displayName: "Guest Account",
        email: "",
        photoUrl: "",
        idToken: "",
        refreshToken: "",
        tokenUpdatedAt: 0,
        accountCreatedAt: now,
        lastSyncMillis: 0
      },
      settings: {
        darkTheme: true,
        hideBalances: false,
        languageCode: "en",
        currencyCode: "INR",
        pinCode: "",
        notificationsEnabled: true,
        customFirebaseConfigJson: "",
        lastBackupMillis: 0
      },
      pendingSyncCount: 0,
      guestRecordsCount: 0,
      wallets: [
        { id: 1, sync_id: "w-cash", user_id: "guest", name: "Cash", initial_balance_paise: 0, icon_key: "cash", color_hex: "#00B04F", description: "Physical cash", sort_order: 0, is_archived: 0, sync_status: "LOCAL_ONLY", version: 1, is_deleted: 0, created_at: now, updated_at: now },
        { id: 2, sync_id: "w-bank", user_id: "guest", name: "Bank Account", initial_balance_paise: 0, icon_key: "bank", color_hex: "#29B6F6", description: "Primary bank & UPI", sort_order: 1, is_archived: 0, sync_status: "LOCAL_ONLY", version: 1, is_deleted: 0, created_at: now, updated_at: now }
      ],
      cashSources: [],
      cashEarnings: [],
      cashEarningPayments: [],
      incomeFolders: [
        { id: 1, sync_id: "f-sal", user_id: "guest", name: "Salary / Job", icon_key: "work", color_hex: "#00B04F", description: "Regular pay", sort_order: 0, is_archived: 0, sync_status: "LOCAL_ONLY", version: 1, is_deleted: 0, created_at: now, updated_at: now }
      ],
      earnings: [],
      earningPayments: [],
      expenseCategories: [
        { id: 1, sync_id: "c-food", user_id: "guest", name: "Food & Dining", icon_key: "food", color_hex: "#FF7043", description: "", sort_order: 0, is_archived: 0, sync_status: "LOCAL_ONLY", version: 1, is_deleted: 0, created_at: now, updated_at: now }
      ],
      transactions: [],
      lendings: [],
      lendingRepayments: [],
      borrowings: [],
      borrowingRepayments: [],
      savingsGoals: [],
      savingsTransactions: [],
      budgets: []
    };
  }

  const state = {
    ws: null,
    view: "dashboard",
    ui: {
      searchQuery: "",
      selectedCashSourceId: null,
      sourceStatusFilter: "ALL",
      selectedFolderId: null,
      debtsTab: "LENDING",
      txFilter: { type: "ALL", walletId: "ALL", period: "ALL" },
      calYear: new Date().getFullYear(),
      calMonth: new Date().getMonth(),
      calSelectedDate: V.todayIso(),
      calSourceFilter: "ALL",
      calPersonFilter: "",
      firebaseConfig: null,
      authBusy: false,
      syncBusy: false,
      syncProgress: "",
      syncError: "",
      unlocked: false
    }
  };

  const CURRENCY_SYMBOLS = { INR: "₹", USD: "$", EUR: "€", GBP: "£", AED: "د.إ ", SAR: "﷼ " };

  function fmt(paise) {
    if (state.ws?.settings?.hideBalances) return "••••";
    const code = state.ws?.settings?.currencyCode || "INR";
    const sym = CURRENCY_SYMBOLS[code] || "₹";
    const num = (Number(paise) || 0) / 100;
    const neg = num < 0 ? "-" : "";
    const abs = Math.abs(num);
    const locale = code === "INR" ? "en-IN" : undefined;
    return `${neg}${sym}${abs.toLocaleString(locale, { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
  }

  function toPaise(val) {
    const n = Number(val);
    if (!Number.isFinite(n)) return 0;
    return Math.round(n * 100);
  }

  function isoToMillis(iso) {
    if (!iso) return null;
    const d = new Date(`${iso}T12:00:00`);
    return Number.isNaN(d.getTime()) ? null : d.getTime();
  }

  function toast(message, isError = false) {
    const host = document.getElementById("toastHost");
    if (!host) return;
    const el = document.createElement("div");
    el.className = `toast${isError ? " error" : ""}`;
    el.textContent = message;
    host.appendChild(el);
    setTimeout(() => el.remove(), isError ? 5200 : 3200);
  }

  async function refreshWorkspace(triggerRender = true) {
    if (isTauri()) {
      state.ws = await invoke("load_full_workspace", { userId: null });
    } else {
      state.ws = loadBrowserWorkspace();
    }
    const bundled = await SYNC.loadBundledConfig();
    state.ui.firebaseConfig = SYNC.parseFirebaseConfig(bundled, state.ws.settings?.customFirebaseConfigJson || "");
    applyGlobalThemeAndLocale();
    if (triggerRender) render();
  }

  function applyGlobalThemeAndLocale() {
    const st = state.ws.settings;
    document.documentElement.setAttribute("data-theme", st.darkTheme ? "dark" : "light");
    I18N.setLanguage(st.languageCode || "en");

    // Account mini-card in sidebar
    const s = state.ws.session;
    const av = document.getElementById("sidebarAvatar");
    const nameEl = document.getElementById("sidebarAccountName");
    const subEl = document.getElementById("sidebarAccountSub");
    if (av) {
      av.innerHTML = s.photoUrl
        ? `<img src="${V.esc(s.photoUrl)}" alt="Avatar" />`
        : V.esc((s.displayName || "G").charAt(0).toUpperCase());
    }
    if (nameEl) nameEl.textContent = s.displayName || I18N.t("guestAccount");
    if (subEl) subEl.textContent = s.isGoogleSignedIn ? s.email || I18N.t("cloudSynced") : I18N.t("localOnly");

    // Sync pill
    const badge = document.getElementById("syncBadge");
    if (badge) {
      if (state.ui.syncBusy) {
        badge.className = "sync-pill syncing";
        badge.textContent = state.ui.syncProgress || "Syncing...";
      } else if (!navigator.onLine) {
        badge.className = "sync-pill offline";
        badge.textContent = `Offline • ${state.ws.pendingSyncCount} queued`;
      } else if (state.ui.syncError) {
        badge.className = "sync-pill error";
        badge.textContent = "Sync Error — Click Sync";
      } else if (s.isGoogleSignedIn) {
        badge.className = "sync-pill online";
        badge.textContent =
          state.ws.pendingSyncCount > 0
            ? `Online • ${state.ws.pendingSyncCount} pending`
            : `Synced • ${V.formatDateTime(s.lastSyncMillis)}`;
      } else {
        badge.className = "sync-pill online";
        badge.textContent = "SQLite Local-First";
      }
    }

    const privacyBtn = document.getElementById("btnTogglePrivacy");
    if (privacyBtn) privacyBtn.textContent = st.hideBalances ? "🔒" : "👁️";

    // Direct 1-click Google Sign-In button in sidebar footer (Guest mode only)
    const sidebarGoogleBtn = document.getElementById("btnSidebarGoogleSignIn");
    if (sidebarGoogleBtn) {
      sidebarGoogleBtn.classList.toggle("hidden", Boolean(s.isGoogleSignedIn));
      sidebarGoogleBtn.disabled = Boolean(state.ui.authBusy);
      sidebarGoogleBtn.textContent = state.ui.authBusy ? "Signing in..." : I18N.t("signInGoogle");
    }

    const welcomeGoogleBtn = document.getElementById("btnWelcomeGoogle");
    if (welcomeGoogleBtn) {
      welcomeGoogleBtn.disabled = Boolean(state.ui.authBusy);
      welcomeGoogleBtn.textContent = state.ui.authBusy ? "Opening Google Sign-In..." : "🔐 Sign in with Google";
    }

    // First-launch Welcome overlay (never blocks returning Guest or signed-in users offline)
    const welcomeOverlay = document.getElementById("welcomeOverlay");
    const welcomeDone = localStorage.getItem("walletto_desktop_welcome_done") === "1";
    const needsPin = Boolean(st.pinCode && !state.ui.unlocked);
    if (welcomeOverlay) {
      if (!s.isGoogleSignedIn && !welcomeDone && !needsPin) {
        welcomeOverlay.classList.remove("hidden");
      } else {
        welcomeOverlay.classList.add("hidden");
      }
    }

    // PIN Lock overlay check
    const pinOverlay = document.getElementById("pinLockOverlay");
    if (pinOverlay) {
      if (needsPin) {
        pinOverlay.classList.remove("hidden");
      } else {
        pinOverlay.classList.add("hidden");
      }
    }
  }

  const VIEW_META = {
    dashboard: ["navDashboard", "Offline-first personal finance synchronized with your Android Wallettoᵐᵗ account"],
    transactions: ["navTransactions", "Full multi-wallet ledger with instant search, filters & sync status"],
    cash_sources: ["navCashSources", "Custom cash sources, pending & partial payments — never inflating available balance"],
    wallets: ["navWallets", "Manage Cash, Bank, UPI, Card wallets and internal wallet transfers"],
    income: ["navIncome", "Organize regular & project income folders with pending collection tracking"],
    expenses: ["navExpenses", "Track daily spending across customizable expense categories"],
    savings: ["navSavings", "Build savings goals with wallet-linked contributions & withdrawals"],
    debts: ["navDebts", "Track money lent and borrowed with partial & full repayments"],
    budgets: ["navBudgets", "Spending limits with automatic 50%, 75%, 90%, and 100% alerts"],
    analytics: ["navAnalytics", "Visual cash flow, category distribution, savings trends & health metrics"],
    calendar: ["navCalendar", "Upcoming, pending, received & overdue expected payments calendar"],
    profile: ["navProfile", "Google Sign-In, cross-device Android & Windows sync, and account isolation"],
    settings: ["navSettings", "Theme, privacy, live English/Malayalam/Arabic localization, PIN & backups"]
  };

  function render() {
    if (!state.ws) return;
    const analytics = V.computeAnalytics(state.ws);
    const ctx = { ws: state.ws, a: analytics, fmt, t: I18N.t, ui: state.ui };

    document.querySelectorAll(".nav-item").forEach((btn) => {
      btn.classList.toggle("active", btn.getAttribute("data-view") === state.view);
    });
    const [titleKey, sub] = VIEW_META[state.view] || ["navDashboard", ""];
    document.getElementById("viewTitle").textContent = I18N.t(titleKey);
    document.getElementById("viewSubtitle").textContent = sub;

    const container = document.getElementById("viewContainer");
    const renderers = {
      dashboard: V.renderDashboard,
      transactions: V.renderTransactions,
      cash_sources: V.renderCashSources,
      wallets: V.renderWallets,
      income: V.renderIncome,
      expenses: V.renderExpenses,
      savings: V.renderSavings,
      debts: V.renderDebts,
      budgets: V.renderBudgets,
      analytics: V.renderAnalytics,
      calendar: V.renderCalendar,
      profile: V.renderProfile,
      settings: V.renderSettings
    };
    container.innerHTML = (renderers[state.view] || V.renderDashboard)(ctx);
    bindViewDynamicInputs();
  }

  function bindViewDynamicInputs() {
    const on = (id, evt, fn) => {
      const el = document.getElementById(id);
      if (el) el.addEventListener(evt, fn);
    };
    on("txTypeFilter", "change", (e) => { state.ui.txFilter.type = e.target.value; render(); });
    on("txWalletFilter", "change", (e) => { state.ui.txFilter.walletId = e.target.value; render(); });
    on("txPeriodFilter", "change", (e) => { state.ui.txFilter.period = e.target.value; render(); });
    on("calSourceFilter", "change", (e) => { state.ui.calSourceFilter = e.target.value; render(); });
    on("calPersonFilter", "input", (e) => { state.ui.calPersonFilter = e.target.value; render(); });
    on("settingLanguage", "change", async (e) => {
      await updateSettings({ languageCode: e.target.value });
      toast("Language updated");
    });
    on("settingCurrency", "change", async (e) => {
      await updateSettings({ currencyCode: e.target.value });
      toast("Currency updated");
    });
    on("jsonRestoreInput", "change", async (e) => {
      const file = e.target.files?.[0];
      if (!file) return;
      try {
        const text = await file.text();
        await restoreBackupJson(text);
      } catch (err) {
        toast(`Restore failed: ${err.message || err}`, true);
      }
      e.target.value = "";
    });
  }

  async function updateSettings(patch) {
    const merged = { ...state.ws.settings, ...patch };
    if (isTauri()) {
      await invoke("save_app_settings", { payload: merged });
      await refreshWorkspace();
    } else {
      state.ws.settings = merged;
      localStorage.setItem(BROWSER_STORE_KEY, JSON.stringify(state.ws));
      applyGlobalThemeAndLocale();
      render();
    }
  }

  // --- AUTO SYNC (debounced background sync after mutations when online + signed in) ---
  let autoSyncTimer = null;
  function scheduleAutoSync() {
    if (!state.ws?.session?.isGoogleSignedIn || !navigator.onLine) return;
    clearTimeout(autoSyncTimer);
    autoSyncTimer = setTimeout(() => {
      runCloudSync(true);
    }, 1800);
  }

  async function runCloudSync(silent = false) {
    if (state.ui.syncBusy) return;
    if (!state.ws?.session?.isGoogleSignedIn) {
      if (!silent) toast("Sign in with Google in Profile to sync with your Android app.", true);
      return;
    }
    if (!isTauri()) {
      if (!silent) toast("Cloud sync runs inside the installed Windows Desktop app.", true);
      return;
    }
    state.ui.syncBusy = true;
    state.ui.syncError = "";
    state.ui.syncProgress = "Starting sync...";
    applyGlobalThemeAndLocale();
    if (state.view === "profile") render();

    try {
      const result = await SYNC.syncNow({
        session: state.ws.session,
        settings: state.ws.settings,
        getUnsynced: (userId) => invoke("get_unsynced_records", { userId }),
        markSynced: (collection, syncIds) => invoke("mark_records_synced", { collection, syncIds }),
        applyRemoteBundle: (userId, bundle) => invoke("apply_remote_sync", { userId, bundle }),
        persistTokens: (idToken, refreshToken) => invoke("update_auth_tokens", { idToken, refreshToken }),
        persistLastSync: (lastSyncMillis) => invoke("update_last_sync", { lastSyncMillis }),
        onProgress: (msg) => {
          state.ui.syncProgress = msg;
          applyGlobalThemeAndLocale();
        }
      });
      state.ui.syncBusy = false;
      state.ui.syncProgress = "";
      await refreshWorkspace();
      if (!silent) {
        toast(`Sync complete! Uploaded ${result.uploaded}, synced ${result.pulled} cloud records.`);
      }
    } catch (err) {
      state.ui.syncBusy = false;
      state.ui.syncProgress = "";
      state.ui.syncError = String(err?.message || err);
      applyGlobalThemeAndLocale();
      if (state.view === "profile") render();
      if (!silent) toast(state.ui.syncError, true);
    }
  }

  function setWelcomeAuthError(message) {
    const el = document.getElementById("welcomeAuthError");
    if (!el) return;
    if (message) {
      el.textContent = message;
      el.classList.remove("hidden");
    } else {
      el.textContent = "";
      el.classList.add("hidden");
    }
  }

  async function startGoogleSignIn() {
    setWelcomeAuthError("");
    if (!isTauri()) {
      const msg = "Run the installed Walletto Windows .exe to sign in with Google.";
      setWelcomeAuthError(msg);
      toast(msg, true);
      return;
    }
    const cfg = state.ui.firebaseConfig;
    if (!cfg || !cfg.apiKey || !cfg.projectId) {
      const msg = "Google Sign-In is not linked in this build yet. Add the GOOGLE_SERVICES_JSON secret in GitHub Settings → Secrets → Actions and rebuild.";
      setWelcomeAuthError(msg);
      toast(msg, true);
      return;
    }
    state.ui.authBusy = true;
    applyGlobalThemeAndLocale();
    render();
    try {
      const authDomain = cfg.authDomain || `${cfg.projectId}.firebaseapp.com`;
      const continueUri = `https://${authDomain}/__/auth/handler`;

      // 1. Ask Firebase Identity Toolkit for the official Google OAuth URL using Firebase's own
      //    authorized domain (https://<project>.firebaseapp.com/__/auth/handler) — ZERO localhost!
      const createResp = await fetch(
        `https://identitytoolkit.googleapis.com/v1/accounts:createAuthUri?key=${encodeURIComponent(cfg.apiKey)}`,
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            continueUri,
            providerId: "google.com",
            oauthScope: "email profile",
            customParameter: { prompt: "select_account" }
          })
        }
      );
      const createData = await createResp.json();
      if (!createResp.ok || !createData?.authUri || !createData?.sessionId) {
        const errMsg = createData?.error?.message || `Failed to start Google Sign-In (${createResp.status})`;
        throw new Error(errMsg);
      }

      // 2. Open native Walletto Google Sign-In window (intercepts https://<project>.firebaseapp.com/__/auth/handler?code=...)
      toast("Opening Google Sign-In window...");
      const callbackUrl = await invoke("open_google_auth_window", {
        authUri: createData.authUri,
        expectedHost: authDomain
      });

      const parsedCb = new URL(callbackUrl);
      const oauthErr = parsedCb.searchParams.get("error");
      if (oauthErr) {
        throw new Error(oauthErr === "access_denied" ? "Google Sign-In was cancelled." : `Google OAuth error: ${oauthErr}`);
      }

      // 3. Exchange the official Firebase OAuth callback URL + sessionId for Firebase ID & Refresh tokens
      const idpResp = await fetch(
        `https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=${encodeURIComponent(cfg.apiKey)}`,
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            requestUri: callbackUrl,
            sessionId: createData.sessionId,
            returnSecureToken: true,
            returnIdpCredential: true
          })
        }
      );
      const idpData = await idpResp.json();
      if (!idpResp.ok || !idpData?.localId || !idpData?.idToken) {
        const errMsg = idpData?.error?.message || `Firebase sign-in failed (${idpResp.status})`;
        throw new Error(errMsg);
      }

      const email = idpData.email || "";
      const displayName =
        idpData.displayName ||
        idpData.fullName ||
        (email ? email.split("@")[0] : "Walletto User");

      // 4. Persist authenticated Firebase session into local SQLite (works 100% offline thereafter)
      const saved = await invoke("save_google_auth_session", {
        payload: {
          uid: idpData.localId,
          displayName,
          email,
          photoUrl: idpData.photoUrl || "",
          idToken: idpData.idToken,
          refreshToken: idpData.refreshToken || "",
          createdAtMillis: Date.now()
        }
      });

      state.ui.authBusy = false;
      localStorage.setItem("walletto_desktop_welcome_done", "1");
      setWelcomeAuthError("");
      await refreshWorkspace();
      toast(`Welcome, ${saved.displayName || saved.email}! Syncing your Android & Desktop data...`);
      await runCloudSync(false);
    } catch (err) {
      state.ui.authBusy = false;
      applyGlobalThemeAndLocale();
      render();
      const rawMsg = String(err?.message || err);
      const msg = rawMsg.toLowerCase().includes("cancelled") ? rawMsg : `Google Sign-In failed: ${rawMsg}`;
      setWelcomeAuthError(msg);
      toast(msg, true);
    }
  }

  // --- MODAL ENGINE ---
  function openModal(title, bodyHtml, onSubmit) {
    const backdrop = document.getElementById("modalBackdrop");
    const card = document.getElementById("modalCard");
    card.innerHTML = `
      <div class="modal-header">
        <h2>${V.esc(title)}</h2>
        <button type="button" class="btn-icon small" id="modalCloseBtn">✕</button>
      </div>
      <form id="activeModalForm">${bodyHtml}</form>
    `;
    backdrop.classList.remove("hidden");

    const close = () => {
      backdrop.classList.add("hidden");
      card.innerHTML = "";
    };
    document.getElementById("modalCloseBtn").addEventListener("click", close);
    card.querySelectorAll("[data-close-modal]").forEach((b) => b.addEventListener("click", close));

    // Bind icon & color pickers inside modal
    card.querySelectorAll("[data-pick-icon]").forEach((btn) => {
      btn.addEventListener("click", () => {
        card.querySelectorAll("[data-pick-icon]").forEach((x) => x.classList.remove("active"));
        btn.classList.add("active");
        const input = card.querySelector('input[name="iconKey"]');
        if (input) input.value = btn.getAttribute("data-pick-icon");
      });
    });
    card.querySelectorAll("[data-pick-color]").forEach((btn) => {
      btn.addEventListener("click", () => {
        card.querySelectorAll("[data-pick-color]").forEach((x) => x.classList.remove("active"));
        btn.classList.add("active");
        const input = card.querySelector('input[name="colorHex"]');
        if (input) input.value = btn.getAttribute("data-pick-color");
      });
    });

    const form = document.getElementById("activeModalForm");
    form.addEventListener("submit", async (e) => {
      e.preventDefault();
      try {
        await onSubmit(new FormData(form), close);
      } catch (err) {
        toast(String(err?.message || err), true);
      }
    });
  }

  function walletOptionsHtml(selectedId) {
    return state.ws.wallets
      .map((w) => `<option value="${w.id}" ${Number(selectedId) === w.id ? "selected" : ""}>${V.esc(w.name)}</option>`)
      .join("");
  }

  function openTransactionModal(defaultType = "EXPENSE", existingTx = null) {
    const tx = existingTx;
    const type = tx ? tx.type : defaultType;
    const title = tx ? "Edit Transaction" : type === "INCOME_RECEIVED" ? "Add Income" : type === "WALLET_TRANSFER" ? "Transfer Money" : "Add Expense";

    openModal(
      title,
      `
      <div class="form-grid">
        <div class="form-field">
          <label>Type</label>
          <select name="type" id="modalTxTypeSelect">
            <option value="INCOME_RECEIVED" ${type === "INCOME_RECEIVED" ? "selected" : ""}>Income Received</option>
            <option value="EXPENSE" ${type === "EXPENSE" ? "selected" : ""}>Expense</option>
            <option value="WALLET_TRANSFER" ${type === "WALLET_TRANSFER" ? "selected" : ""}>Wallet Transfer</option>
          </select>
        </div>
        <div class="form-field">
          <label>Amount</label>
          <input type="number" step="0.01" min="0.01" name="amount" required value="${tx ? (tx.amount_paise / 100).toFixed(2) : ""}" placeholder="0.00" />
        </div>
        <div class="form-field">
          <label>Wallet</label>
          <select name="walletId" required>${walletOptionsHtml(tx?.wallet_id)}</select>
        </div>
        <div class="form-field" id="targetWalletWrap" style="${type === "WALLET_TRANSFER" ? "" : "display:none"}">
          <label>Destination Wallet</label>
          <select name="targetWalletId">${walletOptionsHtml(tx?.target_wallet_id || state.ws.wallets[1]?.id)}</select>
        </div>
        <div class="form-field" id="categoryWrap" style="${type === "EXPENSE" ? "" : "display:none"}">
          <label>Expense Category</label>
          <select name="categoryId">
            <option value="">None / Other</option>
            ${state.ws.expenseCategories.map((c) => `<option value="${c.id}" ${tx?.category_id === c.id ? "selected" : ""}>${V.esc(c.name)}</option>`).join("")}
          </select>
        </div>
        <div class="form-field" id="folderWrap" style="${type === "INCOME_RECEIVED" ? "" : "display:none"}">
          <label>Income Folder</label>
          <select name="folderId">
            <option value="">None</option>
            ${state.ws.incomeFolders.map((f) => `<option value="${f.id}" ${tx?.folder_id === f.id ? "selected" : ""}>${V.esc(f.name)}</option>`).join("")}
          </select>
        </div>
        <div class="form-field">
          <label>Date</label>
          <input type="date" name="date" required value="${tx ? V.millisToIso(tx.date_millis) : V.todayIso()}" />
        </div>
        <div class="form-field">
          <label>Payment Method</label>
          <select name="paymentMethod">
            ${["Cash", "UPI", "Bank Transfer", "Debit Card", "Credit Card", "Cheque"]
              .map((m) => `<option ${tx?.payment_method === m ? "selected" : ""}>${m}</option>`)
              .join("")}
          </select>
        </div>
        <div class="form-field">
          <label>Person / Merchant</label>
          <input type="text" name="relatedPerson" value="${V.esc(tx?.related_person || "")}" placeholder="Optional" />
        </div>
        <div class="form-field full">
          <label>Description</label>
          <input type="text" name="description" required value="${V.esc(tx?.description || "")}" placeholder="e.g., Groceries, Client fee, Bank transfer" />
        </div>
        <div class="form-field full">
          <label>Notes</label>
          <textarea name="notes" placeholder="Optional notes...">${V.esc(tx?.notes || "")}</textarea>
        </div>
      </div>
      <div class="modal-actions">
        <button type="button" class="btn-outline" data-close-modal>Cancel</button>
        <button type="submit" class="btn-primary">Save Locally</button>
      </div>`,
      async (fd, close) => {
        const chosenType = fd.get("type");
        const payload = {
          userId: state.ws.activeUserId,
          id: tx ? tx.id : null,
          type: chosenType,
          amountPaise: toPaise(fd.get("amount")),
          dateMillis: isoToMillis(fd.get("date")) || Date.now(),
          walletId: Number(fd.get("walletId")),
          targetWalletId: chosenType === "WALLET_TRANSFER" ? Number(fd.get("targetWalletId")) : null,
          categoryId: chosenType === "EXPENSE" && fd.get("categoryId") ? Number(fd.get("categoryId")) : null,
          folderId: chosenType === "INCOME_RECEIVED" && fd.get("folderId") ? Number(fd.get("folderId")) : null,
          relatedPerson: String(fd.get("relatedPerson") || "").trim(),
          description: String(fd.get("description") || "").trim(),
          notes: String(fd.get("notes") || "").trim(),
          paymentMethod: String(fd.get("paymentMethod") || "Cash")
        };
        await invoke("save_transaction", { payload });
        close();
        await refreshWorkspace();
        toast("Transaction saved to local SQLite.");
        scheduleAutoSync();
      }
    );

    const sel = document.getElementById("modalTxTypeSelect");
    if (sel) {
      sel.addEventListener("change", () => {
        const v = sel.value;
        document.getElementById("targetWalletWrap").style.display = v === "WALLET_TRANSFER" ? "" : "none";
        document.getElementById("categoryWrap").style.display = v === "EXPENSE" ? "" : "none";
        document.getElementById("folderWrap").style.display = v === "INCOME_RECEIVED" ? "" : "none";
      });
    }
  }

  function openSourceModal(existing = null) {
    openModal(
      existing ? "Edit Cash Source" : "Create Custom Cash Source",
      `
      <div class="form-grid">
        <div class="form-field full">
          <label>Source Name</label>
          <input type="text" name="name" required value="${V.esc(existing?.name || "")}" placeholder="e.g., Teaching, Freelancing, Barber, Designing, Photography" />
        </div>
        <div class="form-field full">
          <label>Description</label>
          <input type="text" name="description" value="${V.esc(existing?.description || "")}" placeholder="Optional description" />
        </div>
        ${V.pickerHtml(existing?.icon_key || "teaching", existing?.color_hex || "#00B04F", ["teaching", "freelance", "barber", "design", "photo", "business", "work", "star", "other"])}
      </div>
      <div class="modal-actions">
        <button type="button" class="btn-outline" data-close-modal>Cancel</button>
        <button type="submit" class="btn-primary">Save Cash Source</button>
      </div>`,
      async (fd, close) => {
        await invoke("save_cash_source", {
          userId: state.ws.activeUserId,
          id: existing ? existing.id : null,
          name: String(fd.get("name")).trim(),
          iconKey: String(fd.get("iconKey") || "teaching"),
          colorHex: String(fd.get("colorHex") || "#00B04F"),
          description: String(fd.get("description") || "").trim()
        });
        close();
        await refreshWorkspace();
        toast("Cash Source saved.");
        scheduleAutoSync();
      }
    );
  }

  function openCashEarningModal(defaultSourceId = null) {
    if (!state.ws.cashSources.length) {
      toast("Create a Cash Source first (e.g., Teaching, Freelancing).", true);
      openSourceModal();
      return;
    }
    openModal(
      "Add Cash Earning",
      `
      <div class="form-grid">
        <div class="form-field">
          <label>Cash Source</label>
          <select name="sourceId" required>
            ${state.ws.cashSources.map((s) => `<option value="${s.id}" ${Number(defaultSourceId) === s.id ? "selected" : ""}>${V.esc(s.name)}</option>`).join("")}
          </select>
        </div>
        <div class="form-field">
          <label>Amount</label>
          <input type="number" step="0.01" min="0.01" name="amount" required placeholder="0.00" />
        </div>
        <div class="form-field">
          <label>Person Name</label>
          <input type="text" name="personName" placeholder="e.g., Rahul" />
        </div>
        <div class="form-field">
          <label>Student / Customer Name</label>
          <input type="text" name="customerName" placeholder="e.g., Student 1 / Client" />
        </div>
        <div class="form-field full">
          <label>Work or Service Description</label>
          <input type="text" name="serviceDescription" required placeholder="e.g., December Tuition, Logo Design, Haircut" />
        </div>
        <div class="form-field">
          <label>Payment Status</label>
          <select name="status" id="ceStatusSelect">
            <option value="PENDING">PENDING (Does NOT add to wallet)</option>
            <option value="RECEIVED">RECEIVED (Credits wallet now)</option>
            <option value="OVERDUE">OVERDUE</option>
          </select>
        </div>
        <div class="form-field">
          <label>Expected Payment Date</label>
          <input type="date" name="expectedDate" value="${V.todayIso()}" />
        </div>
        <div class="form-field" id="ceWalletWrap" style="display:none">
          <label>Destination Wallet</label>
          <select name="destinationWalletId">${walletOptionsHtml()}</select>
        </div>
        <div class="form-field" id="ceActualDateWrap" style="display:none">
          <label>Actual Payment Date</label>
          <input type="date" name="actualDate" value="${V.todayIso()}" />
        </div>
        <div class="form-field">
          <label>Payment Method</label>
          <select name="paymentMethod"><option>Cash</option><option>UPI</option><option>Bank Transfer</option><option>Card</option></select>
        </div>
        <div class="form-field full">
          <label>Notes</label>
          <textarea name="notes" placeholder="Optional notes..."></textarea>
        </div>
      </div>
      <div class="modal-actions">
        <button type="button" class="btn-outline" data-close-modal>Cancel</button>
        <button type="submit" class="btn-primary">Save Cash Earning</button>
      </div>`,
      async (fd, close) => {
        const status = String(fd.get("status") || "PENDING");
        const payload = {
          userId: state.ws.activeUserId,
          sourceId: Number(fd.get("sourceId")),
          personName: String(fd.get("personName") || "").trim(),
          customerName: String(fd.get("customerName") || "").trim(),
          serviceDescription: String(fd.get("serviceDescription") || "").trim(),
          totalAmountPaise: toPaise(fd.get("amount")),
          status,
          destinationWalletId: status === "RECEIVED" ? Number(fd.get("destinationWalletId")) : null,
          dateMillis: Date.now(),
          expectedPaymentDateMillis: isoToMillis(fd.get("expectedDate")),
          actualPaymentDateMillis: status === "RECEIVED" ? isoToMillis(fd.get("actualDate")) || Date.now() : null,
          paymentMethod: String(fd.get("paymentMethod") || "Cash"),
          notes: String(fd.get("notes") || "").trim()
        };
        await invoke("add_cash_earning", { payload });
        close();
        await refreshWorkspace();
        toast(status === "RECEIVED" ? "Earning received & wallet credited." : "Pending earning saved (wallet unchanged).");
        scheduleAutoSync();
      }
    );

    const stSel = document.getElementById("ceStatusSelect");
    if (stSel) {
      stSel.addEventListener("change", () => {
        const show = stSel.value === "RECEIVED";
        document.getElementById("ceWalletWrap").style.display = show ? "" : "none";
        document.getElementById("ceActualDateWrap").style.display = show ? "" : "none";
      });
    }
  }

  function openCashPaymentModal(earningId, mode = "full") {
    const a = V.computeAnalytics(state.ws);
    const e = a.cashEarningsEnriched.find((x) => x.id === earningId);
    if (!e || e.pendingPaise <= 0) return;

    openModal(
      mode === "full" ? "Mark Cash Earning as Received" : "Record Partial Payment",
      `
      <div class="alert-banner emerald" style="margin-bottom:14px">
        <span><strong>${V.esc(e.customer_name || e.person_name || "Client")}</strong> — ${V.esc(e.service_description)}<br/>Remaining Pending: <strong>${V.esc(fmt(e.pendingPaise))}</strong></span>
      </div>
      <div class="form-grid">
        <div class="form-field">
          <label>Amount Received</label>
          <input type="number" step="0.01" min="0.01" max="${(e.pendingPaise / 100).toFixed(2)}" name="amount" required value="${mode === "full" ? (e.pendingPaise / 100).toFixed(2) : ""}" placeholder="Max ${(e.pendingPaise / 100).toFixed(2)}" />
        </div>
        <div class="form-field">
          <label>Actual Payment Date</label>
          <input type="date" name="paymentDate" required value="${V.todayIso()}" />
        </div>
        <div class="form-field">
          <label>Destination Wallet</label>
          <select name="walletId" required>${walletOptionsHtml(e.destination_wallet_id)}</select>
        </div>
        <div class="form-field">
          <label>Payment Method</label>
          <select name="paymentMethod"><option>Cash</option><option>UPI</option><option>Bank Transfer</option><option>Card</option></select>
        </div>
        <div class="form-field full">
          <label>Notes</label>
          <input type="text" name="notes" placeholder="e.g., First installment / Paid in full" />
        </div>
      </div>
      <div class="modal-actions">
        <button type="button" class="btn-outline" data-close-modal>Cancel</button>
        <button type="submit" class="btn-primary">Confirm Payment & Credit Wallet</button>
      </div>`,
      async (fd, close) => {
        await invoke("record_cash_earning_payment", {
          userId: state.ws.activeUserId,
          cashEarningId: earningId,
          walletId: Number(fd.get("walletId")),
          amountPaise: toPaise(fd.get("amount")),
          paymentDateMillis: isoToMillis(fd.get("paymentDate")) || Date.now(),
          paymentMethod: String(fd.get("paymentMethod") || "Cash"),
          notes: String(fd.get("notes") || "").trim()
        });
        close();
        await refreshWorkspace();
        toast("Payment recorded! Pending decreased & wallet credited once.");
        scheduleAutoSync();
      }
    );
  }

  function openWalletModal(existing = null) {
    openModal(
      existing ? "Edit Wallet" : "Create Wallet",
      `
      <div class="form-grid">
        <div class="form-field">
          <label>Wallet Name</label>
          <input type="text" name="name" required value="${V.esc(existing?.name || "")}" placeholder="e.g., Cash, HDFC Bank, GPay UPI" />
        </div>
        <div class="form-field">
          <label>Initial Balance</label>
          <input type="number" step="0.01" name="initialBalance" value="${existing ? (existing.initial_balance_paise / 100).toFixed(2) : "0"}" />
        </div>
        <div class="form-field full">
          <label>Description</label>
          <input type="text" name="description" value="${V.esc(existing?.description || "")}" placeholder="Optional note" />
        </div>
        ${V.pickerHtml(existing?.icon_key || "wallet", existing?.color_hex || "#00B04F", ["wallet", "cash", "bank", "card", "upi", "savings", "other"])}
      </div>
      <div class="modal-actions">
        <button type="button" class="btn-outline" data-close-modal>Cancel</button>
        <button type="submit" class="btn-primary">Save Wallet</button>
      </div>`,
      async (fd, close) => {
        await invoke("save_wallet", {
          userId: state.ws.activeUserId,
          id: existing ? existing.id : null,
          name: String(fd.get("name")).trim(),
          initialBalancePaise: toPaise(fd.get("initialBalance")),
          iconKey: String(fd.get("iconKey") || "wallet"),
          colorHex: String(fd.get("colorHex") || "#00B04F"),
          description: String(fd.get("description") || "").trim()
        });
        close();
        await refreshWorkspace();
        toast("Wallet saved.");
        scheduleAutoSync();
      }
    );
  }

  function openFolderModal(existing = null) {
    openModal(
      existing ? "Edit Income Folder" : "Create Income Folder",
      `
      <div class="form-grid">
        <div class="form-field full">
          <label>Folder Name</label>
          <input type="text" name="name" required value="${V.esc(existing?.name || "")}" placeholder="e.g., Salary, Freelancing, Side Business" />
        </div>
        <div class="form-field full">
          <label>Description</label>
          <input type="text" name="description" value="${V.esc(existing?.description || "")}" />
        </div>
        ${V.pickerHtml(existing?.icon_key || "folder", existing?.color_hex || "#00B04F", ["folder", "work", "freelance", "business", "teaching", "star"])}
      </div>
      <div class="modal-actions">
        <button type="button" class="btn-outline" data-close-modal>Cancel</button>
        <button type="submit" class="btn-primary">Save Folder</button>
      </div>`,
      async (fd, close) => {
        await invoke("save_income_folder", {
          userId: state.ws.activeUserId,
          id: existing ? existing.id : null,
          name: String(fd.get("name")).trim(),
          iconKey: String(fd.get("iconKey") || "folder"),
          colorHex: String(fd.get("colorHex") || "#00B04F"),
          description: String(fd.get("description") || "").trim()
        });
        close();
        await refreshWorkspace();
        toast("Income folder saved.");
        scheduleAutoSync();
      }
    );
  }

  function openFolderEarningModal(folderId) {
    openModal(
      "Add Folder Earning",
      `
      <div class="form-grid">
        <div class="form-field">
          <label>Income Folder</label>
          <select name="folderId" required>
            ${state.ws.incomeFolders.map((f) => `<option value="${f.id}" ${Number(folderId) === f.id ? "selected" : ""}>${V.esc(f.name)}</option>`).join("")}
          </select>
        </div>
        <div class="form-field">
          <label>Amount</label>
          <input type="number" step="0.01" min="0.01" name="amount" required />
        </div>
        <div class="form-field">
          <label>Customer / Client</label>
          <input type="text" name="customerName" />
        </div>
        <div class="form-field">
          <label>Status</label>
          <select name="status"><option value="RECEIVED">RECEIVED</option><option value="PENDING">PENDING</option></select>
        </div>
        <div class="form-field">
          <label>Wallet (if Received)</label>
          <select name="walletId">${walletOptionsHtml()}</select>
        </div>
        <div class="form-field">
          <label>Expected / Date</label>
          <input type="date" name="expectedDate" value="${V.todayIso()}" />
        </div>
        <div class="form-field full">
          <label>Description</label>
          <input type="text" name="serviceDescription" required placeholder="e.g., Monthly salary / Invoice #102" />
        </div>
      </div>
      <div class="modal-actions">
        <button type="button" class="btn-outline" data-close-modal>Cancel</button>
        <button type="submit" class="btn-primary">Save Earning</button>
      </div>`,
      async (fd, close) => {
        const status = String(fd.get("status"));
        await invoke("add_folder_earning", {
          userId: state.ws.activeUserId,
          folderId: Number(fd.get("folderId")),
          customerName: String(fd.get("customerName") || "").trim(),
          serviceDescription: String(fd.get("serviceDescription") || "").trim(),
          totalAmountPaise: toPaise(fd.get("amount")),
          status,
          walletId: status === "RECEIVED" ? Number(fd.get("walletId")) : null,
          dateMillis: Date.now(),
          expectedPaymentDateMillis: isoToMillis(fd.get("expectedDate")),
          paymentMethod: "Cash",
          notes: ""
        });
        close();
        await refreshWorkspace();
        toast("Folder earning saved.");
        scheduleAutoSync();
      }
    );
  }

  function openFolderPaymentModal(earningId) {
    const a = V.computeAnalytics(state.ws);
    const e = a.folderEarningsEnriched.find((x) => x.id === earningId);
    if (!e || e.pendingPaise <= 0) return;
    openModal(
      "Collect Folder Earning Payment",
      `
      <div class="form-grid">
        <div class="form-field">
          <label>Amount (Remaining: ${V.esc(fmt(e.pendingPaise))})</label>
          <input type="number" step="0.01" min="0.01" max="${(e.pendingPaise / 100).toFixed(2)}" name="amount" required value="${(e.pendingPaise / 100).toFixed(2)}" />
        </div>
        <div class="form-field">
          <label>Wallet</label>
          <select name="walletId" required>${walletOptionsHtml()}</select>
        </div>
        <div class="form-field">
          <label>Date</label>
          <input type="date" name="date" required value="${V.todayIso()}" />
        </div>
        <div class="form-field">
          <label>Method</label>
          <select name="paymentMethod"><option>Cash</option><option>UPI</option><option>Bank Transfer</option></select>
        </div>
      </div>
      <div class="modal-actions">
        <button type="button" class="btn-outline" data-close-modal>Cancel</button>
        <button type="submit" class="btn-primary">Confirm Collection</button>
      </div>`,
      async (fd, close) => {
        await invoke("record_folder_earning_payment", {
          userId: state.ws.activeUserId,
          earningId,
          walletId: Number(fd.get("walletId")),
          amountPaise: toPaise(fd.get("amount")),
          dateMillis: isoToMillis(fd.get("date")) || Date.now(),
          paymentMethod: String(fd.get("paymentMethod") || "Cash"),
          notes: ""
        });
        close();
        await refreshWorkspace();
        toast("Payment collected into wallet.");
        scheduleAutoSync();
      }
    );
  }

  function openCategoryModal(existing = null) {
    openModal(
      existing ? "Edit Expense Category" : "Create Expense Category",
      `
      <div class="form-grid">
        <div class="form-field full">
          <label>Category Name</label>
          <input type="text" name="name" required value="${V.esc(existing?.name || "")}" placeholder="e.g., Fuel, Subscriptions, Travel" />
        </div>
        ${V.pickerHtml(existing?.icon_key || "shopping", existing?.color_hex || "#EF5350", ["food", "shopping", "transport", "bills", "home", "health", "education", "bag", "movie", "other"])}
      </div>
      <div class="modal-actions">
        <button type="button" class="btn-outline" data-close-modal>Cancel</button>
        <button type="submit" class="btn-primary">Save Category</button>
      </div>`,
      async (fd, close) => {
        await invoke("save_expense_category", {
          userId: state.ws.activeUserId,
          id: existing ? existing.id : null,
          name: String(fd.get("name")).trim(),
          iconKey: String(fd.get("iconKey") || "shopping"),
          colorHex: String(fd.get("colorHex") || "#EF5350"),
          description: ""
        });
        close();
        await refreshWorkspace();
        toast("Expense category saved.");
        scheduleAutoSync();
      }
    );
  }

  function openGoalModal(existing = null) {
    openModal(
      existing ? "Edit Savings Goal" : "Create Savings Goal",
      `
      <div class="form-grid">
        <div class="form-field full">
          <label>Goal Name</label>
          <input type="text" name="name" required value="${V.esc(existing?.name || "")}" placeholder="e.g., Emergency Fund, New Bike" />
        </div>
        <div class="form-field">
          <label>Target Amount</label>
          <input type="number" step="0.01" min="1" name="targetAmount" required value="${existing ? (existing.target_amount_paise / 100).toFixed(2) : ""}" />
        </div>
        <div class="form-field">
          <label>Initial Saved Amount</label>
          <input type="number" step="0.01" min="0" name="initialAmount" value="${existing ? (existing.initial_amount_paise / 100).toFixed(2) : "0"}" />
        </div>
        <div class="form-field">
          <label>Target Date (Optional)</label>
          <input type="date" name="targetDate" value="${existing?.target_date_millis ? V.millisToIso(existing.target_date_millis) : ""}" />
        </div>
        <div class="form-field">
          <label>Description</label>
          <input type="text" name="description" value="${V.esc(existing?.description || "")}" />
        </div>
        ${V.pickerHtml(existing?.icon_key || "savings", existing?.color_hex || "#00B04F", ["savings", "home", "transport", "education", "star", "bag", "wallet"])}
      </div>
      <div class="modal-actions">
        <button type="button" class="btn-outline" data-close-modal>Cancel</button>
        <button type="submit" class="btn-primary">Save Goal</button>
      </div>`,
      async (fd, close) => {
        await invoke("save_savings_goal", {
          userId: state.ws.activeUserId,
          id: existing ? existing.id : null,
          name: String(fd.get("name")).trim(),
          targetAmountPaise: toPaise(fd.get("targetAmount")),
          initialAmountPaise: toPaise(fd.get("initialAmount")),
          targetDateMillis: isoToMillis(fd.get("targetDate")),
          iconKey: String(fd.get("iconKey") || "savings"),
          colorHex: String(fd.get("colorHex") || "#00B04F"),
          description: String(fd.get("description") || "").trim()
        });
        close();
        await refreshWorkspace();
        toast("Savings goal saved.");
        scheduleAutoSync();
      }
    );
  }

  function openSavingsTxModal(goalId, txType) {
    openModal(
      txType === "WITHDRAWAL" ? "Withdraw from Savings Goal" : "Contribute to Savings Goal",
      `
      <div class="form-grid">
        <div class="form-field">
          <label>Amount</label>
          <input type="number" step="0.01" min="0.01" name="amount" required />
        </div>
        <div class="form-field">
          <label>${txType === "WITHDRAWAL" ? "Destination Wallet" : "Source Wallet"}</label>
          <select name="walletId" required>${walletOptionsHtml()}</select>
        </div>
        <div class="form-field">
          <label>Date</label>
          <input type="date" name="date" required value="${V.todayIso()}" />
        </div>
        <div class="form-field">
          <label>Description</label>
          <input type="text" name="description" value="${txType === "WITHDRAWAL" ? "Savings withdrawal" : "Savings contribution"}" />
        </div>
      </div>
      <div class="modal-actions">
        <button type="button" class="btn-outline" data-close-modal>Cancel</button>
        <button type="submit" class="btn-primary">Confirm</button>
      </div>`,
      async (fd, close) => {
        await invoke("add_savings_transaction", {
          userId: state.ws.activeUserId,
          goalId,
          walletId: Number(fd.get("walletId")),
          txType,
          amountPaise: toPaise(fd.get("amount")),
          dateMillis: isoToMillis(fd.get("date")) || Date.now(),
          description: String(fd.get("description") || "").trim()
        });
        close();
        await refreshWorkspace();
        toast("Savings transaction saved.");
        scheduleAutoSync();
      }
    );
  }

  function openDebtModal(kind) {
    const isLending = kind === "LENDING";
    openModal(
      isLending ? "Record Money Lent" : "Record Money Borrowed",
      `
      <div class="form-grid">
        <div class="form-field">
          <label>${isLending ? "Person Name" : "Lender Name"}</label>
          <input type="text" name="personName" required placeholder="Full name" />
        </div>
        <div class="form-field">
          <label>Amount</label>
          <input type="number" step="0.01" min="0.01" name="amount" required />
        </div>
        <div class="form-field">
          <label>${isLending ? "Paid From Wallet" : "Received Into Wallet"}</label>
          <select name="walletId" required>${walletOptionsHtml()}</select>
        </div>
        <div class="form-field">
          <label>Date</label>
          <input type="date" name="date" required value="${V.todayIso()}" />
        </div>
        <div class="form-field">
          <label>Expected Return / Due Date</label>
          <input type="date" name="dueDate" />
        </div>
        <div class="form-field">
          <label>Description</label>
          <input type="text" name="description" placeholder="Optional reason" />
        </div>
      </div>
      <div class="modal-actions">
        <button type="button" class="btn-outline" data-close-modal>Cancel</button>
        <button type="submit" class="btn-primary">Save Record</button>
      </div>`,
      async (fd, close) => {
        if (isLending) {
          await invoke("add_lending", {
            userId: state.ws.activeUserId,
            personName: String(fd.get("personName")).trim(),
            amountPaise: toPaise(fd.get("amount")),
            walletId: Number(fd.get("walletId")),
            lendingDateMillis: isoToMillis(fd.get("date")) || Date.now(),
            expectedReturnDateMillis: isoToMillis(fd.get("dueDate")),
            description: String(fd.get("description") || "").trim(),
            notes: ""
          });
        } else {
          await invoke("add_borrowing", {
            userId: state.ws.activeUserId,
            lenderName: String(fd.get("personName")).trim(),
            amountPaise: toPaise(fd.get("amount")),
            walletId: Number(fd.get("walletId")),
            borrowingDateMillis: isoToMillis(fd.get("date")) || Date.now(),
            expectedRepaymentDateMillis: isoToMillis(fd.get("dueDate")),
            description: String(fd.get("description") || "").trim(),
            notes: ""
          });
        }
        close();
        await refreshWorkspace();
        toast("Debt record saved & wallet updated.");
        scheduleAutoSync();
      }
    );
  }

  function openDebtRepayModal(kind, id) {
    const a = V.computeAnalytics(state.ws);
    const rec = kind === "LENDING" ? a.lendingsEnriched.find((x) => x.id === id) : a.borrowingsEnriched.find((x) => x.id === id);
    if (!rec) return;
    openModal(
      kind === "LENDING" ? "Record Repayment Received" : "Record Debt Repayment Paid",
      `
      <div class="form-grid">
        <div class="form-field">
          <label>Amount (Remaining: ${V.esc(fmt(rec.remainingPaise))})</label>
          <input type="number" step="0.01" min="0.01" max="${(rec.remainingPaise / 100).toFixed(2)}" name="amount" required value="${(rec.remainingPaise / 100).toFixed(2)}" />
        </div>
        <div class="form-field">
          <label>Wallet</label>
          <select name="walletId" required>${walletOptionsHtml()}</select>
        </div>
        <div class="form-field">
          <label>Date</label>
          <input type="date" name="date" required value="${V.todayIso()}" />
        </div>
        <div class="form-field">
          <label>Notes</label>
          <input type="text" name="notes" placeholder="Optional" />
        </div>
      </div>
      <div class="modal-actions">
        <button type="button" class="btn-outline" data-close-modal>Cancel</button>
        <button type="submit" class="btn-primary">Confirm Repayment</button>
      </div>`,
      async (fd, close) => {
        if (kind === "LENDING") {
          await invoke("record_lending_repayment", {
            userId: state.ws.activeUserId,
            lendingId: id,
            walletId: Number(fd.get("walletId")),
            amountPaise: toPaise(fd.get("amount")),
            dateMillis: isoToMillis(fd.get("date")) || Date.now(),
            notes: String(fd.get("notes") || "").trim()
          });
        } else {
          await invoke("record_borrowing_repayment", {
            userId: state.ws.activeUserId,
            borrowingId: id,
            walletId: Number(fd.get("walletId")),
            amountPaise: toPaise(fd.get("amount")),
            dateMillis: isoToMillis(fd.get("date")) || Date.now(),
            notes: String(fd.get("notes") || "").trim()
          });
        }
        close();
        await refreshWorkspace();
        toast("Repayment saved.");
        scheduleAutoSync();
      }
    );
  }

  function openBudgetModal(existing = null) {
    const now = new Date();
    const defStart = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}-01`;
    const defEnd = V.millisToIso(new Date(now.getFullYear(), now.getMonth() + 1, 0).getTime());
    openModal(
      existing ? "Edit Budget" : "Create Budget",
      `
      <div class="form-grid">
        <div class="form-field">
          <label>Budget Name</label>
          <input type="text" name="name" required value="${V.esc(existing?.name || "")}" placeholder="e.g., Monthly Food Budget" />
        </div>
        <div class="form-field">
          <label>Spending Limit</label>
          <input type="number" step="0.01" min="1" name="amount" required value="${existing ? (existing.amount_paise / 100).toFixed(2) : ""}" />
        </div>
        <div class="form-field">
          <label>Category</label>
          <select name="categoryId">
            <option value="">All Expenses (Overall)</option>
            ${state.ws.expenseCategories.map((c) => `<option value="${c.id}" ${existing?.category_id === c.id ? "selected" : ""}>${V.esc(c.name)}</option>`).join("")}
          </select>
        </div>
        <div class="form-field">
          <label>Period</label>
          <select name="periodType">
            <option value="MONTHLY" ${existing?.period_type === "MONTHLY" ? "selected" : ""}>Monthly</option>
            <option value="WEEKLY" ${existing?.period_type === "WEEKLY" ? "selected" : ""}>Weekly</option>
            <option value="CUSTOM" ${existing?.period_type === "CUSTOM" ? "selected" : ""}>Custom</option>
          </select>
        </div>
        <div class="form-field">
          <label>Start Date</label>
          <input type="date" name="startDate" required value="${existing ? V.millisToIso(existing.start_date_millis) : defStart}" />
        </div>
        <div class="form-field">
          <label>End Date</label>
          <input type="date" name="endDate" required value="${existing ? V.millisToIso(existing.end_date_millis) : defEnd}" />
        </div>
        <div class="form-field full">
          <label>Alert Thresholds (%)</label>
          <input type="text" name="alerts" value="${V.esc(existing?.alert_thresholds_csv || "50,75,90,100")}" />
        </div>
      </div>
      <div class="modal-actions">
        <button type="button" class="btn-outline" data-close-modal>Cancel</button>
        <button type="submit" class="btn-primary">Save Budget</button>
      </div>`,
      async (fd, close) => {
        const sMs = isoToMillis(fd.get("startDate")) || Date.now();
        const eMs = Math.max(sMs, (isoToMillis(fd.get("endDate")) || sMs) + 86399000);
        await invoke("save_budget", {
          userId: state.ws.activeUserId,
          id: existing ? existing.id : null,
          name: String(fd.get("name")).trim(),
          categoryId: fd.get("categoryId") ? Number(fd.get("categoryId")) : null,
          amountPaise: toPaise(fd.get("amount")),
          periodType: String(fd.get("periodType") || "MONTHLY"),
          startDateMillis: sMs,
          endDateMillis: eMs,
          alertThresholdsCsv: String(fd.get("alerts") || "50,75,90,100").trim()
        });
        close();
        await refreshWorkspace();
        toast("Budget saved.");
        scheduleAutoSync();
      }
    );
  }

  function openEditProfileModal() {
    const s = state.ws.session;
    openModal(
      "Edit Profile",
      `
      <div class="form-grid">
        <div class="form-field full">
          <label>Display Name</label>
          <input type="text" name="displayName" required value="${V.esc(s.displayName || "")}" />
        </div>
        <div class="form-field full">
          <label>Profile Picture URL (Optional)</label>
          <input type="text" name="photoUrl" value="${V.esc(s.photoUrl || "")}" placeholder="https://..." />
        </div>
      </div>
      <div class="modal-actions">
        <button type="button" class="btn-outline" data-close-modal>Cancel</button>
        <button type="submit" class="btn-primary">Save Profile</button>
      </div>`,
      async (fd, close) => {
        await invoke("update_user_display_name", { displayName: String(fd.get("displayName")).trim() });
        await invoke("update_user_photo_url", { photoUrl: String(fd.get("photoUrl") || "").trim() });
        close();
        await refreshWorkspace();
        toast("Profile updated.");
        scheduleAutoSync();
      }
    );
  }

  function openPinModal() {
    openModal(
      "Configure App Lock PIN",
      `
      <div class="form-grid">
        <div class="form-field full">
          <label>New 4 to 6-Digit PIN (leave blank to disable PIN lock)</label>
          <input type="password" inputmode="numeric" maxlength="6" name="pinCode" value="${V.esc(state.ws.settings.pinCode || "")}" placeholder="e.g., 1234" />
        </div>
      </div>
      <div class="modal-actions">
        <button type="button" class="btn-outline" data-close-modal>Cancel</button>
        <button type="submit" class="btn-primary">Save PIN</button>
      </div>`,
      async (fd, close) => {
        const pin = String(fd.get("pinCode") || "").trim();
        if (pin && !/^\d{4,6}$/.test(pin)) {
          throw new Error("PIN must be 4 to 6 digits.");
        }
        state.ui.unlocked = true;
        await updateSettings({ pinCode: pin });
        close();
        toast(pin ? "App Lock PIN saved." : "PIN Lock disabled.");
      }
    );
  }

  // --- EXPORT EXCEL (CSV), PRINT/PDF, JSON BACKUP & RESTORE ---
  function exportExcelCsv() {
    const a = V.computeAnalytics(state.ws);
    const headers = ["Date", "Type", "Description", "Person", "Wallet", "Payment Method", "Amount", "Sync Status", "Notes"];
    const csvEsc = (v) => `"${String(v ?? "").replace(/"/g, '""')}"`;
    const rows = state.ws.transactions.map((tx) => [
      V.millisToIso(tx.date_millis),
      tx.type,
      tx.description,
      tx.related_person,
      a.walletMap.get(tx.wallet_id)?.name || "",
      tx.payment_method,
      ((Number(tx.amount_paise) || 0) / 100).toFixed(2),
      tx.sync_status,
      tx.notes
    ]);
    const csv = "\uFEFF" + [headers.map(csvEsc).join(","), ...rows.map((r) => r.map(csvEsc).join(","))].join("\r\n");
    downloadBlob(csv, `Walletto_Ledger_${V.todayIso()}.csv`, "text/csv;charset=utf-8");
    toast("Excel CSV report downloaded.");
  }

  async function exportBackupJson() {
    const backup = {
      app: "Walletto-mt-Desktop",
      schemaVersion: 2,
      exportedAtMillis: Date.now(),
      userId: state.ws.activeUserId,
      wallets: state.ws.wallets,
      cashSources: state.ws.cashSources,
      cashEarnings: state.ws.cashEarnings,
      cashEarningPayments: state.ws.cashEarningPayments,
      incomeFolders: state.ws.incomeFolders,
      earnings: state.ws.earnings,
      earningPayments: state.ws.earningPayments,
      expenseCategories: state.ws.expenseCategories,
      transactions: state.ws.transactions,
      lendings: state.ws.lendings,
      lendingRepayments: state.ws.lendingRepayments,
      borrowings: state.ws.borrowings,
      borrowingRepayments: state.ws.borrowingRepayments,
      savingsGoals: state.ws.savingsGoals,
      savingsTransactions: state.ws.savingsTransactions,
      budgets: state.ws.budgets
    };
    downloadBlob(JSON.stringify(backup, null, 2), `Walletto_Backup_${V.todayIso()}.json`, "application/json");
    await updateSettings({ lastBackupMillis: Date.now() });
    toast("Full JSON backup exported.");
  }

  async function restoreBackupJson(text) {
    const parsed = JSON.parse(text);
    // Normalize snake_case backup rows to RemoteSyncBundle camelCase format for safe non-destructive merge
    const toCamelDoc = (r) => ({
      syncId: r.sync_id || r.syncId,
      localId: r.id ?? r.localId ?? 0,
      version: Math.max(1, Number(r.version) || 1),
      deleted: Boolean(r.is_deleted ?? r.deleted),
      clientUpdatedAtMillis: Number(r.updated_at ?? r.clientUpdatedAtMillis) || Date.now(),
      name: r.name,
      iconKey: r.icon_key ?? r.iconKey,
      colorHex: r.color_hex ?? r.colorHex,
      description: r.description,
      sortOrder: r.sort_order ?? r.sortOrder ?? 0,
      archived: Boolean(r.is_archived ?? r.archived),
      initialBalancePaise: r.initial_balance_paise ?? r.initialBalancePaise ?? 0,
      type: r.type,
      amountPaise: r.amount_paise ?? r.amountPaise,
      dateMillis: r.date_millis ?? r.dateMillis,
      walletId: r.wallet_id ?? r.walletId,
      targetWalletId: r.target_wallet_id ?? r.targetWalletId,
      categoryId: r.category_id ?? r.categoryId,
      folderId: r.folder_id ?? r.folderId,
      cashSourceId: r.cash_source_id ?? r.cashSourceId,
      referenceId: r.reference_id ?? r.referenceId,
      relatedPerson: r.related_person ?? r.relatedPerson,
      notes: r.notes,
      paymentMethod: r.payment_method ?? r.paymentMethod,
      sourceId: r.source_id ?? r.sourceId,
      personName: r.person_name ?? r.personName,
      customerName: r.customer_name ?? r.customerName,
      serviceDescription: r.service_description ?? r.serviceDescription,
      totalAmountPaise: r.total_amount_paise ?? r.totalAmountPaise,
      expectedPaymentDateMillis: r.expected_payment_date_millis ?? r.expectedPaymentDateMillis,
      actualPaymentDateMillis: r.actual_payment_date_millis ?? r.actualPaymentDateMillis,
      status: r.status,
      destinationWalletId: r.destination_wallet_id ?? r.destinationWalletId,
      cashEarningId: r.cash_earning_id ?? r.cashEarningId,
      transactionId: r.transaction_id ?? r.transactionId,
      paymentDateMillis: r.payment_date_millis ?? r.paymentDateMillis,
      earningId: r.earning_id ?? r.earningId,
      lendingDateMillis: r.lending_date_millis ?? r.lendingDateMillis,
      expectedReturnDateMillis: r.expected_return_date_millis ?? r.expectedReturnDateMillis,
      lendingId: r.lending_id ?? r.lendingId,
      lenderName: r.lender_name ?? r.lenderName,
      borrowingDateMillis: r.borrowing_date_millis ?? r.borrowingDateMillis,
      expectedRepaymentDateMillis: r.expected_repayment_date_millis ?? r.expectedRepaymentDateMillis,
      borrowingId: r.borrowing_id ?? r.borrowingId,
      targetAmountPaise: r.target_amount_paise ?? r.targetAmountPaise,
      initialAmountPaise: r.initial_amount_paise ?? r.initialAmountPaise,
      startDateMillis: r.start_date_millis ?? r.startDateMillis,
      targetDateMillis: r.target_date_millis ?? r.targetDateMillis,
      goalId: r.goal_id ?? r.goalId,
      periodType: r.period_type ?? r.periodType,
      endDateMillis: r.end_date_millis ?? r.endDateMillis,
      alertThresholdsCsv: r.alert_thresholds_csv ?? r.alertThresholdsCsv
    });
    const keys = [
      "wallets", "cashSources", "incomeFolders", "expenseCategories", "savingsGoals",
      "transactions", "cashEarnings", "cashEarningPayments", "earnings", "earningPayments",
      "lendings", "lendingRepayments", "borrowings", "borrowingRepayments", "savingsTransactions", "budgets"
    ];
    const bundle = {};
    for (const k of keys) bundle[k] = (parsed[k] || []).map(toCamelDoc);
    const applied = await invoke("apply_remote_sync", { userId: state.ws.activeUserId, bundle });
    await refreshWorkspace();
    toast(`Backup restored safely (${applied} records merged).`);
  }

  function downloadBlob(content, filename, mime) {
    const blob = new Blob([content], { type: mime });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }

  // --- GLOBAL DELEGATED CLICK HANDLER ---
  async function handleContentClick(e) {
    const navBtn = e.target.closest("[data-nav]");
    if (navBtn) {
      state.view = navBtn.getAttribute("data-nav");
      state.ui.selectedCashSourceId = null;
      render();
      return;
    }

    const btn = e.target.closest("[data-action]");
    if (!btn) return;
    const action = btn.getAttribute("data-action");
    const id = Number(btn.getAttribute("data-id") || 0);
    const uid = state.ws.activeUserId;

    try {
      switch (action) {
        case "modal-tx":
          openTransactionModal(btn.getAttribute("data-tx-type") || "EXPENSE");
          break;
        case "edit-tx": {
          const tx = state.ws.transactions.find((x) => x.id === id);
          if (tx) openTransactionModal(tx.type, tx);
          break;
        }
        case "delete-tx":
          if (confirm("Delete this transaction?")) {
            await invoke("delete_transaction", { userId: uid, id });
            await refreshWorkspace();
            toast("Transaction deleted.");
            scheduleAutoSync();
          }
          break;
        case "modal-source":
          openSourceModal(id ? state.ws.cashSources.find((x) => x.id === id) : null);
          break;
        case "open-source":
          state.ui.selectedCashSourceId = id;
          state.ui.sourceStatusFilter = "ALL";
          render();
          break;
        case "close-source":
          state.ui.selectedCashSourceId = null;
          render();
          break;
        case "filter-source-status":
          state.ui.sourceStatusFilter = btn.getAttribute("data-status") || "ALL";
          render();
          break;
        case "reorder-source":
          await invoke("reorder_cash_source", { userId: uid, id, delta: Number(btn.getAttribute("data-delta")) });
          await refreshWorkspace();
          scheduleAutoSync();
          break;
        case "delete-source":
          if (confirm("Delete this Cash Source?")) {
            await invoke("delete_cash_source", { userId: uid, id });
            await refreshWorkspace();
            toast("Cash Source deleted.");
            scheduleAutoSync();
          }
          break;
        case "modal-cash-earning":
          openCashEarningModal(btn.getAttribute("data-source-id") || state.ui.selectedCashSourceId);
          break;
        case "modal-cash-pay":
          openCashPaymentModal(id, btn.getAttribute("data-mode") || "full");
          break;
        case "delete-cash-earning":
          if (confirm("Delete this Cash Earning and any linked payment entries?")) {
            await invoke("delete_cash_earning", { userId: uid, id });
            await refreshWorkspace();
            toast("Cash Earning deleted.");
            scheduleAutoSync();
          }
          break;
        case "modal-wallet":
          openWalletModal(id ? state.ws.wallets.find((x) => x.id === id) : null);
          break;
        case "delete-wallet":
          if (confirm("Delete this wallet?")) {
            await invoke("delete_wallet", { userId: uid, id });
            await refreshWorkspace();
            toast("Wallet deleted.");
            scheduleAutoSync();
          }
          break;
        case "select-folder":
          state.ui.selectedFolderId = id;
          render();
          break;
        case "modal-folder":
          openFolderModal(id ? state.ws.incomeFolders.find((x) => x.id === id) : null);
          break;
        case "delete-folder":
          if (confirm("Delete this Income Folder?")) {
            await invoke("delete_income_folder", { userId: uid, id });
            await refreshWorkspace();
            toast("Income folder deleted.");
            scheduleAutoSync();
          }
          break;
        case "modal-folder-earning":
          openFolderEarningModal(btn.getAttribute("data-folder-id") || state.ui.selectedFolderId);
          break;
        case "modal-folder-pay":
          openFolderPaymentModal(id);
          break;
        case "delete-folder-earning":
          if (confirm("Delete this earning?")) {
            await invoke("delete_folder_earning", { userId: uid, id });
            await refreshWorkspace();
            toast("Earning deleted.");
            scheduleAutoSync();
          }
          break;
        case "modal-category":
          openCategoryModal(id ? state.ws.expenseCategories.find((x) => x.id === id) : null);
          break;
        case "delete-category":
          if (confirm("Delete this expense category?")) {
            await invoke("delete_expense_category", { userId: uid, id });
            await refreshWorkspace();
            toast("Category deleted.");
            scheduleAutoSync();
          }
          break;
        case "modal-goal":
          openGoalModal(id ? state.ws.savingsGoals.find((x) => x.id === id) : null);
          break;
        case "delete-goal":
          if (confirm("Delete this savings goal?")) {
            await invoke("delete_savings_goal", { userId: uid, id });
            await refreshWorkspace();
            toast("Savings goal deleted.");
            scheduleAutoSync();
          }
          break;
        case "modal-savings-tx":
          openSavingsTxModal(id, btn.getAttribute("data-type") || "CONTRIBUTION");
          break;
        case "debts-tab":
          state.ui.debtsTab = btn.getAttribute("data-tab") || "LENDING";
          render();
          break;
        case "modal-lending":
          openDebtModal("LENDING");
          break;
        case "modal-borrowing":
          openDebtModal("BORROWING");
          break;
        case "modal-debt-repay":
          openDebtRepayModal(btn.getAttribute("data-kind"), id);
          break;
        case "delete-lending":
          if (confirm("Delete this lending record and its repayments?")) {
            await invoke("delete_lending", { userId: uid, id });
            await refreshWorkspace();
            toast("Lending deleted.");
            scheduleAutoSync();
          }
          break;
        case "delete-borrowing":
          if (confirm("Delete this borrowing record and its repayments?")) {
            await invoke("delete_borrowing", { userId: uid, id });
            await refreshWorkspace();
            toast("Borrowing deleted.");
            scheduleAutoSync();
          }
          break;
        case "modal-budget":
          openBudgetModal(id ? state.ws.budgets.find((x) => x.id === id) : null);
          break;
        case "delete-budget":
          if (confirm("Delete this budget?")) {
            await invoke("delete_budget", { userId: uid, id });
            await refreshWorkspace();
            toast("Budget deleted.");
            scheduleAutoSync();
          }
          break;
        case "cal-nav": {
          const delta = Number(btn.getAttribute("data-delta") || 0);
          const next = new Date(state.ui.calYear, state.ui.calMonth + delta, 1);
          state.ui.calYear = next.getFullYear();
          state.ui.calMonth = next.getMonth();
          render();
          break;
        }
        case "cal-today": {
          const now = new Date();
          state.ui.calYear = now.getFullYear();
          state.ui.calMonth = now.getMonth();
          state.ui.calSelectedDate = V.todayIso();
          render();
          break;
        }
        case "cal-select":
          state.ui.calSelectedDate = btn.getAttribute("data-date");
          render();
          break;
        case "google-sign-in":
          await startGoogleSignIn();
          break;
        case "sign-out":
          if (confirm("Sign out of Google? Your local SQLite data stays completely safe and isolated on this PC.")) {
            await invoke("sign_out_session");
            await refreshWorkspace();
            toast("Signed out safely. Local data preserved.");
          }
          break;
        case "migrate-guest":
          await invoke("migrate_guest_data", { targetUserId: state.ws.activeUserId });
          await refreshWorkspace();
          toast("Guest records migrated to your Google account!");
          await runCloudSync(false);
          break;
        case "sync-now":
          await runCloudSync(false);
          break;
        case "modal-edit-profile":
          openEditProfileModal();
          break;
        case "toggle-theme":
          await updateSettings({ darkTheme: !state.ws.settings.darkTheme });
          break;
        case "toggle-privacy":
          await updateSettings({ hideBalances: !state.ws.settings.hideBalances });
          break;
        case "toggle-notifications":
          await updateSettings({ notificationsEnabled: !state.ws.settings.notificationsEnabled });
          break;
        case "modal-pin":
          openPinModal();
          break;
        case "lock-now":
          state.ui.unlocked = false;
          applyGlobalThemeAndLocale();
          break;
        case "export-json":
          await exportBackupJson();
          break;
        case "import-json":
          document.getElementById("jsonRestoreInput")?.click();
          break;
      }
    } catch (err) {
      toast(String(err?.message || err), true);
    }
  }

  // --- BOOTSTRAP ---
  async function init() {
    // Sidebar nav
    document.querySelectorAll(".nav-item").forEach((btn) => {
      btn.addEventListener("click", () => {
        state.view = btn.getAttribute("data-view");
        state.ui.selectedCashSourceId = null;
        render();
      });
    });

    document.getElementById("accountMiniCard")?.addEventListener("click", () => {
      state.view = "profile";
      render();
    });
    document.getElementById("btnQuickAdd")?.addEventListener("click", () => openTransactionModal("EXPENSE"));
    document.getElementById("btnSidebarGoogleSignIn")?.addEventListener("click", () => startGoogleSignIn());
    document.getElementById("btnWelcomeGoogle")?.addEventListener("click", () => startGoogleSignIn());
    document.getElementById("btnWelcomeGuest")?.addEventListener("click", () => {
      localStorage.setItem("walletto_desktop_welcome_done", "1");
      setWelcomeAuthError("");
      document.getElementById("welcomeOverlay")?.classList.add("hidden");
    });
    document.getElementById("btnManualSync")?.addEventListener("click", () => runCloudSync(false));
    document.getElementById("btnTogglePrivacy")?.addEventListener("click", () => updateSettings({ hideBalances: !state.ws.settings.hideBalances }));
    document.getElementById("btnExportCsv")?.addEventListener("click", exportExcelCsv);
    document.getElementById("btnExportPdf")?.addEventListener("click", () => window.print());

    document.getElementById("globalSearch")?.addEventListener("input", (e) => {
      state.ui.searchQuery = e.target.value;
      render();
    });

    document.getElementById("viewContainer")?.addEventListener("click", handleContentClick);

    // PIN unlock
    const tryUnlock = () => {
      const inp = document.getElementById("pinUnlockInput");
      const err = document.getElementById("pinUnlockError");
      if (inp.value === state.ws.settings.pinCode) {
        state.ui.unlocked = true;
        inp.value = "";
        err.classList.add("hidden");
        applyGlobalThemeAndLocale();
      } else {
        err.textContent = "Incorrect PIN. Please try again.";
        err.classList.remove("hidden");
      }
    };
    document.getElementById("btnUnlockPin")?.addEventListener("click", tryUnlock);
    document.getElementById("pinUnlockInput")?.addEventListener("keydown", (e) => {
      if (e.key === "Enter") tryUnlock();
    });

    // Keyboard shortcuts
    window.addEventListener("keydown", (e) => {
      if (!e.ctrlKey && !e.metaKey) return;
      const k = e.key.toLowerCase();
      if (k === "k") { e.preventDefault(); document.getElementById("globalSearch")?.focus(); }
      else if (k === "n") { e.preventDefault(); openTransactionModal("EXPENSE"); }
      else if (k === "s") { e.preventDefault(); runCloudSync(false); }
      else if (k === "w") { e.preventDefault(); state.view = "wallets"; render(); }
      else if (k >= "0" && k <= "9") {
        e.preventDefault();
        const map = { "1": "dashboard", "2": "transactions", "3": "cash_sources", "4": "income", "5": "expenses", "6": "savings", "7": "debts", "8": "budgets", "9": "analytics", "0": "calendar" };
        if (map[k]) { state.view = map[k]; state.ui.selectedCashSourceId = null; render(); }
      }
    });

    window.addEventListener("online", () => {
      applyGlobalThemeAndLocale();
      if (state.ws?.session?.isGoogleSignedIn) runCloudSync(true);
    });
    window.addEventListener("offline", () => applyGlobalThemeAndLocale());

    await refreshWorkspace(true);
    if (state.ws?.session?.isGoogleSignedIn && navigator.onLine) {
      runCloudSync(true);
    }
  }

  document.addEventListener("DOMContentLoaded", init);
})();
