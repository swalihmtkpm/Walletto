// Wallettoᵐᵗ Desktop Views & Modals Renderer — 100% Feature Parity with Android APK
window.WallettoViews = (() => {
  const esc = (s) =>
    String(s ?? "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");

  const ICON_MAP = {
    wallet: "👛", cash: "💵", bank: "🏦", card: "💳", upi: "📱",
    teaching: "🎓", freelance: "💻", barber: "✂️", design: "🎨", photo: "📷",
    business: "🏪", work: "💼", folder: "📁", food: "🍽️", shopping: "🛒",
    transport: "🚗", bills: "⚡", home: "🏠", health: "🏥", education: "📚",
    bag: "🛍️", movie: "🎬", savings: "🐷", star: "⭐", other: "📌"
  };

  const COLOR_PALETTE = [
    "#00B04F", "#00E676", "#26C6DA", "#29B6F6", "#5C6BC0",
    "#AB47BC", "#EC407A", "#EF5350", "#FF7043", "#FFA726", "#FFB300", "#78909C"
  ];

  const iconChar = (key) => ICON_MAP[key] || "📌";

  function todayIso() {
    const d = new Date();
    const m = String(d.getMonth() + 1).padStart(2, "0");
    const day = String(d.getDate()).padStart(2, "0");
    return `${d.getFullYear()}-${m}-${day}`;
  }

  function millisToIso(ms) {
    if (!ms) return "";
    const d = new Date(Number(ms));
    if (Number.isNaN(d.getTime())) return "";
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
  }

  function formatDate(ms) {
    if (!ms) return "—";
    const d = new Date(Number(ms));
    if (Number.isNaN(d.getTime())) return "—";
    return d.toLocaleDateString(undefined, { day: "2-digit", month: "short", year: "numeric" });
  }

  function formatDateTime(ms) {
    if (!ms) return "Never";
    const d = new Date(Number(ms));
    if (Number.isNaN(d.getTime())) return "Never";
    return d.toLocaleString(undefined, { day: "2-digit", month: "short", hour: "2-digit", minute: "2-digit" });
  }

  // --- Shared Financial Derivations (100% consistent with Android Ledger) ---
  function computeAnalytics(ws) {
    const now = Date.now();
    const nowDate = new Date(now);
    const monthStart = new Date(nowDate.getFullYear(), nowDate.getMonth(), 1).getTime();
    const todayStart = new Date(nowDate.getFullYear(), nowDate.getMonth(), nowDate.getDate()).getTime();

    const walletMap = new Map();
    for (const w of ws.wallets) {
      walletMap.set(w.id, { ...w, balancePaise: Number(w.initial_balance_paise) || 0, txCount: 0 });
    }

    let monthlyIncome = 0;
    let monthlyExpense = 0;
    let todayExpense = 0;

    for (const t of ws.transactions) {
      const amt = Number(t.amount_paise) || 0;
      const dt = Number(t.date_millis) || 0;
      const w = walletMap.get(t.wallet_id);
      const tw = t.target_wallet_id ? walletMap.get(t.target_wallet_id) : null;
      if (w) w.txCount += 1;

      switch (t.type) {
        case "INCOME_RECEIVED":
          if (w) w.balancePaise += amt;
          if (dt >= monthStart) monthlyIncome += amt;
          break;
        case "EXPENSE":
          if (w) w.balancePaise -= amt;
          if (dt >= monthStart) monthlyExpense += amt;
          if (dt >= todayStart) todayExpense += amt;
          break;
        case "WALLET_TRANSFER":
          if (w) w.balancePaise -= amt;
          if (tw) {
            tw.balancePaise += amt;
            tw.txCount += 1;
          }
          break;
        case "LENDING_GIVEN":
          if (w) w.balancePaise -= amt;
          break;
        case "LENDING_REPAYMENT":
          if (w) w.balancePaise += amt;
          break;
        case "BORROWING_RECEIVED":
          if (w) w.balancePaise += amt;
          break;
        case "BORROWING_REPAYMENT":
          if (w) w.balancePaise -= amt;
          break;
        case "SAVINGS_CONTRIBUTION":
          if (w) w.balancePaise -= amt;
          break;
        case "SAVINGS_WITHDRAWAL":
          if (w) w.balancePaise += amt;
          break;
      }
    }

    const walletsWithBal = Array.from(walletMap.values());
    const availableBalance = walletsWithBal.reduce((a, w) => a + w.balancePaise, 0);

    // Cash earnings paid lookup & effective status (auto-detect OVERDUE)
    const cePaidMap = new Map();
    for (const p of ws.cashEarningPayments) {
      cePaidMap.set(p.cash_earning_id, (cePaidMap.get(p.cash_earning_id) || 0) + (Number(p.amount_paise) || 0));
    }
    const cashEarningsEnriched = ws.cashEarnings.map((ce) => {
      const total = Number(ce.total_amount_paise) || 0;
      const paid = cePaidMap.get(ce.id) || (ce.status === "RECEIVED" ? total : 0);
      const pending = Math.max(0, total - paid);
      let effectiveStatus = ce.status;
      if (pending <= 0) {
        effectiveStatus = "RECEIVED";
      } else if (ce.expected_payment_date_millis && Number(ce.expected_payment_date_millis) < todayStart) {
        effectiveStatus = "OVERDUE";
      } else if (paid > 0) {
        effectiveStatus = "PARTIALLY_RECEIVED";
      } else {
        effectiveStatus = "PENDING";
      }
      return { ...ce, paidPaise: paid, pendingPaise: pending, effectiveStatus };
    });

    // Folder earnings enriched
    const fePaidMap = new Map();
    for (const p of ws.earningPayments) {
      fePaidMap.set(p.earning_id, (fePaidMap.get(p.earning_id) || 0) + (Number(p.amount_paise) || 0));
    }
    const folderEarningsEnriched = ws.earnings.map((e) => {
      const total = Number(e.total_amount_paise) || 0;
      const paid = fePaidMap.get(e.id) || (e.status === "RECEIVED" ? total : 0);
      const pending = Math.max(0, total - paid);
      let effectiveStatus = pending <= 0 ? "RECEIVED" : paid > 0 ? "PARTIALLY_RECEIVED" : "PENDING";
      if (pending > 0 && e.expected_payment_date_millis && Number(e.expected_payment_date_millis) < todayStart) {
        effectiveStatus = "OVERDUE";
      }
      return { ...e, paidPaise: paid, pendingPaise: pending, effectiveStatus };
    });

    const totalPendingCash = cashEarningsEnriched.reduce((a, e) => a + e.pendingPaise, 0);
    const totalPendingFolder = folderEarningsEnriched.reduce((a, e) => a + e.pendingPaise, 0);
    const totalPendingAll = totalPendingCash + totalPendingFolder;
    const totalOverdueCash = cashEarningsEnriched
      .filter((e) => e.effectiveStatus === "OVERDUE")
      .reduce((a, e) => a + e.pendingPaise, 0);

    // Savings goals enriched
    const savingsByGoal = new Map();
    for (const st of ws.savingsTransactions) {
      const cur = savingsByGoal.get(st.goal_id) || 0;
      const delta = st.type === "WITHDRAWAL" ? -Number(st.amount_paise) : Number(st.amount_paise);
      savingsByGoal.set(st.goal_id, cur + delta);
    }
    const goalsEnriched = ws.savingsGoals.map((g) => {
      const saved = Math.max(0, (Number(g.initial_amount_paise) || 0) + (savingsByGoal.get(g.id) || 0));
      const target = Math.max(1, Number(g.target_amount_paise) || 1);
      return { ...g, savedPaise: saved, progressPct: Math.min(100, Math.round((saved / target) * 100)) };
    });
    const totalSavings = goalsEnriched.reduce((a, g) => a + g.savedPaise, 0);

    // Debts enriched
    const lendRepMap = new Map();
    for (const r of ws.lendingRepayments) {
      lendRepMap.set(r.lending_id, (lendRepMap.get(r.lending_id) || 0) + (Number(r.amount_paise) || 0));
    }
    const lendingsEnriched = ws.lendings.map((l) => {
      const repaid = lendRepMap.get(l.id) || 0;
      const remaining = Math.max(0, (Number(l.amount_paise) || 0) - repaid);
      return { ...l, repaidPaise: repaid, remainingPaise: remaining };
    });

    const borrowRepMap = new Map();
    for (const r of ws.borrowingRepayments) {
      borrowRepMap.set(r.borrowing_id, (borrowRepMap.get(r.borrowing_id) || 0) + (Number(r.amount_paise) || 0));
    }
    const borrowingsEnriched = ws.borrowings.map((b) => {
      const repaid = borrowRepMap.get(b.id) || 0;
      const remaining = Math.max(0, (Number(b.amount_paise) || 0) - repaid);
      return { ...b, repaidPaise: repaid, remainingPaise: remaining };
    });

    const lentPending = lendingsEnriched.reduce((a, l) => a + l.remainingPaise, 0);
    const borrowedPending = borrowingsEnriched.reduce((a, b) => a + b.remainingPaise, 0);
    const netWorth = availableBalance + totalSavings + lentPending - borrowedPending;

    // Budgets enriched
    const budgetsEnriched = ws.budgets.map((b) => {
      const spent = ws.transactions
        .filter(
          (t) =>
            t.type === "EXPENSE" &&
            Number(t.date_millis) >= Number(b.start_date_millis) &&
            Number(t.date_millis) <= Number(b.end_date_millis) &&
            (!b.category_id || t.category_id === b.category_id)
        )
        .reduce((a, t) => a + (Number(t.amount_paise) || 0), 0);
      const limit = Math.max(1, Number(b.amount_paise) || 1);
      const pct = Math.round((spent / limit) * 100);
      const thresholds = String(b.alert_thresholds_csv || "50,75,90,100")
        .split(",")
        .map((x) => Number(x.trim()))
        .filter((x) => x > 0)
        .sort((a, c) => a - c);
      let triggered = 0;
      for (const th of thresholds) {
        if (pct >= th) triggered = th;
      }
      return { ...b, spentPaise: spent, remainingPaise: limit - spent, pct, triggeredThreshold: triggered };
    });

    // Monthly series (last 6 months)
    const monthlySeries = [];
    for (let i = 5; i >= 0; i--) {
      const d = new Date(nowDate.getFullYear(), nowDate.getMonth() - i, 1);
      const start = d.getTime();
      const end = new Date(d.getFullYear(), d.getMonth() + 1, 1).getTime();
      let inc = 0;
      let exp = 0;
      for (const t of ws.transactions) {
        const dt = Number(t.date_millis) || 0;
        if (dt >= start && dt < end) {
          if (t.type === "INCOME_RECEIVED") inc += Number(t.amount_paise) || 0;
          if (t.type === "EXPENSE") exp += Number(t.amount_paise) || 0;
        }
      }
      monthlySeries.push({
        label: d.toLocaleDateString(undefined, { month: "short" }),
        income: inc,
        expense: exp,
        net: inc - exp
      });
    }

    return {
      monthStart,
      todayStart,
      walletsWithBal,
      walletMap,
      availableBalance,
      monthlyIncome,
      monthlyExpense,
      todayExpense,
      cashEarningsEnriched,
      folderEarningsEnriched,
      totalPendingCash,
      totalPendingFolder,
      totalPendingAll,
      totalOverdueCash,
      goalsEnriched,
      totalSavings,
      lendingsEnriched,
      borrowingsEnriched,
      lentPending,
      borrowedPending,
      netWorth,
      budgetsEnriched,
      monthlySeries
    };
  }

  function txTypeLabel(type) {
    const map = {
      INCOME_RECEIVED: "Income",
      EXPENSE: "Expense",
      WALLET_TRANSFER: "Transfer",
      LENDING_GIVEN: "Lent",
      LENDING_REPAYMENT: "Lent Repaid",
      BORROWING_RECEIVED: "Borrowed",
      BORROWING_REPAYMENT: "Debt Repaid",
      SAVINGS_CONTRIBUTION: "Saved",
      SAVINGS_WITHDRAWAL: "Withdrawn"
    };
    return map[type] || type;
  }

  function isPositiveTx(type) {
    return ["INCOME_RECEIVED", "LENDING_REPAYMENT", "BORROWING_RECEIVED", "SAVINGS_WITHDRAWAL"].includes(type);
  }

  // --- VIEW 1: DASHBOARD ---
  function renderDashboard(ctx) {
    const { ws, a, fmt, t } = ctx;
    const catById = new Map(ws.expenseCategories.map((c) => [c.id, c]));
    const expByCat = new Map();
    for (const tx of ws.transactions) {
      if (tx.type === "EXPENSE" && Number(tx.date_millis) >= a.monthStart) {
        const cat = catById.get(tx.category_id);
        const key = cat ? cat.name : "Other";
        const prev = expByCat.get(key) || { label: key, value: 0, color: cat?.color_hex || "#78909C" };
        prev.value += Number(tx.amount_paise) || 0;
        expByCat.set(key, prev);
      }
    }

    const triggeredBudgets = a.budgetsEnriched.filter((b) => b.triggeredThreshold >= 75);
    const overdueCount = a.cashEarningsEnriched.filter((e) => e.effectiveStatus === "OVERDUE").length;

    const alertsHtml = [
      triggeredBudgets.length
        ? `<div class="alert-banner">
            <span>⚠️ <strong>Budget Alert:</strong> ${triggeredBudgets.map((b) => `${esc(b.name)} (${b.pct}%)`).join(" • ")}</span>
            <button class="btn-outline small" data-nav="budgets">Review Budgets</button>
          </div>`
        : "",
      overdueCount
        ? `<div class="alert-banner">
            <span>⏰ <strong>${overdueCount} Overdue Cash Earning${overdueCount > 1 ? "s" : ""}</strong> totaling ${esc(fmt(a.totalOverdueCash))} awaiting collection.</span>
            <button class="btn-outline small" data-nav="cash_sources">Collect Now</button>
          </div>`
        : ""
    ].join("");

    const recentRows = ws.transactions
      .slice(0, 8)
      .map((tx) => {
        const w = a.walletMap.get(tx.wallet_id);
        const sign = tx.type === "WALLET_TRANSFER" ? "" : isPositiveTx(tx.type) ? "+" : "-";
        const cls = tx.type === "WALLET_TRANSFER" ? "text-blue" : isPositiveTx(tx.type) ? "text-emerald" : "text-red";
        return `
          <tr>
            <td>${esc(formatDate(tx.date_millis))}</td>
            <td><strong>${esc(tx.description || txTypeLabel(tx.type))}</strong>${tx.related_person ? `<div class="muted" style="font-size:11.5px">${esc(tx.related_person)}</div>` : ""}</td>
            <td><span class="badge ${esc(tx.type)}">${esc(txTypeLabel(tx.type))}</span></td>
            <td>${esc(w?.name || "Wallet")}</td>
            <td class="${cls}" style="font-weight:800">${sign}${esc(fmt(tx.amount_paise))}</td>
          </tr>`;
      })
      .join("");

    return `
      ${alertsHtml}
      <div class="kpi-grid">
        <div class="card card-hero">
          <div class="kpi-label">${esc(t("availableBalance"))}</div>
          <div class="kpi-value text-emerald">${esc(fmt(a.availableBalance))}</div>
          <div class="kpi-sub">${a.walletsWithBal.length} active wallet${a.walletsWithBal.length === 1 ? "" : "s"} • Pending excluded</div>
        </div>
        <div class="card">
          <div class="kpi-label">${esc(t("monthlyIncome"))}</div>
          <div class="kpi-value text-emerald">+${esc(fmt(a.monthlyIncome))}</div>
          <div class="kpi-sub">Received this month</div>
        </div>
        <div class="card">
          <div class="kpi-label">${esc(t("monthlyExpenses"))}</div>
          <div class="kpi-value text-red">-${esc(fmt(a.monthlyExpense))}</div>
          <div class="kpi-sub">Today: ${esc(fmt(a.todayExpense))}</div>
        </div>
        <div class="card">
          <div class="kpi-label">${esc(t("pendingEarnings"))}</div>
          <div class="kpi-value text-amber">${esc(fmt(a.totalPendingAll))}</div>
          <div class="kpi-sub">Cash Sources: ${esc(fmt(a.totalPendingCash))}</div>
        </div>
        <div class="card">
          <div class="kpi-label">${esc(t("totalSavings"))}</div>
          <div class="kpi-value text-blue">${esc(fmt(a.totalSavings))}</div>
          <div class="kpi-sub">${a.goalsEnriched.length} goal${a.goalsEnriched.length === 1 ? "" : "s"}</div>
        </div>
        <div class="card">
          <div class="kpi-label">${esc(t("netWorth"))}</div>
          <div class="kpi-value">${esc(fmt(a.netWorth))}</div>
          <div class="kpi-sub">Lent ${esc(fmt(a.lentPending))} • Owed ${esc(fmt(a.borrowedPending))}</div>
        </div>
      </div>

      <div class="toolbar">
        <div class="toolbar-group">
          <button class="btn-primary" data-action="modal-tx" data-tx-type="INCOME_RECEIVED">+ ${esc(t("addIncome"))}</button>
          <button class="btn-outline" data-action="modal-tx" data-tx-type="EXPENSE">- ${esc(t("addExpense"))}</button>
          <button class="btn-outline" data-action="modal-tx" data-tx-type="WALLET_TRANSFER">⇄ ${esc(t("transferMoney"))}</button>
          <button class="btn-outline" data-action="modal-cash-earning">💼 ${esc(t("addCashEarning"))}</button>
        </div>
        <div class="toolbar-group">
          <button class="btn-ghost" data-nav="calendar">📅 Payment Calendar</button>
          <button class="btn-ghost" data-nav="analytics">📈 Full Analytics</button>
        </div>
      </div>

      <div class="grid-2">
        <div class="card">
          <div class="card-header">
            <h3 class="card-title">6-Month Cash Flow (Income vs Expense)</h3>
          </div>
          ${window.WallettoCharts.groupedBarChart(a.monthlySeries, fmt)}
        </div>
        <div class="card">
          <div class="card-header">
            <h3 class="card-title">This Month Expense Breakdown</h3>
          </div>
          ${window.WallettoCharts.donutChart(Array.from(expByCat.values()), fmt, "Spent")}
        </div>
      </div>

      <div class="grid-2">
        <div class="card">
          <div class="card-header">
            <h3 class="card-title">${esc(t("walletBalances"))}</h3>
            <button class="btn-outline small" data-nav="wallets">Manage Wallets</button>
          </div>
          <div class="col-gap">
            ${a.walletsWithBal
              .map(
                (w) => `
                <div class="row-between" style="padding:10px 12px;background:var(--surface-2);border-radius:12px;border:1px solid var(--border)">
                  <div class="row-gap">
                    <div class="icon-badge" style="background:${esc(w.color_hex)}22;color:${esc(w.color_hex)}">${iconChar(w.icon_key)}</div>
                    <div>
                      <div style="font-weight:700">${esc(w.name)}</div>
                      <div class="muted" style="font-size:11.5px">${esc(w.description || `${w.txCount} transactions`)}</div>
                    </div>
                  </div>
                  <div style="font-size:16px;font-weight:800" class="${w.balancePaise >= 0 ? "text-emerald" : "text-red"}">${esc(fmt(w.balancePaise))}</div>
                </div>`
              )
              .join("")}
          </div>
        </div>

        <div class="card">
          <div class="card-header">
            <h3 class="card-title">${esc(t("recentTransactions"))}</h3>
            <button class="btn-outline small" data-nav="transactions">View All</button>
          </div>
          ${
            recentRows
              ? `<div class="table-wrap"><table><thead><tr><th>Date</th><th>Details</th><th>Type</th><th>Wallet</th><th>Amount</th></tr></thead><tbody>${recentRows}</tbody></table></div>`
              : `<div class="empty-state"><div class="empty-state-ico">🧾</div>No transactions recorded yet.</div>`
          }
        </div>
      </div>
    `;
  }

  // --- VIEW 2: TRANSACTIONS ---
  function renderTransactions(ctx) {
    const { ws, a, fmt, ui } = ctx;
    const f = ui.txFilter;
    const q = (ui.searchQuery || "").toLowerCase();
    const now = new Date();
    const cutoff =
      f.period === "TODAY"
        ? new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime()
        : f.period === "WEEK"
          ? Date.now() - 7 * 86400000
          : f.period === "MONTH"
            ? new Date(now.getFullYear(), now.getMonth(), 1).getTime()
            : f.period === "YEAR"
              ? new Date(now.getFullYear(), 0, 1).getTime()
              : 0;

    const filtered = ws.transactions.filter((tx) => {
      if (f.type !== "ALL" && tx.type !== f.type) return false;
      if (f.walletId !== "ALL" && String(tx.wallet_id) !== String(f.walletId) && String(tx.target_wallet_id) !== String(f.walletId)) return false;
      if (cutoff && Number(tx.date_millis) < cutoff) return false;
      if (q) {
        const hay = `${tx.description} ${tx.related_person} ${tx.notes} ${tx.payment_method} ${txTypeLabel(tx.type)}`.toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });

    const catById = new Map(ws.expenseCategories.map((c) => [c.id, c]));
    const rows = filtered
      .map((tx) => {
        const w = a.walletMap.get(tx.wallet_id);
        const tw = tx.target_wallet_id ? a.walletMap.get(tx.target_wallet_id) : null;
        const cat = tx.category_id ? catById.get(tx.category_id) : null;
        const sign = tx.type === "WALLET_TRANSFER" ? "" : isPositiveTx(tx.type) ? "+" : "-";
        const cls = tx.type === "WALLET_TRANSFER" ? "text-blue" : isPositiveTx(tx.type) ? "text-emerald" : "text-red";
        return `
          <tr>
            <td>${esc(formatDate(tx.date_millis))}</td>
            <td>
              <strong>${esc(tx.description || txTypeLabel(tx.type))}</strong>
              ${tx.related_person ? `<div class="muted" style="font-size:11.5px">${esc(tx.related_person)}</div>` : ""}
              ${cat ? `<span class="badge info" style="margin-top:3px">${iconChar(cat.icon_key)} ${esc(cat.name)}</span>` : ""}
            </td>
            <td><span class="badge ${esc(tx.type)}">${esc(txTypeLabel(tx.type))}</span></td>
            <td>${esc(w?.name || "—")}${tw ? ` → ${esc(tw.name)}` : ""}</td>
            <td>${esc(tx.payment_method || "Cash")}</td>
            <td class="${cls}" style="font-weight:800">${sign}${esc(fmt(tx.amount_paise))}</td>
            <td><span class="badge ${esc(tx.sync_status)}">${esc(tx.sync_status)}</span></td>
            <td>
              <div class="row-gap" style="gap:4px">
                <button class="btn-ghost small" data-action="edit-tx" data-id="${tx.id}">Edit</button>
                <button class="btn-danger small" data-action="delete-tx" data-id="${tx.id}">Del</button>
              </div>
            </td>
          </tr>`;
      })
      .join("");

    return `
      <div class="toolbar">
        <div class="toolbar-group">
          <select id="txTypeFilter" style="width:auto">
            <option value="ALL" ${f.type === "ALL" ? "selected" : ""}>All Types</option>
            <option value="INCOME_RECEIVED" ${f.type === "INCOME_RECEIVED" ? "selected" : ""}>Income</option>
            <option value="EXPENSE" ${f.type === "EXPENSE" ? "selected" : ""}>Expense</option>
            <option value="WALLET_TRANSFER" ${f.type === "WALLET_TRANSFER" ? "selected" : ""}>Transfer</option>
            <option value="SAVINGS_CONTRIBUTION" ${f.type === "SAVINGS_CONTRIBUTION" ? "selected" : ""}>Savings Contribution</option>
            <option value="LENDING_GIVEN" ${f.type === "LENDING_GIVEN" ? "selected" : ""}>Lending</option>
            <option value="BORROWING_RECEIVED" ${f.type === "BORROWING_RECEIVED" ? "selected" : ""}>Borrowing</option>
          </select>
          <select id="txWalletFilter" style="width:auto">
            <option value="ALL">All Wallets</option>
            ${ws.wallets.map((w) => `<option value="${w.id}" ${String(f.walletId) === String(w.id) ? "selected" : ""}>${esc(w.name)}</option>`).join("")}
          </select>
          <select id="txPeriodFilter" style="width:auto">
            <option value="ALL" ${f.period === "ALL" ? "selected" : ""}>All Time</option>
            <option value="TODAY" ${f.period === "TODAY" ? "selected" : ""}>Today</option>
            <option value="WEEK" ${f.period === "WEEK" ? "selected" : ""}>Last 7 Days</option>
            <option value="MONTH" ${f.period === "MONTH" ? "selected" : ""}>This Month</option>
            <option value="YEAR" ${f.period === "YEAR" ? "selected" : ""}>This Year</option>
          </select>
        </div>
        <div class="toolbar-group">
          <button class="btn-primary" data-action="modal-tx" data-tx-type="INCOME_RECEIVED">+ Income</button>
          <button class="btn-outline" data-action="modal-tx" data-tx-type="EXPENSE">- Expense</button>
          <button class="btn-outline" data-action="modal-tx" data-tx-type="WALLET_TRANSFER">⇄ Transfer</button>
        </div>
      </div>

      <div class="card">
        <div class="card-header">
          <h3 class="card-title">Ledger History (${filtered.length} records)</h3>
        </div>
        ${
          rows
            ? `<div class="table-wrap"><table><thead><tr><th>Date</th><th>Description</th><th>Type</th><th>Wallet</th><th>Method</th><th>Amount</th><th>Sync</th><th>Actions</th></tr></thead><tbody>${rows}</tbody></table></div>`
            : `<div class="empty-state"><div class="empty-state-ico">🧾</div>No transactions match your filters.</div>`
        }
      </div>
    `;
  }

  // --- VIEW 3: CASH SOURCES + INDIVIDUAL SOURCE DASHBOARD ---
  function renderCashSources(ctx) {
    const { ws, a, fmt, ui } = ctx;
    if (ui.selectedCashSourceId) {
      const src = ws.cashSources.find((s) => s.id === ui.selectedCashSourceId);
      if (src) return renderCashSourceDetail(ctx, src);
    }

    const totalAll = a.cashEarningsEnriched.reduce((s, e) => s + (Number(e.total_amount_paise) || 0), 0);
    const totalRecv = a.cashEarningsEnriched.reduce((s, e) => s + e.paidPaise, 0);

    const cards = ws.cashSources
      .map((s, idx) => {
        const list = a.cashEarningsEnriched.filter((e) => e.source_id === s.id);
        const tot = list.reduce((acc, e) => acc + (Number(e.total_amount_paise) || 0), 0);
        const rec = list.reduce((acc, e) => acc + e.paidPaise, 0);
        const pen = list.reduce((acc, e) => acc + e.pendingPaise, 0);
        const ov = list.filter((e) => e.effectiveStatus === "OVERDUE").reduce((acc, e) => acc + e.pendingPaise, 0);
        return `
          <div class="card" style="border-top:3px solid ${esc(s.color_hex || "#00B04F")}">
            <div class="row-between" style="margin-bottom:10px">
              <div class="row-gap">
                <div class="icon-badge" style="background:${esc(s.color_hex)}22;color:${esc(s.color_hex)}">${iconChar(s.icon_key)}</div>
                <div>
                  <div style="font-weight:800;font-size:16px">${esc(s.name)}</div>
                  <div class="muted" style="font-size:12px">${esc(s.description || `${list.length} earning record${list.length === 1 ? "" : "s"}`)}</div>
                </div>
              </div>
              <div class="row-gap" style="gap:4px">
                <button class="btn-icon small" title="Move Up" data-action="reorder-source" data-id="${s.id}" data-delta="-1" ${idx === 0 ? "disabled" : ""}>▲</button>
                <button class="btn-icon small" title="Move Down" data-action="reorder-source" data-id="${s.id}" data-delta="1" ${idx === ws.cashSources.length - 1 ? "disabled" : ""}>▼</button>
              </div>
            </div>
            <div class="kpi-grid" style="grid-template-columns:repeat(2,1fr);gap:8px;margin-bottom:12px">
              <div style="background:var(--surface-2);padding:8px 10px;border-radius:10px">
                <div class="kpi-label">Total</div>
                <div style="font-weight:800;font-size:15px">${esc(fmt(tot))}</div>
              </div>
              <div style="background:var(--surface-2);padding:8px 10px;border-radius:10px">
                <div class="kpi-label">Received</div>
                <div style="font-weight:800;font-size:15px" class="text-emerald">${esc(fmt(rec))}</div>
              </div>
              <div style="background:var(--surface-2);padding:8px 10px;border-radius:10px">
                <div class="kpi-label">Pending</div>
                <div style="font-weight:800;font-size:15px" class="text-amber">${esc(fmt(pen))}</div>
              </div>
              <div style="background:var(--surface-2);padding:8px 10px;border-radius:10px">
                <div class="kpi-label">Overdue</div>
                <div style="font-weight:800;font-size:15px" class="${ov > 0 ? "text-red" : "muted"}">${esc(fmt(ov))}</div>
              </div>
            </div>
            <div class="row-between">
              <button class="btn-primary small" data-action="open-source" data-id="${s.id}">Open Dashboard →</button>
              <div class="row-gap" style="gap:4px">
                <button class="btn-outline small" data-action="modal-cash-earning" data-source-id="${s.id}">+ Earning</button>
                <button class="btn-ghost small" data-action="modal-source" data-id="${s.id}">Edit</button>
                <button class="btn-danger small" data-action="delete-source" data-id="${s.id}">Del</button>
              </div>
            </div>
          </div>`;
      })
      .join("");

    return `
      <div class="kpi-grid">
        <div class="card"><div class="kpi-label">Total Cash Sources</div><div class="kpi-value">${ws.cashSources.length}</div></div>
        <div class="card"><div class="kpi-label">Total Earnings</div><div class="kpi-value">${esc(fmt(totalAll))}</div></div>
        <div class="card"><div class="kpi-label">Total Received</div><div class="kpi-value text-emerald">${esc(fmt(totalRecv))}</div></div>
        <div class="card"><div class="kpi-label">Pending Collection</div><div class="kpi-value text-amber">${esc(fmt(a.totalPendingCash))}</div><div class="kpi-sub">Never counted in available wallet balance</div></div>
        <div class="card"><div class="kpi-label">Overdue Earnings</div><div class="kpi-value text-red">${esc(fmt(a.totalOverdueCash))}</div></div>
      </div>

      <div class="toolbar">
        <div class="toolbar-group">
          <button class="btn-primary" data-action="modal-source">+ Create Cash Source</button>
          <button class="btn-outline" data-action="modal-cash-earning">+ Add Cash Earning</button>
          <button class="btn-outline" data-nav="calendar">📅 Expected Payment Calendar</button>
        </div>
      </div>

      ${
        cards
          ? `<div class="grid-3">${cards}</div>`
          : `<div class="card"><div class="empty-state"><div class="empty-state-ico">💼</div>No custom Cash Sources yet. Create sources like Teaching, Freelancing, Barber, Designing, or Photography to track pending & received earnings.</div></div>`
      }
    `;
  }

  function renderCashSourceDetail(ctx, src) {
    const { ws, a, fmt, ui } = ctx;
    const allList = a.cashEarningsEnriched.filter((e) => e.source_id === src.id);
    const total = allList.reduce((acc, e) => acc + (Number(e.total_amount_paise) || 0), 0);
    const recv = allList.reduce((acc, e) => acc + e.paidPaise, 0);
    const pending = allList.reduce((acc, e) => acc + e.pendingPaise, 0);
    const overdue = allList.filter((e) => e.effectiveStatus === "OVERDUE").reduce((acc, e) => acc + e.pendingPaise, 0);
    const monthly = allList.filter((e) => Number(e.date_millis) >= a.monthStart).reduce((acc, e) => acc + (Number(e.total_amount_paise) || 0), 0);

    const statusTab = ui.sourceStatusFilter || "ALL";
    const q = (ui.searchQuery || "").toLowerCase();
    const filtered = allList.filter((e) => {
      if (statusTab !== "ALL" && e.effectiveStatus !== statusTab) return false;
      if (q && !`${e.person_name} ${e.customer_name} ${e.service_description} ${e.notes}`.toLowerCase().includes(q)) return false;
      return true;
    });

    const sourceEarningIds = new Set(allList.map((e) => e.id));
    const recentPayments = ws.cashEarningPayments.filter((p) => sourceEarningIds.has(p.cash_earning_id)).slice(0, 12);

    const rows = filtered
      .map((e) => {
        const payments = ws.cashEarningPayments.filter((p) => p.cash_earning_id === e.id);
        const pct = Math.min(100, Math.round((e.paidPaise / Math.max(1, e.total_amount_paise)) * 100));
        return `
          <tr>
            <td>
              <strong>${esc(e.customer_name || e.person_name || "Client")}</strong>
              ${e.person_name && e.customer_name && e.person_name !== e.customer_name ? `<div class="muted" style="font-size:11.5px">${esc(e.person_name)}</div>` : ""}
            </td>
            <td>
              <div>${esc(e.service_description)}</div>
              ${e.notes ? `<div class="muted" style="font-size:11.5px">${esc(e.notes)}</div>` : ""}
              ${
                payments.length
                  ? `<div class="muted" style="font-size:11px;margin-top:3px">Payments: ${payments.map((p) => `${fmt(p.amount_paise)} (${formatDate(p.payment_date_millis)})`).join(" • ")}</div>`
                  : ""
              }
            </td>
            <td>
              <div>${esc(formatDate(e.expected_payment_date_millis))}</div>
              ${e.actual_payment_date_millis ? `<div class="text-emerald" style="font-size:11px">Paid ${esc(formatDate(e.actual_payment_date_millis))}</div>` : ""}
            </td>
            <td style="min-width:155px">
              <div style="font-weight:800">${esc(fmt(e.total_amount_paise))}</div>
              <div style="font-size:11.5px"><span class="text-emerald">Rec: ${esc(fmt(e.paidPaise))}</span> • <span class="text-amber">Pen: ${esc(fmt(e.pendingPaise))}</span></div>
              <div class="progress-track" style="height:6px;margin:4px 0 0"><div class="progress-fill" style="width:${pct}%"></div></div>
            </td>
            <td><span class="badge ${esc(e.effectiveStatus)}">${esc(e.effectiveStatus.replace(/_/g, " "))}</span></td>
            <td>
              <div class="row-gap" style="gap:5px;flex-wrap:wrap">
                ${
                  e.pendingPaise > 0
                    ? `<button class="btn-primary small" data-action="modal-cash-pay" data-id="${e.id}" data-mode="full">Mark Received</button>
                       <button class="btn-outline small" data-action="modal-cash-pay" data-id="${e.id}" data-mode="partial">Partial</button>`
                    : `<span class="text-emerald" style="font-size:12px;font-weight:700">✓ Settled</span>`
                }
                <button class="btn-danger small" data-action="delete-cash-earning" data-id="${e.id}">Del</button>
              </div>
            </td>
          </tr>`;
      })
      .join("");

    return `
      <div class="toolbar">
        <div class="toolbar-group">
          <button class="btn-outline" data-action="close-source">← All Cash Sources</button>
          <div class="icon-badge" style="background:${esc(src.color_hex)}22;color:${esc(src.color_hex)}">${iconChar(src.icon_key)}</div>
          <div>
            <div style="font-size:18px;font-weight:800">${esc(src.name)}</div>
            <div class="muted" style="font-size:12px">${esc(src.description || "Individual Cash Source Dashboard")}</div>
          </div>
        </div>
        <div class="toolbar-group">
          <button class="btn-primary" data-action="modal-cash-earning" data-source-id="${src.id}">+ Add Cash Earning</button>
          <button class="btn-outline" data-action="modal-source" data-id="${src.id}">Edit Source</button>
        </div>
      </div>

      <div class="kpi-grid">
        <div class="card"><div class="kpi-label">Total Earnings</div><div class="kpi-value">${esc(fmt(total))}</div></div>
        <div class="card"><div class="kpi-label">Total Received</div><div class="kpi-value text-emerald">${esc(fmt(recv))}</div></div>
        <div class="card"><div class="kpi-label">Total Pending</div><div class="kpi-value text-amber">${esc(fmt(pending))}</div></div>
        <div class="card"><div class="kpi-label">Overdue Earnings</div><div class="kpi-value text-red">${esc(fmt(overdue))}</div></div>
        <div class="card"><div class="kpi-label">Records</div><div class="kpi-value">${allList.length}</div></div>
        <div class="card"><div class="kpi-label">This Month</div><div class="kpi-value text-blue">${esc(fmt(monthly))}</div></div>
      </div>

      <div class="toolbar">
        <div class="tab-strip">
          ${["ALL", "PENDING", "PARTIALLY_RECEIVED", "OVERDUE", "RECEIVED"]
            .map(
              (st) =>
                `<button class="tab-btn ${statusTab === st ? "active" : ""}" data-action="filter-source-status" data-status="${st}">${st.replace(/_/g, " ")}</button>`
            )
            .join("")}
        </div>
      </div>

      <div class="card" style="margin-bottom:18px">
        <div class="card-header"><h3 class="card-title">Earnings & Payments (${filtered.length})</h3></div>
        ${
          rows
            ? `<div class="table-wrap"><table><thead><tr><th>Person / Customer</th><th>Work & Payment History</th><th>Expected Date</th><th>Breakdown</th><th>Status</th><th>Actions</th></tr></thead><tbody>${rows}</tbody></table></div>`
            : `<div class="empty-state"><div class="empty-state-ico">📋</div>No earnings in this filter yet. Click "+ Add Cash Earning" to add one.</div>`
        }
      </div>

      <div class="card">
        <div class="card-header"><h3 class="card-title">Recent Payment Activities</h3></div>
        ${
          recentPayments.length
            ? `<div class="table-wrap"><table><thead><tr><th>Paid On</th><th>Wallet</th><th>Method</th><th>Amount</th><th>Notes</th></tr></thead><tbody>${recentPayments
                .map((p) => {
                  const w = a.walletMap.get(p.wallet_id);
                  return `<tr><td>${esc(formatDate(p.payment_date_millis))}</td><td>${esc(w?.name || "Wallet")}</td><td>${esc(p.payment_method)}</td><td class="text-emerald" style="font-weight:800">+${esc(fmt(p.amount_paise))}</td><td>${esc(p.notes || "—")}</td></tr>`;
                })
                .join("")}</tbody></table></div>`
            : `<div class="empty-state">No payments collected for this source yet.</div>`
        }
      </div>
    `;
  }

  // --- VIEW 4: WALLETS ---
  function renderWallets(ctx) {
    const { a, fmt } = ctx;
    return `
      <div class="kpi-grid">
        <div class="card card-hero"><div class="kpi-label">Total Available Across Wallets</div><div class="kpi-value text-emerald">${esc(fmt(a.availableBalance))}</div></div>
        <div class="card"><div class="kpi-label">Active Wallets</div><div class="kpi-value">${a.walletsWithBal.length}</div></div>
      </div>

      <div class="toolbar">
        <div class="toolbar-group">
          <button class="btn-primary" data-action="modal-wallet">+ Create Wallet</button>
          <button class="btn-outline" data-action="modal-tx" data-tx-type="WALLET_TRANSFER">⇄ Transfer Between Wallets</button>
        </div>
      </div>

      <div class="grid-3">
        ${a.walletsWithBal
          .map(
            (w) => `
            <div class="card" style="border-top:3px solid ${esc(w.color_hex || "#00B04F")}">
              <div class="row-between" style="margin-bottom:12px">
                <div class="row-gap">
                  <div class="icon-badge" style="background:${esc(w.color_hex)}22;color:${esc(w.color_hex)}">${iconChar(w.icon_key)}</div>
                  <div>
                    <div style="font-weight:800;font-size:16px">${esc(w.name)}</div>
                    <div class="muted" style="font-size:12px">${esc(w.description || "Personal Wallet")}</div>
                  </div>
                </div>
              </div>
              <div class="kpi-label">Current Balance</div>
              <div class="kpi-value ${w.balancePaise >= 0 ? "text-emerald" : "text-red"}" style="margin-bottom:8px">${esc(fmt(w.balancePaise))}</div>
              <div class="muted" style="font-size:12px;margin-bottom:14px">Initial: ${esc(fmt(w.initial_balance_paise))} • ${w.txCount} ledger entries</div>
              <div class="row-between">
                <button class="btn-outline small" data-action="modal-tx" data-tx-type="WALLET_TRANSFER">Transfer</button>
                <div class="row-gap" style="gap:5px">
                  <button class="btn-ghost small" data-action="modal-wallet" data-id="${w.id}">Edit</button>
                  <button class="btn-danger small" data-action="delete-wallet" data-id="${w.id}">Del</button>
                </div>
              </div>
            </div>`
          )
          .join("")}
      </div>
    `;
  }

  // --- VIEW 5: INCOME FOLDERS ---
  function renderIncome(ctx) {
    const { ws, a, fmt, ui } = ctx;
    const selectedId = ui.selectedFolderId || ws.incomeFolders[0]?.id || null;
    const selectedFolder = ws.incomeFolders.find((f) => f.id === selectedId);
    const folderEarnings = selectedFolder ? a.folderEarningsEnriched.filter((e) => e.folder_id === selectedFolder.id) : [];

    return `
      <div class="toolbar">
        <div class="toolbar-group">
          <button class="btn-primary" data-action="modal-folder">+ Create Income Folder</button>
          <button class="btn-outline" data-action="modal-folder-earning" data-folder-id="${selectedFolder?.id || ""}">+ Add Folder Earning</button>
          <button class="btn-outline" data-action="modal-tx" data-tx-type="INCOME_RECEIVED">+ Quick Direct Income</button>
        </div>
      </div>

      <div class="grid-3">
        ${ws.incomeFolders
          .map((f) => {
            const list = a.folderEarningsEnriched.filter((e) => e.folder_id === f.id);
            const rec = list.reduce((s, e) => s + e.paidPaise, 0);
            const pen = list.reduce((s, e) => s + e.pendingPaise, 0);
            const directInc = ws.transactions
              .filter((t) => t.type === "INCOME_RECEIVED" && t.folder_id === f.id && !t.reference_id)
              .reduce((s, t) => s + (Number(t.amount_paise) || 0), 0);
            const active = selectedFolder && selectedFolder.id === f.id;
            return `
              <div class="card" style="cursor:pointer;border-color:${active ? "var(--emerald-bright)" : "var(--border)"};border-top:3px solid ${esc(f.color_hex)}" data-action="select-folder" data-id="${f.id}">
                <div class="row-between" style="margin-bottom:10px">
                  <div class="row-gap">
                    <div class="icon-badge" style="background:${esc(f.color_hex)}22;color:${esc(f.color_hex)}">${iconChar(f.icon_key)}</div>
                    <div>
                      <div style="font-weight:800">${esc(f.name)}</div>
                      <div class="muted" style="font-size:11.5px">${esc(f.description || `${list.length} records`)}</div>
                    </div>
                  </div>
                </div>
                <div class="row-between" style="font-size:13px;margin-bottom:10px">
                  <span class="text-emerald">Rec: <strong>${esc(fmt(rec + directInc))}</strong></span>
                  <span class="text-amber">Pen: <strong>${esc(fmt(pen))}</strong></span>
                </div>
                <div class="row-between">
                  <button class="btn-outline small" data-action="modal-folder-earning" data-folder-id="${f.id}">+ Earning</button>
                  <div class="row-gap" style="gap:4px">
                    <button class="btn-ghost small" data-action="modal-folder" data-id="${f.id}">Edit</button>
                    <button class="btn-danger small" data-action="delete-folder" data-id="${f.id}">Del</button>
                  </div>
                </div>
              </div>`;
          })
          .join("")}
      </div>

      ${
        selectedFolder
          ? `<div class="card">
              <div class="card-header">
                <h3 class="card-title">${iconChar(selectedFolder.icon_key)} ${esc(selectedFolder.name)} — Earnings & Pending (${folderEarnings.length})</h3>
                <button class="btn-primary small" data-action="modal-folder-earning" data-folder-id="${selectedFolder.id}">+ Add Earning</button>
              </div>
              ${
                folderEarnings.length
                  ? `<div class="table-wrap"><table><thead><tr><th>Customer / Source</th><th>Description</th><th>Expected</th><th>Total / Paid</th><th>Status</th><th>Actions</th></tr></thead><tbody>${folderEarnings
                      .map(
                        (e) => `
                        <tr>
                          <td><strong>${esc(e.customer_name || "—")}</strong></td>
                          <td>${esc(e.service_description)}</td>
                          <td>${esc(formatDate(e.expected_payment_date_millis || e.date_millis))}</td>
                          <td><strong>${esc(fmt(e.total_amount_paise))}</strong><div class="muted" style="font-size:11px">Paid: ${esc(fmt(e.paidPaise))} • Pending: ${esc(fmt(e.pendingPaise))}</div></td>
                          <td><span class="badge ${esc(e.effectiveStatus)}">${esc(e.effectiveStatus.replace(/_/g, " "))}</span></td>
                          <td>
                            <div class="row-gap" style="gap:5px">
                              ${
                                e.pendingPaise > 0
                                  ? `<button class="btn-primary small" data-action="modal-folder-pay" data-id="${e.id}">Collect Payment</button>`
                                  : `<span class="text-emerald" style="font-weight:700;font-size:12px">✓ Paid</span>`
                              }
                              <button class="btn-danger small" data-action="delete-folder-earning" data-id="${e.id}">Del</button>
                            </div>
                          </td>
                        </tr>`
                      )
                      .join("")}</tbody></table></div>`
                  : `<div class="empty-state">No earnings in ${esc(selectedFolder.name)} yet.</div>`
              }
            </div>`
          : ""
      }
    `;
  }

  // --- VIEW 6: EXPENSES ---
  function renderExpenses(ctx) {
    const { ws, a, fmt } = ctx;
    const expenses = ws.transactions.filter((t) => t.type === "EXPENSE");
    const catById = new Map(ws.expenseCategories.map((c) => [c.id, c]));
    const byCat = ws.expenseCategories.map((c) => {
      const sum = expenses.filter((t) => t.category_id === c.id).reduce((s, t) => s + (Number(t.amount_paise) || 0), 0);
      return { ...c, spentPaise: sum };
    });

    return `
      <div class="kpi-grid">
        <div class="card"><div class="kpi-label">This Month Expenses</div><div class="kpi-value text-red">${esc(fmt(a.monthlyExpense))}</div></div>
        <div class="card"><div class="kpi-label">Today's Expenses</div><div class="kpi-value text-amber">${esc(fmt(a.todayExpense))}</div></div>
        <div class="card"><div class="kpi-label">Total Expense Entries</div><div class="kpi-value">${expenses.length}</div></div>
        <div class="card"><div class="kpi-label">Categories</div><div class="kpi-value">${ws.expenseCategories.length}</div></div>
      </div>

      <div class="toolbar">
        <div class="toolbar-group">
          <button class="btn-primary" data-action="modal-tx" data-tx-type="EXPENSE">- Add Expense</button>
          <button class="btn-outline" data-action="modal-category">+ New Category</button>
        </div>
      </div>

      <div class="grid-2">
        <div class="card">
          <div class="card-header"><h3 class="card-title">All-Time Spending by Category</h3></div>
          ${window.WallettoCharts.donutChart(
            byCat.map((c) => ({ label: c.name, value: c.spentPaise, color: c.color_hex })),
            fmt,
            "Expenses"
          )}
        </div>
        <div class="card">
          <div class="card-header"><h3 class="card-title">Expense Categories (${byCat.length})</h3></div>
          <div class="col-gap" style="max-height:290px;overflow-y:auto">
            ${byCat
              .map(
                (c) => `
                <div class="row-between" style="padding:8px 10px;background:var(--surface-2);border-radius:10px">
                  <div class="row-gap">
                    <div class="icon-badge" style="width:34px;height:34px;background:${esc(c.color_hex)}22;color:${esc(c.color_hex)}">${iconChar(c.icon_key)}</div>
                    <div>
                      <div style="font-weight:700">${esc(c.name)}</div>
                      <div class="muted" style="font-size:11.5px">${esc(fmt(c.spentPaise))} spent</div>
                    </div>
                  </div>
                  <div class="row-gap" style="gap:4px">
                    <button class="btn-ghost small" data-action="modal-category" data-id="${c.id}">Edit</button>
                    <button class="btn-danger small" data-action="delete-category" data-id="${c.id}">Del</button>
                  </div>
                </div>`
              )
              .join("")}
          </div>
        </div>
      </div>

      <div class="card">
        <div class="card-header"><h3 class="card-title">Recent Expenses (${expenses.length})</h3></div>
        ${
          expenses.length
            ? `<div class="table-wrap"><table><thead><tr><th>Date</th><th>Category</th><th>Description</th><th>Wallet</th><th>Amount</th><th>Actions</th></tr></thead><tbody>${expenses
                .slice(0, 40)
                .map((tx) => {
                  const cat = catById.get(tx.category_id);
                  const w = a.walletMap.get(tx.wallet_id);
                  return `<tr>
                    <td>${esc(formatDate(tx.date_millis))}</td>
                    <td>${cat ? `${iconChar(cat.icon_key)} ${esc(cat.name)}` : "Other"}</td>
                    <td><strong>${esc(tx.description || "Expense")}</strong>${tx.notes ? `<div class="muted" style="font-size:11px">${esc(tx.notes)}</div>` : ""}</td>
                    <td>${esc(w?.name || "—")}</td>
                    <td class="text-red" style="font-weight:800">-${esc(fmt(tx.amount_paise))}</td>
                    <td>
                      <button class="btn-ghost small" data-action="edit-tx" data-id="${tx.id}">Edit</button>
                      <button class="btn-danger small" data-action="delete-tx" data-id="${tx.id}">Del</button>
                    </td>
                  </tr>`;
                })
                .join("")}</tbody></table></div>`
            : `<div class="empty-state">No expenses recorded yet.</div>`
        }
      </div>
    `;
  }

  // --- VIEW 7: SAVINGS ---
  function renderSavings(ctx) {
    const { ws, a, fmt } = ctx;
    const totalTarget = a.goalsEnriched.reduce((s, g) => s + (Number(g.target_amount_paise) || 0), 0);
    const overallPct = totalTarget > 0 ? Math.min(100, Math.round((a.totalSavings / totalTarget) * 100)) : 0;

    return `
      <div class="kpi-grid">
        <div class="card card-hero"><div class="kpi-label">Total Savings</div><div class="kpi-value text-emerald">${esc(fmt(a.totalSavings))}</div></div>
        <div class="card"><div class="kpi-label">Combined Target</div><div class="kpi-value">${esc(fmt(totalTarget))}</div></div>
        <div class="card"><div class="kpi-label">Overall Progress</div><div class="kpi-value text-blue">${overallPct}%</div></div>
        <div class="card"><div class="kpi-label">Active Goals</div><div class="kpi-value">${a.goalsEnriched.length}</div></div>
      </div>

      <div class="toolbar">
        <button class="btn-primary" data-action="modal-goal">+ Create Savings Goal</button>
      </div>

      ${
        a.goalsEnriched.length
          ? `<div class="grid-3">${a.goalsEnriched
              .map(
                (g) => `
                <div class="card" style="border-top:3px solid ${esc(g.color_hex || "#00B04F")}">
                  <div class="row-between" style="margin-bottom:8px">
                    <div class="row-gap">
                      <div class="icon-badge" style="background:${esc(g.color_hex)}22;color:${esc(g.color_hex)}">${iconChar(g.icon_key)}</div>
                      <div>
                        <div style="font-weight:800;font-size:15.5px">${esc(g.name)}</div>
                        <div class="muted" style="font-size:11.5px">Target: ${g.target_date_millis ? esc(formatDate(g.target_date_millis)) : "Open"}</div>
                      </div>
                    </div>
                    <span class="badge ok">${g.progressPct}%</span>
                  </div>
                  <div class="row-between" style="font-size:13px">
                    <strong class="text-emerald">${esc(fmt(g.savedPaise))}</strong>
                    <span class="muted">of ${esc(fmt(g.target_amount_paise))}</span>
                  </div>
                  <div class="progress-track"><div class="progress-fill" style="width:${g.progressPct}%;background:${esc(g.color_hex || "#00B04F")}"></div></div>
                  <div class="row-between" style="margin-top:12px">
                    <div class="row-gap" style="gap:5px">
                      <button class="btn-primary small" data-action="modal-savings-tx" data-id="${g.id}" data-type="CONTRIBUTION">+ Save</button>
                      <button class="btn-outline small" data-action="modal-savings-tx" data-id="${g.id}" data-type="WITHDRAWAL">- Withdraw</button>
                    </div>
                    <div class="row-gap" style="gap:4px">
                      <button class="btn-ghost small" data-action="modal-goal" data-id="${g.id}">Edit</button>
                      <button class="btn-danger small" data-action="delete-goal" data-id="${g.id}">Del</button>
                    </div>
                  </div>
                </div>`
              )
              .join("")}</div>`
          : `<div class="card" style="margin-bottom:18px"><div class="empty-state"><div class="empty-state-ico">🏦</div>Create your first savings goal (Emergency Fund, Laptop, Travel, Home).</div></div>`
      }

      <div class="card">
        <div class="card-header"><h3 class="card-title">Savings Activity History</h3></div>
        ${
          ws.savingsTransactions.length
            ? `<div class="table-wrap"><table><thead><tr><th>Date</th><th>Goal</th><th>Type</th><th>Wallet</th><th>Description</th><th>Amount</th></tr></thead><tbody>${ws.savingsTransactions
                .slice(0, 30)
                .map((st) => {
                  const g = ws.savingsGoals.find((x) => x.id === st.goal_id);
                  const w = a.walletMap.get(st.wallet_id);
                  const isW = st.type === "WITHDRAWAL";
                  return `<tr><td>${esc(formatDate(st.date_millis))}</td><td>${esc(g?.name || "Goal")}</td><td><span class="badge ${isW ? "warn" : "ok"}">${esc(st.type)}</span></td><td>${esc(w?.name || "—")}</td><td>${esc(st.description || "—")}</td><td class="${isW ? "text-amber" : "text-emerald"}" style="font-weight:800">${isW ? "-" : "+"}${esc(fmt(st.amount_paise))}</td></tr>`;
                })
                .join("")}</tbody></table></div>`
            : `<div class="empty-state">No savings contributions or withdrawals yet.</div>`
        }
      </div>
    `;
  }

  // --- VIEW 8: DEBTS (LENDING & BORROWING) ---
  function renderDebts(ctx) {
    const { a, fmt, ui } = ctx;
    const tab = ui.debtsTab || "LENDING";
    const totalLent = a.lendingsEnriched.reduce((s, l) => s + (Number(l.amount_paise) || 0), 0);
    const totalBorrowed = a.borrowingsEnriched.reduce((s, b) => s + (Number(b.amount_paise) || 0), 0);

    return `
      <div class="kpi-grid">
        <div class="card"><div class="kpi-label">Money I Lent (Total)</div><div class="kpi-value">${esc(fmt(totalLent))}</div></div>
        <div class="card"><div class="kpi-label">To Receive Back</div><div class="kpi-value text-emerald">${esc(fmt(a.lentPending))}</div></div>
        <div class="card"><div class="kpi-label">Money I Borrowed (Total)</div><div class="kpi-value">${esc(fmt(totalBorrowed))}</div></div>
        <div class="card"><div class="kpi-label">To Repay</div><div class="kpi-value text-red">${esc(fmt(a.borrowedPending))}</div></div>
      </div>

      <div class="toolbar">
        <div class="tab-strip">
          <button class="tab-btn ${tab === "LENDING" ? "active" : ""}" data-action="debts-tab" data-tab="LENDING">Money I Lent (${a.lendingsEnriched.length})</button>
          <button class="tab-btn ${tab === "BORROWING" ? "active" : ""}" data-action="debts-tab" data-tab="BORROWING">Money I Borrowed (${a.borrowingsEnriched.length})</button>
        </div>
        <div class="toolbar-group">
          <button class="btn-primary" data-action="modal-lending">+ Record Lending</button>
          <button class="btn-outline" data-action="modal-borrowing">+ Record Borrowing</button>
        </div>
      </div>

      <div class="card">
        ${
          tab === "LENDING"
            ? a.lendingsEnriched.length
              ? `<div class="table-wrap"><table><thead><tr><th>Person</th><th>Lent Date / Expected</th><th>Amount & Progress</th><th>Status</th><th>Actions</th></tr></thead><tbody>${a.lendingsEnriched
                  .map((l) => {
                    const pct = Math.min(100, Math.round((l.repaidPaise / Math.max(1, l.amount_paise)) * 100));
                    return `<tr>
                      <td><strong>${esc(l.person_name)}</strong>${l.description ? `<div class="muted" style="font-size:11.5px">${esc(l.description)}</div>` : ""}</td>
                      <td>${esc(formatDate(l.lending_date_millis))}<div class="muted" style="font-size:11px">Due: ${esc(formatDate(l.expected_return_date_millis))}</div></td>
                      <td style="min-width:170px"><strong>${esc(fmt(l.amount_paise))}</strong><div style="font-size:11.5px">Repaid: ${esc(fmt(l.repaidPaise))} • Left: <span class="text-amber">${esc(fmt(l.remainingPaise))}</span></div><div class="progress-track" style="height:6px;margin:4px 0 0"><div class="progress-fill" style="width:${pct}%"></div></div></td>
                      <td><span class="badge ${l.remainingPaise <= 0 ? "ok" : "warn"}">${l.remainingPaise <= 0 ? "SETTLED" : "PENDING"}</span></td>
                      <td>
                        <div class="row-gap" style="gap:5px">
                          ${l.remainingPaise > 0 ? `<button class="btn-primary small" data-action="modal-debt-repay" data-kind="LENDING" data-id="${l.id}">Receive Repayment</button>` : ""}
                          <button class="btn-danger small" data-action="delete-lending" data-id="${l.id}">Del</button>
                        </div>
                      </td>
                    </tr>`;
                  })
                  .join("")}</tbody></table></div>`
              : `<div class="empty-state">No lending records yet.</div>`
            : a.borrowingsEnriched.length
              ? `<div class="table-wrap"><table><thead><tr><th>Lender</th><th>Borrowed Date / Due</th><th>Amount & Progress</th><th>Status</th><th>Actions</th></tr></thead><tbody>${a.borrowingsEnriched
                  .map((b) => {
                    const pct = Math.min(100, Math.round((b.repaidPaise / Math.max(1, b.amount_paise)) * 100));
                    return `<tr>
                      <td><strong>${esc(b.lender_name)}</strong>${b.description ? `<div class="muted" style="font-size:11.5px">${esc(b.description)}</div>` : ""}</td>
                      <td>${esc(formatDate(b.borrowing_date_millis))}<div class="muted" style="font-size:11px">Due: ${esc(formatDate(b.expected_repayment_date_millis))}</div></td>
                      <td style="min-width:170px"><strong>${esc(fmt(b.amount_paise))}</strong><div style="font-size:11.5px">Paid: ${esc(fmt(b.repaidPaise))} • Left: <span class="text-red">${esc(fmt(b.remainingPaise))}</span></div><div class="progress-track" style="height:6px;margin:4px 0 0"><div class="progress-fill warn" style="width:${pct}%"></div></div></td>
                      <td><span class="badge ${b.remainingPaise <= 0 ? "ok" : "danger"}">${b.remainingPaise <= 0 ? "SETTLED" : "OWED"}</span></td>
                      <td>
                        <div class="row-gap" style="gap:5px">
                          ${b.remainingPaise > 0 ? `<button class="btn-primary small" data-action="modal-debt-repay" data-kind="BORROWING" data-id="${b.id}">Record Repayment</button>` : ""}
                          <button class="btn-danger small" data-action="delete-borrowing" data-id="${b.id}">Del</button>
                        </div>
                      </td>
                    </tr>`;
                  })
                  .join("")}</tbody></table></div>`
              : `<div class="empty-state">No borrowing records yet.</div>`
        }
      </div>
    `;
  }

  // --- VIEW 9: BUDGETS ---
  function renderBudgets(ctx) {
    const { ws, a, fmt } = ctx;
    const catById = new Map(ws.expenseCategories.map((c) => [c.id, c]));

    return `
      <div class="toolbar">
        <button class="btn-primary" data-action="modal-budget">+ Create Budget</button>
      </div>
      ${
        a.budgetsEnriched.length
          ? `<div class="grid-3">${a.budgetsEnriched
              .map((b) => {
                const cat = b.category_id ? catById.get(b.category_id) : null;
                const fillCls = b.pct >= 100 ? "danger" : b.pct >= 75 ? "warn" : "";
                const badgeCls = b.pct >= 100 ? "danger" : b.pct >= 75 ? "warn" : "ok";
                return `
                  <div class="card">
                    <div class="row-between" style="margin-bottom:8px">
                      <div>
                        <div style="font-weight:800;font-size:15.5px">${esc(b.name)}</div>
                        <div class="muted" style="font-size:11.5px">${cat ? `${iconChar(cat.icon_key)} ${esc(cat.name)}` : "All Categories"} • ${esc(b.period_type)}</div>
                      </div>
                      <span class="badge ${badgeCls}">${b.pct}%${b.triggeredThreshold ? ` (Alert ${b.triggeredThreshold}%)` : ""}</span>
                    </div>
                    <div class="row-between" style="font-size:13px">
                      <span>Spent: <strong>${esc(fmt(b.spentPaise))}</strong></span>
                      <span>Limit: <strong>${esc(fmt(b.amount_paise))}</strong></span>
                    </div>
                    <div class="progress-track"><div class="progress-fill ${fillCls}" style="width:${Math.min(100, b.pct)}%"></div></div>
                    <div class="row-between muted" style="font-size:11.5px;margin-bottom:12px">
                      <span>${esc(formatDate(b.start_date_millis))} → ${esc(formatDate(b.end_date_millis))}</span>
                      <span class="${b.remainingPaise < 0 ? "text-red" : "text-emerald"}">${b.remainingPaise < 0 ? `Over by ${esc(fmt(-b.remainingPaise))}` : `${esc(fmt(b.remainingPaise))} left`}</span>
                    </div>
                    <div class="row-between">
                      <span class="muted" style="font-size:11px">Alerts: ${esc(b.alert_thresholds_csv)}%</span>
                      <div class="row-gap" style="gap:4px">
                        <button class="btn-ghost small" data-action="modal-budget" data-id="${b.id}">Edit</button>
                        <button class="btn-danger small" data-action="delete-budget" data-id="${b.id}">Del</button>
                      </div>
                    </div>
                  </div>`;
              })
              .join("")}</div>`
          : `<div class="card"><div class="empty-state"><div class="empty-state-ico">🎯</div>Set monthly, weekly, or category budgets with automatic 50% / 75% / 90% / 100% alerts.</div></div>`
      }
    `;
  }

  // --- VIEW 10: ANALYTICS ---
  function renderAnalytics(ctx) {
    const { ws, a, fmt } = ctx;
    const savingsRate = a.monthlyIncome > 0 ? Math.round(((a.monthlyIncome - a.monthlyExpense) / a.monthlyIncome) * 100) : 0;

    // Expense by category
    const catById = new Map(ws.expenseCategories.map((c) => [c.id, c]));
    const expSlicesMap = new Map();
    for (const tx of ws.transactions) {
      if (tx.type !== "EXPENSE") continue;
      const c = catById.get(tx.category_id);
      const k = c ? c.name : "Other";
      const cur = expSlicesMap.get(k) || { label: k, value: 0, color: c?.color_hex || "#78909C" };
      cur.value += Number(tx.amount_paise) || 0;
      expSlicesMap.set(k, cur);
    }

    // Income by Cash Source + Folder
    const srcById = new Map(ws.cashSources.map((s) => [s.id, s]));
    const folById = new Map(ws.incomeFolders.map((f) => [f.id, f]));
    const incSlicesMap = new Map();
    for (const tx of ws.transactions) {
      if (tx.type !== "INCOME_RECEIVED") continue;
      const src = tx.cash_source_id ? srcById.get(tx.cash_source_id) : null;
      const fol = tx.folder_id ? folById.get(tx.folder_id) : null;
      const label = src ? src.name : fol ? fol.name : "Direct Income";
      const color = src?.color_hex || fol?.color_hex || "#00B04F";
      const cur = incSlicesMap.get(label) || { label, value: 0, color };
      cur.value += Number(tx.amount_paise) || 0;
      incSlicesMap.set(label, cur);
    }

    // Weekly spending (last 7 days)
    const weeklyPts = [];
    for (let i = 6; i >= 0; i--) {
      const d = new Date(Date.now() - i * 86400000);
      const start = new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime();
      const end = start + 86400000;
      const val = ws.transactions
        .filter((t) => t.type === "EXPENSE" && Number(t.date_millis) >= start && Number(t.date_millis) < end)
        .reduce((s, t) => s + (Number(t.amount_paise) || 0), 0);
      weeklyPts.push({ label: d.toLocaleDateString(undefined, { weekday: "short" }), value: val });
    }

    const totalCashAll = a.cashEarningsEnriched.reduce((s, e) => s + (Number(e.total_amount_paise) || 0), 0);
    const totalCashRec = a.cashEarningsEnriched.reduce((s, e) => s + e.paidPaise, 0);
    const collectionRate = totalCashAll > 0 ? Math.round((totalCashRec / totalCashAll) * 100) : 100;

    return `
      <div class="kpi-grid">
        <div class="card"><div class="kpi-label">Monthly Net Cash Flow</div><div class="kpi-value ${a.monthlyIncome - a.monthlyExpense >= 0 ? "text-emerald" : "text-red"}">${esc(fmt(a.monthlyIncome - a.monthlyExpense))}</div></div>
        <div class="card"><div class="kpi-label">Savings Rate</div><div class="kpi-value text-blue">${savingsRate}%</div></div>
        <div class="card"><div class="kpi-label">Cash Source Collection Rate</div><div class="kpi-value text-emerald">${collectionRate}%</div></div>
        <div class="card"><div class="kpi-label">Total Ledger Entries</div><div class="kpi-value">${ws.transactions.length}</div></div>
      </div>

      <div class="grid-2">
        <div class="card">
          <div class="card-header"><h3 class="card-title">Monthly Income vs Expenses (6M)</h3></div>
          ${window.WallettoCharts.groupedBarChart(a.monthlySeries, fmt)}
        </div>
        <div class="card">
          <div class="card-header"><h3 class="card-title">Monthly Net Savings Trend (6M)</h3></div>
          ${window.WallettoCharts.lineChart(a.monthlySeries.map((m) => ({ label: m.label, value: Math.max(0, m.net) })), fmt, "#00E676")}
        </div>
      </div>

      <div class="grid-2">
        <div class="card">
          <div class="card-header"><h3 class="card-title">Expense Distribution by Category</h3></div>
          ${window.WallettoCharts.donutChart(Array.from(expSlicesMap.values()), fmt, "Expenses")}
        </div>
        <div class="card">
          <div class="card-header"><h3 class="card-title">Income by Cash Source & Folder</h3></div>
          ${window.WallettoCharts.donutChart(Array.from(incSlicesMap.values()), fmt, "Income")}
        </div>
      </div>

      <div class="grid-2">
        <div class="card">
          <div class="card-header"><h3 class="card-title">Last 7 Days Spending Trend</h3></div>
          ${window.WallettoCharts.lineChart(weeklyPts, fmt, "#F26161")}
        </div>
        <div class="card">
          <div class="card-header"><h3 class="card-title">Wallet Balance Comparison</h3></div>
          ${window.WallettoCharts.horizontalBars(
            a.walletsWithBal.map((w) => ({ label: w.name, value: Math.max(0, w.balancePaise), color: w.color_hex })),
            fmt
          )}
        </div>
      </div>
    `;
  }

  // --- VIEW 11: EXPECTED PAYMENT CALENDAR ---
  function renderCalendar(ctx) {
    const { ws, a, fmt, ui } = ctx;
    const year = ui.calYear;
    const month = ui.calMonth; // 0..11
    const srcFilter = ui.calSourceFilter || "ALL";
    const personFilter = (ui.calPersonFilter || "").toLowerCase();

    const srcById = new Map(ws.cashSources.map((s) => [s.id, s]));
    const folById = new Map(ws.incomeFolders.map((f) => [f.id, f]));

    // Combine Cash Earnings + Folder Earnings into unified calendar events
    const events = [];
    for (const ce of a.cashEarningsEnriched) {
      if (srcFilter !== "ALL" && String(ce.source_id) !== String(srcFilter)) continue;
      const person = ce.customer_name || ce.person_name || "";
      if (personFilter && !`${person} ${ce.service_description}`.toLowerCase().includes(personFilter)) continue;
      const ms = ce.expected_payment_date_millis || ce.actual_payment_date_millis || ce.date_millis;
      if (!ms) continue;
      events.push({
        kind: "cash",
        id: ce.id,
        dateKey: millisToIso(ms),
        title: `${person || "Client"} • ${ce.service_description}`,
        sourceName: srcById.get(ce.source_id)?.name || "Cash Source",
        totalPaise: ce.total_amount_paise,
        pendingPaise: ce.pendingPaise,
        status: ce.effectiveStatus
      });
    }
    if (srcFilter === "ALL") {
      for (const fe of a.folderEarningsEnriched) {
        if (personFilter && !`${fe.customer_name} ${fe.service_description}`.toLowerCase().includes(personFilter)) continue;
        const ms = fe.expected_payment_date_millis || fe.date_millis;
        if (!ms) continue;
        events.push({
          kind: "folder",
          id: fe.id,
          dateKey: millisToIso(ms),
          title: `${fe.customer_name || "Customer"} • ${fe.service_description}`,
          sourceName: folById.get(fe.folder_id)?.name || "Income Folder",
          totalPaise: fe.total_amount_paise,
          pendingPaise: fe.pendingPaise,
          status: fe.effectiveStatus
        });
      }
    }

    const eventsByDay = new Map();
    for (const ev of events) {
      if (!eventsByDay.has(ev.dateKey)) eventsByDay.set(ev.dateKey, []);
      eventsByDay.get(ev.dateKey).push(ev);
    }

    const firstDay = new Date(year, month, 1);
    const startWeekday = firstDay.getDay();
    const daysInMonth = new Date(year, month + 1, 0).getDate();
    const prevDays = new Date(year, month, 0).getDate();
    const todayKey = todayIso();
    const selectedKey = ui.calSelectedDate || todayKey;

    const cells = [];
    for (let i = startWeekday - 1; i >= 0; i--) {
      cells.push({ day: prevDays - i, other: true, key: "" });
    }
    for (let d = 1; d <= daysInMonth; d++) {
      const key = `${year}-${String(month + 1).padStart(2, "0")}-${String(d).padStart(2, "0")}`;
      cells.push({ day: d, other: false, key, evs: eventsByDay.get(key) || [] });
    }
    while (cells.length % 7 !== 0) {
      cells.push({ day: cells.length % 7, other: true, key: "" });
    }

    const selectedEvents = eventsByDay.get(selectedKey) || [];
    const monthLabel = firstDay.toLocaleDateString(undefined, { month: "long", year: "numeric" });

    return `
      <div class="toolbar">
        <div class="toolbar-group">
          <button class="btn-outline small" data-action="cal-nav" data-delta="-1">◀ Prev</button>
          <strong style="min-width:160px;text-align:center;font-size:16px">${esc(monthLabel)}</strong>
          <button class="btn-outline small" data-action="cal-nav" data-delta="1">Next ▶</button>
          <button class="btn-ghost small" data-action="cal-today">Today</button>
        </div>
        <div class="toolbar-group">
          <select id="calSourceFilter" style="width:auto">
            <option value="ALL">All Sources</option>
            ${ws.cashSources.map((s) => `<option value="${s.id}" ${String(srcFilter) === String(s.id) ? "selected" : ""}>${esc(s.name)}</option>`).join("")}
          </select>
          <input id="calPersonFilter" type="text" value="${esc(ui.calPersonFilter || "")}" placeholder="Filter by person..." style="width:190px" />
          <button class="btn-primary small" data-action="modal-cash-earning">+ Schedule Earning</button>
        </div>
      </div>

      <div class="card" style="margin-bottom:18px">
        <div class="calendar-weekdays">
          <div>Sun</div><div>Mon</div><div>Tue</div><div>Wed</div><div>Thu</div><div>Fri</div><div>Sat</div>
        </div>
        <div class="calendar-grid">
          ${cells
            .map((c) => {
              if (c.other) return `<div class="cal-cell other-month"><span class="cal-day-num">${c.day}</span></div>`;
              const cls = ["cal-cell", c.key === todayKey ? "today" : "", c.key === selectedKey ? "selected" : ""].filter(Boolean).join(" ");
              return `
                <div class="${cls}" data-action="cal-select" data-date="${c.key}">
                  <span class="cal-day-num">${c.day}</span>
                  ${c.evs
                    .slice(0, 3)
                    .map((ev) => `<div class="cal-event-chip ${esc(ev.status)}">${esc(fmt(ev.pendingPaise > 0 ? ev.pendingPaise : ev.totalPaise))} ${esc(ev.title)}</div>`)
                    .join("")}
                  ${c.evs.length > 3 ? `<span class="muted" style="font-size:10px">+${c.evs.length - 3} more</span>` : ""}
                </div>`;
            })
            .join("")}
        </div>
      </div>

      <div class="card">
        <div class="card-header">
          <h3 class="card-title">Payments on ${esc(selectedKey)} (${selectedEvents.length})</h3>
        </div>
        ${
          selectedEvents.length
            ? `<div class="table-wrap"><table><thead><tr><th>Source</th><th>Person & Service</th><th>Amount</th><th>Status</th><th>Action</th></tr></thead><tbody>${selectedEvents
                .map(
                  (ev) => `
                  <tr>
                    <td>${esc(ev.sourceName)}</td>
                    <td><strong>${esc(ev.title)}</strong></td>
                    <td>${esc(fmt(ev.totalPaise))}${ev.pendingPaise > 0 ? `<div class="text-amber" style="font-size:11px">Pending: ${esc(fmt(ev.pendingPaise))}</div>` : ""}</td>
                    <td><span class="badge ${esc(ev.status)}">${esc(ev.status.replace(/_/g, " "))}</span></td>
                    <td>
                      ${
                        ev.pendingPaise > 0
                          ? ev.kind === "cash"
                            ? `<button class="btn-primary small" data-action="modal-cash-pay" data-id="${ev.id}" data-mode="full">Mark Received</button>`
                            : `<button class="btn-primary small" data-action="modal-folder-pay" data-id="${ev.id}">Collect</button>`
                          : `<span class="text-emerald" style="font-weight:700;font-size:12px">✓ Collected</span>`
                      }
                    </td>
                  </tr>`
                )
                .join("")}</tbody></table></div>`
            : `<div class="empty-state">No payments scheduled for ${esc(selectedKey)}.</div>`
        }
      </div>
    `;
  }

  // --- VIEW 12: PROFILE & CLOUD SYNC ---
  function renderProfile(ctx) {
    const { ws, ui } = ctx;
    const s = ws.session;
    const signedIn = Boolean(s.isGoogleSignedIn);

    return `
      ${
        signedIn && ws.guestRecordsCount > 0
          ? `<div class="alert-banner emerald">
              <span>📦 You have <strong>${ws.guestRecordsCount} offline Guest record${ws.guestRecordsCount > 1 ? "s" : ""}</strong> on this PC. Merge them into your Google account so they sync to your Android phone too?</span>
              <button class="btn-primary small" data-action="migrate-guest">Migrate & Sync Now</button>
            </div>`
          : ""
      }

      <div class="card card-hero" style="margin-bottom:18px">
        <div class="profile-banner">
          <div class="row-gap" style="gap:16px">
            <div class="avatar-lg">
              ${s.photoUrl ? `<img src="${esc(s.photoUrl)}" alt="Profile" />` : esc((s.displayName || "G").charAt(0).toUpperCase())}
            </div>
            <div>
              <div style="font-size:21px;font-weight:800">${esc(s.displayName || "Guest Account")}</div>
              <div class="muted">${signedIn ? esc(s.email) : "Offline Guest Mode (Local SQLite Storage)"}</div>
              <div class="row-gap" style="margin-top:8px;flex-wrap:wrap">
                <span class="badge ${signedIn ? "ok" : "info"}">${signedIn ? "Google Authenticated" : "Guest Account"}</span>
                <span class="badge info">UID: ${esc(s.userId)}</span>
                <span class="muted" style="font-size:12px">Created: ${esc(formatDate(s.accountCreatedAt))}</span>
              </div>
            </div>
          </div>
          <div class="row-gap" style="flex-wrap:wrap">
            ${
              signedIn
                ? `<button class="btn-outline" data-action="modal-edit-profile">Edit Profile</button>
                   <button class="btn-danger" data-action="sign-out">Sign Out (Keep Local Data)</button>`
                : `<button class="btn-primary" data-action="google-sign-in" ${ui.authBusy ? "disabled" : ""}>🔐 ${ui.authBusy ? "Waiting for Browser..." : "Sign in with Google"}</button>
                   <button class="btn-outline" data-action="modal-edit-profile">Edit Name</button>`
            }
          </div>
        </div>
      </div>

      <div class="grid-2">
        <div class="card">
          <div class="card-header">
            <h3 class="card-title">Offline-First Cloud Synchronization</h3>
            <span class="badge ${navigator.onLine ? "ok" : "warn"}">${navigator.onLine ? "ONLINE" : "OFFLINE"}</span>
          </div>
          <div class="col-gap">
            <div class="setting-row">
              <div><strong>Last Successful Sync</strong><div class="muted" style="font-size:12px">Synced across Android APK & Windows EXE</div></div>
              <strong>${esc(formatDateTime(s.lastSyncMillis))}</strong>
            </div>
            <div class="setting-row">
              <div><strong>Pending Local Changes</strong><div class="muted" style="font-size:12px">Safely saved in local SQLite queue</div></div>
              <span class="badge ${ws.pendingSyncCount > 0 ? "warn" : "ok"}">${ws.pendingSyncCount} pending</span>
            </div>
            ${
              ui.syncProgress
                ? `<div class="setting-row"><strong>Sync Progress</strong><span class="text-blue">${esc(ui.syncProgress)}</span></div>`
                : ""
            }
            ${
              ui.syncError
                ? `<div class="alert-banner" style="margin:0"><span>⚠️ ${esc(ui.syncError)}</span></div>`
                : ""
            }
            <div class="row-gap" style="margin-top:6px">
              <button class="btn-primary" data-action="sync-now" ${!signedIn || ui.syncBusy ? "disabled" : ""}>🔄 ${ui.syncBusy ? "Syncing..." : "Sync Now"}</button>
              ${ui.syncError ? `<button class="btn-outline" data-action="sync-now">Retry Sync</button>` : ""}
            </div>
          </div>
        </div>

        <div class="card">
          <div class="card-header">
            <h3 class="card-title">Multi-Device Sync (Android + Windows)</h3>
            <span class="badge ${signedIn ? "ok" : "info"}">${signedIn ? "LINKED" : "READY"}</span>
          </div>
          <div class="col-gap">
            <div class="setting-row">
              <span class="muted">Account Sync</span>
              <strong>${signedIn ? esc(s.email) : "Sign in with Google above"}</strong>
            </div>
            <div class="setting-row">
              <span class="muted">Synced Modules</span>
              <span>All 16 financial collections</span>
            </div>
            <div class="setting-row">
              <span class="muted">Offline Safety</span>
              <span>Local SQLite first — never cleared on sign-out</span>
            </div>
            ${
              !signedIn
                ? `<div class="row-gap" style="margin-top:6px">
                    <button class="btn-primary full-width" data-action="google-sign-in" ${ui.authBusy ? "disabled" : ""}>🔐 ${ui.authBusy ? "Waiting for Browser..." : "Sign in with Google"}</button>
                  </div>`
                : ""
            }
          </div>
        </div>
      </div>
    `;
  }

  // --- VIEW 13: SETTINGS ---
  function renderSettings(ctx) {
    const { ws, t } = ctx;
    const st = ws.settings;
    return `
      <div class="grid-2">
        <div class="card">
          <div class="card-header"><h3 class="card-title">Appearance & Localization</h3></div>
          <div class="setting-row">
            <div><strong>${esc(t("darkTheme"))}</strong><div class="muted" style="font-size:12px">Official Wallettoᵐᵗ Emerald palette</div></div>
            <button class="btn-outline small" data-action="toggle-theme">${st.darkTheme ? "Dark Mode ✓" : "Light Mode ☀️"}</button>
          </div>
          <div class="setting-row">
            <div><strong>${esc(t("hideBalances"))}</strong><div class="muted" style="font-size:12px">Mask all monetary figures with ••••</div></div>
            <button class="btn-outline small" data-action="toggle-privacy">${st.hideBalances ? "Hidden 🔒" : "Visible 👁️"}</button>
          </div>
          <div class="setting-row">
            <div><strong>${esc(t("language"))}</strong><div class="muted" style="font-size:12px">Live switch with Arabic RTL layout</div></div>
            <select id="settingLanguage" style="width:185px">
              <option value="en" ${st.languageCode === "en" ? "selected" : ""}>English (LTR)</option>
              <option value="ml" ${st.languageCode === "ml" ? "selected" : ""}>മലയാളം (Malayalam)</option>
              <option value="ar" ${st.languageCode === "ar" ? "selected" : ""}>العربية (Arabic RTL)</option>
            </select>
          </div>
          <div class="setting-row">
            <div><strong>${esc(t("currency"))}</strong><div class="muted" style="font-size:12px">Display currency symbol across all views</div></div>
            <select id="settingCurrency" style="width:185px">
              <option value="INR" ${st.currencyCode === "INR" ? "selected" : ""}>INR (₹)</option>
              <option value="USD" ${st.currencyCode === "USD" ? "selected" : ""}>USD ($)</option>
              <option value="EUR" ${st.currencyCode === "EUR" ? "selected" : ""}>EUR (€)</option>
              <option value="GBP" ${st.currencyCode === "GBP" ? "selected" : ""}>GBP (£)</option>
              <option value="AED" ${st.currencyCode === "AED" ? "selected" : ""}>AED (د.إ)</option>
              <option value="SAR" ${st.currencyCode === "SAR" ? "selected" : ""}>SAR (﷼)</option>
            </select>
          </div>
        </div>

        <div class="card">
          <div class="card-header"><h3 class="card-title">Security, Backups & Shortcuts</h3></div>
          <div class="setting-row">
            <div><strong>${esc(t("appLockPin"))}</strong><div class="muted" style="font-size:12px">${st.pinCode ? "PIN Protection Active" : "No PIN set"}</div></div>
            <div class="row-gap">
              <button class="btn-outline small" data-action="modal-pin">${st.pinCode ? "Change / Remove" : "Set PIN"}</button>
              ${st.pinCode ? `<button class="btn-ghost small" data-action="lock-now">Lock Now</button>` : ""}
            </div>
          </div>
          <div class="setting-row">
            <div><strong>Desktop Payment Reminders</strong><div class="muted" style="font-size:12px">Notify for overdue & upcoming payments</div></div>
            <button class="btn-outline small" data-action="toggle-notifications">${st.notificationsEnabled ? "Enabled 🔔" : "Muted 🔕"}</button>
          </div>
          <div class="setting-row">
            <div><strong>${esc(t("backupRestore"))}</strong><div class="muted" style="font-size:12px">Last backup: ${esc(formatDateTime(st.lastBackupMillis))}</div></div>
            <div class="row-gap">
              <button class="btn-primary small" data-action="export-json">Export JSON</button>
              <button class="btn-outline small" data-action="import-json">Restore JSON</button>
              <input id="jsonRestoreInput" type="file" accept=".json,application/json" class="hidden" />
            </div>
          </div>
          <div class="setting-row">
            <div><strong>Keyboard Shortcuts</strong><div class="muted" style="font-size:12px">Ctrl+N Quick Add • Ctrl+K Search • Ctrl+S Sync • Ctrl+1..0 Views</div></div>
            <span class="badge ok">Active</span>
          </div>
        </div>
      </div>
    `;
  }

  // --- REUSABLE ICON + COLOR PICKER HTML ---
  function pickerHtml(selectedIcon, selectedColor, keys) {
    const iconKeys = keys || Object.keys(ICON_MAP);
    return `
      <div class="form-field full">
        <label>Icon</label>
        <input type="hidden" name="iconKey" value="${esc(selectedIcon)}" />
        <div class="icon-picker">
          ${iconKeys
            .map((k) => `<button type="button" class="icon-opt-btn ${k === selectedIcon ? "active" : ""}" data-pick-icon="${k}">${iconChar(k)}</button>`)
            .join("")}
        </div>
      </div>
      <div class="form-field full">
        <label>Color</label>
        <input type="hidden" name="colorHex" value="${esc(selectedColor)}" />
        <div class="color-swatches">
          ${COLOR_PALETTE.map(
            (c) => `<button type="button" class="swatch-btn ${c.toLowerCase() === (selectedColor || "").toLowerCase() ? "active" : ""}" style="background:${c}" data-pick-color="${c}"></button>`
          ).join("")}
        </div>
      </div>`;
  }

  return {
    esc,
    iconChar,
    todayIso,
    millisToIso,
    formatDate,
    formatDateTime,
    computeAnalytics,
    txTypeLabel,
    pickerHtml,
    renderDashboard,
    renderTransactions,
    renderCashSources,
    renderWallets,
    renderIncome,
    renderExpenses,
    renderSavings,
    renderDebts,
    renderBudgets,
    renderAnalytics,
    renderCalendar,
    renderProfile,
    renderSettings
  };
})();
