use serde::{Deserialize, Serialize};
use std::io::{Read, Write};
use std::net::TcpListener;
use std::process::Command;
use std::time::{Duration, Instant};

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct GoogleAuthResult {
    pub uid: String,
    pub display_name: String,
    pub email: String,
    pub photo_url: String,
    pub id_token: String,
    pub refresh_token: String,
    pub created_at_millis: i64,
}

fn open_system_browser(url: &str) -> Result<(), String> {
    #[cfg(target_os = "windows")]
    {
        Command::new("cmd")
            .args(["/C", "start", "", url])
            .spawn()
            .map_err(|e| format!("Failed to open browser: {}", e))?;
        return Ok(());
    }
    #[cfg(target_os = "macos")]
    {
        Command::new("open")
            .arg(url)
            .spawn()
            .map_err(|e| format!("Failed to open browser: {}", e))?;
        return Ok(());
    }
    #[cfg(all(unix, not(target_os = "macos")))]
    {
        Command::new("xdg-open")
            .arg(url)
            .spawn()
            .map_err(|e| format!("Failed to open browser: {}", e))?;
        return Ok(());
    }
}

fn build_auth_page_html(api_key: &str, auth_domain: &str, project_id: &str) -> String {
    let cfg_json = serde_json::json!({
        "apiKey": api_key,
        "authDomain": auth_domain,
        "projectId": project_id
    })
    .to_string();

    format!(
        r#"<!doctype html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Sign in with Google — Wallettoᵐᵗ</title>
  <style>
    body {{
      margin: 0; min-height: 100vh; display: flex; align-items: center; justify-content: center;
      background: radial-gradient(circle at top, #173524, #0d1410);
      font-family: "Segoe UI", system-ui, sans-serif; color: #f3f7f4;
    }}
    .card {{
      width: 420px; max-width: 92vw; background: #19281f; border: 1px solid #2b4234;
      border-radius: 20px; padding: 32px; text-align: center; box-shadow: 0 24px 60px rgba(0,0,0,.45);
    }}
    .logo {{
      width: 56px; height: 56px; border-radius: 16px; margin: 0 auto 14px;
      background: linear-gradient(135deg, #00b04f, #007a36);
      display: flex; align-items: center; justify-content: center; font-size: 28px; font-weight: 800;
    }}
    h1 {{ margin: 0 0 6px; font-size: 22px; }}
    p {{ margin: 0 0 22px; color: #9ab0a3; font-size: 14px; line-height: 1.5; }}
    button {{
      width: 100%; padding: 13px 16px; border-radius: 12px; border: 0; font-size: 15px; font-weight: 600;
      background: #00b04f; color: #fff; cursor: pointer; transition: background .15s;
    }}
    button:hover {{ background: #00d25e; }}
    button:disabled {{ opacity: .6; cursor: wait; }}
    .status {{ margin-top: 16px; font-size: 13px; color: #9ab0a3; min-height: 20px; word-break: break-word; }}
    .err {{ color: #ff7979; }}
    .ok {{ color: #00e676; }}
  </style>
  <script src="https://www.gstatic.com/firebasejs/10.14.1/firebase-app-compat.js"></script>
  <script src="https://www.gstatic.com/firebasejs/10.14.1/firebase-auth-compat.js"></script>
</head>
<body>
  <div class="card">
    <div class="logo">W</div>
    <h1>Walletto<sup>mt</sup> Desktop</h1>
    <p>Sign in with your Google account to sync all Wallets, Cash Sources, Transactions, Savings, Debts, and Budgets with your Android Wallettoᵐᵗ app.</p>
    <button id="btnSignIn">Continue with Google</button>
    <div id="status" class="status">Ready to sign in securely via Firebase Auth...</div>
  </div>
  <script>
    const firebaseConfig = {cfg_json};
    const statusEl = document.getElementById("status");
    const btn = document.getElementById("btnSignIn");

    function setStatus(msg, cls) {{
      statusEl.textContent = msg;
      statusEl.className = "status " + (cls || "");
    }}

    firebase.initializeApp(firebaseConfig);
    const auth = firebase.auth();
    const provider = new firebase.auth.GoogleAuthProvider();
    provider.setCustomParameters({{ prompt: "select_account" }});

    async function completeDesktopSignIn(user) {{
      setStatus("Completing sign-in and linking Desktop workspace...", "");
      const idToken = await user.getIdToken(true);
      const refreshToken = user.refreshToken || "";
      const created = user.metadata && user.metadata.creationTime
        ? Date.parse(user.metadata.creationTime) || Date.now()
        : Date.now();
      const payload = {{
        uid: user.uid,
        displayName: user.displayName || (user.email ? user.email.split("@")[0] : "Walletto User"),
        email: user.email || "",
        photoUrl: user.photoURL || "",
        idToken,
        refreshToken,
        createdAtMillis: created
      }};
      const res = await fetch("/complete", {{
        method: "POST",
        headers: {{ "Content-Type": "application/json" }},
        body: JSON.stringify(payload)
      }});
      if (!res.ok) throw new Error("Desktop callback failed");
      btn.disabled = true;
      btn.textContent = "Signed In Successfully";
      setStatus("Signed in as " + (payload.email || payload.displayName) + "! You can close this browser tab and return to Wallettoᵐᵗ Desktop.", "ok");
    }}

    async function startFlow() {{
      btn.disabled = true;
      setStatus("Opening Google Sign-In popup...", "");
      try {{
        const result = await auth.signInWithPopup(provider);
        await completeDesktopSignIn(result.user);
      }} catch (err) {{
        if (err && (err.code === "auth/popup-blocked" || err.code === "auth/operation-not-supported-in-this-environment")) {{
          setStatus("Popup blocked — redirecting to Google Sign-In...", "");
          await auth.signInWithRedirect(provider);
        }} else {{
          btn.disabled = false;
          setStatus("Sign-in error: " + (err && err.message ? err.message : String(err)), "err");
        }}
      }}
    }}

    btn.addEventListener("click", startFlow);

    auth.getRedirectResult().then(async (res) => {{
      if (res && res.user) {{
        await completeDesktopSignIn(res.user);
      }}
    }}).catch((err) => {{
      setStatus("Redirect sign-in error: " + (err && err.message ? err.message : String(err)), "err");
    }});
  </script>
</body>
</html>"#
    )
}

fn read_http_request(stream: &mut std::net::TcpStream) -> Result<(String, String, Vec<u8>), String> {
    let _ = stream.set_read_timeout(Some(Duration::from_secs(10)));
    let mut buf = Vec::new();
    let mut chunk = [0u8; 4096];
    let mut header_end = None;
    let mut content_length: usize = 0;

    loop {
        let n = stream.read(&mut chunk).map_err(|e| e.to_string())?;
        if n == 0 {
            break;
        }
        buf.extend_from_slice(&chunk[..n]);
        if header_end.is_none() {
            if let Some(pos) = buf.windows(4).position(|w| w == b"\r\n\r\n") {
                header_end = Some(pos + 4);
                let header_str = String::from_utf8_lossy(&buf[..pos]);
                for line in header_str.lines() {
                    if let Some((k, v)) = line.split_once(':') {
                        if k.trim().eq_ignore_ascii_case("content-length") {
                            content_length = v.trim().parse::<usize>().unwrap_or(0);
                        }
                    }
                }
            }
        }
        if let Some(end) = header_end {
            if buf.len() >= end + content_length {
                break;
            }
        }
        if buf.len() > 2 * 1024 * 1024 {
            return Err("Request too large".to_string());
        }
    }

    let end = header_end.ok_or_else(|| "Malformed HTTP request".to_string())?;
    let header_str = String::from_utf8_lossy(&buf[..end]).to_string();
    let first_line = header_str.lines().next().unwrap_or("");
    let mut parts = first_line.split_whitespace();
    let method = parts.next().unwrap_or("GET").to_string();
    let path = parts.next().unwrap_or("/").to_string();
    let body = buf[end..buf.len().min(end + content_length)].to_vec();
    Ok((method, path, body))
}

fn write_http_response(stream: &mut std::net::TcpStream, status: &str, content_type: &str, body: &[u8]) {
    let headers = format!(
        "HTTP/1.1 {status}\r\nContent-Type: {content_type}\r\nContent-Length: {}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n",
        body.len()
    );
    let _ = stream.write_all(headers.as_bytes());
    let _ = stream.write_all(body);
    let _ = stream.flush();
}

/// Runs a temporary localhost Firebase Auth bridge (using Firebase's pre-authorized `localhost`
/// domain) in the user's real system browser so Google Sign-In works seamlessly on Windows
/// and produces the exact same Firebase UID as the Android APK.
pub fn run_google_sign_in_loopback(
    api_key: String,
    auth_domain: String,
    project_id: String,
) -> Result<GoogleAuthResult, String> {
    if api_key.trim().is_empty() || project_id.trim().is_empty() {
        return Err("Google Sign-In is not linked in this build yet. Add the GOOGLE_SERVICES_JSON secret in GitHub Settings -> Secrets -> Actions and rebuild.".to_string());
    }

    let listener_v4 = TcpListener::bind("127.0.0.1:0")
        .map_err(|e| format!("Failed to start local sign-in server: {}", e))?;
    let port = listener_v4
        .local_addr()
        .map_err(|e| e.to_string())?
        .port();
    listener_v4
        .set_nonblocking(true)
        .map_err(|e| e.to_string())?;

    // Best-effort IPv6 loopback listener on the same port for Windows 11 browsers resolving localhost -> ::1
    let listener_v6 = TcpListener::bind(format!("[::1]:{port}")).ok();
    if let Some(ref l6) = listener_v6 {
        let _ = l6.set_nonblocking(true);
    }

    let login_url = format!("http://localhost:{port}/login");
    open_system_browser(&login_url)?;

    let html_page = build_auth_page_html(&api_key, &auth_domain, &project_id);
    let deadline = Instant::now() + Duration::from_secs(240);

    while Instant::now() < deadline {
        let mut accepted = None;
        match listener_v4.accept() {
            Ok((stream, _)) => accepted = Some(stream),
            Err(ref e) if e.kind() == std::io::ErrorKind::WouldBlock => {}
            Err(e) => return Err(format!("Local sign-in server error: {}", e)),
        }
        if accepted.is_none() {
            if let Some(ref l6) = listener_v6 {
                if let Ok((stream, _)) = l6.accept() {
                    accepted = Some(stream);
                }
            }
        }

        if let Some(mut stream) = accepted {
            let _ = stream.set_nonblocking(false);
            if let Ok((method, path, body)) = read_http_request(&mut stream) {
                if method == "GET" && (path == "/" || path.starts_with("/login")) {
                    write_http_response(
                        &mut stream,
                        "200 OK",
                        "text/html; charset=utf-8",
                        html_page.as_bytes(),
                    );
                } else if method == "POST" && path == "/complete" {
                    match serde_json::from_slice::<GoogleAuthResult>(&body) {
                        Ok(result) if !result.uid.trim().is_empty() => {
                            write_http_response(
                                &mut stream,
                                "200 OK",
                                "application/json",
                                br#"{"ok":true}"#,
                            );
                            return Ok(result);
                        }
                        _ => {
                            write_http_response(
                                &mut stream,
                                "400 Bad Request",
                                "application/json",
                                br#"{"ok":false,"error":"Invalid auth payload"}"#,
                            );
                        }
                    }
                } else {
                    write_http_response(&mut stream, "404 Not Found", "text/plain", b"Not Found");
                }
            }
        } else {
            std::thread::sleep(Duration::from_millis(60));
        }
    }

    Err("Google Sign-In timed out after 4 minutes. Please try again.".to_string())
}
