use rusqlite::{params, Connection};
use serde::Deserialize;
use serde_json::{json, Value};
use std::collections::HashMap;
use std::path::PathBuf;
use std::time::{SystemTime, UNIX_EPOCH};
use uuid::Uuid;

pub fn now_millis() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

pub fn new_sync_id() -> String {
    Uuid::new_v4().to_string()
}

pub fn sync_status_for(user_id: &str) -> &'static str {
    if user_id == "guest" {
        "LOCAL_ONLY"
    } else {
        "PENDING_UPLOAD"
    }
}

pub fn init_database(db_path: &PathBuf) -> rusqlite::Result<Connection> {
    if let Some(parent) = db_path.parent() {
        let _ = std::fs::create_dir_all(parent);
    }
    let conn = Connection::open(db_path)?;
    conn.execute_batch(
        "
        PRAGMA journal_mode = WAL;
        PRAGMA foreign_keys = OFF;

        CREATE TABLE IF NOT EXISTS auth_sessions (
            id INTEGER PRIMARY KEY CHECK (id = 1),
            user_id TEXT NOT NULL DEFAULT 'guest',
            is_google_signed_in INTEGER NOT NULL DEFAULT 0,
            display_name TEXT NOT NULL DEFAULT 'Guest Account',
            email TEXT NOT NULL DEFAULT '',
            photo_url TEXT NOT NULL DEFAULT '',
            id_token TEXT NOT NULL DEFAULT '',
            refresh_token TEXT NOT NULL DEFAULT '',
            token_updated_at INTEGER NOT NULL DEFAULT 0,
            account_created_at INTEGER NOT NULL DEFAULT 0,
            last_sync_millis INTEGER NOT NULL DEFAULT 0
        );

        CREATE TABLE IF NOT EXISTS app_settings (
            id INTEGER PRIMARY KEY CHECK (id = 1),
            dark_theme INTEGER NOT NULL DEFAULT 1,
            hide_balances INTEGER NOT NULL DEFAULT 0,
            language_code TEXT NOT NULL DEFAULT 'en',
            currency_code TEXT NOT NULL DEFAULT 'INR',
            pin_code TEXT NOT NULL DEFAULT '',
            notifications_enabled INTEGER NOT NULL DEFAULT 1,
            custom_firebase_config_json TEXT NOT NULL DEFAULT '',
            last_backup_millis INTEGER NOT NULL DEFAULT 0
        );

        CREATE TABLE IF NOT EXISTS wallets (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sync_id TEXT NOT NULL UNIQUE,
            user_id TEXT NOT NULL DEFAULT 'guest',
            name TEXT NOT NULL,
            initial_balance_paise INTEGER NOT NULL DEFAULT 0,
            icon_key TEXT NOT NULL DEFAULT 'wallet',
            color_hex TEXT NOT NULL DEFAULT '#00B04F',
            description TEXT NOT NULL DEFAULT '',
            sort_order INTEGER NOT NULL DEFAULT 0,
            is_archived INTEGER NOT NULL DEFAULT 0,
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
            is_archived INTEGER NOT NULL DEFAULT 0,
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
            date_millis INTEGER NOT NULL DEFAULT 0,
            expected_payment_date_millis INTEGER,
            actual_payment_date_millis INTEGER,
            status TEXT NOT NULL DEFAULT 'PENDING',
            destination_wallet_id INTEGER,
            payment_method TEXT NOT NULL DEFAULT 'Cash',
            notes TEXT NOT NULL DEFAULT '',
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
            transaction_id INTEGER NOT NULL DEFAULT 0,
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

        CREATE TABLE IF NOT EXISTS income_folders (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sync_id TEXT NOT NULL UNIQUE,
            user_id TEXT NOT NULL DEFAULT 'guest',
            name TEXT NOT NULL,
            icon_key TEXT NOT NULL DEFAULT 'folder',
            color_hex TEXT NOT NULL DEFAULT '#00B04F',
            description TEXT NOT NULL DEFAULT '',
            sort_order INTEGER NOT NULL DEFAULT 0,
            is_archived INTEGER NOT NULL DEFAULT 0,
            sync_status TEXT NOT NULL DEFAULT 'LOCAL_ONLY',
            version INTEGER NOT NULL DEFAULT 1,
            is_deleted INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        );

        CREATE TABLE IF NOT EXISTS earnings (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sync_id TEXT NOT NULL UNIQUE,
            user_id TEXT NOT NULL DEFAULT 'guest',
            folder_id INTEGER NOT NULL,
            customer_name TEXT NOT NULL DEFAULT '',
            service_description TEXT NOT NULL DEFAULT '',
            total_amount_paise INTEGER NOT NULL,
            date_millis INTEGER NOT NULL,
            expected_payment_date_millis INTEGER,
            status TEXT NOT NULL DEFAULT 'PENDING',
            payment_method TEXT NOT NULL DEFAULT 'Cash',
            notes TEXT NOT NULL DEFAULT '',
            sync_status TEXT NOT NULL DEFAULT 'LOCAL_ONLY',
            version INTEGER NOT NULL DEFAULT 1,
            is_deleted INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        );

        CREATE TABLE IF NOT EXISTS earning_payments (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sync_id TEXT NOT NULL UNIQUE,
            user_id TEXT NOT NULL DEFAULT 'guest',
            earning_id INTEGER NOT NULL,
            wallet_id INTEGER NOT NULL,
            transaction_id INTEGER NOT NULL DEFAULT 0,
            amount_paise INTEGER NOT NULL,
            date_millis INTEGER NOT NULL,
            payment_method TEXT NOT NULL DEFAULT 'Cash',
            notes TEXT NOT NULL DEFAULT '',
            sync_status TEXT NOT NULL DEFAULT 'LOCAL_ONLY',
            version INTEGER NOT NULL DEFAULT 1,
            is_deleted INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        );

        CREATE TABLE IF NOT EXISTS expense_categories (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sync_id TEXT NOT NULL UNIQUE,
            user_id TEXT NOT NULL DEFAULT 'guest',
            name TEXT NOT NULL,
            icon_key TEXT NOT NULL DEFAULT 'shopping',
            color_hex TEXT NOT NULL DEFAULT '#EF5350',
            description TEXT NOT NULL DEFAULT '',
            sort_order INTEGER NOT NULL DEFAULT 0,
            is_archived INTEGER NOT NULL DEFAULT 0,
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
            target_wallet_id INTEGER,
            category_id INTEGER,
            folder_id INTEGER,
            cash_source_id INTEGER,
            reference_id INTEGER,
            related_person TEXT NOT NULL DEFAULT '',
            description TEXT NOT NULL DEFAULT '',
            notes TEXT NOT NULL DEFAULT '',
            payment_method TEXT NOT NULL DEFAULT 'Cash',
            sync_status TEXT NOT NULL DEFAULT 'LOCAL_ONLY',
            version INTEGER NOT NULL DEFAULT 1,
            is_deleted INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        );

        CREATE TABLE IF NOT EXISTS lendings (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sync_id TEXT NOT NULL UNIQUE,
            user_id TEXT NOT NULL DEFAULT 'guest',
            person_name TEXT NOT NULL,
            amount_paise INTEGER NOT NULL,
            wallet_id INTEGER NOT NULL,
            transaction_id INTEGER NOT NULL DEFAULT 0,
            lending_date_millis INTEGER NOT NULL,
            expected_return_date_millis INTEGER,
            description TEXT NOT NULL DEFAULT '',
            notes TEXT NOT NULL DEFAULT '',
            sync_status TEXT NOT NULL DEFAULT 'LOCAL_ONLY',
            version INTEGER NOT NULL DEFAULT 1,
            is_deleted INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        );

        CREATE TABLE IF NOT EXISTS lending_repayments (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sync_id TEXT NOT NULL UNIQUE,
            user_id TEXT NOT NULL DEFAULT 'guest',
            lending_id INTEGER NOT NULL,
            wallet_id INTEGER NOT NULL,
            transaction_id INTEGER NOT NULL DEFAULT 0,
            amount_paise INTEGER NOT NULL,
            date_millis INTEGER NOT NULL,
            notes TEXT NOT NULL DEFAULT '',
            sync_status TEXT NOT NULL DEFAULT 'LOCAL_ONLY',
            version INTEGER NOT NULL DEFAULT 1,
            is_deleted INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        );

        CREATE TABLE IF NOT EXISTS borrowings (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sync_id TEXT NOT NULL UNIQUE,
            user_id TEXT NOT NULL DEFAULT 'guest',
            lender_name TEXT NOT NULL,
            amount_paise INTEGER NOT NULL,
            wallet_id INTEGER NOT NULL,
            transaction_id INTEGER NOT NULL DEFAULT 0,
            borrowing_date_millis INTEGER NOT NULL,
            expected_repayment_date_millis INTEGER,
            description TEXT NOT NULL DEFAULT '',
            notes TEXT NOT NULL DEFAULT '',
            sync_status TEXT NOT NULL DEFAULT 'LOCAL_ONLY',
            version INTEGER NOT NULL DEFAULT 1,
            is_deleted INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        );

        CREATE TABLE IF NOT EXISTS borrowing_repayments (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sync_id TEXT NOT NULL UNIQUE,
            user_id TEXT NOT NULL DEFAULT 'guest',
            borrowing_id INTEGER NOT NULL,
            wallet_id INTEGER NOT NULL,
            transaction_id INTEGER NOT NULL DEFAULT 0,
            amount_paise INTEGER NOT NULL,
            date_millis INTEGER NOT NULL,
            notes TEXT NOT NULL DEFAULT '',
            sync_status TEXT NOT NULL DEFAULT 'LOCAL_ONLY',
            version INTEGER NOT NULL DEFAULT 1,
            is_deleted INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        );

        CREATE TABLE IF NOT EXISTS savings_goals (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sync_id TEXT NOT NULL UNIQUE,
            user_id TEXT NOT NULL DEFAULT 'guest',
            name TEXT NOT NULL,
            target_amount_paise INTEGER NOT NULL,
            initial_amount_paise INTEGER NOT NULL DEFAULT 0,
            start_date_millis INTEGER NOT NULL,
            target_date_millis INTEGER,
            icon_key TEXT NOT NULL DEFAULT 'savings',
            color_hex TEXT NOT NULL DEFAULT '#00B04F',
            description TEXT NOT NULL DEFAULT '',
            sort_order INTEGER NOT NULL DEFAULT 0,
            is_archived INTEGER NOT NULL DEFAULT 0,
            sync_status TEXT NOT NULL DEFAULT 'LOCAL_ONLY',
            version INTEGER NOT NULL DEFAULT 1,
            is_deleted INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        );

        CREATE TABLE IF NOT EXISTS savings_transactions (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sync_id TEXT NOT NULL UNIQUE,
            user_id TEXT NOT NULL DEFAULT 'guest',
            goal_id INTEGER NOT NULL,
            wallet_id INTEGER NOT NULL,
            transaction_id INTEGER NOT NULL DEFAULT 0,
            type TEXT NOT NULL DEFAULT 'CONTRIBUTION',
            amount_paise INTEGER NOT NULL,
            date_millis INTEGER NOT NULL,
            description TEXT NOT NULL DEFAULT '',
            sync_status TEXT NOT NULL DEFAULT 'LOCAL_ONLY',
            version INTEGER NOT NULL DEFAULT 1,
            is_deleted INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        );

        CREATE TABLE IF NOT EXISTS budgets (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sync_id TEXT NOT NULL UNIQUE,
            user_id TEXT NOT NULL DEFAULT 'guest',
            name TEXT NOT NULL,
            category_id INTEGER,
            amount_paise INTEGER NOT NULL,
            period_type TEXT NOT NULL DEFAULT 'MONTHLY',
            start_date_millis INTEGER NOT NULL,
            end_date_millis INTEGER NOT NULL,
            alert_thresholds_csv TEXT NOT NULL DEFAULT '50,75,90,100',
            sync_status TEXT NOT NULL DEFAULT 'LOCAL_ONLY',
            version INTEGER NOT NULL DEFAULT 1,
            is_deleted INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        );
        ",
    )?;

    // Safely upgrade older v2.0 desktop databases if columns were missing
    let migrations = [
        "ALTER TABLE wallets ADD COLUMN description TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE wallets ADD COLUMN sort_order INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE wallets ADD COLUMN is_archived INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE cash_sources ADD COLUMN is_archived INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE cash_earnings ADD COLUMN date_millis INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE cash_earnings ADD COLUMN destination_wallet_id INTEGER",
        "ALTER TABLE cash_earnings ADD COLUMN payment_method TEXT NOT NULL DEFAULT 'Cash'",
        "ALTER TABLE cash_earnings ADD COLUMN notes TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE transactions ADD COLUMN target_wallet_id INTEGER",
        "ALTER TABLE transactions ADD COLUMN category_id INTEGER",
        "ALTER TABLE transactions ADD COLUMN folder_id INTEGER",
        "ALTER TABLE transactions ADD COLUMN reference_id INTEGER",
        "ALTER TABLE transactions ADD COLUMN notes TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE transactions ADD COLUMN payment_method TEXT NOT NULL DEFAULT 'Cash'",
    ];
    for sql in migrations {
        let _ = conn.execute(sql, []);
    }

    let now = now_millis();
    conn.execute(
        "INSERT OR IGNORE INTO auth_sessions (id, user_id, is_google_signed_in, display_name, account_created_at) VALUES (1, 'guest', 0, 'Guest Account', ?1)",
        params![now],
    )?;
    conn.execute(
        "INSERT OR IGNORE INTO app_settings (id) VALUES (1)",
        [],
    )?;

    ensure_default_seed(&conn, "guest")?;
    Ok(conn)
}

pub fn ensure_default_seed(conn: &Connection, user_id: &str) -> rusqlite::Result<()> {
    let now = now_millis();
    let status = sync_status_for(user_id);

    let wallet_count: i64 = conn.query_row(
        "SELECT COUNT(*) FROM wallets WHERE user_id = ?1",
        params![user_id],
        |r| r.get(0),
    )?;
    if wallet_count == 0 {
        conn.execute(
            "INSERT INTO wallets (sync_id, user_id, name, initial_balance_paise, icon_key, color_hex, description, sort_order, sync_status, created_at, updated_at) VALUES (?1, ?2, 'Cash', 0, 'cash', '#00B04F', 'Physical cash on hand', 0, ?3, ?4, ?4)",
            params![new_sync_id(), user_id, status, now],
        )?;
        conn.execute(
            "INSERT INTO wallets (sync_id, user_id, name, initial_balance_paise, icon_key, color_hex, description, sort_order, sync_status, created_at, updated_at) VALUES (?1, ?2, 'Bank Account', 0, 'bank', '#29B6F6', 'Primary bank & UPI account', 1, ?3, ?4, ?4)",
            params![new_sync_id(), user_id, status, now],
        )?;
    }

    let folder_count: i64 = conn.query_row(
        "SELECT COUNT(*) FROM income_folders WHERE user_id = ?1",
        params![user_id],
        |r| r.get(0),
    )?;
    if folder_count == 0 {
        let defaults = [
            ("Salary / Job", "work", "#00B04F", "Regular monthly pay"),
            ("Freelancing", "freelance", "#26C6DA", "Client projects & gigs"),
            ("Business", "business", "#FFB300", "Business revenue"),
            ("Other Income", "folder", "#AB47BC", "Miscellaneous earnings"),
        ];
        for (i, (name, icon, color, desc)) in defaults.iter().enumerate() {
            conn.execute(
                "INSERT INTO income_folders (sync_id, user_id, name, icon_key, color_hex, description, sort_order, sync_status, created_at, updated_at) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?9)",
                params![new_sync_id(), user_id, name, icon, color, desc, i as i64, status, now],
            )?;
        }
    }

    let cat_count: i64 = conn.query_row(
        "SELECT COUNT(*) FROM expense_categories WHERE user_id = ?1",
        params![user_id],
        |r| r.get(0),
    )?;
    if cat_count == 0 {
        let defaults = [
            ("Food & Dining", "food", "#FF7043"),
            ("Groceries", "shopping", "#66BB6A"),
            ("Transport", "transport", "#29B6F6"),
            ("Bills & Utilities", "bills", "#FFA726"),
            ("Rent & Housing", "home", "#AB47BC"),
            ("Health", "health", "#EF5350"),
            ("Education", "education", "#5C6BC0"),
            ("Shopping", "bag", "#EC407A"),
            ("Entertainment", "movie", "#26C6DA"),
            ("Other", "other", "#78909C"),
        ];
        for (i, (name, icon, color)) in defaults.iter().enumerate() {
            conn.execute(
                "INSERT INTO expense_categories (sync_id, user_id, name, icon_key, color_hex, description, sort_order, sync_status, created_at, updated_at) VALUES (?1, ?2, ?3, ?4, ?5, '', ?6, ?7, ?8, ?8)",
                params![new_sync_id(), user_id, name, icon, color, i as i64, status, now],
            )?;
        }
    }
    Ok(())
}

fn query_json_rows(conn: &Connection, sql: &str, user_id: &str) -> Result<Vec<Value>, String> {
    let mut stmt = conn.prepare(sql).map_err(|e| e.to_string())?;
    let col_names: Vec<String> = stmt.column_names().iter().map(|s| s.to_string()).collect();
    let rows = stmt
        .query_map(params![user_id], |row| {
            let mut map = serde_json::Map::new();
            for (i, name) in col_names.iter().enumerate() {
                let val = match row.get_ref(i)? {
                    rusqlite::types::ValueRef::Null => Value::Null,
                    rusqlite::types::ValueRef::Integer(n) => json!(n),
                    rusqlite::types::ValueRef::Real(f) => json!(f),
                    rusqlite::types::ValueRef::Text(t) => json!(String::from_utf8_lossy(t).to_string()),
                    rusqlite::types::ValueRef::Blob(_) => Value::Null,
                };
                map.insert(name.clone(), val);
            }
            Ok(Value::Object(map))
        })
        .map_err(|e| e.to_string())?;
    let mut out = Vec::new();
    for r in rows {
        if let Ok(v) = r {
            out.push(v);
        }
    }
    Ok(out)
}

pub fn load_full_workspace_json(conn: &Connection, requested_user_id: Option<String>) -> Result<Value, String> {
    let session: Value = conn
        .query_row(
            "SELECT user_id, is_google_signed_in, display_name, email, photo_url, id_token, refresh_token, token_updated_at, account_created_at, last_sync_millis FROM auth_sessions WHERE id = 1",
            [],
            |r| {
                Ok(json!({
                    "userId": r.get::<_, String>(0)?,
                    "isGoogleSignedIn": r.get::<_, i64>(1)? != 0,
                    "displayName": r.get::<_, String>(2)?,
                    "email": r.get::<_, String>(3)?,
                    "photoUrl": r.get::<_, String>(4)?,
                    "idToken": r.get::<_, String>(5)?,
                    "refreshToken": r.get::<_, String>(6)?,
                    "tokenUpdatedAt": r.get::<_, i64>(7)?,
                    "accountCreatedAt": r.get::<_, i64>(8)?,
                    "lastSyncMillis": r.get::<_, i64>(9)?
                }))
            },
        )
        .map_err(|e| e.to_string())?;

    let active_uid = requested_user_id
        .filter(|s| !s.trim().is_empty())
        .unwrap_or_else(|| session["userId"].as_str().unwrap_or("guest").to_string());

    ensure_default_seed(conn, &active_uid).map_err(|e| e.to_string())?;

    let settings: Value = conn
        .query_row(
            "SELECT dark_theme, hide_balances, language_code, currency_code, pin_code, notifications_enabled, custom_firebase_config_json, last_backup_millis FROM app_settings WHERE id = 1",
            [],
            |r| {
                Ok(json!({
                    "darkTheme": r.get::<_, i64>(0)? != 0,
                    "hideBalances": r.get::<_, i64>(1)? != 0,
                    "languageCode": r.get::<_, String>(2)?,
                    "currencyCode": r.get::<_, String>(3)?,
                    "pinCode": r.get::<_, String>(4)?,
                    "notificationsEnabled": r.get::<_, i64>(5)? != 0,
                    "customFirebaseConfigJson": r.get::<_, String>(6)?,
                    "lastBackupMillis": r.get::<_, i64>(7)?
                }))
            },
        )
        .map_err(|e| e.to_string())?;

    let pending_sync_count = count_unsynced_for_user(conn, &active_uid)?;
    let guest_records_count: i64 = conn
        .query_row(
            "SELECT (SELECT COUNT(*) FROM transactions WHERE user_id='guest' AND is_deleted=0) + (SELECT COUNT(*) FROM cash_sources WHERE user_id='guest' AND is_deleted=0) + (SELECT COUNT(*) FROM cash_earnings WHERE user_id='guest' AND is_deleted=0) + (SELECT COUNT(*) FROM savings_goals WHERE user_id='guest' AND is_deleted=0) + (SELECT COUNT(*) FROM lendings WHERE user_id='guest' AND is_deleted=0) + (SELECT COUNT(*) FROM borrowings WHERE user_id='guest' AND is_deleted=0)",
            [],
            |r| r.get(0),
        )
        .unwrap_or(0);

    Ok(json!({
        "activeUserId": active_uid,
        "session": session,
        "settings": settings,
        "pendingSyncCount": pending_sync_count,
        "guestRecordsCount": guest_records_count,
        "wallets": query_json_rows(conn, "SELECT * FROM wallets WHERE user_id = ?1 AND is_deleted = 0 ORDER BY sort_order ASC, id ASC", &active_uid)?,
        "cashSources": query_json_rows(conn, "SELECT * FROM cash_sources WHERE user_id = ?1 AND is_deleted = 0 ORDER BY sort_order ASC, id ASC", &active_uid)?,
        "cashEarnings": query_json_rows(conn, "SELECT * FROM cash_earnings WHERE user_id = ?1 AND is_deleted = 0 ORDER BY date_millis DESC, id DESC", &active_uid)?,
        "cashEarningPayments": query_json_rows(conn, "SELECT * FROM cash_earning_payments WHERE user_id = ?1 AND is_deleted = 0 ORDER BY payment_date_millis DESC, id DESC", &active_uid)?,
        "incomeFolders": query_json_rows(conn, "SELECT * FROM income_folders WHERE user_id = ?1 AND is_deleted = 0 ORDER BY sort_order ASC, id ASC", &active_uid)?,
        "earnings": query_json_rows(conn, "SELECT * FROM earnings WHERE user_id = ?1 AND is_deleted = 0 ORDER BY date_millis DESC, id DESC", &active_uid)?,
        "earningPayments": query_json_rows(conn, "SELECT * FROM earning_payments WHERE user_id = ?1 AND is_deleted = 0 ORDER BY date_millis DESC, id DESC", &active_uid)?,
        "expenseCategories": query_json_rows(conn, "SELECT * FROM expense_categories WHERE user_id = ?1 AND is_deleted = 0 ORDER BY sort_order ASC, id ASC", &active_uid)?,
        "transactions": query_json_rows(conn, "SELECT * FROM transactions WHERE user_id = ?1 AND is_deleted = 0 ORDER BY date_millis DESC, id DESC", &active_uid)?,
        "lendings": query_json_rows(conn, "SELECT * FROM lendings WHERE user_id = ?1 AND is_deleted = 0 ORDER BY lending_date_millis DESC, id DESC", &active_uid)?,
        "lendingRepayments": query_json_rows(conn, "SELECT * FROM lending_repayments WHERE user_id = ?1 AND is_deleted = 0 ORDER BY date_millis DESC, id DESC", &active_uid)?,
        "borrowings": query_json_rows(conn, "SELECT * FROM borrowings WHERE user_id = ?1 AND is_deleted = 0 ORDER BY borrowing_date_millis DESC, id DESC", &active_uid)?,
        "borrowingRepayments": query_json_rows(conn, "SELECT * FROM borrowing_repayments WHERE user_id = ?1 AND is_deleted = 0 ORDER BY date_millis DESC, id DESC", &active_uid)?,
        "savingsGoals": query_json_rows(conn, "SELECT * FROM savings_goals WHERE user_id = ?1 AND is_deleted = 0 ORDER BY sort_order ASC, id ASC", &active_uid)?,
        "savingsTransactions": query_json_rows(conn, "SELECT * FROM savings_transactions WHERE user_id = ?1 AND is_deleted = 0 ORDER BY date_millis DESC, id DESC", &active_uid)?,
        "budgets": query_json_rows(conn, "SELECT * FROM budgets WHERE user_id = ?1 AND is_deleted = 0 ORDER BY created_at DESC", &active_uid)?
    }))
}

pub const ALL_SYNC_TABLES: [&str; 16] = [
    "wallets",
    "cash_sources",
    "cash_earnings",
    "cash_earning_payments",
    "income_folders",
    "earnings",
    "earning_payments",
    "expense_categories",
    "transactions",
    "lendings",
    "lending_repayments",
    "borrowings",
    "borrowing_repayments",
    "savings_goals",
    "savings_transactions",
    "budgets",
];

pub fn count_unsynced_for_user(conn: &Connection, user_id: &str) -> Result<i64, String> {
    if user_id == "guest" {
        return Ok(0);
    }
    let mut total = 0i64;
    for tbl in ALL_SYNC_TABLES {
        let sql = format!("SELECT COUNT(*) FROM {tbl} WHERE user_id = ?1 AND sync_status != 'SYNCED'");
        let c: i64 = conn.query_row(&sql, params![user_id], |r| r.get(0)).unwrap_or(0);
        total += c;
    }
    Ok(total)
}

pub fn get_unsynced_records_json(conn: &Connection, user_id: &str) -> Result<Value, String> {
    let mut map = serde_json::Map::new();
    for tbl in ALL_SYNC_TABLES {
        let sql = format!("SELECT * FROM {tbl} WHERE user_id = ?1 AND sync_status != 'SYNCED'");
        map.insert(tbl.to_string(), Value::Array(query_json_rows(conn, &sql, user_id)?));
    }
    Ok(Value::Object(map))
}

pub fn mark_synced(conn: &Connection, collection: &str, sync_ids: &[String]) -> Result<(), String> {
    if !ALL_SYNC_TABLES.contains(&collection) {
        return Err(format!("Unknown collection: {collection}"));
    }
    let sql = format!("UPDATE {collection} SET sync_status = 'SYNCED' WHERE sync_id = ?1");
    for sid in sync_ids {
        conn.execute(&sql, params![sid]).map_err(|e| e.to_string())?;
    }
    Ok(())
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RemoteSyncBundle {
    #[serde(default)] pub wallets: Vec<Value>,
    #[serde(default)] pub cash_sources: Vec<Value>,
    #[serde(default)] pub income_folders: Vec<Value>,
    #[serde(default)] pub expense_categories: Vec<Value>,
    #[serde(default)] pub savings_goals: Vec<Value>,
    #[serde(default)] pub transactions: Vec<Value>,
    #[serde(default)] pub cash_earnings: Vec<Value>,
    #[serde(default)] pub cash_earning_payments: Vec<Value>,
    #[serde(default)] pub earnings: Vec<Value>,
    #[serde(default)] pub earning_payments: Vec<Value>,
    #[serde(default)] pub lendings: Vec<Value>,
    #[serde(default)] pub lending_repayments: Vec<Value>,
    #[serde(default)] pub borrowings: Vec<Value>,
    #[serde(default)] pub borrowing_repayments: Vec<Value>,
    #[serde(default)] pub savings_transactions: Vec<Value>,
    #[serde(default)] pub budgets: Vec<Value>,
}

fn should_apply_remote(conn: &Connection, table: &str, user_id: &str, sync_id: &str, remote_ver: i64, remote_upd: i64) -> (bool, Option<i64>) {
    let sql = format!("SELECT id, version, updated_at, sync_status FROM {table} WHERE user_id = ?1 AND sync_id = ?2 LIMIT 1");
    let existing: Option<(i64, i64, i64, String)> = conn
        .query_row(&sql, params![user_id, sync_id], |r| {
            Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?))
        })
        .ok();
    match existing {
        None => (true, None),
        Some((id, l_ver, l_upd, l_status)) => {
            // Never overwrite unsynced newer local edits
            if l_status != "SYNCED" && l_upd >= remote_upd {
                return (false, Some(id));
            }
            if remote_ver > l_ver || (remote_ver == l_ver && remote_upd > l_upd) {
                (true, Some(id))
            } else {
                (false, Some(id))
            }
        }
    }
}

