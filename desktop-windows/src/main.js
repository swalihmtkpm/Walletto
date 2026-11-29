// Wallettoᵐᵗ Windows Desktop Companion UI Controller (Tauri v2 + SQLite)
// Cross-platform schema mirrors Android Room v2 & Firebase Firestore database:
// ai-studio-android-walletto-2efc9fd6-0e73-4976-8e40-b0be9d6327f1

const tauriInvoke = window.__TAURI__?.core?.invoke;

const state = {
  activeView: "dashboard",
  searchQuery: "",
  activeUserId: "guest",
  wallets: [],
  cashSources: [],
  cashEarnings: [],
  transactions: []
};

function formatINR(paise) {
  const rupees = (paise || 0) / 100;
  return new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR" }).format(rupees);
}

async function loadLocalData() {
  if (!tauriInvoke) return;
  try {
    const snap = await tauriInvoke("load_workspace_snapshot", { userId: state.activeUserId });
    state.wallets = snap.wallets || [];
    state.cashSources = snap.cash_sources || [];
    state.cashEarnings = snap.cash_earnings || [];
    state.transactions = snap.transactions || [];
  } catch (err) {
    console.warn("SQLite snapshot load error:", err);
  }
  renderView();
}

function computeKpis() {
  let balance = state.wallets.reduce((sum, w) => sum + (w.initial_balance_paise || 0), 0);
  let totalExpenses = 0;
  let totalSavings = 0;
  let totalReceivables = 0;
  let totalLiabilities = 0;

  for (const tx of state.transactions) {
    if (tx.is_deleted) continue;
    if (tx.type === "INCOME_RECEIVED" || tx.type === "BORROWING_RECEIVED" || tx.type === "LENDING_REPAYMENT" || tx.type === "SAVINGS_WITHDRAWAL") {
      balance += tx.amount_paise;
    } else if (tx.type === "EXPENSE") {
      balance -= tx.amount_paise;
      totalExpenses += tx.amount_paise;
    } else if (tx.type === "SAVINGS_CONTRIBUTION") {
      balance -= tx.amount_paise;
      totalSavings += tx.amount_paise;
    } else if (tx.type === "LENDING_GIVEN") {
      balance -= tx.amount_paise;
      totalReceivables += tx.amount_paise;
    } else if (tx.type === "BORROWING_REPAYMENT") {
      balance -= tx.amount_paise;
    }
    if (tx.type === "BORROWING_RECEIVED") totalLiabilities += tx.amount_paise;
  }

  const totalEarnings = state.cashEarnings.reduce((s, e) => s + (e.total_amount_paise || 0), 0);
  const receivedEarnings = state.cashEarnings.reduce((s, e) => s + (e.paid_paise || 0), 0);
  const pendingEarnings = Math.max(0, totalEarnings - receivedEarnings);

  return { balance, totalEarnings, receivedEarnings, pendingEarnings, totalExpenses, totalSavings, totalReceivables, totalLiabilities };
}

