#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod auth;
mod db;

use auth::{open_google_auth_window_flow, GoogleAuthResult};
use db::{
    apply_remote_sync_bundle, get_unsynced_records_json, init_database, load_full_workspace_json,
    mark_synced, migrate_guest_to_user, new_sync_id, now_millis, sync_status_for, RemoteSyncBundle,
};
use rusqlite::{params, Connection};
use serde::Deserialize;
use serde_json::Value;
use std::sync::Mutex;
use tauri::{Manager, State};

struct DbState(Mutex<Connection>);

#[tauri::command]
fn load_full_workspace(user_id: Option<String>, state: State<DbState>) -> Result<Value, String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    load_full_workspace_json(&conn, user_id)
}

// --- AUTH & PROFILE COMMANDS ---

#[tauri::command]
async fn open_google_auth_window(
    app: tauri::AppHandle,
    auth_uri: String,
    expected_host: String,
) -> Result<String, String> {
    open_google_auth_window_flow(app, auth_uri, expected_host).await
}

#[tauri::command]
fn save_google_auth_session(
    payload: GoogleAuthResult,
    state: State<'_, DbState>,
) -> Result<GoogleAuthResult, String> {
    if payload.uid.trim().is_empty() {
        return Err("Invalid Google account UID.".to_string());
    }
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    let now = now_millis();
    conn.execute(
        "UPDATE auth_sessions SET user_id=?1, is_google_signed_in=1, display_name=?2, email=?3, photo_url=?4, id_token=?5, refresh_token=?6, token_updated_at=?7, account_created_at=?8 WHERE id=1",
        params![
            payload.uid,
            payload.display_name,
            payload.email,
            payload.photo_url,
            payload.id_token,
            payload.refresh_token,
            now,
            payload.created_at_millis
        ],
    )
    .map_err(|e| e.to_string())?;
    let _ = db::ensure_default_seed(&conn, &payload.uid);
    Ok(payload)
}

#[tauri::command]
fn update_auth_tokens(
    id_token: String,
    refresh_token: String,
    state: State<DbState>,
) -> Result<(), String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    conn.execute(
        "UPDATE auth_sessions SET id_token=?1, refresh_token=?2, token_updated_at=?3 WHERE id=1",
        params![id_token, refresh_token, now_millis()],
    )
    .map_err(|e| e.to_string())?;
    Ok(())
}

#[tauri::command]
fn update_last_sync(last_sync_millis: i64, state: State<DbState>) -> Result<(), String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    conn.execute(
        "UPDATE auth_sessions SET last_sync_millis=?1 WHERE id=1",
        params![last_sync_millis],
    )
    .map_err(|e| e.to_string())?;
    Ok(())
}

#[tauri::command]
fn update_user_display_name(display_name: String, state: State<DbState>) -> Result<(), String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    conn.execute(
        "UPDATE auth_sessions SET display_name=?1 WHERE id=1",
        params![display_name.trim()],
    )
    .map_err(|e| e.to_string())?;
    Ok(())
}

#[tauri::command]
fn sign_out_session(state: State<DbState>) -> Result<(), String> {
    // NEVER deletes local SQLite data — only switches active session back to guest
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    conn.execute(
        "UPDATE auth_sessions SET user_id='guest', is_google_signed_in=0, display_name='Guest Account', email='', photo_url='', id_token='', refresh_token='', token_updated_at=0 WHERE id=1",
        [],
    )
    .map_err(|e| e.to_string())?;
    Ok(())
}

#[tauri::command]
fn migrate_guest_data(target_user_id: String, state: State<DbState>) -> Result<(), String> {
    let mut conn = state.0.lock().map_err(|e| e.to_string())?;
    migrate_guest_to_user(&mut conn, &target_user_id)
}

// --- SETTINGS ---

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct SettingsPayload {
    dark_theme: bool,
    hide_balances: bool,
    language_code: String,
    currency_code: String,
    pin_code: String,
    notifications_enabled: bool,
    custom_firebase_config_json: String,
    last_backup_millis: i64,
}

#[tauri::command]
fn save_app_settings(payload: SettingsPayload, state: State<DbState>) -> Result<(), String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    conn.execute(
        "UPDATE app_settings SET dark_theme=?1, hide_balances=?2, language_code=?3, currency_code=?4, pin_code=?5, notifications_enabled=?6, custom_firebase_config_json=?7, last_backup_millis=?8 WHERE id=1",
        params![
            if payload.dark_theme { 1 } else { 0 },
            if payload.hide_balances { 1 } else { 0 },
            payload.language_code,
            payload.currency_code,
            payload.pin_code,
            if payload.notifications_enabled { 1 } else { 0 },
            payload.custom_firebase_config_json,
            payload.last_backup_millis
        ],
    )
    .map_err(|e| e.to_string())?;
    Ok(())
}

// --- WALLETS ---

#[tauri::command]
fn save_wallet(
    user_id: String,
    id: Option<i64>,
    name: String,
    initial_balance_paise: i64,
    icon_key: String,
    color_hex: String,
    description: String,
    state: State<DbState>,
) -> Result<i64, String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&user_id);
    if let Some(wid) = id.filter(|v| *v > 0) {
        conn.execute(
            "UPDATE wallets SET name=?1, initial_balance_paise=?2, icon_key=?3, color_hex=?4, description=?5, sync_status=?6, version=version+1, updated_at=?7 WHERE id=?8 AND user_id=?9",
            params![name, initial_balance_paise, icon_key, color_hex, description, st, now, wid, user_id],
        ).map_err(|e| e.to_string())?;
        Ok(wid)
    } else {
        conn.execute(
            "INSERT INTO wallets (sync_id, user_id, name, initial_balance_paise, icon_key, color_hex, description, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?9)",
            params![new_sync_id(), user_id, name, initial_balance_paise, icon_key, color_hex, description, st, now],
        ).map_err(|e| e.to_string())?;
        Ok(conn.last_insert_rowid())
    }
}