fn str_field<'a>(v: &'a Value, k: &str, fallback: &'a str) -> String {
    v.get(k).and_then(|x| x.as_str()).unwrap_or(fallback).to_string()
}

fn i64_field(v: &Value, k: &str, fallback: i64) -> i64 {
    v.get(k)
        .and_then(|x| x.as_i64().or_else(|| x.as_str().and_then(|s| s.parse::<i64>().ok())))
        .unwrap_or(fallback)
}

fn opt_i64_field(v: &Value, k: &str) -> Option<i64> {
    v.get(k)
        .and_then(|x| x.as_i64().or_else(|| x.as_str().and_then(|s| s.parse::<i64>().ok())))
}

fn bool_i64(v: &Value, k: &str) -> i64 {
    if v.get(k).and_then(|x| x.as_bool()).unwrap_or(false) { 1 } else { 0 }
}

pub fn apply_remote_sync_bundle(conn: &mut Connection, user_id: &str, bundle: RemoteSyncBundle) -> Result<i64, String> {
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    let mut applied = 0i64;

    let mut wallet_map: HashMap<i64, i64> = HashMap::new();
    let mut source_map: HashMap<i64, i64> = HashMap::new();
    let mut folder_map: HashMap<i64, i64> = HashMap::new();
    let mut cat_map: HashMap<i64, i64> = HashMap::new();
    let mut goal_map: HashMap<i64, i64> = HashMap::new();
    let mut tx_map: HashMap<i64, i64> = HashMap::new();
    let mut ce_map: HashMap<i64, i64> = HashMap::new();
    let mut e_map: HashMap<i64, i64> = HashMap::new();
    let mut lend_map: HashMap<i64, i64> = HashMap::new();
    let mut borrow_map: HashMap<i64, i64> = HashMap::new();

    // 1. Wallets
    for doc in &bundle.wallets {
        let sync_id = str_field(doc, "syncId", "");
        if sync_id.is_empty() { continue; }
        let r_local = opt_i64_field(doc, "localId");
        let r_ver = i64_field(doc, "version", 1);
        let r_upd = i64_field(doc, "clientUpdatedAtMillis", now_millis());
        let (apply, existing_id) = should_apply_remote(&tx, "wallets", user_id, &sync_id, r_ver, r_upd);
        let local_id = if apply {
            applied += 1;
            if let Some(eid) = existing_id {
                tx.execute(
                    "UPDATE wallets SET name=?1, initial_balance_paise=?2, icon_key=?3, color_hex=?4, description=?5, sort_order=?6, is_archived=?7, is_deleted=?8, version=?9, updated_at=?10, sync_status='SYNCED' WHERE id=?11",
                    params![str_field(doc,"name","Wallet"), i64_field(doc,"initialBalancePaise",0), str_field(doc,"iconKey","wallet"), str_field(doc,"colorHex","#00B04F"), str_field(doc,"description",""), i64_field(doc,"sortOrder",0), bool_i64(doc,"archived"), bool_i64(doc,"deleted"), r_ver, r_upd, eid],
                ).map_err(|e| e.to_string())?;
                Some(eid)
            } else {
                tx.execute(
                    "INSERT INTO wallets (sync_id, user_id, name, initial_balance_paise, icon_key, color_hex, description, sort_order, is_archived, is_deleted, version, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,'SYNCED',?12,?12)",
                    params![sync_id, user_id, str_field(doc,"name","Wallet"), i64_field(doc,"initialBalancePaise",0), str_field(doc,"iconKey","wallet"), str_field(doc,"colorHex","#00B04F"), str_field(doc,"description",""), i64_field(doc,"sortOrder",0), bool_i64(doc,"archived"), bool_i64(doc,"deleted"), r_ver, r_upd],
                ).map_err(|e| e.to_string())?;
                Some(tx.last_insert_rowid())
            }
        } else { existing_id };
        if let (Some(rl), Some(lid)) = (r_local, local_id) { wallet_map.insert(rl, lid); }
    }

    // 2. Cash Sources
    for doc in &bundle.cash_sources {
        let sync_id = str_field(doc, "syncId", "");
        if sync_id.is_empty() { continue; }
        let r_local = opt_i64_field(doc, "localId");
        let r_ver = i64_field(doc, "version", 1);
        let r_upd = i64_field(doc, "clientUpdatedAtMillis", now_millis());
        let (apply, existing_id) = should_apply_remote(&tx, "cash_sources", user_id, &sync_id, r_ver, r_upd);
        let local_id = if apply {
            applied += 1;
            if let Some(eid) = existing_id {
                tx.execute(
                    "UPDATE cash_sources SET name=?1, icon_key=?2, color_hex=?3, description=?4, sort_order=?5, is_archived=?6, is_deleted=?7, version=?8, updated_at=?9, sync_status='SYNCED' WHERE id=?10",
                    params![str_field(doc,"name","Source"), str_field(doc,"iconKey","teaching"), str_field(doc,"colorHex","#00B04F"), str_field(doc,"description",""), i64_field(doc,"sortOrder",0), bool_i64(doc,"archived"), bool_i64(doc,"deleted"), r_ver, r_upd, eid],
                ).map_err(|e| e.to_string())?;
                Some(eid)
            } else {
                tx.execute(
                    "INSERT INTO cash_sources (sync_id, user_id, name, icon_key, color_hex, description, sort_order, is_archived, is_deleted, version, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,'SYNCED',?11,?11)",
                    params![sync_id, user_id, str_field(doc,"name","Source"), str_field(doc,"iconKey","teaching"), str_field(doc,"colorHex","#00B04F"), str_field(doc,"description",""), i64_field(doc,"sortOrder",0), bool_i64(doc,"archived"), bool_i64(doc,"deleted"), r_ver, r_upd],
                ).map_err(|e| e.to_string())?;
                Some(tx.last_insert_rowid())
            }
        } else { existing_id };
        if let (Some(rl), Some(lid)) = (r_local, local_id) { source_map.insert(rl, lid); }
    }

    // 3. Income Folders
    for doc in &bundle.income_folders {
        let sync_id = str_field(doc, "syncId", "");
        if sync_id.is_empty() { continue; }
        let r_local = opt_i64_field(doc, "localId");
        let r_ver = i64_field(doc, "version", 1);
        let r_upd = i64_field(doc, "clientUpdatedAtMillis", now_millis());
        let (apply, existing_id) = should_apply_remote(&tx, "income_folders", user_id, &sync_id, r_ver, r_upd);
        let local_id = if apply {
            applied += 1;
            if let Some(eid) = existing_id {
                tx.execute(
                    "UPDATE income_folders SET name=?1, icon_key=?2, color_hex=?3, description=?4, sort_order=?5, is_archived=?6, is_deleted=?7, version=?8, updated_at=?9, sync_status='SYNCED' WHERE id=?10",
                    params![str_field(doc,"name","Folder"), str_field(doc,"iconKey","folder"), str_field(doc,"colorHex","#00B04F"), str_field(doc,"description",""), i64_field(doc,"sortOrder",0), bool_i64(doc,"archived"), bool_i64(doc,"deleted"), r_ver, r_upd, eid],
                ).map_err(|e| e.to_string())?;
                Some(eid)
            } else {
                tx.execute(
                    "INSERT INTO income_folders (sync_id, user_id, name, icon_key, color_hex, description, sort_order, is_archived, is_deleted, version, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,'SYNCED',?11,?11)",
                    params![sync_id, user_id, str_field(doc,"name","Folder"), str_field(doc,"iconKey","folder"), str_field(doc,"colorHex","#00B04F"), str_field(doc,"description",""), i64_field(doc,"sortOrder",0), bool_i64(doc,"archived"), bool_i64(doc,"deleted"), r_ver, r_upd],
                ).map_err(|e| e.to_string())?;
                Some(tx.last_insert_rowid())
            }
        } else { existing_id };
        if let (Some(rl), Some(lid)) = (r_local, local_id) { folder_map.insert(rl, lid); }
    }

    // 4. Expense Categories
    for doc in &bundle.expense_categories {
        let sync_id = str_field(doc, "syncId", "");
        if sync_id.is_empty() { continue; }
        let r_local = opt_i64_field(doc, "localId");
        let r_ver = i64_field(doc, "version", 1);
        let r_upd = i64_field(doc, "clientUpdatedAtMillis", now_millis());
        let (apply, existing_id) = should_apply_remote(&tx, "expense_categories", user_id, &sync_id, r_ver, r_upd);
        let local_id = if apply {
            applied += 1;
            if let Some(eid) = existing_id {
                tx.execute(
                    "UPDATE expense_categories SET name=?1, icon_key=?2, color_hex=?3, description=?4, sort_order=?5, is_archived=?6, is_deleted=?7, version=?8, updated_at=?9, sync_status='SYNCED' WHERE id=?10",
                    params![str_field(doc,"name","Category"), str_field(doc,"iconKey","shopping"), str_field(doc,"colorHex","#EF5350"), str_field(doc,"description",""), i64_field(doc,"sortOrder",0), bool_i64(doc,"archived"), bool_i64(doc,"deleted"), r_ver, r_upd, eid],
                ).map_err(|e| e.to_string())?;
                Some(eid)
            } else {
                tx.execute(
                    "INSERT INTO expense_categories (sync_id, user_id, name, icon_key, color_hex, description, sort_order, is_archived, is_deleted, version, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,'SYNCED',?11,?11)",
                    params![sync_id, user_id, str_field(doc,"name","Category"), str_field(doc,"iconKey","shopping"), str_field(doc,"colorHex","#EF5350"), str_field(doc,"description",""), i64_field(doc,"sortOrder",0), bool_i64(doc,"archived"), bool_i64(doc,"deleted"), r_ver, r_upd],
                ).map_err(|e| e.to_string())?;
                Some(tx.last_insert_rowid())
            }
        } else { existing_id };
        if let (Some(rl), Some(lid)) = (r_local, local_id) { cat_map.insert(rl, lid); }
    }

    // 5. Savings Goals
    for doc in &bundle.savings_goals {
        let sync_id = str_field(doc, "syncId", "");
        if sync_id.is_empty() { continue; }
        let r_local = opt_i64_field(doc, "localId");
        let r_ver = i64_field(doc, "version", 1);
        let r_upd = i64_field(doc, "clientUpdatedAtMillis", now_millis());
        let (apply, existing_id) = should_apply_remote(&tx, "savings_goals", user_id, &sync_id, r_ver, r_upd);
        let local_id = if apply {
            applied += 1;
            if let Some(eid) = existing_id {
                tx.execute(
                    "UPDATE savings_goals SET name=?1, target_amount_paise=?2, initial_amount_paise=?3, start_date_millis=?4, target_date_millis=?5, icon_key=?6, color_hex=?7, description=?8, sort_order=?9, is_archived=?10, is_deleted=?11, version=?12, updated_at=?13, sync_status='SYNCED' WHERE id=?14",
                    params![str_field(doc,"name","Savings"), i64_field(doc,"targetAmountPaise",100), i64_field(doc,"initialAmountPaise",0), i64_field(doc,"startDateMillis",r_upd), opt_i64_field(doc,"targetDateMillis"), str_field(doc,"iconKey","savings"), str_field(doc,"colorHex","#00B04F"), str_field(doc,"description",""), i64_field(doc,"sortOrder",0), bool_i64(doc,"archived"), bool_i64(doc,"deleted"), r_ver, r_upd, eid],
                ).map_err(|e| e.to_string())?;
                Some(eid)
            } else {
                tx.execute(
                    "INSERT INTO savings_goals (sync_id, user_id, name, target_amount_paise, initial_amount_paise, start_date_millis, target_date_millis, icon_key, color_hex, description, sort_order, is_archived, is_deleted, version, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,'SYNCED',?15,?15)",
                    params![sync_id, user_id, str_field(doc,"name","Savings"), i64_field(doc,"targetAmountPaise",100), i64_field(doc,"initialAmountPaise",0), i64_field(doc,"startDateMillis",r_upd), opt_i64_field(doc,"targetDateMillis"), str_field(doc,"iconKey","savings"), str_field(doc,"colorHex","#00B04F"), str_field(doc,"description",""), i64_field(doc,"sortOrder",0), bool_i64(doc,"archived"), bool_i64(doc,"deleted"), r_ver, r_upd],
                ).map_err(|e| e.to_string())?;
                Some(tx.last_insert_rowid())
            }
        } else { existing_id };
        if let (Some(rl), Some(lid)) = (r_local, local_id) { goal_map.insert(rl, lid); }
    }

    let fallback_wallet: i64 = tx
        .query_row("SELECT id FROM wallets WHERE user_id = ?1 AND is_deleted = 0 ORDER BY id ASC LIMIT 1", params![user_id], |r| r.get(0))
        .unwrap_or(1);

    let map_id = |m: &HashMap<i64, i64>, raw: Option<i64>| -> Option<i64> {
        raw.map(|v| m.get(&v).copied().unwrap_or(v))
    };

    // 6. Transactions
    for doc in &bundle.transactions {
        let sync_id = str_field(doc, "syncId", "");
        if sync_id.is_empty() { continue; }
        let r_local = opt_i64_field(doc, "localId");
        let r_ver = i64_field(doc, "version", 1);
        let r_upd = i64_field(doc, "clientUpdatedAtMillis", now_millis());
        let (apply, existing_id) = should_apply_remote(&tx, "transactions", user_id, &sync_id, r_ver, r_upd);
        let local_id = if apply {
            applied += 1;
            let w_id = map_id(&wallet_map, opt_i64_field(doc, "walletId")).unwrap_or(fallback_wallet);
            let tw_id = map_id(&wallet_map, opt_i64_field(doc, "targetWalletId"));
            let c_id = map_id(&cat_map, opt_i64_field(doc, "categoryId"));
            let f_id = map_id(&folder_map, opt_i64_field(doc, "folderId"));
            let cs_id = map_id(&source_map, opt_i64_field(doc, "cashSourceId"));
            if let Some(eid) = existing_id {
                tx.execute(
                    "UPDATE transactions SET type=?1, amount_paise=?2, date_millis=?3, wallet_id=?4, target_wallet_id=?5, category_id=?6, folder_id=?7, cash_source_id=?8, reference_id=?9, related_person=?10, description=?11, notes=?12, payment_method=?13, is_deleted=?14, version=?15, updated_at=?16, sync_status='SYNCED' WHERE id=?17",
                    params![str_field(doc,"type","EXPENSE"), i64_field(doc,"amountPaise",1), i64_field(doc,"dateMillis",r_upd), w_id, tw_id, c_id, f_id, cs_id, opt_i64_field(doc,"referenceId"), str_field(doc,"relatedPerson",""), str_field(doc,"description",""), str_field(doc,"notes",""), str_field(doc,"paymentMethod","Cash"), bool_i64(doc,"deleted"), r_ver, r_upd, eid],
                ).map_err(|e| e.to_string())?;
                Some(eid)
            } else {
                tx.execute(
                    "INSERT INTO transactions (sync_id, user_id, type, amount_paise, date_millis, wallet_id, target_wallet_id, category_id, folder_id, cash_source_id, reference_id, related_person, description, notes, payment_method, is_deleted, version, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,?15,?16,?17,'SYNCED',?18,?18)",
                    params![sync_id, user_id, str_field(doc,"type","EXPENSE"), i64_field(doc,"amountPaise",1), i64_field(doc,"dateMillis",r_upd), w_id, tw_id, c_id, f_id, cs_id, opt_i64_field(doc,"referenceId"), str_field(doc,"relatedPerson",""), str_field(doc,"description",""), str_field(doc,"notes",""), str_field(doc,"paymentMethod","Cash"), bool_i64(doc,"deleted"), r_ver, r_upd],
                ).map_err(|e| e.to_string())?;
                Some(tx.last_insert_rowid())
            }
        } else { existing_id };
        if let (Some(rl), Some(lid)) = (r_local, local_id) { tx_map.insert(rl, lid); }
    }

    // 7. Cash Earnings
    for doc in &bundle.cash_earnings {
        let sync_id = str_field(doc, "syncId", "");
        if sync_id.is_empty() { continue; }
        let r_local = opt_i64_field(doc, "localId");
        let r_ver = i64_field(doc, "version", 1);
        let r_upd = i64_field(doc, "clientUpdatedAtMillis", now_millis());
        let (apply, existing_id) = should_apply_remote(&tx, "cash_earnings", user_id, &sync_id, r_ver, r_upd);
        let local_id = if apply {
            applied += 1;
            let src_id = map_id(&source_map, opt_i64_field(doc, "sourceId")).unwrap_or(1);
            let dw_id = map_id(&wallet_map, opt_i64_field(doc, "destinationWalletId"));
            if let Some(eid) = existing_id {
                tx.execute(
                    "UPDATE cash_earnings SET source_id=?1, person_name=?2, customer_name=?3, service_description=?4, total_amount_paise=?5, date_millis=?6, expected_payment_date_millis=?7, actual_payment_date_millis=?8, status=?9, destination_wallet_id=?10, payment_method=?11, notes=?12, is_deleted=?13, version=?14, updated_at=?15, sync_status='SYNCED' WHERE id=?16",
                    params![src_id, str_field(doc,"personName",""), str_field(doc,"customerName",""), str_field(doc,"serviceDescription","Service"), i64_field(doc,"totalAmountPaise",1), i64_field(doc,"dateMillis",r_upd), opt_i64_field(doc,"expectedPaymentDateMillis"), opt_i64_field(doc,"actualPaymentDateMillis"), str_field(doc,"status","PENDING"), dw_id, str_field(doc,"paymentMethod","Cash"), str_field(doc,"notes",""), bool_i64(doc,"deleted"), r_ver, r_upd, eid],
                ).map_err(|e| e.to_string())?;
                Some(eid)
            } else {
                tx.execute(
                    "INSERT INTO cash_earnings (sync_id, user_id, source_id, person_name, customer_name, service_description, total_amount_paise, date_millis, expected_payment_date_millis, actual_payment_date_millis, status, destination_wallet_id, payment_method, notes, is_deleted, version, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,?15,?16,'SYNCED',?17,?17)",
                    params![sync_id, user_id, src_id, str_field(doc,"personName",""), str_field(doc,"customerName",""), str_field(doc,"serviceDescription","Service"), i64_field(doc,"totalAmountPaise",1), i64_field(doc,"dateMillis",r_upd), opt_i64_field(doc,"expectedPaymentDateMillis"), opt_i64_field(doc,"actualPaymentDateMillis"), str_field(doc,"status","PENDING"), dw_id, str_field(doc,"paymentMethod","Cash"), str_field(doc,"notes",""), bool_i64(doc,"deleted"), r_ver, r_upd],
                ).map_err(|e| e.to_string())?;
                Some(tx.last_insert_rowid())
            }
        } else { existing_id };
        if let (Some(rl), Some(lid)) = (r_local, local_id) { ce_map.insert(rl, lid); }
    }

    // 8. Cash Earning Payments
    for doc in &bundle.cash_earning_payments {
        let sync_id = str_field(doc, "syncId", "");
        if sync_id.is_empty() { continue; }
        let r_ver = i64_field(doc, "version", 1);
        let r_upd = i64_field(doc, "clientUpdatedAtMillis", now_millis());
        let (apply, existing_id) = should_apply_remote(&tx, "cash_earning_payments", user_id, &sync_id, r_ver, r_upd);
        if apply {
            applied += 1;
            let ce_id = map_id(&ce_map, opt_i64_field(doc, "cashEarningId")).unwrap_or(0);
            let w_id = map_id(&wallet_map, opt_i64_field(doc, "walletId")).unwrap_or(fallback_wallet);
            let t_id = map_id(&tx_map, opt_i64_field(doc, "transactionId")).unwrap_or(0);
            if let Some(eid) = existing_id {
                tx.execute(
                    "UPDATE cash_earning_payments SET cash_earning_id=?1, wallet_id=?2, transaction_id=?3, amount_paise=?4, payment_date_millis=?5, payment_method=?6, notes=?7, is_deleted=?8, version=?9, updated_at=?10, sync_status='SYNCED' WHERE id=?11",
                    params![ce_id, w_id, t_id, i64_field(doc,"amountPaise",1), i64_field(doc,"paymentDateMillis",r_upd), str_field(doc,"paymentMethod","Cash"), str_field(doc,"notes",""), bool_i64(doc,"deleted"), r_ver, r_upd, eid],
                ).map_err(|e| e.to_string())?;
            } else {
                tx.execute(
                    "INSERT INTO cash_earning_payments (sync_id, user_id, cash_earning_id, wallet_id, transaction_id, amount_paise, payment_date_millis, payment_method, notes, is_deleted, version, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,'SYNCED',?12,?12)",
                    params![sync_id, user_id, ce_id, w_id, t_id, i64_field(doc,"amountPaise",1), i64_field(doc,"paymentDateMillis",r_upd), str_field(doc,"paymentMethod","Cash"), str_field(doc,"notes",""), bool_i64(doc,"deleted"), r_ver, r_upd],
                ).map_err(|e| e.to_string())?;
            }
        }
    }

    // 9. Earnings (Income Folders)
    for doc in &bundle.earnings {
        let sync_id = str_field(doc, "syncId", "");
        if sync_id.is_empty() { continue; }
        let r_local = opt_i64_field(doc, "localId");
        let r_ver = i64_field(doc, "version", 1);
        let r_upd = i64_field(doc, "clientUpdatedAtMillis", now_millis());
        let (apply, existing_id) = should_apply_remote(&tx, "earnings", user_id, &sync_id, r_ver, r_upd);
        let local_id = if apply {
            applied += 1;
            let f_id = map_id(&folder_map, opt_i64_field(doc, "folderId")).unwrap_or(1);
            if let Some(eid) = existing_id {
                tx.execute(
                    "UPDATE earnings SET folder_id=?1, customer_name=?2, service_description=?3, total_amount_paise=?4, date_millis=?5, expected_payment_date_millis=?6, status=?7, payment_method=?8, notes=?9, is_deleted=?10, version=?11, updated_at=?12, sync_status='SYNCED' WHERE id=?13",
                    params![f_id, str_field(doc,"customerName",""), str_field(doc,"serviceDescription","Earning"), i64_field(doc,"totalAmountPaise",1), i64_field(doc,"dateMillis",r_upd), opt_i64_field(doc,"expectedPaymentDateMillis"), str_field(doc,"status","PENDING"), str_field(doc,"paymentMethod","Cash"), str_field(doc,"notes",""), bool_i64(doc,"deleted"), r_ver, r_upd, eid],
                ).map_err(|e| e.to_string())?;
                Some(eid)
            } else {
                tx.execute(
                    "INSERT INTO earnings (sync_id, user_id, folder_id, customer_name, service_description, total_amount_paise, date_millis, expected_payment_date_millis, status, payment_method, notes, is_deleted, version, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,'SYNCED',?14,?14)",
                    params![sync_id, user_id, f_id, str_field(doc,"customerName",""), str_field(doc,"serviceDescription","Earning"), i64_field(doc,"totalAmountPaise",1), i64_field(doc,"dateMillis",r_upd), opt_i64_field(doc,"expectedPaymentDateMillis"), str_field(doc,"status","PENDING"), str_field(doc,"paymentMethod","Cash"), str_field(doc,"notes",""), bool_i64(doc,"deleted"), r_ver, r_upd],
                ).map_err(|e| e.to_string())?;
                Some(tx.last_insert_rowid())
            }
        } else { existing_id };
        if let (Some(rl), Some(lid)) = (r_local, local_id) { e_map.insert(rl, lid); }
    }

    // 10. Earning Payments
    for doc in &bundle.earning_payments {
        let sync_id = str_field(doc, "syncId", "");
        if sync_id.is_empty() { continue; }
        let r_ver = i64_field(doc, "version", 1);
        let r_upd = i64_field(doc, "clientUpdatedAtMillis", now_millis());
        let (apply, existing_id) = should_apply_remote(&tx, "earning_payments", user_id, &sync_id, r_ver, r_upd);
        if apply {
            applied += 1;
            let e_id = map_id(&e_map, opt_i64_field(doc, "earningId")).unwrap_or(0);
            let w_id = map_id(&wallet_map, opt_i64_field(doc, "walletId")).unwrap_or(fallback_wallet);
            let t_id = map_id(&tx_map, opt_i64_field(doc, "transactionId")).unwrap_or(0);
            if let Some(eid) = existing_id {
                tx.execute(
                    "UPDATE earning_payments SET earning_id=?1, wallet_id=?2, transaction_id=?3, amount_paise=?4, date_millis=?5, payment_method=?6, notes=?7, is_deleted=?8, version=?9, updated_at=?10, sync_status='SYNCED' WHERE id=?11",
                    params![e_id, w_id, t_id, i64_field(doc,"amountPaise",1), i64_field(doc,"dateMillis",r_upd), str_field(doc,"paymentMethod","Cash"), str_field(doc,"notes",""), bool_i64(doc,"deleted"), r_ver, r_upd, eid],
                ).map_err(|e| e.to_string())?;
            } else {
                tx.execute(
                    "INSERT INTO earning_payments (sync_id, user_id, earning_id, wallet_id, transaction_id, amount_paise, date_millis, payment_method, notes, is_deleted, version, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,'SYNCED',?12,?12)",
                    params![sync_id, user_id, e_id, w_id, t_id, i64_field(doc,"amountPaise",1), i64_field(doc,"dateMillis",r_upd), str_field(doc,"paymentMethod","Cash"), str_field(doc,"notes",""), bool_i64(doc,"deleted"), r_ver, r_upd],
                ).map_err(|e| e.to_string())?;
            }
        }
    }

    // 11. Lendings
    for doc in &bundle.lendings {
        let sync_id = str_field(doc, "syncId", "");
        if sync_id.is_empty() { continue; }
        let r_local = opt_i64_field(doc, "localId");
        let r_ver = i64_field(doc, "version", 1);
        let r_upd = i64_field(doc, "clientUpdatedAtMillis", now_millis());
        let (apply, existing_id) = should_apply_remote(&tx, "lendings", user_id, &sync_id, r_ver, r_upd);
        let local_id = if apply {
            applied += 1;
            let w_id = map_id(&wallet_map, opt_i64_field(doc, "walletId")).unwrap_or(fallback_wallet);
            let t_id = map_id(&tx_map, opt_i64_field(doc, "transactionId")).unwrap_or(0);
            if let Some(eid) = existing_id {
                tx.execute(
                    "UPDATE lendings SET person_name=?1, amount_paise=?2, wallet_id=?3, transaction_id=?4, lending_date_millis=?5, expected_return_date_millis=?6, description=?7, notes=?8, is_deleted=?9, version=?10, updated_at=?11, sync_status='SYNCED' WHERE id=?12",
                    params![str_field(doc,"personName","Person"), i64_field(doc,"amountPaise",1), w_id, t_id, i64_field(doc,"lendingDateMillis",r_upd), opt_i64_field(doc,"expectedReturnDateMillis"), str_field(doc,"description",""), str_field(doc,"notes",""), bool_i64(doc,"deleted"), r_ver, r_upd, eid],
                ).map_err(|e| e.to_string())?;
                Some(eid)
            } else {
                tx.execute(
                    "INSERT INTO lendings (sync_id, user_id, person_name, amount_paise, wallet_id, transaction_id, lending_date_millis, expected_return_date_millis, description, notes, is_deleted, version, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,'SYNCED',?13,?13)",
                    params![sync_id, user_id, str_field(doc,"personName","Person"), i64_field(doc,"amountPaise",1), w_id, t_id, i64_field(doc,"lendingDateMillis",r_upd), opt_i64_field(doc,"expectedReturnDateMillis"), str_field(doc,"description",""), str_field(doc,"notes",""), bool_i64(doc,"deleted"), r_ver, r_upd],
                ).map_err(|e| e.to_string())?;
                Some(tx.last_insert_rowid())
            }
        } else { existing_id };
        if let (Some(rl), Some(lid)) = (r_local, local_id) { lend_map.insert(rl, lid); }
    }

    // 12. Lending Repayments
    for doc in &bundle.lending_repayments {
        let sync_id = str_field(doc, "syncId", "");
        if sync_id.is_empty() { continue; }
        let r_ver = i64_field(doc, "version", 1);
        let r_upd = i64_field(doc, "clientUpdatedAtMillis", now_millis());
        let (apply, existing_id) = should_apply_remote(&tx, "lending_repayments", user_id, &sync_id, r_ver, r_upd);
        if apply {
            applied += 1;
            let l_id = map_id(&lend_map, opt_i64_field(doc, "lendingId")).unwrap_or(0);
            let w_id = map_id(&wallet_map, opt_i64_field(doc, "walletId")).unwrap_or(fallback_wallet);
            let t_id = map_id(&tx_map, opt_i64_field(doc, "transactionId")).unwrap_or(0);
            if let Some(eid) = existing_id {
                tx.execute(
                    "UPDATE lending_repayments SET lending_id=?1, wallet_id=?2, transaction_id=?3, amount_paise=?4, date_millis=?5, notes=?6, is_deleted=?7, version=?8, updated_at=?9, sync_status='SYNCED' WHERE id=?10",
                    params![l_id, w_id, t_id, i64_field(doc,"amountPaise",1), i64_field(doc,"dateMillis",r_upd), str_field(doc,"notes",""), bool_i64(doc,"deleted"), r_ver, r_upd, eid],
                ).map_err(|e| e.to_string())?;
            } else {
                tx.execute(
                    "INSERT INTO lending_repayments (sync_id, user_id, lending_id, wallet_id, transaction_id, amount_paise, date_millis, notes, is_deleted, version, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,'SYNCED',?11,?11)",
                    params![sync_id, user_id, l_id, w_id, t_id, i64_field(doc,"amountPaise",1), i64_field(doc,"dateMillis",r_upd), str_field(doc,"notes",""), bool_i64(doc,"deleted"), r_ver, r_upd],
                ).map_err(|e| e.to_string())?;
            }
        }
    }

    // 13. Borrowings
    for doc in &bundle.borrowings {
        let sync_id = str_field(doc, "syncId", "");
        if sync_id.is_empty() { continue; }
        let r_local = opt_i64_field(doc, "localId");
        let r_ver = i64_field(doc, "version", 1);
        let r_upd = i64_field(doc, "clientUpdatedAtMillis", now_millis());
        let (apply, existing_id) = should_apply_remote(&tx, "borrowings", user_id, &sync_id, r_ver, r_upd);
        let local_id = if apply {
            applied += 1;
            let w_id = map_id(&wallet_map, opt_i64_field(doc, "walletId")).unwrap_or(fallback_wallet);
            let t_id = map_id(&tx_map, opt_i64_field(doc, "transactionId")).unwrap_or(0);
            if let Some(eid) = existing_id {
                tx.execute(
                    "UPDATE borrowings SET lender_name=?1, amount_paise=?2, wallet_id=?3, transaction_id=?4, borrowing_date_millis=?5, expected_repayment_date_millis=?6, description=?7, notes=?8, is_deleted=?9, version=?10, updated_at=?11, sync_status='SYNCED' WHERE id=?12",
                    params![str_field(doc,"lenderName","Lender"), i64_field(doc,"amountPaise",1), w_id, t_id, i64_field(doc,"borrowingDateMillis",r_upd), opt_i64_field(doc,"expectedRepaymentDateMillis"), str_field(doc,"description",""), str_field(doc,"notes",""), bool_i64(doc,"deleted"), r_ver, r_upd, eid],
                ).map_err(|e| e.to_string())?;
                Some(eid)
            } else {
                tx.execute(
                    "INSERT INTO borrowings (sync_id, user_id, lender_name, amount_paise, wallet_id, transaction_id, borrowing_date_millis, expected_repayment_date_millis, description, notes, is_deleted, version, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,'SYNCED',?13,?13)",
                    params![sync_id, user_id, str_field(doc,"lenderName","Lender"), i64_field(doc,"amountPaise",1), w_id, t_id, i64_field(doc,"borrowingDateMillis",r_upd), opt_i64_field(doc,"expectedRepaymentDateMillis"), str_field(doc,"description",""), str_field(doc,"notes",""), bool_i64(doc,"deleted"), r_ver, r_upd],
                ).map_err(|e| e.to_string())?;
                Some(tx.last_insert_rowid())
            }
        } else { existing_id };
        if let (Some(rl), Some(lid)) = (r_local, local_id) { borrow_map.insert(rl, lid); }
    }

    // 14. Borrowing Repayments
    for doc in &bundle.borrowing_repayments {
        let sync_id = str_field(doc, "syncId", "");
        if sync_id.is_empty() { continue; }
        let r_ver = i64_field(doc, "version", 1);
        let r_upd = i64_field(doc, "clientUpdatedAtMillis", now_millis());
        let (apply, existing_id) = should_apply_remote(&tx, "borrowing_repayments", user_id, &sync_id, r_ver, r_upd);
        if apply {
            applied += 1;
            let b_id = map_id(&borrow_map, opt_i64_field(doc, "borrowingId")).unwrap_or(0);
            let w_id = map_id(&wallet_map, opt_i64_field(doc, "walletId")).unwrap_or(fallback_wallet);
            let t_id = map_id(&tx_map, opt_i64_field(doc, "transactionId")).unwrap_or(0);
            if let Some(eid) = existing_id {
                tx.execute(
                    "UPDATE borrowing_repayments SET borrowing_id=?1, wallet_id=?2, transaction_id=?3, amount_paise=?4, date_millis=?5, notes=?6, is_deleted=?7, version=?8, updated_at=?9, sync_status='SYNCED' WHERE id=?10",
                    params![b_id, w_id, t_id, i64_field(doc,"amountPaise",1), i64_field(doc,"dateMillis",r_upd), str_field(doc,"notes",""), bool_i64(doc,"deleted"), r_ver, r_upd, eid],
                ).map_err(|e| e.to_string())?;
            } else {
                tx.execute(
                    "INSERT INTO borrowing_repayments (sync_id, user_id, borrowing_id, wallet_id, transaction_id, amount_paise, date_millis, notes, is_deleted, version, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,'SYNCED',?11,?11)",
                    params![sync_id, user_id, b_id, w_id, t_id, i64_field(doc,"amountPaise",1), i64_field(doc,"dateMillis",r_upd), str_field(doc,"notes",""), bool_i64(doc,"deleted"), r_ver, r_upd],
                ).map_err(|e| e.to_string())?;
            }
        }
    }

    // 15. Savings Transactions
    for doc in &bundle.savings_transactions {
        let sync_id = str_field(doc, "syncId", "");
        if sync_id.is_empty() { continue; }
        let r_ver = i64_field(doc, "version", 1);
        let r_upd = i64_field(doc, "clientUpdatedAtMillis", now_millis());
        let (apply, existing_id) = should_apply_remote(&tx, "savings_transactions", user_id, &sync_id, r_ver, r_upd);
        if apply {
            applied += 1;
            let g_id = map_id(&goal_map, opt_i64_field(doc, "goalId")).unwrap_or(0);
            let w_id = map_id(&wallet_map, opt_i64_field(doc, "walletId")).unwrap_or(fallback_wallet);
            let t_id = map_id(&tx_map, opt_i64_field(doc, "transactionId")).unwrap_or(0);
            if let Some(eid) = existing_id {
                tx.execute(
                    "UPDATE savings_transactions SET goal_id=?1, wallet_id=?2, transaction_id=?3, type=?4, amount_paise=?5, date_millis=?6, description=?7, is_deleted=?8, version=?9, updated_at=?10, sync_status='SYNCED' WHERE id=?11",
                    params![g_id, w_id, t_id, str_field(doc,"type","CONTRIBUTION"), i64_field(doc,"amountPaise",1), i64_field(doc,"dateMillis",r_upd), str_field(doc,"description",""), bool_i64(doc,"deleted"), r_ver, r_upd, eid],
                ).map_err(|e| e.to_string())?;
            } else {
                tx.execute(
                    "INSERT INTO savings_transactions (sync_id, user_id, goal_id, wallet_id, transaction_id, type, amount_paise, date_millis, description, is_deleted, version, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,'SYNCED',?12,?12)",
                    params![sync_id, user_id, g_id, w_id, t_id, str_field(doc,"type","CONTRIBUTION"), i64_field(doc,"amountPaise",1), i64_field(doc,"dateMillis",r_upd), str_field(doc,"description",""), bool_i64(doc,"deleted"), r_ver, r_upd],
                ).map_err(|e| e.to_string())?;
            }
        }
    }

    // 16. Budgets
    for doc in &bundle.budgets {
        let sync_id = str_field(doc, "syncId", "");
        if sync_id.is_empty() { continue; }
        let r_ver = i64_field(doc, "version", 1);
        let r_upd = i64_field(doc, "clientUpdatedAtMillis", now_millis());
        let (apply, existing_id) = should_apply_remote(&tx, "budgets", user_id, &sync_id, r_ver, r_upd);
        if apply {
            applied += 1;
            let c_id = map_id(&cat_map, opt_i64_field(doc, "categoryId"));
            if let Some(eid) = existing_id {
                tx.execute(
                    "UPDATE budgets SET name=?1, category_id=?2, amount_paise=?3, period_type=?4, start_date_millis=?5, end_date_millis=?6, alert_thresholds_csv=?7, is_deleted=?8, version=?9, updated_at=?10, sync_status='SYNCED' WHERE id=?11",
                    params![str_field(doc,"name","Budget"), c_id, i64_field(doc,"amountPaise",1), str_field(doc,"periodType","MONTHLY"), i64_field(doc,"startDateMillis",r_upd), i64_field(doc,"endDateMillis",r_upd), str_field(doc,"alertThresholdsCsv","50,75,90,100"), bool_i64(doc,"deleted"), r_ver, r_upd, eid],
                ).map_err(|e| e.to_string())?;
            } else {
                tx.execute(
                    "INSERT INTO budgets (sync_id, user_id, name, category_id, amount_paise, period_type, start_date_millis, end_date_millis, alert_thresholds_csv, is_deleted, version, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,'SYNCED',?12,?12)",
                    params![sync_id, user_id, str_field(doc,"name","Budget"), c_id, i64_field(doc,"amountPaise",1), str_field(doc,"periodType","MONTHLY"), i64_field(doc,"startDateMillis",r_upd), i64_field(doc,"endDateMillis",r_upd), str_field(doc,"alertThresholdsCsv","50,75,90,100"), bool_i64(doc,"deleted"), r_ver, r_upd],
                ).map_err(|e| e.to_string())?;
            }
        }
    }

    tx.commit().map_err(|e| e.to_string())?;
    Ok(applied)
}

pub fn migrate_guest_to_user(conn: &mut Connection, target_user_id: &str) -> Result<(), String> {
    if target_user_id == "guest" || target_user_id.trim().is_empty() {
        return Ok(());
    }
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    let now = now_millis();
    for tbl in ALL_SYNC_TABLES {
        let sql = format!(
            "UPDATE {tbl} SET user_id = ?1, sync_status = 'PENDING_UPLOAD', version = version + 1, updated_at = ?2 WHERE user_id = 'guest'"
        );
        tx.execute(&sql, params![target_user_id, now])
            .map_err(|e| e.to_string())?;
    }
    tx.commit().map_err(|e| e.to_string())?;
    Ok(())
}
