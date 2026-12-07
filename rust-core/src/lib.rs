pub mod parser;
pub mod tun_bridge;
pub mod xray_config;

use crate::parser::{
    decode_component, decode_profile_title, parse_subscription_with_meta, parse_userinfo_meta,
    ServerConfig, SubscriptionPayloadResult, UserInfoMeta,
};
use crate::tun_bridge::{get_traffic_counters, reset_traffic_counters, run_tun_bridge};
use crate::xray_config::{
    build_xray_balancer_config_with_ports, build_xray_balancer_config_with_routing,
    build_xray_config_for_socks_probe, build_xray_config_with_ports,
    build_xray_config_with_routing, build_xray_multi_probe_config, build_xray_outbound_only_probe,
    RoutingOptions, LOCALHOST, SOCKS_PORT,
};
use jni::objects::{JClass, JString};
use jni::sys::{jboolean, jint, jlong, jlongArray, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use once_cell::sync::OnceCell;
use reqwest::dns::{Addrs, Name, Resolve, Resolving};
use reqwest::header::{HeaderMap, HeaderName, HeaderValue, USER_AGENT};
use reqwest::redirect::Policy;
use serde::{Deserialize, Serialize};
use std::net::{IpAddr, SocketAddr, ToSocketAddrs};
use std::process::Command;
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};
use tokio::net::TcpStream;
use tokio::runtime::Runtime;
use tokio::sync::{watch, Semaphore};
use tokio::task::{JoinHandle, JoinSet};
use url::Url;

const MAX_SUBSCRIPTION_BYTES: usize = 8 * 1024 * 1024;
const MAX_BATCH_PING_TARGETS: usize = 500;
const MAX_CONCURRENT_PINGS: usize = 16;

static RUNTIME: OnceCell<Runtime> = OnceCell::new();
static BRIDGE_STATE: OnceCell<Mutex<Option<BridgeSession>>> = OnceCell::new();

struct BridgeSession {
    shutdown_tx: watch::Sender<bool>,
    bridge_task: JoinHandle<()>,
}

fn runtime() -> &'static Runtime {
    RUNTIME.get_or_init(|| {
        tokio::runtime::Builder::new_multi_thread()
            .enable_all()
            .worker_threads(4)
            .build()
            .expect("Failed to initialize Tokio runtime")
    })
}

fn bridge_state() -> &'static Mutex<Option<BridgeSession>> {
    BRIDGE_STATE.get_or_init(|| Mutex::new(None))
}