#[tauri::command]
fn delete_wallet(user_id: String, id: i64, state: State<DbState>) -> Result<(), String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    let tx_count: i64 = conn
        .query_row(
            "SELECT COUNT(*) FROM transactions WHERE user_id=?1 AND is_deleted=0 AND (wallet_id=?2 OR target_wallet_id=?2)",
            params![user_id, id],
            |r| r.get(0),
        )
        .unwrap_or(0);
    if tx_count > 0 {
        return Err("Cannot delete wallet with existing transactions. Delete or move its transactions first.".to_string());
    }
    conn.execute(
        "UPDATE wallets SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE id=?3 AND user_id=?4",
        params![sync_status_for(&user_id), now_millis(), id, user_id],
    ).map_err(|e| e.to_string())?;
    Ok(())
}

// --- CASH SOURCES & CASH EARNINGS ---

#[tauri::command]
fn save_cash_source(
    user_id: String,
    id: Option<i64>,
    name: String,
    icon_key: String,
    color_hex: String,
    description: String,
    state: State<DbState>,
) -> Result<i64, String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&user_id);
    if let Some(sid) = id.filter(|v| *v > 0) {
        conn.execute(
            "UPDATE cash_sources SET name=?1, icon_key=?2, color_hex=?3, description=?4, sync_status=?5, version=version+1, updated_at=?6 WHERE id=?7 AND user_id=?8",
            params![name, icon_key, color_hex, description, st, now, sid, user_id],
        ).map_err(|e| e.to_string())?;
        Ok(sid)
    } else {
        let next_order: i64 = conn
            .query_row("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM cash_sources WHERE user_id=?1", params![user_id], |r| r.get(0))
            .unwrap_or(0);
        conn.execute(
            "INSERT INTO cash_sources (sync_id, user_id, name, icon_key, color_hex, description, sort_order, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?9)",
            params![new_sync_id(), user_id, name, icon_key, color_hex, description, next_order, st, now],
        ).map_err(|e| e.to_string())?;
        Ok(conn.last_insert_rowid())
    }
}

#[tauri::command]
fn reorder_cash_source(user_id: String, id: i64, delta: i64, state: State<DbState>) -> Result<(), String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    let mut ids: Vec<i64> = {
        let mut stmt = conn
            .prepare("SELECT id FROM cash_sources WHERE user_id=?1 AND is_deleted=0 ORDER BY sort_order ASC, id ASC")
            .map_err(|e| e.to_string())?;
        let rows: Vec<i64> = stmt
            .query_map(params![user_id], |r| r.get(0))
            .map_err(|e| e.to_string())?
            .filter_map(Result::ok)
            .collect();
        rows
    };
    if let Some(pos) = ids.iter().position(|x| *x == id) {
        let target = (pos as i64 + delta).clamp(0, (ids.len() as i64 - 1).max(0)) as usize;
        if target != pos {
            ids.swap(pos, target);
            let now = now_millis();
            let st = sync_status_for(&user_id);
            for (idx, cid) in ids.iter().enumerate() {
                let _ = conn.execute(
                    "UPDATE cash_sources SET sort_order=?1, sync_status=?2, version=version+1, updated_at=?3 WHERE id=?4",
                    params![idx as i64, st, now, cid],
                );
            }
        }
    }
    Ok(())
}

#[tauri::command]
fn delete_cash_source(user_id: String, id: i64, state: State<DbState>) -> Result<(), String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    let cnt: i64 = conn
        .query_row("SELECT COUNT(*) FROM cash_earnings WHERE user_id=?1 AND source_id=?2 AND is_deleted=0", params![user_id, id], |r| r.get(0))
        .unwrap_or(0);
    if cnt > 0 {
        return Err("Cannot delete a Cash Source that has active earnings records.".to_string());
    }
    conn.execute(
        "UPDATE cash_sources SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE id=?3 AND user_id=?4",
        params![sync_status_for(&user_id), now_millis(), id, user_id],
    ).map_err(|e| e.to_string())?;
    Ok(())
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct AddCashEarningPayload {
    user_id: String,
    source_id: i64,
    person_name: String,
    customer_name: String,
    service_description: String,
    total_amount_paise: i64,
    status: String,
    destination_wallet_id: Option<i64>,
    date_millis: i64,
    expected_payment_date_millis: Option<i64>,
    actual_payment_date_millis: Option<i64>,
    payment_method: String,
    notes: String,
}