function escapeHtml(value) {
  return String(value ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;");
}

function renderView() {
  const container = document.getElementById("viewContainer");
  const titleEl = document.getElementById("viewTitle");
  const k = computeKpis();
  const q = state.searchQuery.toLowerCase();

  document.querySelectorAll(".nav-item").forEach((btn) => {
    btn.classList.toggle("active", btn.dataset.view === state.activeView);
  });

  if (state.activeView === "dashboard") {
    titleEl.textContent = "Dashboard";
    container.innerHTML = `
      <div class="kpi-grid">
        <div class="card"><div class="kpi-label">Total Balance</div><div class="kpi-value green">${formatINR(k.balance)}</div></div>
        <div class="card"><div class="kpi-label">Total Earnings</div><div class="kpi-value">${formatINR(k.totalEarnings)}</div></div>
        <div class="card"><div class="kpi-label">Received Earnings</div><div class="kpi-value green">${formatINR(k.receivedEarnings)}</div></div>
        <div class="card"><div class="kpi-label">Pending Earnings</div><div class="kpi-value amber">${formatINR(k.pendingEarnings)}</div></div>
        <div class="card"><div class="kpi-label">Total Expenses</div><div class="kpi-value red">${formatINR(k.totalExpenses)}</div></div>
        <div class="card"><div class="kpi-label">Total Savings</div><div class="kpi-value">${formatINR(k.totalSavings)}</div></div>
        <div class="card"><div class="kpi-label">Total Receivables</div><div class="kpi-value green">${formatINR(k.totalReceivables)}</div></div>
        <div class="card"><div class="kpi-label">Total Liabilities</div><div class="kpi-value red">${formatINR(k.totalLiabilities)}</div></div>
      </div>
      <div class="two-col">
        <div class="card">
          <h3>Cash Sources Overview (${state.cashSources.length})</h3>
          <table>
            <thead><tr><th>Source</th><th>Description</th><th>Status</th></tr></thead>
            <tbody>
              ${state.cashSources.length === 0
                ? '<tr><td colspan="3" class="muted">No Cash Sources yet. Click "+ Cash Source" above to create Teaching, Freelancing, Barber, etc.</td></tr>'
                : state.cashSources.map((s) => `<tr><td><strong>${escapeHtml(s.name)}</strong></td><td>${escapeHtml(s.description)}</td><td><span class="badge received">ACTIVE</span></td></tr>`).join("")}
            </tbody>
          </table>
        </div>
        <div class="card">
          <h3>Recent Transactions (${state.transactions.length})</h3>
          <table>
            <thead><tr><th>Description</th><th>Type</th><th>Amount</th></tr></thead>
            <tbody>
              ${state.transactions.slice(0, 8).map((t) => `<tr><td>${escapeHtml(t.description)}</td><td>${escapeHtml(t.type)}</td><td>${formatINR(t.amount_paise)}</td></tr>`).join("") || '<tr><td colspan="3" class="muted">No local transactions yet.</td></tr>'}
            </tbody>
          </table>
        </div>
      </div>
    `;
  } else if (state.activeView === "cash_sources") {
    titleEl.textContent = "Cash Sources";
    const rows = state.cashSources.filter((s) => !q || s.name.toLowerCase().includes(q));
    container.innerHTML = `
      <div class="card">
        <h3>Dedicated Cash Sources</h3>
        <p class="muted">Unlimited custom sources (Teaching, Freelancing, Barber, Designing, Photography, Business). Pending earnings never inflate Available Wallet Balance.</p>
        <table>
          <thead><tr><th>Source Name</th><th>Description</th><th>Sync Status</th></tr></thead>
          <tbody>
            ${rows.map((s) => `<tr><td><strong>${escapeHtml(s.name)}</strong></td><td>${escapeHtml(s.description)}</td><td><span class="badge pending">${escapeHtml(s.sync_status)}</span></td></tr>`).join("") || '<tr><td colspan="3" class="muted">Click "+ Cash Source" to add your first custom source.</td></tr>'}
          </tbody>
        </table>
      </div>
    `;
  } else if (state.activeView === "transactions") {
    titleEl.textContent = "Transactions";
    const rows = state.transactions.filter((t) => !q || (t.description || "").toLowerCase().includes(q) || (t.related_person || "").toLowerCase().includes(q));
    container.innerHTML = `
      <div class="card">
        <h3>All Local SQLite Transactions (${rows.length})</h3>
        <table>
          <thead><tr><th>Date</th><th>Description</th><th>Person</th><th>Type</th><th>Amount</th></tr></thead>
          <tbody>
            ${rows.map((t) => `<tr><td>${new Date(t.date_millis).toLocaleDateString()}</td><td>${escapeHtml(t.description)}</td><td>${escapeHtml(t.related_person)}</td><td>${escapeHtml(t.type)}</td><td>${formatINR(t.amount_paise)}</td></tr>`).join("") || '<tr><td colspan="5" class="muted">No matching transactions.</td></tr>'}
          </tbody>
        </table>
      </div>
    `;
  } else {
    titleEl.textContent = state.activeView.replace("_", " ").replace(/\b\w/g, (c) => c.toUpperCase());
    container.innerHTML = `
      <div class="card">
        <h3>${escapeHtml(titleEl.textContent)} Workspace</h3>
        <p class="muted">Backed by local Windows SQLite database with identical sync schema to Wallettoᵐᵗ Android. Sign in with Google PKCE OAuth in Profile to sync across Android & Windows.</p>
      </div>
    `;
  }
}

document.querySelectorAll(".nav-item").forEach((btn) => {
  btn.addEventListener("click", () => {
    state.activeView = btn.dataset.view;
    renderView();
  });
});

document.getElementById("globalSearch").addEventListener("input", (e) => {
  state.searchQuery = e.target.value;
  renderView();
});

document.getElementById("btnNewCashSource").addEventListener("click", async () => {
  const name = window.prompt("Enter Cash Source name (e.g. Teaching, Freelancing, Barber):");
  if (!name || !name.trim()) return;
  const description = window.prompt("Optional description:") || "";
  if (tauriInvoke) {
    await tauriInvoke("create_cash_source", { userId: state.activeUserId, name: name.trim(), description: description.trim() });
    await loadLocalData();
  } else {
    state.cashSources.push({ name: name.trim(), description: description.trim(), sync_status: "LOCAL_ONLY" });
    renderView();
  }
});

document.getElementById("btnExportCsv").addEventListener("click", () => {
  const header = "Date,Description,Person,Type,AmountINR\n";
  const body = state.transactions.map((t) => `"${new Date(t.date_millis).toISOString()}","${(t.description || "").replaceAll('"', '""')}","${(t.related_person || "").replaceAll('"', '""')}","${t.type}",${((t.amount_paise || 0) / 100).toFixed(2)}`).join("\n");
  const blob = new Blob([header + body], { type: "text/csv;charset=utf-8;" });
  const link = document.createElement("a");
  link.href = URL.createObjectURL(blob);
  link.download = `walletto_mt_desktop_export_${new Date().toISOString().slice(0, 10)}.csv`;
  link.click();
});

document.getElementById("btnExportPdf").addEventListener("click", () => window.print());

// Keyboard shortcuts: Ctrl+1..9 for navigation, Ctrl+K for search
window.addEventListener("keydown", (e) => {
  if (!e.ctrlKey) return;
  if (e.key.toLowerCase() === "k") {
    e.preventDefault();
    document.getElementById("globalSearch").focus();
    return;
  }
  const map = { "1": "dashboard", "2": "transactions", "3": "cash_sources", "4": "income", "5": "expenses", "6": "savings", "7": "debts", "8": "budgets", "9": "analytics" };
  if (map[e.key]) {
    e.preventDefault();
    state.activeView = map[e.key];
    renderView();
  }
});

window.addEventListener("online", () => {
  const b = document.getElementById("syncBadge");
  b.textContent = "Online • SQLite Ready";
  b.classList.remove("offline");
});
window.addEventListener("offline", () => {
  const b = document.getElementById("syncBadge");
  b.textContent = "Offline • SQLite Local";
  b.classList.add("offline");
});

loadLocalData();
renderView();