fn safe_new_jstring<'local>(env: &mut JNIEnv<'local>, text: &str) -> jni::sys::jstring {
    match env.new_string(text) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

fn is_disallowed_ip(ip: IpAddr) -> bool {
    match ip {
        IpAddr::V4(v4) => {
            let oct = v4.octets();
            let is_cgnat = oct[0] == 100 && (oct[1] & 0b1100_0000) == 64;
            let is_benchmark = oct[0] == 198 && (oct[1] & 0xfe) == 18;
            v4.is_loopback()
                || v4.is_unspecified()
                || v4.is_link_local()
                || v4.is_private()
                || v4.is_broadcast()
                || v4.is_multicast()
                || v4.is_documentation()
                || is_cgnat
                || is_benchmark
                || oct[0] == 0
                || oct[0] >= 240
                || (oct[0] == 192 && oct[1] == 0 && oct[2] == 0)
        }
        IpAddr::V6(v6) => {
            if let Some(mapped) = v6.to_ipv4() {
                return is_disallowed_ip(IpAddr::V4(mapped));
            }
            let seg = v6.segments();
            if seg[..6] == [0x64, 0xff9b, 0, 0, 0, 0] {
                let bytes = v6.octets();
                return is_disallowed_ip(IpAddr::V4(std::net::Ipv4Addr::new(
                    bytes[12], bytes[13], bytes[14], bytes[15],
                )));
            }
            let is_ula = (seg[0] & 0xfe00) == 0xfc00;
            let is_unicast_link_local = (seg[0] & 0xffc0) == 0xfe80;
            v6.is_loopback()
                || v6.is_unspecified()
                || v6.is_multicast()
                || is_ula
                || is_unicast_link_local
                || (seg[0] == 0x2001 && seg[1] == 0x0db8)
                || (seg[0] == 0x64 && seg[1] == 0xff9b && seg[2] == 1)
                || seg[0] == 0x2002
                || (seg[0] & 0xffc0 == 0xfec0)
        }
    }
}

pub(crate) fn is_disallowed_subscription_host(url: &Url) -> bool {
    if url.scheme() != "https" || url.as_str().len() > 8192 {
        return true;
    }
    if !url.username().is_empty() || url.password().is_some() {
        return true;
    }
    let Some(host) = url.host_str() else {
        return true;
    };
    let lower = host.trim_end_matches('.').to_ascii_lowercase();
    if lower == "localhost"
        || lower.ends_with(".localhost")
        || lower.ends_with(".local")
        || lower.ends_with(".internal")
    {
        return true;
    }
    if let Ok(ip) = host.trim_matches(|c| c == '[' || c == ']').parse::<IpAddr>() {
        return is_disallowed_ip(ip);
    }
    false
}

/// Custom DNS resolver for reqwest that blocks DNS rebinding to loopback,
/// link-local, metadata (169.254.169.254), CGNAT, or private RFC1918 addresses.
struct SafeDnsResolver;

impl Resolve for SafeDnsResolver {
    fn resolve(&self, name: Name) -> Resolving {
        Box::pin(async move {
            let host = name.as_str().to_string();
            let addrs = tokio::task::spawn_blocking(move || {
                (host.as_str(), 0u16)
                    .to_socket_addrs()
                    .map(|iter| iter.collect::<Vec<SocketAddr>>())
            })
            .await
            .map_err(|e| Box::new(e) as Box<dyn std::error::Error + Send + Sync>)?
            .map_err(|e| Box::new(e) as Box<dyn std::error::Error + Send + Sync>)?;

            if addrs.is_empty() || addrs.iter().any(|addr| is_disallowed_ip(addr.ip())) {
                return Err(Box::new(std::io::Error::new(
                    std::io::ErrorKind::PermissionDenied,
                    "Blocked unsafe or private resolved IP address",
                ))
                    as Box<dyn std::error::Error + Send + Sync>);
            }

            let iter: Addrs = Box::new(addrs.into_iter());
            Ok(iter)
        })
    }
}

pub(crate) fn sanitize_external_url(raw: &str) -> Option<String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() || trimmed.len() > 2048 || trimmed.chars().any(|c| c.is_control() || c.is_whitespace()) {
        return None;
    }
    let parsed = Url::parse(trimmed).ok()?;
    match parsed.scheme() {
        "https" | "tg" => {}
        _ => return None,
    }
    if !parsed.username().is_empty() || parsed.password().is_some() {
        return None;
    }
    let host = parsed.host_str()?;
    if host.is_empty() {
        return None;
    }
    if let Ok(ip) = host.trim_matches(|c| c == '[' || c == ']').parse::<IpAddr>() {
        if is_disallowed_ip(ip) {
            return None;
        }
    }
    Some(trimmed.to_string())
}

#[no_mangle]
pub extern "system" fn Java_com_veyro_vpn_native_VeyroCore_initLogger(
    _env: JNIEnv,
    _class: JClass,
) {
    #[cfg(target_os = "android")]
    {
        android_logger::init_once(
            android_logger::Config::default()
                .with_max_level(if cfg!(debug_assertions) {
                    log::LevelFilter::Info
                } else {
                    log::LevelFilter::Warn
                })
                .with_tag("VeyroCore"),
        );
    }
    log::info!("VeyroCore Rust helpers initialized");
}