#[tauri::command]
fn add_cash_earning(payload: AddCashEarningPayload, state: State<DbState>) -> Result<i64, String> {
    let mut conn = state.0.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&payload.user_id);

    let initial_status = if payload.status == "RECEIVED" && payload.destination_wallet_id.is_some() {
        "RECEIVED"
    } else if payload.status == "OVERDUE" {
        "OVERDUE"
    } else {
        "PENDING"
    };

    tx.execute(
        "INSERT INTO cash_earnings (sync_id, user_id, source_id, person_name, customer_name, service_description, total_amount_paise, date_millis, expected_payment_date_millis, actual_payment_date_millis, status, destination_wallet_id, payment_method, notes, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,?15,?16,?16)",
        params![
            new_sync_id(),
            payload.user_id,
            payload.source_id,
            payload.person_name,
            payload.customer_name,
            payload.service_description,
            payload.total_amount_paise,
            payload.date_millis,
            payload.expected_payment_date_millis,
            if initial_status == "RECEIVED" { payload.actual_payment_date_millis.or(Some(payload.date_millis)) } else { None },
            initial_status,
            payload.destination_wallet_id,
            payload.payment_method,
            payload.notes,
            st,
            now
        ],
    ).map_err(|e| e.to_string())?;
    let earning_id = tx.last_insert_rowid();

    // CRITICAL INVARIANT: Only RECEIVED earnings credit wallet balance — NEVER PENDING!
    if initial_status == "RECEIVED" {
        if let Some(w_id) = payload.destination_wallet_id {
            let pay_date = payload.actual_payment_date_millis.unwrap_or(payload.date_millis);
            let person = if !payload.customer_name.trim().is_empty() { &payload.customer_name } else { &payload.person_name };
            tx.execute(
                "INSERT INTO transactions (sync_id, user_id, type, amount_paise, date_millis, wallet_id, cash_source_id, reference_id, related_person, description, notes, payment_method, sync_status, created_at, updated_at) VALUES (?1,?2,'INCOME_RECEIVED',?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?13)",
                params![new_sync_id(), payload.user_id, payload.total_amount_paise, pay_date, w_id, payload.source_id, earning_id, person, payload.service_description, payload.notes, payload.payment_method, st, now],
            ).map_err(|e| e.to_string())?;
            let tx_id = tx.last_insert_rowid();
            tx.execute(
                "INSERT INTO cash_earning_payments (sync_id, user_id, cash_earning_id, wallet_id, transaction_id, amount_paise, payment_date_millis, payment_method, notes, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?11)",
                params![new_sync_id(), payload.user_id, earning_id, w_id, tx_id, payload.total_amount_paise, pay_date, payload.payment_method, payload.notes, st, now],
            ).map_err(|e| e.to_string())?;
        }
    }

    tx.commit().map_err(|e| e.to_string())?;
    Ok(earning_id)
}

#[tauri::command]
fn record_cash_earning_payment(
    user_id: String,
    cash_earning_id: i64,
    wallet_id: i64,
    amount_paise: i64,
    payment_date_millis: i64,
    payment_method: String,
    notes: String,
    state: State<DbState>,
) -> Result<(), String> {
    if amount_paise <= 0 {
        return Err("Payment amount must be greater than zero.".to_string());
    }
    let mut conn = state.0.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&user_id);

    let (source_id, person, customer, desc, total_paise): (i64, String, String, String, i64) = tx
        .query_row(
            "SELECT source_id, person_name, customer_name, service_description, total_amount_paise FROM cash_earnings WHERE id=?1 AND user_id=?2 AND is_deleted=0",
            params![cash_earning_id, user_id],
            |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?, r.get(4)?)),
        )
        .map_err(|_| "Cash earning record not found.".to_string())?;

    let paid_so_far: i64 = tx
        .query_row(
            "SELECT COALESCE(SUM(amount_paise), 0) FROM cash_earning_payments WHERE cash_earning_id=?1 AND is_deleted=0",
            params![cash_earning_id],
            |r| r.get(0),
        )
        .unwrap_or(0);
    let remaining = (total_paise - paid_so_far).max(0);
    if amount_paise > remaining {
        return Err("Payment exceeds remaining pending amount.".to_string());
    }

    let related = if !customer.trim().is_empty() { customer } else { person };
    tx.execute(
        "INSERT INTO transactions (sync_id, user_id, type, amount_paise, date_millis, wallet_id, cash_source_id, reference_id, related_person, description, notes, payment_method, sync_status, created_at, updated_at) VALUES (?1,?2,'INCOME_RECEIVED',?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?13)",
        params![new_sync_id(), user_id, amount_paise, payment_date_millis, wallet_id, source_id, cash_earning_id, related, desc, notes, payment_method, st, now],
    ).map_err(|e| e.to_string())?;
    let tx_id = tx.last_insert_rowid();

    tx.execute(
        "INSERT INTO cash_earning_payments (sync_id, user_id, cash_earning_id, wallet_id, transaction_id, amount_paise, payment_date_millis, payment_method, notes, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?11)",
        params![new_sync_id(), user_id, cash_earning_id, wallet_id, tx_id, amount_paise, payment_date_millis, payment_method, notes, st, now],
    ).map_err(|e| e.to_string())?;

    let new_paid = paid_so_far + amount_paise;
    let new_status = if new_paid >= total_paise { "RECEIVED" } else { "PARTIALLY_RECEIVED" };
    tx.execute(
        "UPDATE cash_earnings SET status=?1, actual_payment_date_millis=?2, destination_wallet_id=?3, sync_status=?4, version=version+1, updated_at=?5 WHERE id=?6",
        params![new_status, payment_date_millis, wallet_id, st, now, cash_earning_id],
    ).map_err(|e| e.to_string())?;

    tx.commit().map_err(|e| e.to_string())?;
    Ok(())
}

#[tauri::command]
fn delete_cash_earning(user_id: String, id: i64, state: State<DbState>) -> Result<(), String> {
    let mut conn = state.0.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&user_id);

    let tx_ids: Vec<i64> = {
        let mut stmt = tx
            .prepare("SELECT transaction_id FROM cash_earning_payments WHERE cash_earning_id=?1 AND user_id=?2 AND is_deleted=0")
            .map_err(|e| e.to_string())?;
        let rows: Vec<i64> = stmt
            .query_map(params![id, user_id], |r| r.get(0))
            .map_err(|e| e.to_string())?
            .filter_map(Result::ok)
            .collect();
        rows
    };
    for tid in tx_ids {
        let _ = tx.execute(
            "UPDATE transactions SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE id=?3",
            params![st, now, tid],
        );
    }
    tx.execute(
        "UPDATE cash_earning_payments SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE cash_earning_id=?3",
        params![st, now, id],
    ).map_err(|e| e.to_string())?;
    tx.execute(
        "UPDATE cash_earnings SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE id=?3 AND user_id=?4",
        params![st, now, id, user_id],
    ).map_err(|e| e.to_string())?;

    tx.commit().map_err(|e| e.to_string())?;
    Ok(())
}

