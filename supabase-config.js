
// ⚡ Central Supabase Configuration
// New Star Creator Hub

(function () {
    "use strict";

    const SUPABASE_URL = "https://uzsusgoetrkujmofxcmb.supabase.co";
    const SUPABASE_ANON_KEY = "sb_publishable_Zz2hljevMsXBcK8c33UvFw_wuc2itVr";
    // Public publishable key for authenticated Edge Function/TUS requests.
    window.SUPABASE_ANON_KEY = SUPABASE_ANON_KEY;

    // Check Supabase SDK
    if (!window.supabase || typeof window.supabase.createClient !== "function") {
        console.error("Supabase SDK not loaded. Load Supabase CDN before supabase-config.js");
        return;
    }

    // Reuse existing client if already initialized
    let client = window.supabaseClient || window.cloudClient;

    if (!client) {
        client = window.supabase.createClient(
            SUPABASE_URL,
            SUPABASE_ANON_KEY,
            {
                auth: {
                    persistSession: true,
                    autoRefreshToken: true,
                    detectSessionInUrl: true
                },
                realtime: {
                    timeout: 30000
                }
            }
        );
    }

    // Make client available to every connected page
    window.supabaseClient = client;
    window.cloudClient = client;

    // Register the static-shell service worker on HTTPS pages.
    // It deliberately does not cache Supabase auth, database, storage, or function responses.
    if ("serviceWorker" in navigator && location.protocol === "https:") {
        window.addEventListener("load", function () {
            navigator.serviceWorker.register("/sw.js", { scope: "/" })
                .catch(function (error) {
                    console.warn("New Star offline shell could not be registered:", error);
                });
        }, { once: true });
    }

    // Global toast notification
    window.showGlobalFastToast = function (message) {
        let toast = document.getElementById("globalFastToast");

        if (!toast) {
            toast = document.createElement("div");
            toast.id = "globalFastToast";

            toast.style.cssText = `
                position: fixed;
                bottom: 90px;
                left: 50%;
                transform: translateX(-50%);
                background: rgba(20,20,25,0.95);
                border: 1px solid #25f4ee;
                color: #fff;
                padding: 10px 22px;
                border-radius: 30px;
                font-size: 12px;
                z-index: 999999;
                box-shadow: 0 5px 20px rgba(0,0,0,0.8);
                transition: opacity 0.3s ease;
                pointer-events: none;
                opacity: 0;
            `;

            document.body.appendChild(toast);
        }

        toast.textContent = String(message);
        toast.style.opacity = "1";

        clearTimeout(toast._hideTimer);

        toast._hideTimer = setTimeout(function () {
            toast.style.opacity = "0";
        }, 2200);
    };


    // Shared, public read-only runtime configuration for immediate web UI changes.
    window.NewStarRuntimeConfig = window.NewStarRuntimeConfig || {};
    let runtimeBanner = null;
    function renderRuntimeConfig(config) {
        const value = config && typeof config === "object" ? config : {};
        window.NewStarRuntimeConfig = value;
        document.documentElement.dataset.newStarMaintenance = value.maintenance_mode ? "true" : "false";
        document.documentElement.dataset.newStarLiveEnabled = value.feature_flags?.live_streaming === false ? "false" : "true";
        document.documentElement.dataset.newStarUploadEnabled = value.feature_flags?.allow_video_upload === false ? "false" : "true";
        const message = String(value.announcement || value.announcement_text || "").trim().slice(0, 240);
        if (!document.body) return;
        if (value.announcement_enabled !== true || !message) {
            runtimeBanner?.remove();
            runtimeBanner = null;
            return;
        }
        if (!runtimeBanner) {
            runtimeBanner = document.createElement("aside");
            runtimeBanner.id = "newStarRuntimeAnnouncement";
            runtimeBanner.setAttribute("role", "status");
            runtimeBanner.style.cssText = "position:fixed;z-index:2147483000;top:8px;left:10px;right:10px;max-width:900px;margin:auto;padding:11px 16px;border:1px solid #666;border-radius:12px;background:#20232bef;color:#fff;font:600 13px/1.45 system-ui;box-shadow:0 5px 22px #0008;text-align:center";
            document.body.appendChild(runtimeBanner);
        }
        runtimeBanner.textContent = message;
    }
    async function refreshRuntimeConfig() {
        try {
            const { data, error } = await client.from("app_runtime_config")
                .select("config,version").eq("id", true).maybeSingle();
            if (error) throw error;
            if (data?.config) {
                const cachedVersion = Number(sessionStorage.getItem("newstar_runtime_version") || 0);
                if (Number(data.version || 0) >= cachedVersion) {
                    sessionStorage.setItem("newstar_runtime_config", JSON.stringify(data.config));
                    sessionStorage.setItem("newstar_runtime_version", String(data.version || 0));
                    renderRuntimeConfig(data.config);
                    window.dispatchEvent(new CustomEvent("newstar:runtime-config", { detail: data.config }));
                }
            }
        } catch (error) {
            console.warn("New Star runtime config refresh deferred:", error);
        }
    }
    try {
        const cached = sessionStorage.getItem("newstar_runtime_config");
        if (cached) renderRuntimeConfig(JSON.parse(cached));
    } catch (_) {}
    window.addEventListener("load", function () {
        refreshRuntimeConfig();
        window.setInterval(refreshRuntimeConfig, 5 * 60 * 1000);
    }, { once: true });

    console.log("New Star Supabase connected successfully.");
})();