#[no_mangle]
pub extern "system" fn Java_com_veyro_vpn_native_VeyroCore_buildXrayConfig(
    mut env: JNIEnv,
    _class: JClass,
    server_json: JString,
    enable_tun: jboolean,
    socks_port: jint,
    http_port: jint,
    api_port: jint,
) -> jni::sys::jstring {
    let server_str: String = env.get_string(&server_json).map(Into::into).unwrap_or_default();
    if server_str.len() > MAX_SUBSCRIPTION_BYTES {
        return safe_new_jstring(&mut env, "");
    }
    let Ok(server) = serde_json::from_str::<ServerConfig>(&server_str) else {
        return safe_new_jstring(&mut env, "");
    };
    let s_port = u16::try_from(socks_port).unwrap_or(SOCKS_PORT);
    let h_port = u16::try_from(http_port).unwrap_or(10809);
    let a_port = u16::try_from(api_port).unwrap_or(10085);
    let json = build_xray_config_with_ports(&server, enable_tun != JNI_FALSE, s_port, h_port, a_port)
        .unwrap_or_default();
    safe_new_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_veyro_vpn_native_VeyroCore_buildXrayConfigWithRouting(
    mut env: JNIEnv,
    _class: JClass,
    server_json: JString,
    enable_tun: jboolean,
    socks_port: jint,
    http_port: jint,
    api_port: jint,
    bypass_ru: jboolean,
    bypass_cn: jboolean,
    block_ads: jboolean,
) -> jni::sys::jstring {
    let server_str: String = env.get_string(&server_json).map(Into::into).unwrap_or_default();
    if server_str.len() > MAX_SUBSCRIPTION_BYTES {
        return safe_new_jstring(&mut env, "");
    }
    let Ok(server) = serde_json::from_str::<ServerConfig>(&server_str) else {
        return safe_new_jstring(&mut env, "");
    };
    let s_port = u16::try_from(socks_port).unwrap_or(SOCKS_PORT);
    let h_port = u16::try_from(http_port).unwrap_or(10809);
    let a_port = u16::try_from(api_port).unwrap_or(10085);
    let opts = RoutingOptions {
        bypass_ru: bypass_ru != JNI_FALSE,
        bypass_cn: bypass_cn != JNI_FALSE,
        block_ads: block_ads != JNI_FALSE,
    };
    let json = build_xray_config_with_routing(&server, enable_tun != JNI_FALSE, s_port, h_port, a_port, opts)
        .unwrap_or_default();
    safe_new_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_veyro_vpn_native_VeyroCore_buildXrayPingConfig(
    mut env: JNIEnv,
    _class: JClass,
    server_json: JString,
) -> jni::sys::jstring {
    let server_str: String = env.get_string(&server_json).map(Into::into).unwrap_or_default();
    if server_str.len() > MAX_SUBSCRIPTION_BYTES {
        return safe_new_jstring(&mut env, "");
    }
    let Ok(server) = serde_json::from_str::<ServerConfig>(&server_str) else {
        return safe_new_jstring(&mut env, "");
    };
    let json = build_xray_config_for_socks_probe(&server, SOCKS_PORT).unwrap_or_default();
    safe_new_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_veyro_vpn_native_VeyroCore_buildXrayOutboundPingConfig(
    mut env: JNIEnv,
    _class: JClass,
    server_json: JString,
) -> jni::sys::jstring {
    let server_str: String = env.get_string(&server_json).map(Into::into).unwrap_or_default();
    if server_str.len() > MAX_SUBSCRIPTION_BYTES {
        return safe_new_jstring(&mut env, "");
    }
    let Ok(server) = serde_json::from_str::<ServerConfig>(&server_str) else {
        return safe_new_jstring(&mut env, "");
    };
    let json = build_xray_outbound_only_probe(&server).unwrap_or_default();
    safe_new_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_veyro_vpn_native_VeyroCore_buildXrayMultiProbeConfig(
    mut env: JNIEnv,
    _class: JClass,
    servers_json: JString,
    ports_json: JString,
) -> jni::sys::jstring {
    let servers_str: String = env.get_string(&servers_json).map(Into::into).unwrap_or_default();
    let ports_str: String = env.get_string(&ports_json).map(Into::into).unwrap_or_default();
    if servers_str.len() > MAX_SUBSCRIPTION_BYTES || ports_str.len() > 32_768 {
        return safe_new_jstring(&mut env, "");
    }
    let Ok(servers) = serde_json::from_str::<Vec<ServerConfig>>(&servers_str) else {
        return safe_new_jstring(&mut env, "");
    };
    let Ok(ports) = serde_json::from_str::<Vec<u16>>(&ports_str) else {
        return safe_new_jstring(&mut env, "");
    };
    let json = build_xray_multi_probe_config(&servers, &ports).unwrap_or_default();
    safe_new_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_veyro_vpn_native_VeyroCore_buildXrayBalancerConfig(
    mut env: JNIEnv,
    _class: JClass,
    members_json: JString,
    strategy: JString,
    probe_url: JString,
    enable_tun: jboolean,
    socks_port: jint,
    http_port: jint,
    api_port: jint,
) -> jni::sys::jstring {
    let members_str: String = env.get_string(&members_json).map(Into::into).unwrap_or_default();
    if members_str.len() > MAX_SUBSCRIPTION_BYTES {
        return safe_new_jstring(&mut env, "");
    }
    let Ok(members) = serde_json::from_str::<Vec<ServerConfig>>(&members_str) else {
        return safe_new_jstring(&mut env, "");
    };
    let strategy_str: String = env
        .get_string(&strategy)
        .map(Into::into)
        .unwrap_or_else(|_| "leastPing".to_string());
    let probe_str: String = env
        .get_string(&probe_url)
        .map(Into::into)
        .unwrap_or_else(|_| "https://www.gstatic.com/generate_204".to_string());
    let s_port = u16::try_from(socks_port).unwrap_or(SOCKS_PORT);
    let h_port = u16::try_from(http_port).unwrap_or(10809);
    let a_port = u16::try_from(api_port).unwrap_or(10085);
    let json = build_xray_balancer_config_with_ports(
        &members,
        &strategy_str,
        &probe_str,
        enable_tun != JNI_FALSE,
        s_port,
        h_port,
        a_port,
    )
    .unwrap_or_default();
    safe_new_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_veyro_vpn_native_VeyroCore_buildXrayBalancerConfigWithRouting(
    mut env: JNIEnv,
    _class: JClass,
    members_json: JString,
    strategy: JString,
    probe_url: JString,
    enable_tun: jboolean,
    socks_port: jint,
    http_port: jint,
    api_port: jint,
    bypass_ru: jboolean,
    bypass_cn: jboolean,
    block_ads: jboolean,
) -> jni::sys::jstring {
    let members_str: String = env.get_string(&members_json).map(Into::into).unwrap_or_default();
    if members_str.len() > MAX_SUBSCRIPTION_BYTES {
        return safe_new_jstring(&mut env, "");
    }
    let Ok(members) = serde_json::from_str::<Vec<ServerConfig>>(&members_str) else {
        return safe_new_jstring(&mut env, "");
    };
    let strategy_str: String = env
        .get_string(&strategy)
        .map(Into::into)
        .unwrap_or_else(|_| "leastPing".to_string());
    let probe_str: String = env
        .get_string(&probe_url)
        .map(Into::into)
        .unwrap_or_else(|_| "https://www.gstatic.com/generate_204".to_string());
    let s_port = u16::try_from(socks_port).unwrap_or(SOCKS_PORT);
    let h_port = u16::try_from(http_port).unwrap_or(10809);
    let a_port = u16::try_from(api_port).unwrap_or(10085);
    let opts = RoutingOptions {
        bypass_ru: bypass_ru != JNI_FALSE,
        bypass_cn: bypass_cn != JNI_FALSE,
        block_ads: block_ads != JNI_FALSE,
    };
    let json = build_xray_balancer_config_with_routing(
        &members,
        &strategy_str,
        &probe_str,
        enable_tun != JNI_FALSE,
        s_port,
        h_port,
        a_port,
        opts,
    )
    .unwrap_or_default();
    safe_new_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_veyro_vpn_native_VeyroCore_fetchAndParseSubscriptionWithHeaders(
    mut env: JNIEnv,
    _class: JClass,
    url: JString,
    user_agent: JString,
    hwid: JString,
    device_os: JString,
    ver_os: JString,
    device_model: JString,
    app_version: JString,
    timeout_secs: jint,
) -> jni::sys::jstring {
    let url_str: String = match env.get_string(&url) {
        Ok(s) => s.into(),
        Err(_) => return safe_new_jstring(&mut env, r#"{"error":"Invalid URL"}"#),
    };

    let parsed_url = match Url::parse(url_str.trim()) {
        Ok(u) if !is_disallowed_subscription_host(&u) => u,
        _ => {
            return safe_new_jstring(
                &mut env,
                r#"{"error":"Unsupported or unsafe subscription URL"}"#,
            )
        }
    };

    let ua_str: String = env
        .get_string(&user_agent)
        .map(Into::into)
        .unwrap_or_else(|_| "happ/4.12.0/android".to_string());
    let hwid_str: String = env.get_string(&hwid).map(Into::into).unwrap_or_default();
    let os_str: String = env
        .get_string(&device_os)
        .map(Into::into)
        .unwrap_or_else(|_| "Android".to_string());
    let ver_os_str: String = env.get_string(&ver_os).map(Into::into).unwrap_or_default();
    let model_str: String = env
        .get_string(&device_model)
        .map(Into::into)
        .unwrap_or_default();
    let app_ver_str: String = env
        .get_string(&app_version)
        .map(Into::into)
        .unwrap_or_default();

    let req_timeout_secs = (timeout_secs as u64).clamp(5, 20);

    let result = runtime().block_on(async move {
        let initial_is_https = parsed_url.scheme().eq_ignore_ascii_case("https");
        let mut headers = HeaderMap::new();
        if let Ok(v) = HeaderValue::from_str(&ua_str) {
            headers.insert(USER_AGENT, v);
        }
        // Security: never send device HWID or telemetry headers over cleartext HTTP
        if initial_is_https {
            insert_header(&mut headers, "x-hwid", &hwid_str);
            insert_header(&mut headers, "x-device-os", &os_str);
            insert_header(&mut headers, "x-ver-os", &ver_os_str);
            insert_header(&mut headers, "x-device-model", &model_str);
            insert_header(&mut headers, "x-app-version", &app_ver_str);
        }
        let sends_device_headers = headers.keys().any(|name| name.as_str().starts_with("x-"));
        let subscription_origin = parsed_url.origin();
        let redirect_policy = Policy::custom(move |attempt| {
            if attempt.previous().len() >= 5 {
                return attempt.stop();
            }
            if initial_is_https && !attempt.url().scheme().eq_ignore_ascii_case("https") {
                return attempt.error("Blocked HTTPS to HTTP redirect downgrade");
            }
            if sends_device_headers && attempt.url().origin() != subscription_origin {
                return attempt.error("Blocked cross-origin redirect with subscription device headers");
            }
            if is_disallowed_subscription_host(attempt.url()) {
                attempt.error("Blocked redirect to unsafe host")
            } else {
                attempt.follow()
            }
        });

        let client = reqwest::Client::builder()
            .no_proxy()
            .https_only(true)
            .connect_timeout(Duration::from_secs(req_timeout_secs.min(8)))
            .timeout(Duration::from_secs(req_timeout_secs))
            .redirect(redirect_policy)
            .dns_resolver(Arc::new(SafeDnsResolver))
            .default_headers(headers)
            .build()?;

        let mut resp = client.get(parsed_url).send().await?.error_for_status()?;

        if let Some(len) = resp.content_length() {
            if len as usize > MAX_SUBSCRIPTION_BYTES {
                anyhow::bail!("Subscription payload exceeds 8 MiB limit");
            }
        }

        let mut header_title: Option<String> = None;
        if let Some(val) = resp
            .headers()
            .get("profile-title")
            .and_then(|v| v.to_str().ok())
        {
            let decoded = decode_profile_title(val);
            if !decoded.is_empty() {
                header_title = Some(decoded);
            }
        }
        if header_title.is_none() {
            if let Some(cd) = resp
                .headers()
                .get("content-disposition")
                .and_then(|v| v.to_str().ok())
            {
                header_title = extract_filename_from_cd(cd);
            }
        }

        let mut desc_parts: Vec<String> = Vec::new();
        if let Some(announce) = resp
            .headers()
            .get("announce")
            .or_else(|| resp.headers().get("profile-description"))
            .and_then(|v| v.to_str().ok())
        {
            let decoded = decode_profile_title(announce);
            if !decoded.is_empty() {
                desc_parts.push(decoded);
            }
        }

        let header_userinfo: Option<UserInfoMeta> = resp
            .headers()
            .get("subscription-userinfo")
            .and_then(|v| v.to_str().ok())
            .and_then(parse_userinfo_meta);

        let header_update_interval: Option<u32> = resp
            .headers()
            .get("profile-update-interval")
            .and_then(|v| v.to_str().ok())
            .and_then(|s| s.trim().parse::<u32>().ok())
            .filter(|&h| h > 0);

        let header_web_url: Option<String> = resp
            .headers()
            .get("profile-web-page-url")
            .and_then(|v| v.to_str().ok())
            .and_then(sanitize_external_url);

        let header_support_url: Option<String> = resp
            .headers()
            .get("support-url")
            .and_then(|v| v.to_str().ok())
            .and_then(sanitize_external_url);

        let header_desc = if desc_parts.is_empty() {
            None
        } else {
            Some(desc_parts.join("\n"))
        };

        let mut raw_bytes = Vec::new();
        while let Some(chunk) = resp.chunk().await? {
            if raw_bytes.len() + chunk.len() > MAX_SUBSCRIPTION_BYTES {
                anyhow::bail!("Subscription payload exceeds 8 MiB limit");
            }
            raw_bytes.extend_from_slice(&chunk);
        }
        let body = String::from_utf8_lossy(&raw_bytes).into_owned();

        let mut parsed = parse_subscription_with_meta(
            &body,
            header_title.as_deref(),
            header_desc.as_deref(),
            header_userinfo,
            header_update_interval,
        );
        if header_web_url.is_some() {
            parsed.profile_web_page_url = header_web_url;
        }
        if header_support_url.is_some() {
            parsed.support_url = header_support_url;
        }
        Ok::<SubscriptionPayloadResult, anyhow::Error>(parsed)
    });

    match result {
        Ok(payload_result) => {
            let json = serde_json::to_string(&payload_result)
                .unwrap_or_else(|_| r#"{"servers":[]}"#.to_string());
            safe_new_jstring(&mut env, &json)
        }
        Err(e) => {
            let safe_msg = match e.downcast::<reqwest::Error>() {
                Ok(req_err) => req_err.without_url().to_string(),
                Err(orig) => orig.to_string(),
            };
            #[cfg(debug_assertions)]
            log::error!("Subscription retrieval failed");
            let err_json = serde_json::json!({ "error": safe_msg }).to_string();
            safe_new_jstring(&mut env, &err_json)
        }
    }
}

fn insert_header(headers: &mut HeaderMap, name: &'static str, value: &str) {
    let trimmed = value.trim();
    if trimmed.is_empty() {
        return;
    }
    if let (Ok(hn), Ok(hv)) = (
        HeaderName::from_bytes(name.as_bytes()),
        HeaderValue::from_str(trimmed),
    ) {
        headers.insert(hn, hv);
    }
}

fn extract_filename_from_cd(cd: &str) -> Option<String> {
    for part in cd.split(';') {
        let p = part.trim();
        if let Some(rest) = p.strip_prefix("filename*=") {
            let cleaned = rest.trim_matches('"');
            let value = cleaned
                .split_once("''")
                .map(|(_, v)| v)
                .unwrap_or(cleaned);
            let decoded = decode_component(value).trim().to_string();
            if !decoded.is_empty() {
                return Some(decoded);
            }
        } else if let Some(rest) = p.strip_prefix("filename=") {
            let decoded = decode_component(rest.trim_matches('"')).trim().to_string();
            if !decoded.is_empty() {
                return Some(decoded);
            }
        }
    }
    None
}

#[no_mangle]
pub extern "system" fn Java_com_veyro_vpn_native_VeyroCore_parseSubscriptionText(
    mut env: JNIEnv,
    _class: JClass,
    payload: JString,
) -> jni::sys::jstring {
    let text: String = match env.get_string(&payload) {
        Ok(s) => s.into(),
        Err(_) => return safe_new_jstring(&mut env, r#"{"servers":[]}"#),
    };
    if text.len() > MAX_SUBSCRIPTION_BYTES {
        return safe_new_jstring(&mut env, r#"{"error":"Payload exceeds 8 MiB limit"}"#);
    }
    let parsed = parse_subscription_with_meta(&text, None, None, None, None);
    let json = serde_json::to_string(&parsed).unwrap_or_else(|_| r#"{"servers":[]}"#.to_string());
    safe_new_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_veyro_vpn_native_VeyroCore_measurePingSocket(
    mut env: JNIEnv,
    _class: JClass,
    host: JString,
    port: jint,
    mode: JString,
    timeout_ms: jint,
) -> jlong {
    let host_str: String = env.get_string(&host).map(Into::into).unwrap_or_default();
    let mode_str: String = env
        .get_string(&mode)
        .map(Into::into)
        .unwrap_or_else(|_| "TCP".to_string());
    if host_str.trim().eq_ignore_ascii_case("balancer") || port == 0 {
        return -2;
    }
    if host_str.is_empty() || port < 0 || port > 65535 {
        return -1;
    }
    let timeout = timeout_ms.clamp(500, 30_000) as u64;

    runtime().block_on(async move {
        if mode_str.eq_ignore_ascii_case("ICMP") {
            measure_icmp_ping(host_str, timeout).await
        } else {
            measure_tcp_ping(host_str, port as u16, timeout).await
        }
    })
}

#[derive(Deserialize)]
struct PingTarget {
    id: String,
    host: String,
    port: u16,
    #[serde(default)]
    is_balancer: Option<bool>,
}

#[derive(Serialize)]
struct PingResult {
    id: String,
    ping_ms: i64,
}

#[no_mangle]
pub extern "system" fn Java_com_veyro_vpn_native_VeyroCore_measurePingsBatchSocket(
    mut env: JNIEnv,
    _class: JClass,
    targets_json: JString,
    mode: JString,
    timeout_ms: jint,
) -> jni::sys::jstring {
    let raw: String = env.get_string(&targets_json).map(Into::into).unwrap_or_default();
    let mode_str: String = env
        .get_string(&mode)
        .map(Into::into)
        .unwrap_or_else(|_| "TCP".to_string());
    let timeout = timeout_ms.clamp(500, 30_000) as u64;
    let targets: Vec<PingTarget> = serde_json::from_str(&raw).unwrap_or_default();

    let results = runtime().block_on(async move {
        let sem = Arc::new(Semaphore::new(MAX_CONCURRENT_PINGS));
        let mut join_set = JoinSet::new();
        for target in targets.into_iter().take(MAX_BATCH_PING_TARGETS) {
            let mode_c = mode_str.clone();
            let sem_c = sem.clone();
            join_set.spawn(async move {
                let _permit = sem_c.acquire().await;
                let ping = if target.is_balancer == Some(true)
                    || target.port == 0
                    || target.host.trim().eq_ignore_ascii_case("balancer")
                {
                    -2
                } else if target.host.trim().is_empty() {
                    -1
                } else if mode_c.eq_ignore_ascii_case("ICMP") {
                    measure_icmp_ping(target.host, timeout).await
                } else {
                    measure_tcp_ping(target.host, target.port, timeout).await
                };
                PingResult {
                    id: target.id,
                    ping_ms: ping,
                }
            });
        }

        let mut out = Vec::new();
        while let Some(res) = join_set.join_next().await {
            if let Ok(item) = res {
                out.push(item);
            }
        }
        out
    });

    let json = serde_json::to_string(&results).unwrap_or_else(|_| "[]".to_string());
    safe_new_jstring(&mut env, &json)
}

async fn measure_tcp_ping(host: String, port: u16, timeout_ms: u64) -> i64 {
    let start = Instant::now();
    let connect_res = tokio::time::timeout(
        Duration::from_millis(timeout_ms),
        TcpStream::connect((host.as_str(), port)),
    )
    .await;

    match connect_res {
        Ok(Ok(_stream)) => start.elapsed().as_millis().max(1) as i64,
        _ => -1,
    }
}

fn is_safe_icmp_host(host: &str) -> bool {
    let trimmed = host.trim();
    !trimmed.is_empty()
        && trimmed.len() <= 253
        && !trimmed.starts_with('-')
        && trimmed
            .bytes()
            .all(|b| b.is_ascii_alphanumeric() || matches!(b, b'.' | b'-' | b':'))
}

async fn measure_icmp_ping(host: String, timeout_ms: u64) -> i64 {
    if !is_safe_icmp_host(&host) {
        return -1;
    }
    #[cfg(not(windows))]
    let timeout_secs = ((timeout_ms + 999) / 1000).max(1);
    let ping_fut = tokio::task::spawn_blocking(move || {
        #[cfg(target_os = "android")]
        let bin = "/system/bin/ping";
        #[cfg(not(target_os = "android"))]
        let bin = "ping";

        let start = Instant::now();
        #[cfg(windows)]
        let output = Command::new(bin)
            .arg("-n")
            .arg("1")
            .arg("-w")
            .arg(timeout_ms.to_string())
            .arg(&host)
            .output();
        #[cfg(not(windows))]
        let output = Command::new(bin)
            .arg("-c")
            .arg("1")
            .arg("-W")
            .arg(timeout_secs.to_string())
            .arg(&host)
            .output();

        let Ok(out) = output else {
            return -1;
        };
        if !out.status.success() {
            return -1;
        }
        let stdout = String::from_utf8_lossy(&out.stdout);
        parse_ping_output_ms(&stdout).unwrap_or_else(|| start.elapsed().as_millis().max(1) as i64)
    });

    match tokio::time::timeout(Duration::from_millis(timeout_ms + 1000), ping_fut).await {
        Ok(Ok(ms)) => ms,
        _ => -1,
    }
}

fn parse_ping_output_ms(stdout: &str) -> Option<i64> {
    for token in stdout.split_whitespace() {
        if let Some(rest) = token
            .strip_prefix("time=")
            .or_else(|| token.strip_prefix("time<"))
        {
            let num_part = rest.trim_end_matches("ms");
            if let Ok(val) = num_part.parse::<f64>() {
                return Some((val.round() as i64).max(1));
            }
        }
    }
    None
}

#[no_mangle]
pub extern "system" fn Java_com_veyro_vpn_native_VeyroCore_startTunBridge(
    _env: JNIEnv,
    _class: JClass,
    tun_fd: jint,
    socks_port: jint,
) -> jboolean {
    if tun_fd < 0 {
        return JNI_FALSE;
    }
    stop_tun_bridge_internal();
    reset_traffic_counters();

    let port = u16::try_from(socks_port).unwrap_or(SOCKS_PORT);
    let (shutdown_tx, shutdown_rx) = watch::channel(false);
    let socks_addr: SocketAddr = match format!("{LOCALHOST}:{port}").parse() {
        Ok(addr) => addr,
        Err(_) => return JNI_FALSE,
    };

    let bridge_task = runtime().spawn(async move {
        if let Err(e) = run_tun_bridge(tun_fd, socks_addr, shutdown_rx).await {
            log::error!("TUN bridge stopped: {e}");
        }
    });

    let mut guard = bridge_state().lock().unwrap_or_else(|e| e.into_inner());
    *guard = Some(BridgeSession {
        shutdown_tx,
        bridge_task,
    });
    JNI_TRUE
}

#[no_mangle]
pub extern "system" fn Java_com_veyro_vpn_native_VeyroCore_stopTunBridge(
    _env: JNIEnv,
    _class: JClass,
) {
    stop_tun_bridge_internal();
}

fn stop_tun_bridge_internal() {
    let session = {
        let mut guard = bridge_state().lock().unwrap_or_else(|e| e.into_inner());
        guard.take()
    };
    if let Some(s) = session {
        let _ = s.shutdown_tx.send(true);
        let handle = s.bridge_task;
        let _ = runtime().block_on(async move {
            let _ = tokio::time::timeout(Duration::from_millis(350), handle).await;
        });
    }
}

#[no_mangle]
pub extern "system" fn Java_com_veyro_vpn_native_VeyroCore_getTrafficStats(
    env: JNIEnv,
    _class: JClass,
) -> jlongArray {
    let (rx, tx) = get_traffic_counters();
    let Ok(arr) = env.new_long_array(2) else {
        return std::ptr::null_mut();
    };
    let data = [rx as jlong, tx as jlong];
    let _ = env.set_long_array_region(&arr, 0, &data);
    arr.into_raw()
}

#[cfg(test)]
mod subscription_security_tests {
    use super::*;

    #[test]
    fn subscription_url_policy_rejects_cleartext_and_private_destinations() {
        for value in [
            "http://example.org/",
            "https://localhost./",
            "https://127.0.0.1/",
            "https://[::ffff:10.1.2.3]/",
            "https://[64:ff9b::a01:203]/",
            "https://240.0.0.1/",
            "https://name:secret@example.org/",
        ] {
            assert!(is_disallowed_subscription_host(&Url::parse(value).unwrap()));
        }
        assert!(!is_disallowed_subscription_host(&Url::parse("https://example.org/sub").unwrap()));
        assert!(!is_disallowed_subscription_host(&Url::parse("https://1.1.1.1/sub").unwrap()));
    }

    #[test]
    fn incomplete_share_links_are_rejected() {
        for value in ["vless://", "vless://@example.org:443", "hysteria2://", "hy2://@example.org:443", "https🙂пример"] {
            assert!(crate::parser::parse_share_uri(value).is_none());
        }
    }

    #[test]
    fn parser_handles_mutated_utf8_and_delimiters() {
        let alphabet = ['a', 'я', '🙂', '@', '%', '/', ':', '#', '?', '[', '}', '\n'];
        let mut state = 0x6a09e667u32;
        for prefix in ["", "vless://", "hy2://", "{", "["] {
            for length in 0..128 {
                let mut input = prefix.to_owned();
                for _ in 0..length {
                    state = state.wrapping_mul(1_664_525).wrapping_add(1_013_904_223);
                    input.push(alphabet[(state >> 16) as usize % alphabet.len()]);
                }
                let _ = crate::parser::parse_subscription_payload(&input);
                let _ = crate::parser::parse_share_uri(&input);
            }
        }
    }
}