// --- INCOME FOLDERS & EARNINGS ---

#[tauri::command]
fn save_income_folder(
    user_id: String,
    id: Option<i64>,
    name: String,
    icon_key: String,
    color_hex: String,
    description: String,
    state: State<DbState>,
) -> Result<i64, String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&user_id);
    if let Some(fid) = id.filter(|v| *v > 0) {
        conn.execute(
            "UPDATE income_folders SET name=?1, icon_key=?2, color_hex=?3, description=?4, sync_status=?5, version=version+1, updated_at=?6 WHERE id=?7 AND user_id=?8",
            params![name, icon_key, color_hex, description, st, now, fid, user_id],
        ).map_err(|e| e.to_string())?;
        Ok(fid)
    } else {
        conn.execute(
            "INSERT INTO income_folders (sync_id, user_id, name, icon_key, color_hex, description, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?8)",
            params![new_sync_id(), user_id, name, icon_key, color_hex, description, st, now],
        ).map_err(|e| e.to_string())?;
        Ok(conn.last_insert_rowid())
    }
}

#[tauri::command]
fn delete_income_folder(user_id: String, id: i64, state: State<DbState>) -> Result<(), String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    conn.execute(
        "UPDATE income_folders SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE id=?3 AND user_id=?4",
        params![sync_status_for(&user_id), now_millis(), id, user_id],
    ).map_err(|e| e.to_string())?;
    Ok(())
}

#[tauri::command]
fn add_folder_earning(
    user_id: String,
    folder_id: i64,
    customer_name: String,
    service_description: String,
    total_amount_paise: i64,
    status: String,
    wallet_id: Option<i64>,
    date_millis: i64,
    expected_payment_date_millis: Option<i64>,
    payment_method: String,
    notes: String,
    state: State<DbState>,
) -> Result<i64, String> {
    let mut conn = state.0.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&user_id);
    let actual_status = if status == "RECEIVED" && wallet_id.is_some() { "RECEIVED" } else { "PENDING" };

    tx.execute(
        "INSERT INTO earnings (sync_id, user_id, folder_id, customer_name, service_description, total_amount_paise, date_millis, expected_payment_date_millis, status, payment_method, notes, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?13)",
        params![new_sync_id(), user_id, folder_id, customer_name, service_description, total_amount_paise, date_millis, expected_payment_date_millis, actual_status, payment_method, notes, st, now],
    ).map_err(|e| e.to_string())?;
    let eid = tx.last_insert_rowid();

    if actual_status == "RECEIVED" {
        if let Some(wid) = wallet_id {
            tx.execute(
                "INSERT INTO transactions (sync_id, user_id, type, amount_paise, date_millis, wallet_id, folder_id, reference_id, related_person, description, notes, payment_method, sync_status, created_at, updated_at) VALUES (?1,?2,'INCOME_RECEIVED',?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?13)",
                params![new_sync_id(), user_id, total_amount_paise, date_millis, wid, folder_id, eid, customer_name, service_description, notes, payment_method, st, now],
            ).map_err(|e| e.to_string())?;
            let tid = tx.last_insert_rowid();
            tx.execute(
                "INSERT INTO earning_payments (sync_id, user_id, earning_id, wallet_id, transaction_id, amount_paise, date_millis, payment_method, notes, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?11)",
                params![new_sync_id(), user_id, eid, wid, tid, total_amount_paise, date_millis, payment_method, notes, st, now],
            ).map_err(|e| e.to_string())?;
        }
    }

    tx.commit().map_err(|e| e.to_string())?;
    Ok(eid)
}

#[tauri::command]
fn record_folder_earning_payment(
    user_id: String,
    earning_id: i64,
    wallet_id: i64,
    amount_paise: i64,
    date_millis: i64,
    payment_method: String,
    notes: String,
    state: State<DbState>,
) -> Result<(), String> {
    let mut conn = state.0.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&user_id);

    let (folder_id, customer, desc, total_paise): (i64, String, String, i64) = tx
        .query_row(
            "SELECT folder_id, customer_name, service_description, total_amount_paise FROM earnings WHERE id=?1 AND user_id=?2",
            params![earning_id, user_id],
            |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?)),
        )
        .map_err(|_| "Earning not found.".to_string())?;

    let paid_so_far: i64 = tx
        .query_row("SELECT COALESCE(SUM(amount_paise), 0) FROM earning_payments WHERE earning_id=?1 AND is_deleted=0", params![earning_id], |r| r.get(0))
        .unwrap_or(0);
    if amount_paise <= 0 || paid_so_far + amount_paise > total_paise {
        return Err("Invalid payment amount.".to_string());
    }

    tx.execute(
        "INSERT INTO transactions (sync_id, user_id, type, amount_paise, date_millis, wallet_id, folder_id, reference_id, related_person, description, notes, payment_method, sync_status, created_at, updated_at) VALUES (?1,?2,'INCOME_RECEIVED',?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?13)",
        params![new_sync_id(), user_id, amount_paise, date_millis, wallet_id, folder_id, earning_id, customer, desc, notes, payment_method, st, now],
    ).map_err(|e| e.to_string())?;
    let tid = tx.last_insert_rowid();

    tx.execute(
        "INSERT INTO earning_payments (sync_id, user_id, earning_id, wallet_id, transaction_id, amount_paise, date_millis, payment_method, notes, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?11)",
        params![new_sync_id(), user_id, earning_id, wallet_id, tid, amount_paise, date_millis, payment_method, notes, st, now],
    ).map_err(|e| e.to_string())?;

    let new_status = if paid_so_far + amount_paise >= total_paise { "RECEIVED" } else { "PARTIALLY_RECEIVED" };
    tx.execute(
        "UPDATE earnings SET status=?1, sync_status=?2, version=version+1, updated_at=?3 WHERE id=?4",
        params![new_status, st, now, earning_id],
    ).map_err(|e| e.to_string())?;

    tx.commit().map_err(|e| e.to_string())?;
    Ok(())
}

