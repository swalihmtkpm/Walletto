// Wallettoᵐᵗ Desktop Bidirectional Firestore Cloud Sync Engine
// 100% compliant with /firestore.rules and Android CloudSyncEngine.kt across all 16 collections + users/{uid}.
window.WallettoSync = (() => {
  const COLLECTIONS = [
    "wallets",
    "cash_sources",
    "income_folders",
    "expense_categories",
    "savings_goals",
    "transactions",
    "cash_earnings",
    "cash_earning_payments",
    "earnings",
    "earning_payments",
    "lendings",
    "lending_repayments",
    "borrowings",
    "borrowing_repayments",
    "savings_transactions",
    "budgets"
  ];

  const COLLECTION_TO_BUNDLE_KEY = {
    wallets: "wallets",
    cash_sources: "cashSources",
    income_folders: "incomeFolders",
    expense_categories: "expenseCategories",
    savings_goals: "savingsGoals",
    transactions: "transactions",
    cash_earnings: "cashEarnings",
    cash_earning_payments: "cashEarningPayments",
    earnings: "earnings",
    earning_payments: "earningPayments",
    lendings: "lendings",
    lending_repayments: "lendingRepayments",
    borrowings: "borrowings",
    borrowing_repayments: "borrowingRepayments",
    savings_transactions: "savingsTransactions",
    budgets: "budgets"
  };

  let bundledFirebaseConfig = null;

  async function loadBundledConfig() {
    if (bundledFirebaseConfig) return bundledFirebaseConfig;
    try {
      const resp = await fetch("./firebase-config.json", { cache: "no-store" });
      if (resp.ok) {
        bundledFirebaseConfig = await resp.json();
        return bundledFirebaseConfig;
      }
    } catch (_) {
      // ignore if opened outside dist
    }
    return { projectId: "", apiKey: "", authDomain: "", databaseId: "(default)", appId: "" };
  }

  function parseFirebaseConfig(bundled, customJsonStr) {
    let custom = null;
    if (customJsonStr && customJsonStr.trim()) {
      try {
        const raw = JSON.parse(customJsonStr);
        // Accept either our flat config OR raw Android google-services.json!
        if (raw.project_info && Array.isArray(raw.client)) {
          const client =
            raw.client.find((c) => c?.client_info?.android_client_info?.package_name === "com.walletto.mt") ||
            raw.client[0];
          const projectId = raw.project_info.project_id || "";
          custom = {
            projectId,
            apiKey: client?.api_key?.[0]?.current_key || "",
            authDomain: projectId ? `${projectId}.firebaseapp.com` : "",
            databaseId: bundled?.databaseId || "(default)",
            appId: client?.client_info?.mobilesdk_app_id || ""
          };
        } else {
          custom = raw;
        }
      } catch (_) {
        custom = null;
      }
    }
    const bundledDb = bundled?.databaseId && bundled.databaseId !== "(default)" ? bundled.databaseId : "";
    const customDb = custom?.databaseId && custom.databaseId !== "(default)" ? custom.databaseId : "";
    const merged = {
      projectId: bundled?.projectId || custom?.projectId || "",
      apiKey: bundled?.apiKey || custom?.apiKey || "",
      authDomain: bundled?.authDomain || custom?.authDomain || "",
      databaseId: bundledDb || customDb || bundled?.databaseId || custom?.databaseId || "(default)",
      appId: bundled?.appId || custom?.appId || ""
    };
    if (!merged.authDomain && merged.projectId) {
      merged.authDomain = `${merged.projectId}.firebaseapp.com`;
    }
    return merged;
  }

  function decodeJwtPayload(token) {
    try {
      if (!token || typeof token !== "string") return null;
      const parts = token.split(".");
      if (parts.length < 2) return null;
      let b64 = parts[1].replace(/-/g, "+").replace(/_/g, "/");
      while (b64.length % 4 !== 0) b64 += "=";
      const jsonStr = atob(b64);
      return JSON.parse(jsonStr);
    } catch (_) {
      return null;
    }
  }

  function isJwtExpiredOrNearExpiry(payload) {
    if (!payload || typeof payload.exp !== "number") return true;
    return payload.exp * 1000 <= Date.now() + 120 * 1000;
  }

  async function refreshIdTokenIfNeeded(session, config, persistTokens, forceRefresh = false) {
    if (!session || !session.isGoogleSignedIn) {
      throw new Error("Sign in with Google first to sync with the cloud.");
    }
    const existingPayload = decodeJwtPayload(session.idToken);
    const tokenStillFresh =
      !forceRefresh &&
      Boolean(session.idToken) &&
      existingPayload &&
      !isJwtExpiredOrNearExpiry(existingPayload) &&
      (!existingPayload.aud || existingPayload.aud === config.projectId);

    if (tokenStillFresh) {
      return session.idToken;
    }
    if (!session.refreshToken) {
      if (session.idToken && existingPayload && !isJwtExpiredOrNearExpiry(existingPayload)) {
        return session.idToken;
      }
      throw new Error("Session token expired. Please Sign Out and Sign in with Google again.");
    }
    const url = `https://securetoken.googleapis.com/v1/token?key=${encodeURIComponent(config.apiKey)}`;
    const body = new URLSearchParams({
      grant_type: "refresh_token",
      refresh_token: session.refreshToken
    });
    const resp = await fetch(url, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body
    });
    if (!resp.ok) {
      const errText = await resp.text();
      throw new Error(`Token refresh failed (${resp.status}). Please Sign Out and Sign in with Google again. ${errText.slice(0, 120)}`);
    }
    const data = await resp.json();
    const newIdToken = data.id_token;
    const newRefresh = data.refresh_token || session.refreshToken;
    session.idToken = newIdToken;
    session.refreshToken = newRefresh;
    session.tokenUpdatedAt = Date.now();
    if (persistTokens) {
      await persistTokens(newIdToken, newRefresh);
    }
    return newIdToken;
  }

  // --- Firestore REST Value Converters ---
  function toFsVal(val) {
    if (val === null || val === undefined) return { nullValue: null };
    if (typeof val === "boolean") return { booleanValue: val };
    if (typeof val === "number") {
      return { integerValue: String(Math.trunc(val)) };
    }
    return { stringValue: String(val) };
  }

  function fromFsVal(v) {
    if (!v || typeof v !== "object") return null;
    if ("nullValue" in v) return null;
    if ("booleanValue" in v) return Boolean(v.booleanValue);
    if ("integerValue" in v) return Number(v.integerValue);
    if ("doubleValue" in v) return Number(v.doubleValue);
    if ("stringValue" in v) return String(v.stringValue);
    if ("timestampValue" in v) return Date.parse(v.timestampValue) || 0;
    return null;
  }

  function decodeDocument(doc) {
    const out = {};
    const nameParts = String(doc.name || "").split("/");
    out.syncId = nameParts[nameParts.length - 1] || "";
    const fields = doc.fields || {};
    for (const [k, v] of Object.entries(fields)) {
      out[k] = fromFsVal(v);
    }
    return out;
  }

  function safeStr(v, fallback = "", maxLen = 300) {
    const s = String(v ?? "").trim();
    const chosen = s.length > 0 ? s : fallback;
    return chosen.slice(0, maxLen);
  }

  function posInt(v, fallback = 1) {
    const n = Math.trunc(Number(v) || 0);
    return n > 0 ? n : fallback;
  }

  function nonNegInt(v, fallback = 0) {
    const n = Math.trunc(Number(v) || 0);
    return n >= 0 ? n : fallback;
  }

  function optInt(v) {
    if (v === null || v === undefined || v === "") return null;
    const n = Math.trunc(Number(v));
    return Number.isFinite(n) ? n : null;
  }

  // Builds exact field payload validated by /firestore.rules for each of the 16 collections
  function mapLocalRowToFirestoreFields(collection, row, uid) {
    const base = {
      userId: uid,
      localId: nonNegInt(row.id, 0),
      deleted: Boolean(row.is_deleted),
      version: Math.max(1, nonNegInt(row.version, 1)),
      clientUpdatedAtMillis: nonNegInt(row.updated_at, Date.now())
    };

    const named = {
      name: safeStr(row.name, "Untitled", 100),
      iconKey: safeStr(row.icon_key, "wallet", 50),
      colorHex: safeStr(row.color_hex, "#00B04F", 16).length >= 4 ? safeStr(row.color_hex, "#00B04F", 16) : "#00B04F",
      description: String(row.description ?? "").slice(0, 500),
      sortOrder: nonNegInt(row.sort_order, 0),
      archived: Boolean(row.is_archived)
    };

    switch (collection) {
      case "wallets":
        return { ...base, ...named, initialBalancePaise: Math.trunc(Number(row.initial_balance_paise) || 0) };
      case "cash_sources":
      case "income_folders":
      case "expense_categories":
        return { ...base, ...named };
      case "savings_goals": {
        const out = {
          ...base,
          ...named,
          targetAmountPaise: posInt(row.target_amount_paise, 100),
          initialAmountPaise: nonNegInt(row.initial_amount_paise, 0),
          startDateMillis: nonNegInt(row.start_date_millis, Date.now())
        };
        const td = optInt(row.target_date_millis);
        if (td !== null) out.targetDateMillis = td;
        return out;
      }
      case "transactions": {
        const validTypes = [
          "INCOME_RECEIVED", "EXPENSE", "WALLET_TRANSFER",
          "LENDING_GIVEN", "LENDING_REPAYMENT",
          "BORROWING_RECEIVED", "BORROWING_REPAYMENT",
          "SAVINGS_CONTRIBUTION", "SAVINGS_WITHDRAWAL"
        ];
        const out = {
          ...base,
          type: validTypes.includes(row.type) ? row.type : "EXPENSE",
          amountPaise: posInt(row.amount_paise, 1),
          dateMillis: nonNegInt(row.date_millis, Date.now()),
          walletId: nonNegInt(row.wallet_id, 0),
          relatedPerson: String(row.related_person ?? "").slice(0, 120),
          description: String(row.description ?? "").slice(0, 300),
          notes: String(row.notes ?? "").slice(0, 1000),
          paymentMethod: safeStr(row.payment_method, "Cash", 50)
        };
        for (const [col, key] of [
          ["target_wallet_id", "targetWalletId"],
          ["category_id", "categoryId"],
          ["folder_id", "folderId"],
          ["cash_source_id", "cashSourceId"],
          ["reference_id", "referenceId"]
        ]) {
          const val = optInt(row[col]);
          if (val !== null) out[key] = val;
        }
        return out;
      }
      case "cash_earnings": {
        const validSt = ["RECEIVED", "PENDING", "PARTIALLY_RECEIVED", "OVERDUE"];
        const out = {
          ...base,
          sourceId: nonNegInt(row.source_id, 0),
          personName: String(row.person_name ?? "").slice(0, 120),
          customerName: String(row.customer_name ?? "").slice(0, 120),
          serviceDescription: safeStr(row.service_description, "Service", 300),
          totalAmountPaise: posInt(row.total_amount_paise, 1),
          dateMillis: nonNegInt(row.date_millis, Date.now()),
          status: validSt.includes(row.status) ? row.status : "PENDING",
          paymentMethod: safeStr(row.payment_method, "Cash", 50),
          notes: String(row.notes ?? "").slice(0, 1000)
        };
        const exp = optInt(row.expected_payment_date_millis);
        if (exp !== null) out.expectedPaymentDateMillis = exp;
        const act = optInt(row.actual_payment_date_millis);
        if (act !== null) out.actualPaymentDateMillis = act;
        const dw = optInt(row.destination_wallet_id);
        if (dw !== null) out.destinationWalletId = dw;
        return out;
      }
      case "cash_earning_payments":
        return {
          ...base,
          cashEarningId: nonNegInt(row.cash_earning_id, 0),
          walletId: nonNegInt(row.wallet_id, 0),
          transactionId: nonNegInt(row.transaction_id, 0),
          amountPaise: posInt(row.amount_paise, 1),
          paymentDateMillis: nonNegInt(row.payment_date_millis, Date.now()),
          paymentMethod: safeStr(row.payment_method, "Cash", 50),
          notes: String(row.notes ?? "").slice(0, 1000)
        };
      case "earnings": {
        const validSt = ["RECEIVED", "PENDING", "PARTIALLY_RECEIVED"];
        const out = {
          ...base,
          folderId: nonNegInt(row.folder_id, 0),
          customerName: String(row.customer_name ?? "").slice(0, 120),
          serviceDescription: safeStr(row.service_description, "Service", 300),
          totalAmountPaise: posInt(row.total_amount_paise, 1),
          dateMillis: nonNegInt(row.date_millis, Date.now()),
          status: validSt.includes(row.status) ? row.status : "PENDING",
          paymentMethod: safeStr(row.payment_method, "Cash", 50),
          notes: String(row.notes ?? "").slice(0, 1000)
        };
        const exp = optInt(row.expected_payment_date_millis);
        if (exp !== null) out.expectedPaymentDateMillis = exp;
        return out;
      }
      case "earning_payments":
        return {
          ...base,
          earningId: nonNegInt(row.earning_id, 0),
          walletId: nonNegInt(row.wallet_id, 0),
          transactionId: nonNegInt(row.transaction_id, 0),
          amountPaise: posInt(row.amount_paise, 1),
          dateMillis: nonNegInt(row.date_millis, Date.now()),
          paymentMethod: safeStr(row.payment_method, "Cash", 50),
          notes: String(row.notes ?? "").slice(0, 1000)
        };
      case "lendings": {
        const out = {
          ...base,
          personName: safeStr(row.person_name, "Person", 120),
          amountPaise: posInt(row.amount_paise, 1),
          walletId: nonNegInt(row.wallet_id, 0),
          transactionId: nonNegInt(row.transaction_id, 0),
          lendingDateMillis: nonNegInt(row.lending_date_millis, Date.now()),
          description: String(row.description ?? "").slice(0, 300),
          notes: String(row.notes ?? "").slice(0, 1000)
        };
        const exp = optInt(row.expected_return_date_millis);
        if (exp !== null) out.expectedReturnDateMillis = exp;
        return out;
      }
      case "lending_repayments":
        return {
          ...base,
          lendingId: nonNegInt(row.lending_id, 0),
          walletId: nonNegInt(row.wallet_id, 0),
          transactionId: nonNegInt(row.transaction_id, 0),
          amountPaise: posInt(row.amount_paise, 1),
          dateMillis: nonNegInt(row.date_millis, Date.now()),
          notes: String(row.notes ?? "").slice(0, 1000)
        };
      case "borrowings": {
        const out = {
          ...base,
          lenderName: safeStr(row.lender_name, "Lender", 120),
          amountPaise: posInt(row.amount_paise, 1),
          walletId: nonNegInt(row.wallet_id, 0),
          transactionId: nonNegInt(row.transaction_id, 0),
          borrowingDateMillis: nonNegInt(row.borrowing_date_millis, Date.now()),
          description: String(row.description ?? "").slice(0, 300),
          notes: String(row.notes ?? "").slice(0, 1000)
        };
        const exp = optInt(row.expected_repayment_date_millis);
        if (exp !== null) out.expectedRepaymentDateMillis = exp;
        return out;
      }
      case "borrowing_repayments":
        return {
          ...base,
          borrowingId: nonNegInt(row.borrowing_id, 0),
          walletId: nonNegInt(row.wallet_id, 0),
          transactionId: nonNegInt(row.transaction_id, 0),
          amountPaise: posInt(row.amount_paise, 1),
          dateMillis: nonNegInt(row.date_millis, Date.now()),
          notes: String(row.notes ?? "").slice(0, 1000)
        };
      case "savings_transactions":
        return {
          ...base,
          goalId: nonNegInt(row.goal_id, 0),
          walletId: nonNegInt(row.wallet_id, 0),
          transactionId: nonNegInt(row.transaction_id, 0),
          type: row.type === "WITHDRAWAL" ? "WITHDRAWAL" : "CONTRIBUTION",
          amountPaise: posInt(row.amount_paise, 1),
          dateMillis: nonNegInt(row.date_millis, Date.now()),
          description: String(row.description ?? "").slice(0, 300)
        };
      case "budgets": {
        const startMs = nonNegInt(row.start_date_millis, Date.now());
        const endMs = Math.max(startMs, nonNegInt(row.end_date_millis, startMs));
        const validPeriods = ["MONTHLY", "WEEKLY", "CUSTOM"];
        const out = {
          ...base,
          name: safeStr(row.name, "Budget", 120),
          amountPaise: posInt(row.amount_paise, 1),
          periodType: validPeriods.includes(row.period_type) ? row.period_type : "MONTHLY",
          startDateMillis: startMs,
          endDateMillis: endMs,
          alertThresholdsCsv: String(row.alert_thresholds_csv ?? "50,75,90,100").slice(0, 100)
        };
        const cid = optInt(row.category_id);
        if (cid !== null) out.categoryId = cid;
        return out;
      }
      default:
        return base;
    }
  }

  function dbBasePath(config) {
    return `projects/${encodeURIComponent(config.projectId)}/databases/${encodeURIComponent(config.databaseId)}`;
  }

  function restBaseUrl(config) {
    return `https://firestore.googleapis.com/v1/${dbBasePath(config)}`;
  }

  function apiKeyQs(config) {
    return config?.apiKey ? `?key=${encodeURIComponent(config.apiKey)}` : "";
  }

  function formatAuthDiagnostics(config, idToken, uid) {
    const payload = decodeJwtPayload(idToken);
    const tokenUid = payload?.user_id || payload?.sub || "";
    const tokenAud = payload?.aud || "";
    const uidMatch = Boolean(tokenUid && tokenUid === uid);
    const audMatch = Boolean(tokenAud && tokenAud === config.projectId);
    return `project=${config.projectId}, db=${config.databaseId}, uidMatch=${uidMatch}, audMatch=${audMatch}`;
  }

  function assertTokenMatchesConfig(idToken, config, uid) {
    const payload = decodeJwtPayload(idToken);
    if (!payload) return;
    if (payload.aud && config.projectId && payload.aud !== config.projectId) {
      throw new Error(
        `Saved Google session belongs to project "${payload.aud}" instead of "${config.projectId}". Click Sign Out and Sign in with Google again.`
      );
    }
    const tokenUid = payload.user_id || payload.sub || "";
    if (tokenUid && tokenUid !== uid) {
      throw new Error(
        "Saved Google session user ID does not match the active account. Click Sign Out and Sign in with Google again."
      );
    }
  }

  async function listCollectionDocs(config, idToken, uid, collection) {
    // Primary: structured runQuery (same RPC used by Firebase Android & Web SDKs)
    const runQueryUrl = `${restBaseUrl(config)}/documents/users/${encodeURIComponent(uid)}:runQuery${apiKeyQs(config)}`;
    const resp = await fetch(runQueryUrl, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${idToken}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        structuredQuery: {
          from: [{ collectionId: collection }]
        }
      })
    });
    if (resp.status === 404) return [];
    if (resp.ok) {
      const rows = await resp.json();
      const docs = [];
      if (Array.isArray(rows)) {
        for (const entry of rows) {
          if (entry && entry.document) {
            docs.push(decodeDocument(entry.document));
          }
        }
      }
      return docs;
    }

    const runQueryErrText = await resp.text();

    // Fallback: standard paginated REST listDocuments
    const listSep = config?.apiKey ? `&key=${encodeURIComponent(config.apiKey)}` : "";
    const listUrl = `${restBaseUrl(config)}/documents/users/${encodeURIComponent(uid)}/${encodeURIComponent(collection)}?pageSize=300${listSep}`;
    const listResp = await fetch(listUrl, {
      headers: { Authorization: `Bearer ${idToken}` }
    });
    if (listResp.status === 404) return [];
    if (listResp.ok) {
      const data = await listResp.json();
      const docs = Array.isArray(data.documents) ? data.documents.map(decodeDocument) : [];
      return docs;
    }

    const diag = formatAuthDiagnostics(config, idToken, uid);
    const err = new Error(
      `Pull ${collection} failed (${resp.status}) [${diag}]: ${runQueryErrText.slice(0, 160)}`
    );
    err.httpStatus = resp.status;
    throw err;
  }

  async function syncUserProfileDoc(config, idToken, session, currencyCode) {
    const uid = session.userId;
    const docPath = `${dbBasePath(config)}/documents/users/${encodeURIComponent(uid)}`;
    const getResp = await fetch(`https://firestore.googleapis.com/v1/${docPath}${apiKeyQs(config)}`, {
      headers: { Authorization: `Bearer ${idToken}` }
    });
    if (getResp.status === 401 || getResp.status === 403) {
      const err = new Error(`Profile check failed (${getResp.status})`);
      err.httpStatus = getResp.status;
      throw err;
    }
    const exists = getResp.ok;
    const fieldsObj = {
      displayName: safeStr(session.displayName, "Walletto User", 100),
      currencyCode: safeStr(currencyCode, "INR", 10)
    };
    if (session.email) fieldsObj.email = safeStr(session.email, "", 254);
    if (session.photoUrl) fieldsObj.photoUrl = safeStr(session.photoUrl, "", 1000);
    if (!exists) fieldsObj.userId = uid;

    const fsFields = {};
    for (const [k, v] of Object.entries(fieldsObj)) fsFields[k] = toFsVal(v);

    const write = {
      update: { name: docPath, fields: fsFields },
      updateTransforms: exists
        ? [{ fieldPath: "updatedAt", setToServerValue: "REQUEST_TIME" }]
        : [
            { fieldPath: "createdAt", setToServerValue: "REQUEST_TIME" },
            { fieldPath: "updatedAt", setToServerValue: "REQUEST_TIME" }
          ]
    };
    if (exists) {
      write.updateMask = { fieldPaths: Object.keys(fieldsObj) };
    }

    const commitResp = await fetch(`${restBaseUrl(config)}/documents:commit${apiKeyQs(config)}`, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${idToken}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({ writes: [write] })
    });
    if (!commitResp.ok) {
      const txt = await commitResp.text();
      console.warn("Profile sync warning:", txt.slice(0, 160));
    }
  }

  async function commitBatchWrites(config, idToken, writes) {
    // Firestore commit supports up to 500 writes per request; chunk by 80 for reliability
    for (let i = 0; i < writes.length; i += 80) {
      const chunk = writes.slice(i, i + 80);
      const resp = await fetch(`${restBaseUrl(config)}/documents:commit${apiKeyQs(config)}`, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${idToken}`,
          "Content-Type": "application/json"
        },
        body: JSON.stringify({ writes: chunk })
      });
      if (!resp.ok) {
        const txt = await resp.text();
        const err = new Error(`Cloud upload failed (${resp.status}): ${txt.slice(0, 180)}`);
        err.httpStatus = resp.status;
        throw err;
      }
    }
  }

  async function syncNow({
    session,
    settings,
    getUnsynced,
    markSynced,
    applyRemoteBundle,
    persistTokens,
    persistLastSync,
    onProgress
  }) {
    if (!navigator.onLine) {
      throw new Error("You are currently offline. Your changes are safely stored in local SQLite.");
    }
    const bundled = await loadBundledConfig();
    const config = parseFirebaseConfig(bundled, settings?.customFirebaseConfigJson || "");
    if (!config.projectId || !config.apiKey) {
      throw new Error("Google Sign-In is not linked in this build yet. Add the GOOGLE_SERVICES_JSON secret in GitHub Settings → Secrets → Actions and rebuild.");
    }

    const uid = session.userId;
    if (!uid || uid === "guest" || !session.isGoogleSignedIn) {
      throw new Error("Sign in with Google to synchronize across Android & Windows.");
    }

    onProgress?.("Refreshing Google session...");
    let idToken = await refreshIdTokenIfNeeded(session, config, persistTokens, false);
    assertTokenMatchesConfig(idToken, config, uid);

    let retriedAuth = false;
    onProgress?.("Syncing profile...");
    try {
      await syncUserProfileDoc(config, idToken, session, settings?.currencyCode || "INR");
    } catch (err) {
      if (!retriedAuth && (err?.httpStatus === 401 || err?.httpStatus === 403) && session.refreshToken) {
        retriedAuth = true;
        onProgress?.("Refreshing Firebase token...");
        idToken = await refreshIdTokenIfNeeded(session, config, persistTokens, true);
        assertTokenMatchesConfig(idToken, config, uid);
        await syncUserProfileDoc(config, idToken, session, settings?.currencyCode || "INR").catch((e) => {
          console.warn("Profile sync retry warning:", e?.message || e);
        });
      }
    }

    // 1. Pull remote docs across all 16 collections (also tells us which syncIds exist remotely!)
    const remoteBundle = {};
    const existingSyncIdsByCol = {};
    let totalPulledDocs = 0;

    for (let i = 0; i < COLLECTIONS.length; i++) {
      const col = COLLECTIONS[i];
      onProgress?.(`Pulling ${col.replace(/_/g, " ")} (${i + 1}/${COLLECTIONS.length})...`);
      let docs;
      try {
        docs = await listCollectionDocs(config, idToken, uid, col);
      } catch (err) {
        if (!retriedAuth && (err?.httpStatus === 401 || err?.httpStatus === 403) && session.refreshToken) {
          retriedAuth = true;
          onProgress?.("Refreshing Firebase token...");
          idToken = await refreshIdTokenIfNeeded(session, config, persistTokens, true);
          assertTokenMatchesConfig(idToken, config, uid);
          docs = await listCollectionDocs(config, idToken, uid, col);
        } else {
          throw err;
        }
      }
      remoteBundle[COLLECTION_TO_BUNDLE_KEY[col]] = docs;
      existingSyncIdsByCol[col] = new Set(docs.map((d) => d.syncId));
      totalPulledDocs += docs.length;
    }

    onProgress?.("Merging cloud data into local SQLite...");
    const appliedCount = await applyRemoteBundle(uid, remoteBundle);

    // 2. Push local unsynced changes across all 16 collections using server REQUEST_TIME
    onProgress?.("Checking local changes...");
    const unsyncedByCol = await getUnsynced(uid);
    let uploadedCount = 0;

    for (const col of COLLECTIONS) {
      const rows = unsyncedByCol[col] || [];
      if (!rows.length) continue;
      onProgress?.(`Uploading ${rows.length} ${col.replace(/_/g, " ")}...`);
      const existingSet = existingSyncIdsByCol[col] || new Set();
      const writes = [];
      const syncedIds = [];

      for (const row of rows) {
        const sid = String(row.sync_id || "").trim();
        if (!sid || !/^[a-zA-Z0-9_-]{1,128}$/.test(sid)) continue;
        const exists = existingSet.has(sid);
        const mapped = mapLocalRowToFirestoreFields(col, row, uid);
        const docName = `${dbBasePath(config)}/documents/users/${encodeURIComponent(uid)}/${col}/${encodeURIComponent(sid)}`;

        if (exists) {
          // Immutable rules: NEVER touch userId or createdAt on update
          const mutable = { ...mapped };
          delete mutable.userId;
          const fsFields = {};
          for (const [k, v] of Object.entries(mutable)) fsFields[k] = toFsVal(v);
          writes.push({
            update: { name: docName, fields: fsFields },
            updateMask: { fieldPaths: Object.keys(mutable) },
            updateTransforms: [{ fieldPath: "updatedAt", setToServerValue: "REQUEST_TIME" }]
          });
        } else {
          const fsFields = {};
          for (const [k, v] of Object.entries(mapped)) fsFields[k] = toFsVal(v);
          writes.push({
            update: { name: docName, fields: fsFields },
            updateTransforms: [
              { fieldPath: "createdAt", setToServerValue: "REQUEST_TIME" },
              { fieldPath: "updatedAt", setToServerValue: "REQUEST_TIME" }
            ]
          });
        }
        syncedIds.push(sid);
      }

      if (writes.length) {
        try {
          await commitBatchWrites(config, idToken, writes);
        } catch (err) {
          if (!retriedAuth && (err?.httpStatus === 401 || err?.httpStatus === 403) && session.refreshToken) {
            retriedAuth = true;
            onProgress?.("Refreshing Firebase token...");
            idToken = await refreshIdTokenIfNeeded(session, config, persistTokens, true);
            assertTokenMatchesConfig(idToken, config, uid);
            await commitBatchWrites(config, idToken, writes);
          } else {
            throw err;
          }
        }
        await markSynced(col, syncedIds);
        uploadedCount += syncedIds.length;
      }
    }

    const now = Date.now();
    await persistLastSync(now);
    return {
      uploaded: uploadedCount,
      pulled: totalPulledDocs,
      applied: appliedCount,
      lastSyncMillis: now
    };
  }

  return {
    COLLECTIONS,
    loadBundledConfig,
    parseFirebaseConfig,
    syncNow
  };
})();
