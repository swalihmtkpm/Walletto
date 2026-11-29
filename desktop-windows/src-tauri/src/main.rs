#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use rusqlite::{params, Connection};
use serde::Serialize;
use std::path::PathBuf;
use std::sync::Mutex;
use std::time::{SystemTime, UNIX_EPOCH};
use tauri::{Manager, State};
use uuid::Uuid;

struct DbState(Mutex<Connection>);

#[derive(Serialize)]
struct WalletRow {
    id: i64,
    sync_id: String,
    name: String,
    initial_balance_paise: i64,
    sync_status: String,
}

#[derive(Serialize)]
struct CashSourceRow {
    id: i64,
    sync_id: String,
    name: String,
    description: String,
    icon_key: String,
    color_hex: String,
    sync_status: String,
}

#[derive(Serialize)]
struct CashEarningRow {
    id: i64,
    sync_id: String,
    source_id: i64,
    customer_name: String,
    service_description: String,
    total_amount_paise: i64,
    paid_paise: i64,
    status: String,
}

#[derive(Serialize)]
struct TransactionRow {
    id: i64,
    sync_id: String,
    #[serde(rename = "type")]
    tx_type: String,
    amount_paise: i64,
    date_millis: i64,
    related_person: String,
    description: String,
    is_deleted: bool,
}

#[derive(Serialize)]
struct WorkspaceSnapshot {
    wallets: Vec<WalletRow>,
    cash_sources: Vec<CashSourceRow>,
    cash_earnings: Vec<CashEarningRow>,
    transactions: Vec<TransactionRow>,
}

fn now_millis() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

fn init_database(db_path: &PathBuf) -> rusqlite::Result<Connection> {
    if let Some(parent) = db_path.parent() {
        let _ = std::fs::create_dir_all(parent);
    }
    let conn = Connection::open(db_path)?;
    conn.execute_batch(
        "
        PRAGMA journal_mode = WAL;
        PRAGMA foreign_keys = ON;

        CREATE TABLE IF NOT EXISTS wallets (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sync_id TEXT NOT NULL UNIQUE,
            user_id TEXT NOT NULL DEFAULT 'guest',
            name TEXT NOT NULL,
            initial_balance_paise INTEGER NOT NULL DEFAULT 0,
            icon_key TEXT NOT NULL DEFAULT 'wallet',
            color_hex TEXT NOT NULL DEFAULT '#00B04F',
            sync_status TEXT NOT NULL DEFAULT 'LOCAL_ONLY',
            version INTEGER NOT NULL DEFAULT 1,
            is_deleted INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        );

        CREATE TABLE IF NOT EXISTS cash_sources (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sync_id TEXT NOT NULL UNIQUE,
            user_id TEXT NOT NULL DEFAULT 'guest',
            name TEXT NOT NULL,
            icon_key TEXT NOT NULL DEFAULT 'teaching',
            color_hex TEXT NOT NULL DEFAULT '#00B04F',
            description TEXT NOT NULL DEFAULT '',
            sort_order INTEGER NOT NULL DEFAULT 0,
            sync_status TEXT NOT NULL DEFAULT 'LOCAL_ONLY',
            version INTEGER NOT NULL DEFAULT 1,
            is_deleted INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        );

        CREATE TABLE IF NOT EXISTS cash_earnings (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sync_id TEXT NOT NULL UNIQUE,
            user_id TEXT NOT NULL DEFAULT 'guest',
            source_id INTEGER NOT NULL,
            person_name TEXT NOT NULL DEFAULT '',
            customer_name TEXT NOT NULL DEFAULT '',
            service_description TEXT NOT NULL DEFAULT '',
            total_amount_paise INTEGER NOT NULL,
            expected_payment_date_millis INTEGER,
            actual_payment_date_millis INTEGER,
            status TEXT NOT NULL DEFAULT 'PENDING',
            sync_status TEXT NOT NULL DEFAULT 'LOCAL_ONLY',
            version INTEGER NOT NULL DEFAULT 1,
            is_deleted INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        );

        CREATE TABLE IF NOT EXISTS cash_earning_payments (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sync_id TEXT NOT NULL UNIQUE,
            user_id TEXT NOT NULL DEFAULT 'guest',
            cash_earning_id INTEGER NOT NULL,
            wallet_id INTEGER NOT NULL,
            transaction_id INTEGER NOT NULL,
            amount_paise INTEGER NOT NULL,
            payment_date_millis INTEGER NOT NULL,
            payment_method TEXT NOT NULL DEFAULT 'Cash',
            notes TEXT NOT NULL DEFAULT '',
            sync_status TEXT NOT NULL DEFAULT 'LOCAL_ONLY',
            version INTEGER NOT NULL DEFAULT 1,
            is_deleted INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        );

        CREATE TABLE IF NOT EXISTS transactions (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sync_id TEXT NOT NULL UNIQUE,
            user_id TEXT NOT NULL DEFAULT 'guest',
            type TEXT NOT NULL,
            amount_paise INTEGER NOT NULL,
            date_millis INTEGER NOT NULL,
            wallet_id INTEGER NOT NULL,
            cash_source_id INTEGER,
            related_person TEXT NOT NULL DEFAULT '',
            description TEXT NOT NULL DEFAULT '',
            sync_status TEXT NOT NULL DEFAULT 'LOCAL_ONLY',
            version INTEGER NOT NULL DEFAULT 1,
            is_deleted INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        );
        ",
    )?;
    Ok(conn)
}