// --- EXPENSE CATEGORIES ---

#[tauri::command]
fn save_expense_category(
    user_id: String,
    id: Option<i64>,
    name: String,
    icon_key: String,
    color_hex: String,
    description: String,
    state: State<DbState>,
) -> Result<i64, String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&user_id);
    if let Some(cid) = id.filter(|v| *v > 0) {
        conn.execute(
            "UPDATE expense_categories SET name=?1, icon_key=?2, color_hex=?3, description=?4, sync_status=?5, version=version+1, updated_at=?6 WHERE id=?7 AND user_id=?8",
            params![name, icon_key, color_hex, description, st, now, cid, user_id],
        ).map_err(|e| e.to_string())?;
        Ok(cid)
    } else {
        conn.execute(
            "INSERT INTO expense_categories (sync_id, user_id, name, icon_key, color_hex, description, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?8)",
            params![new_sync_id(), user_id, name, icon_key, color_hex, description, st, now],
        ).map_err(|e| e.to_string())?;
        Ok(conn.last_insert_rowid())
    }
}

#[tauri::command]
fn delete_expense_category(user_id: String, id: i64, state: State<DbState>) -> Result<(), String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    conn.execute(
        "UPDATE expense_categories SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE id=?3 AND user_id=?4",
        params![sync_status_for(&user_id), now_millis(), id, user_id],
    ).map_err(|e| e.to_string())?;
    Ok(())
}

// --- TRANSACTIONS (INCOME, EXPENSE, TRANSFER) ---

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct TransactionPayload {
    user_id: String,
    id: Option<i64>,
    #[serde(rename = "type")]
    tx_type: String,
    amount_paise: i64,
    date_millis: i64,
    wallet_id: i64,
    target_wallet_id: Option<i64>,
    category_id: Option<i64>,
    folder_id: Option<i64>,
    related_person: String,
    description: String,
    notes: String,
    payment_method: String,
}

#[tauri::command]
fn save_transaction(payload: TransactionPayload, state: State<DbState>) -> Result<i64, String> {
    if payload.amount_paise <= 0 {
        return Err("Amount must be greater than zero.".to_string());
    }
    if payload.tx_type == "WALLET_TRANSFER" && payload.target_wallet_id == Some(payload.wallet_id) {
        return Err("Source and destination wallets must be different.".to_string());
    }
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&payload.user_id);

    if let Some(tid) = payload.id.filter(|v| *v > 0) {
        conn.execute(
            "UPDATE transactions SET type=?1, amount_paise=?2, date_millis=?3, wallet_id=?4, target_wallet_id=?5, category_id=?6, folder_id=?7, related_person=?8, description=?9, notes=?10, payment_method=?11, sync_status=?12, version=version+1, updated_at=?13 WHERE id=?14 AND user_id=?15",
            params![
                payload.tx_type, payload.amount_paise, payload.date_millis, payload.wallet_id,
                payload.target_wallet_id, payload.category_id, payload.folder_id,
                payload.related_person, payload.description, payload.notes, payload.payment_method,
                st, now, tid, payload.user_id
            ],
        ).map_err(|e| e.to_string())?;
        Ok(tid)
    } else {
        conn.execute(
            "INSERT INTO transactions (sync_id, user_id, type, amount_paise, date_millis, wallet_id, target_wallet_id, category_id, folder_id, related_person, description, notes, payment_method, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,?15,?15)",
            params![
                new_sync_id(), payload.user_id, payload.tx_type, payload.amount_paise, payload.date_millis,
                payload.wallet_id, payload.target_wallet_id, payload.category_id, payload.folder_id,
                payload.related_person, payload.description, payload.notes, payload.payment_method, st, now
            ],
        ).map_err(|e| e.to_string())?;
        Ok(conn.last_insert_rowid())
    }
}

#[tauri::command]
fn delete_transaction(user_id: String, id: i64, state: State<DbState>) -> Result<(), String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    conn.execute(
        "UPDATE transactions SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE id=?3 AND user_id=?4",
        params![sync_status_for(&user_id), now_millis(), id, user_id],
    ).map_err(|e| e.to_string())?;
    Ok(())
}

// --- SAVINGS GOALS & TRANSACTIONS ---

#[tauri::command]
fn save_savings_goal(
    user_id: String,
    id: Option<i64>,
    name: String,
    target_amount_paise: i64,
    initial_amount_paise: i64,
    target_date_millis: Option<i64>,
    icon_key: String,
    color_hex: String,
    description: String,
    state: State<DbState>,
) -> Result<i64, String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&user_id);
    if let Some(gid) = id.filter(|v| *v > 0) {
        conn.execute(
            "UPDATE savings_goals SET name=?1, target_amount_paise=?2, initial_amount_paise=?3, target_date_millis=?4, icon_key=?5, color_hex=?6, description=?7, sync_status=?8, version=version+1, updated_at=?9 WHERE id=?10 AND user_id=?11",
            params![name, target_amount_paise, initial_amount_paise, target_date_millis, icon_key, color_hex, description, st, now, gid, user_id],
        ).map_err(|e| e.to_string())?;
        Ok(gid)
    } else {
        conn.execute(
            "INSERT INTO savings_goals (sync_id, user_id, name, target_amount_paise, initial_amount_paise, start_date_millis, target_date_millis, icon_key, color_hex, description, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?6,?6)",
            params![new_sync_id(), user_id, name, target_amount_paise, initial_amount_paise, now, target_date_millis, icon_key, color_hex, description, st],
        ).map_err(|e| e.to_string())?;
        Ok(conn.last_insert_rowid())
    }
}

