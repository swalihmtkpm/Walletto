import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const desktopRoot = path.resolve(__dirname, "..");
const repoRoot = path.resolve(desktopRoot, "..");
const distDir = path.join(desktopRoot, "dist");

fs.rmSync(distDir, { recursive: true, force: true });
fs.mkdirSync(path.join(distDir, "src"), { recursive: true });

const filesToCopy = [
  ["index.html", "index.html"],
  ["src/styles.css", "src/styles.css"],
  ["src/i18n.js", "src/i18n.js"],
  ["src/charts.js", "src/charts.js"],
  ["src/sync.js", "src/sync.js"],
  ["src/views.js", "src/views.js"],
  ["src/main.js", "src/main.js"]
];

for (const [srcRel, dstRel] of filesToCopy) {
  fs.copyFileSync(path.join(desktopRoot, srcRel), path.join(distDir, dstRel));
}

// Extract public Firebase client identifiers from app/google-services.json & firebase_applet_config.xml
// at build time so keys are never hardcoded in source control.
const firebaseConfig = {
  projectId: "",
  apiKey: "",
  authDomain: "",
  databaseId: "(default)",
  appId: ""
};

const googleServicesPath = path.join(repoRoot, "app", "google-services.json");
if (fs.existsSync(googleServicesPath)) {
  try {
    const gs = JSON.parse(fs.readFileSync(googleServicesPath, "utf8"));
    const projectId = gs?.project_info?.project_id || "";
    const client =
      (gs?.client || []).find(
        (c) => c?.client_info?.android_client_info?.package_name === "com.walletto.mt"
      ) || gs?.client?.[0];
    const apiKey = client?.api_key?.[0]?.current_key || "";
    const appId = client?.client_info?.mobilesdk_app_id || "";
    firebaseConfig.projectId = projectId;
    firebaseConfig.apiKey = apiKey;
    firebaseConfig.authDomain = projectId ? `${projectId}.firebaseapp.com` : "";
    firebaseConfig.appId = appId;
  } catch (err) {
    console.warn("Warning: could not parse app/google-services.json:", err.message);
  }
}

const appletConfigPath = path.join(
  repoRoot,
  "app",
  "src",
  "main",
  "res",
  "values",
  "firebase_applet_config.xml"
);
if (fs.existsSync(appletConfigPath)) {
  try {
    const xml = fs.readFileSync(appletConfigPath, "utf8");
    const match = xml.match(/name="firestore_database_id"[^>]*>([^<]+)</);
    if (match && match[1]?.trim()) {
      firebaseConfig.databaseId = match[1].trim();
    }
  } catch (err) {
    console.warn("Warning: could not parse firebase_applet_config.xml:", err.message);
  }
}

fs.writeFileSync(
  path.join(distDir, "firebase-config.json"),
  JSON.stringify(firebaseConfig, null, 2),
  "utf8"
);

console.log(
  `Prepared desktop dist/ (Firebase project: ${firebaseConfig.projectId || "not configured"}, DB: ${firebaseConfig.databaseId})`
);