#[tauri::command]
fn load_workspace_snapshot(user_id: String, state: State<DbState>) -> Result<WorkspaceSnapshot, String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;

    let mut w_stmt = conn
        .prepare("SELECT id, sync_id, name, initial_balance_paise, sync_status FROM wallets WHERE user_id = ?1 AND is_deleted = 0")
        .map_err(|e| e.to_string())?;
    let wallets = w_stmt
        .query_map(params![&user_id], |r| {
            Ok(WalletRow {
                id: r.get(0)?,
                sync_id: r.get(1)?,
                name: r.get(2)?,
                initial_balance_paise: r.get(3)?,
                sync_status: r.get(4)?,
            })
        })
        .map_err(|e| e.to_string())?
        .filter_map(Result::ok)
        .collect();

    let mut cs_stmt = conn
        .prepare("SELECT id, sync_id, name, description, icon_key, color_hex, sync_status FROM cash_sources WHERE user_id = ?1 AND is_deleted = 0 ORDER BY sort_order ASC, id ASC")
        .map_err(|e| e.to_string())?;
    let cash_sources = cs_stmt
        .query_map(params![&user_id], |r| {
            Ok(CashSourceRow {
                id: r.get(0)?,
                sync_id: r.get(1)?,
                name: r.get(2)?,
                description: r.get(3)?,
                icon_key: r.get(4)?,
                color_hex: r.get(5)?,
                sync_status: r.get(6)?,
            })
        })
        .map_err(|e| e.to_string())?
        .filter_map(Result::ok)
        .collect();

    let mut ce_stmt = conn
        .prepare(
            "SELECT e.id, e.sync_id, e.source_id, e.customer_name, e.service_description, e.total_amount_paise,
                    COALESCE((SELECT SUM(p.amount_paise) FROM cash_earning_payments p WHERE p.cash_earning_id = e.id AND p.is_deleted = 0), 0),
                    e.status
             FROM cash_earnings e WHERE e.user_id = ?1 AND e.is_deleted = 0",
        )
        .map_err(|e| e.to_string())?;
    let cash_earnings = ce_stmt
        .query_map(params![&user_id], |r| {
            Ok(CashEarningRow {
                id: r.get(0)?,
                sync_id: r.get(1)?,
                source_id: r.get(2)?,
                customer_name: r.get(3)?,
                service_description: r.get(4)?,
                total_amount_paise: r.get(5)?,
                paid_paise: r.get(6)?,
                status: r.get(7)?,
            })
        })
        .map_err(|e| e.to_string())?
        .filter_map(Result::ok)
        .collect();

    let mut tx_stmt = conn
        .prepare("SELECT id, sync_id, type, amount_paise, date_millis, related_person, description, is_deleted FROM transactions WHERE user_id = ?1 AND is_deleted = 0 ORDER BY date_millis DESC LIMIT 250")
        .map_err(|e| e.to_string())?;
    let transactions = tx_stmt
        .query_map(params![&user_id], |r| {
            Ok(TransactionRow {
                id: r.get(0)?,
                sync_id: r.get(1)?,
                tx_type: r.get(2)?,
                amount_paise: r.get(3)?,
                date_millis: r.get(4)?,
                related_person: r.get(5)?,
                description: r.get(6)?,
                is_deleted: r.get::<_, i64>(7)? != 0,
            })
        })
        .map_err(|e| e.to_string())?
        .filter_map(Result::ok)
        .collect();

    Ok(WorkspaceSnapshot {
        wallets,
        cash_sources,
        cash_earnings,
        transactions,
    })
}

#[tauri::command]
fn create_cash_source(user_id: String, name: String, description: String, state: State<DbState>) -> Result<i64, String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    let now = now_millis();
    let sync_id = Uuid::new_v4().to_string();
    let sync_status = if user_id == "guest" { "LOCAL_ONLY" } else { "PENDING_UPLOAD" };
    conn.execute(
        "INSERT INTO cash_sources (sync_id, user_id, name, description, sync_status, created_at, updated_at) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)",
        params![sync_id, user_id, name, description, sync_status, now, now],
    )
    .map_err(|e| e.to_string())?;
    Ok(conn.last_insert_rowid())
}

fn main() {
    tauri::Builder::default()
        .setup(|app| {
            let app_dir = app.path().app_data_dir().expect("resolve app data dir");
            let db_path = app_dir.join("walletto_mt_desktop.sqlite3");
            let conn = init_database(&db_path).expect("initialize Walletto SQLite DB");
            app.manage(DbState(Mutex::new(conn)));
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            load_workspace_snapshot,
            create_cash_source
        ])
        .run(tauri::generate_context!())
        .expect("error while running Wallettoᵐᵗ Desktop");
}