#[tauri::command]
fn delete_savings_goal(user_id: String, id: i64, state: State<DbState>) -> Result<(), String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    conn.execute(
        "UPDATE savings_goals SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE id=?3 AND user_id=?4",
        params![sync_status_for(&user_id), now_millis(), id, user_id],
    ).map_err(|e| e.to_string())?;
    Ok(())
}

#[tauri::command]
fn add_savings_transaction(
    user_id: String,
    goal_id: i64,
    wallet_id: i64,
    tx_type: String,
    amount_paise: i64,
    date_millis: i64,
    description: String,
    state: State<DbState>,
) -> Result<(), String> {
    if amount_paise <= 0 {
        return Err("Amount must be greater than zero.".to_string());
    }
    let mut conn = state.0.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&user_id);

    let ledger_type = if tx_type == "WITHDRAWAL" { "SAVINGS_WITHDRAWAL" } else { "SAVINGS_CONTRIBUTION" };
    tx.execute(
        "INSERT INTO transactions (sync_id, user_id, type, amount_paise, date_millis, wallet_id, reference_id, description, payment_method, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,'Transfer',?9,?10,?10)",
        params![new_sync_id(), user_id, ledger_type, amount_paise, date_millis, wallet_id, goal_id, description, st, now],
    ).map_err(|e| e.to_string())?;
    let tid = tx.last_insert_rowid();

    tx.execute(
        "INSERT INTO savings_transactions (sync_id, user_id, goal_id, wallet_id, transaction_id, type, amount_paise, date_millis, description, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?11)",
        params![new_sync_id(), user_id, goal_id, wallet_id, tid, if tx_type == "WITHDRAWAL" { "WITHDRAWAL" } else { "CONTRIBUTION" }, amount_paise, date_millis, description, st, now],
    ).map_err(|e| e.to_string())?;

    tx.commit().map_err(|e| e.to_string())?;
    Ok(())
}

// --- LENDING & BORROWING ---

#[tauri::command]
fn add_lending(
    user_id: String,
    person_name: String,
    amount_paise: i64,
    wallet_id: i64,
    lending_date_millis: i64,
    expected_return_date_millis: Option<i64>,
    description: String,
    notes: String,
    state: State<DbState>,
) -> Result<i64, String> {
    let mut conn = state.0.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&user_id);

    tx.execute(
        "INSERT INTO transactions (sync_id, user_id, type, amount_paise, date_millis, wallet_id, related_person, description, notes, payment_method, sync_status, created_at, updated_at) VALUES (?1,?2,'LENDING_GIVEN',?3,?4,?5,?6,?7,?8,'Cash',?9,?10,?10)",
        params![new_sync_id(), user_id, amount_paise, lending_date_millis, wallet_id, person_name, description, notes, st, now],
    ).map_err(|e| e.to_string())?;
    let tid = tx.last_insert_rowid();

    tx.execute(
        "INSERT INTO lendings (sync_id, user_id, person_name, amount_paise, wallet_id, transaction_id, lending_date_millis, expected_return_date_millis, description, notes, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?12)",
        params![new_sync_id(), user_id, person_name, amount_paise, wallet_id, tid, lending_date_millis, expected_return_date_millis, description, notes, st, now],
    ).map_err(|e| e.to_string())?;
    let lid = tx.last_insert_rowid();

    tx.commit().map_err(|e| e.to_string())?;
    Ok(lid)
}

#[tauri::command]
fn record_lending_repayment(
    user_id: String,
    lending_id: i64,
    wallet_id: i64,
    amount_paise: i64,
    date_millis: i64,
    notes: String,
    state: State<DbState>,
) -> Result<(), String> {
    let mut conn = state.0.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&user_id);

    let person: String = tx
        .query_row("SELECT person_name FROM lendings WHERE id=?1 AND user_id=?2", params![lending_id, user_id], |r| r.get(0))
        .map_err(|_| "Lending record not found.".to_string())?;

    tx.execute(
        "INSERT INTO transactions (sync_id, user_id, type, amount_paise, date_millis, wallet_id, reference_id, related_person, description, notes, payment_method, sync_status, created_at, updated_at) VALUES (?1,?2,'LENDING_REPAYMENT',?3,?4,?5,?6,?7,?8,?9,'Cash',?10,?11,?11)",
        params![new_sync_id(), user_id, amount_paise, date_millis, wallet_id, lending_id, person, format!("Repayment from {person}"), notes, st, now],
    ).map_err(|e| e.to_string())?;
    let tid = tx.last_insert_rowid();

    tx.execute(
        "INSERT INTO lending_repayments (sync_id, user_id, lending_id, wallet_id, transaction_id, amount_paise, date_millis, notes, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?10)",
        params![new_sync_id(), user_id, lending_id, wallet_id, tid, amount_paise, date_millis, notes, st, now],
    ).map_err(|e| e.to_string())?;

    tx.commit().map_err(|e| e.to_string())?;
    Ok(())
}

#[tauri::command]
fn add_borrowing(
    user_id: String,
    lender_name: String,
    amount_paise: i64,
    wallet_id: i64,
    borrowing_date_millis: i64,
    expected_repayment_date_millis: Option<i64>,
    description: String,
    notes: String,
    state: State<DbState>,
) -> Result<i64, String> {
    let mut conn = state.0.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&user_id);

    tx.execute(
        "INSERT INTO transactions (sync_id, user_id, type, amount_paise, date_millis, wallet_id, related_person, description, notes, payment_method, sync_status, created_at, updated_at) VALUES (?1,?2,'BORROWING_RECEIVED',?3,?4,?5,?6,?7,?8,'Cash',?9,?10,?10)",
        params![new_sync_id(), user_id, amount_paise, borrowing_date_millis, wallet_id, lender_name, description, notes, st, now],
    ).map_err(|e| e.to_string())?;
    let tid = tx.last_insert_rowid();

    tx.execute(
        "INSERT INTO borrowings (sync_id, user_id, lender_name, amount_paise, wallet_id, transaction_id, borrowing_date_millis, expected_repayment_date_millis, description, notes, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?12)",
        params![new_sync_id(), user_id, lender_name, amount_paise, wallet_id, tid, borrowing_date_millis, expected_repayment_date_millis, description, notes, st, now],
    ).map_err(|e| e.to_string())?;
    let bid = tx.last_insert_rowid();

    tx.commit().map_err(|e| e.to_string())?;
    Ok(bid)
}

#[tauri::command]
fn record_borrowing_repayment(
    user_id: String,
    borrowing_id: i64,
    wallet_id: i64,
    amount_paise: i64,
    date_millis: i64,
    notes: String,
    state: State<DbState>,
) -> Result<(), String> {
    let mut conn = state.0.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&user_id);

    let lender: String = tx
        .query_row("SELECT lender_name FROM borrowings WHERE id=?1 AND user_id=?2", params![borrowing_id, user_id], |r| r.get(0))
        .map_err(|_| "Borrowing record not found.".to_string())?;

    tx.execute(
        "INSERT INTO transactions (sync_id, user_id, type, amount_paise, date_millis, wallet_id, reference_id, related_person, description, notes, payment_method, sync_status, created_at, updated_at) VALUES (?1,?2,'BORROWING_REPAYMENT',?3,?4,?5,?6,?7,?8,?9,'Cash',?10,?11,?11)",
        params![new_sync_id(), user_id, amount_paise, date_millis, wallet_id, borrowing_id, lender, format!("Repayment to {lender}"), notes, st, now],
    ).map_err(|e| e.to_string())?;
    let tid = tx.last_insert_rowid();

    tx.execute(
        "INSERT INTO borrowing_repayments (sync_id, user_id, borrowing_id, wallet_id, transaction_id, amount_paise, date_millis, notes, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?10)",
        params![new_sync_id(), user_id, borrowing_id, wallet_id, tid, amount_paise, date_millis, notes, st, now],
    ).map_err(|e| e.to_string())?;

    tx.commit().map_err(|e| e.to_string())?;
    Ok(())
}

// --- BUDGETS ---

#[tauri::command]
fn save_budget(
    user_id: String,
    id: Option<i64>,
    name: String,
    category_id: Option<i64>,
    amount_paise: i64,
    period_type: String,
    start_date_millis: i64,
    end_date_millis: i64,
    alert_thresholds_csv: String,
    state: State<DbState>,
) -> Result<i64, String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&user_id);
    if let Some(bid) = id.filter(|v| *v > 0) {
        conn.execute(
            "UPDATE budgets SET name=?1, category_id=?2, amount_paise=?3, period_type=?4, start_date_millis=?5, end_date_millis=?6, alert_thresholds_csv=?7, sync_status=?8, version=version+1, updated_at=?9 WHERE id=?10 AND user_id=?11",
            params![name, category_id, amount_paise, period_type, start_date_millis, end_date_millis, alert_thresholds_csv, st, now, bid, user_id],
        ).map_err(|e| e.to_string())?;
        Ok(bid)
    } else {
        conn.execute(
            "INSERT INTO budgets (sync_id, user_id, name, category_id, amount_paise, period_type, start_date_millis, end_date_millis, alert_thresholds_csv, sync_status, created_at, updated_at) VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?11)",
            params![new_sync_id(), user_id, name, category_id, amount_paise, period_type, start_date_millis, end_date_millis, alert_thresholds_csv, st, now],
        ).map_err(|e| e.to_string())?;
        Ok(conn.last_insert_rowid())
    }
}

#[tauri::command]
fn delete_budget(user_id: String, id: i64, state: State<DbState>) -> Result<(), String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    conn.execute(
        "UPDATE budgets SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE id=?3 AND user_id=?4",
        params![sync_status_for(&user_id), now_millis(), id, user_id],
    ).map_err(|e| e.to_string())?;
    Ok(())
}

// --- SYNC BRIDGE COMMANDS ---

#[tauri::command]
fn get_unsynced_records(user_id: String, state: State<DbState>) -> Result<Value, String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    get_unsynced_records_json(&conn, &user_id)
}

#[tauri::command]
fn update_user_photo_url(photo_url: String, state: State<DbState>) -> Result<(), String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    conn.execute(
        "UPDATE auth_sessions SET photo_url=?1 WHERE id=1",
        params![photo_url.trim()],
    )
    .map_err(|e| e.to_string())?;
    Ok(())
}

#[tauri::command]
fn delete_folder_earning(user_id: String, id: i64, state: State<DbState>) -> Result<(), String> {
    let mut conn = state.0.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&user_id);
    let tx_ids: Vec<i64> = {
        let mut stmt = tx
            .prepare("SELECT transaction_id FROM earning_payments WHERE earning_id=?1 AND user_id=?2 AND is_deleted=0")
            .map_err(|e| e.to_string())?;
        let rows: Vec<i64> = stmt
            .query_map(params![id, user_id], |r| r.get(0))
            .map_err(|e| e.to_string())?
            .filter_map(Result::ok)
            .collect();
        rows
    };
    for tid in tx_ids {
        let _ = tx.execute(
            "UPDATE transactions SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE id=?3",
            params![st, now, tid],
        );
    }
    tx.execute(
        "UPDATE earning_payments SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE earning_id=?3",
        params![st, now, id],
    ).map_err(|e| e.to_string())?;
    tx.execute(
        "UPDATE earnings SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE id=?3 AND user_id=?4",
        params![st, now, id, user_id],
    ).map_err(|e| e.to_string())?;
    tx.commit().map_err(|e| e.to_string())?;
    Ok(())
}

#[tauri::command]
fn delete_lending(user_id: String, id: i64, state: State<DbState>) -> Result<(), String> {
    let mut conn = state.0.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&user_id);
    let main_tx: Option<i64> = tx
        .query_row("SELECT transaction_id FROM lendings WHERE id=?1 AND user_id=?2", params![id, user_id], |r| r.get(0))
        .ok();
    if let Some(tid) = main_tx {
        let _ = tx.execute("UPDATE transactions SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE id=?3", params![st, now, tid]);
    }
    let rep_txs: Vec<i64> = {
        let mut stmt = tx
            .prepare("SELECT transaction_id FROM lending_repayments WHERE lending_id=?1 AND user_id=?2 AND is_deleted=0")
            .map_err(|e| e.to_string())?;
        let rows: Vec<i64> = stmt
            .query_map(params![id, user_id], |r| r.get(0))
            .map_err(|e| e.to_string())?
            .filter_map(Result::ok)
            .collect();
        rows
    };
    for tid in rep_txs {
        let _ = tx.execute("UPDATE transactions SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE id=?3", params![st, now, tid]);
    }
    tx.execute("UPDATE lending_repayments SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE lending_id=?3", params![st, now, id]).map_err(|e| e.to_string())?;
    tx.execute("UPDATE lendings SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE id=?3 AND user_id=?4", params![st, now, id, user_id]).map_err(|e| e.to_string())?;
    tx.commit().map_err(|e| e.to_string())?;
    Ok(())
}

#[tauri::command]
fn delete_borrowing(user_id: String, id: i64, state: State<DbState>) -> Result<(), String> {
    let mut conn = state.0.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    let now = now_millis();
    let st = sync_status_for(&user_id);
    let main_tx: Option<i64> = tx
        .query_row("SELECT transaction_id FROM borrowings WHERE id=?1 AND user_id=?2", params![id, user_id], |r| r.get(0))
        .ok();
    if let Some(tid) = main_tx {
        let _ = tx.execute("UPDATE transactions SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE id=?3", params![st, now, tid]);
    }
    let rep_txs: Vec<i64> = {
        let mut stmt = tx
            .prepare("SELECT transaction_id FROM borrowing_repayments WHERE borrowing_id=?1 AND user_id=?2 AND is_deleted=0")
            .map_err(|e| e.to_string())?;
        let rows: Vec<i64> = stmt
            .query_map(params![id, user_id], |r| r.get(0))
            .map_err(|e| e.to_string())?
            .filter_map(Result::ok)
            .collect();
        rows
    };
    for tid in rep_txs {
        let _ = tx.execute("UPDATE transactions SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE id=?3", params![st, now, tid]);
    }
    tx.execute("UPDATE borrowing_repayments SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE borrowing_id=?3", params![st, now, id]).map_err(|e| e.to_string())?;
    tx.execute("UPDATE borrowings SET is_deleted=1, sync_status=?1, version=version+1, updated_at=?2 WHERE id=?3 AND user_id=?4", params![st, now, id, user_id]).map_err(|e| e.to_string())?;
    tx.commit().map_err(|e| e.to_string())?;
    Ok(())
}

#[tauri::command]
fn mark_records_synced(collection: String, sync_ids: Vec<String>, state: State<DbState>) -> Result<(), String> {
    let conn = state.0.lock().map_err(|e| e.to_string())?;
    mark_synced(&conn, &collection, &sync_ids)
}

#[tauri::command]
fn apply_remote_sync(user_id: String, bundle: RemoteSyncBundle, state: State<DbState>) -> Result<i64, String> {
    let mut conn = state.0.lock().map_err(|e| e.to_string())?;
    apply_remote_sync_bundle(&mut conn, &user_id, bundle)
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
            load_full_workspace,
            open_google_auth_window,
            save_google_auth_session,
            update_auth_tokens,
            update_last_sync,
            update_user_display_name,
            update_user_photo_url,
            sign_out_session,
            migrate_guest_data,
            save_app_settings,
            save_wallet,
            delete_wallet,
            save_cash_source,
            reorder_cash_source,
            delete_cash_source,
            add_cash_earning,
            record_cash_earning_payment,
            delete_cash_earning,
            save_income_folder,
            delete_income_folder,
            add_folder_earning,
            record_folder_earning_payment,
            delete_folder_earning,
            save_expense_category,
            delete_expense_category,
            save_transaction,
            delete_transaction,
            save_savings_goal,
            delete_savings_goal,
            add_savings_transaction,
            add_lending,
            record_lending_repayment,
            delete_lending,
            add_borrowing,
            record_borrowing_repayment,
            delete_borrowing,
            save_budget,
            delete_budget,
            get_unsynced_records,
            mark_records_synced,
            apply_remote_sync
        ])
        .run(tauri::generate_context!())
        .expect("error while running Walletto Desktop");
}
