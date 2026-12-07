use base64::engine::general_purpose::{STANDARD, STANDARD_NO_PAD, URL_SAFE, URL_SAFE_NO_PAD};
use base64::Engine;
use serde::{Deserialize, Serialize};
use serde_json::Value;
use sha2::{Digest, Sha256};
use std::collections::HashMap;

const MAX_SERVERS_PER_SUBSCRIPTION: usize = 500;
const MAX_RAW_XRAY_JSON_BYTES: usize = 512 * 1024;

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct ServerConfig {
    pub id: String,
    #[serde(default = "default_protocol")]
    pub protocol: String,
    pub name: String,
    pub description: Option<String>,
    pub address: String,
    pub port: u16,
    pub uuid: String,
    pub security: String,
    pub flow: Option<String>,
    pub sni: Option<String>,
    pub fingerprint: Option<String>,
    pub public_key: Option<String>,
    pub short_id: Option<String>,
    pub spider_x: Option<String>,
    pub alpn: Vec<String>,
    pub network: String,
    pub header_type: Option<String>,
    pub path: Option<String>,
    pub host: Option<String>,
    pub xhttp_mode: Option<String>,
    pub xhttp_extra_json: Option<String>,
    pub fragment_json: Option<String>,
    #[serde(default)]
    pub obfs: Option<String>,
    #[serde(default)]
    pub obfs_password: Option<String>,
    #[serde(default)]
    pub port_hopping: Option<String>,
    #[serde(default)]
    pub hop_interval: Option<u32>,
    #[serde(default)]
    pub brutal_up: Option<String>,
    #[serde(default)]
    pub brutal_down: Option<String>,
    #[serde(default)]
    pub balancer_json: Option<String>,
    #[serde(default)]
    pub raw_xray_json: Option<String>,
    pub raw_uri: String,
    pub sort_order: i32,
}

fn default_protocol() -> String {
    "vless".to_string()
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct SubscriptionPayloadResult {
    pub title: Option<String>,
    pub description: Option<String>,
    pub used_traffic_bytes: Option<u64>,
    pub total_traffic_bytes: Option<u64>,
    pub expire_timestamp: Option<u64>,
    pub update_interval_hours: Option<u32>,
    pub profile_web_page_url: Option<String>,
    pub support_url: Option<String>,
    pub servers: Vec<ServerConfig>,
}

#[derive(Debug, Clone, Default)]
pub struct UserInfoMeta {
    pub used_bytes: Option<u64>,
    pub total_bytes: Option<u64>,
    pub expire_ts: Option<u64>,
}

pub fn parse_subscription_payload(payload: &str) -> Vec<ServerConfig> {
    parse_subscription_with_meta(payload, None, None, None, None).servers
}

pub fn parse_subscription_with_meta(
    payload: &str,
    header_title: Option<&str>,
    header_description: Option<&str>,
    header_userinfo: Option<UserInfoMeta>,
    header_update_interval_hours: Option<u32>,
) -> SubscriptionPayloadResult {
    let trimmed = payload.trim();
    if trimmed.is_empty() {
        let ui = header_userinfo.unwrap_or_default();
        return SubscriptionPayloadResult {
            title: header_title.map(ToString::to_string),
            description: header_description.map(ToString::to_string),
            used_traffic_bytes: ui.used_bytes,
            total_traffic_bytes: ui.total_bytes,
            expire_timestamp: ui.expire_ts,
            update_interval_hours: header_update_interval_hours,
            profile_web_page_url: None,
            support_url: None,
            servers: Vec::new(),
        };
    }

    let lower = trimmed.to_ascii_lowercase();
    let decoded = if trimmed.starts_with('{')
        || trimmed.starts_with('[')
        || lower.contains("vless://")
        || lower.contains("hysteria2://")
        || lower.contains("hy2://")
    {
        trimmed.to_string()
    } else {
        decode_base64_str(trimmed).unwrap_or_else(|| trimmed.to_string())
    };

    let decoded_trimmed = decoded.trim();
    if decoded_trimmed.starts_with('{') || decoded_trimmed.starts_with('[') {
        if let Some(json_result) = parse_json_subscription(
            decoded_trimmed,
            header_title,
            header_description,
            header_userinfo.clone(),
            header_update_interval_hours,
        ) {
            if !json_result.servers.is_empty() {
                return json_result;
            }
        }
    }

    let mut body_title: Option<String> = None;
    let mut body_desc_lines: Vec<String> = Vec::new();
    let mut body_userinfo: Option<UserInfoMeta> = None;
    let mut body_update_interval: Option<u32> = None;
    let mut body_web_url: Option<String> = None;
    let mut body_support_url: Option<String> = None;
    let mut servers = Vec::new();

    for line in decoded.lines().map(str::trim).filter(|l| !l.is_empty()) {
        if is_supported_share_uri(line) {
            if servers.len() >= MAX_SERVERS_PER_SUBSCRIPTION {
                continue;
            }
            let order = servers.len() as i32;
            if let Some(mut srv) = parse_share_uri(line) {
                srv.sort_order = order;
                servers.push(srv);
            }
        } else if let Some(comment) = line.strip_prefix('#').or_else(|| line.strip_prefix("//")) {
            let c = comment.trim();
            if let Some(val) = strip_prefix_ci(c, "profile-title:") {
                let decoded_val = decode_profile_title(val.trim());
                if !decoded_val.is_empty() {
                    body_title = Some(decoded_val);
                }
            } else if let Some(val) = strip_prefix_ci(c, "announce:") {
                let decoded_val = decode_profile_title(val.trim());
                if !decoded_val.is_empty() {
                    body_desc_lines.push(decoded_val);
                }
            } else if let Some(val) = strip_prefix_ci(c, "profile-description:") {
                let decoded_val = decode_profile_title(val.trim());
                if !decoded_val.is_empty() {
                    body_desc_lines.push(decoded_val);
                }
            } else if let Some(val) = strip_prefix_ci(c, "subscription-userinfo:") {
                if let Some(meta) = parse_userinfo_meta(val.trim()) {
                    body_userinfo = Some(meta);
                }
            } else if let Some(val) = strip_prefix_ci(c, "profile-update-interval:") {
                if let Ok(hours) = val.trim().parse::<u32>() {
                    if hours > 0 {
                        body_update_interval = Some(hours);
                    }
                }
            } else if let Some(val) = strip_prefix_ci(c, "profile-web-page-url:") {
                if let Some(safe) = crate::sanitize_external_url(val) {
                    body_web_url = Some(safe);
                }
            } else if let Some(val) = strip_prefix_ci(c, "support-url:") {
                if let Some(safe) = crate::sanitize_external_url(val) {
                    body_support_url = Some(safe);
                }
            } else if !c.is_empty() {
                body_desc_lines.push(c.to_string());
            }
        }
    }

    let title = header_title
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(ToString::to_string)
        .or(body_title);

    let mut desc_parts = Vec::new();
    if let Some(hd) = header_description.map(str::trim).filter(|s| !s.is_empty()) {
        desc_parts.push(hd.to_string());
    }
    for d in body_desc_lines {
        if !desc_parts.contains(&d) {
            desc_parts.push(d);
        }
    }
    let description = if desc_parts.is_empty() {
        None
    } else {
        Some(desc_parts.join("\n"))
    };

    let final_ui = header_userinfo.or(body_userinfo).unwrap_or_default();

    SubscriptionPayloadResult {
        title,
        description,
        used_traffic_bytes: final_ui.used_bytes,
        total_traffic_bytes: final_ui.total_bytes,
        expire_timestamp: final_ui.expire_ts,
        update_interval_hours: header_update_interval_hours.or(body_update_interval),
        profile_web_page_url: body_web_url,
        support_url: body_support_url,
        servers,
    }
}

fn is_supported_share_uri(line: &str) -> bool {
    strip_prefix_ci(line, "vless://").is_some()
        || strip_prefix_ci(line, "hysteria2://").is_some()
        || strip_prefix_ci(line, "hy2://").is_some()
}

pub fn parse_share_uri(raw_uri: &str) -> Option<ServerConfig> {
    let trimmed = raw_uri.trim();
    if strip_prefix_ci(trimmed, "vless://").is_some() {
        parse_vless_uri(trimmed)
    } else if strip_prefix_ci(trimmed, "hysteria2://").is_some()
        || strip_prefix_ci(trimmed, "hy2://").is_some()
    {
        parse_hysteria2_uri(trimmed)
    } else {
        None
    }
}

pub fn parse_hysteria2_uri(raw_uri: &str) -> Option<ServerConfig> {
    let trimmed = raw_uri.trim();
    let without_scheme = strip_prefix_ci(trimmed, "hysteria2://")
        .or_else(|| strip_prefix_ci(trimmed, "hy2://"))?;

    let (main_part, raw_fragment) = match without_scheme.find('#') {
        Some(idx) => (&without_scheme[..idx], &without_scheme[idx + 1..]),
        None => (without_scheme, ""),
    };

    let (authority_and_path, raw_query) = match main_part.find('?') {
        Some(idx) => (&main_part[..idx], &main_part[idx + 1..]),
        None => (main_part, ""),
    };

    let authority_part = authority_and_path
        .split('/')
        .next()
        .unwrap_or(authority_and_path);

    let (auth, host_port) = match authority_part.rfind('@') {
        Some(at_idx) => (
            decode_component(&authority_part[..at_idx]).trim().to_string(),
            authority_part[at_idx + 1..].trim(),
        ),
        None => (String::new(), authority_part.trim()),
    };
    if (authority_part.contains('@') && auth.is_empty()) || auth.chars().any(char::is_control) {
        return None;
    }

    let (address, port_str) = split_host_and_port_str(host_port)?;
    if address.is_empty() {
        return None;
    }

    let params = parse_query_params(raw_query);

    // Support port hopping ranges in authority (e.g. host:20000-50000) or query (?mport= / ?ports=)
    let mut port_hopping: Option<String> = None;
    let first_port: u16 = if port_str.contains('-') || port_str.contains(',') {
        port_hopping = Some(port_str.clone());
        parse_first_port(&port_str)?
    } else {
        port_str.parse::<u16>().ok().filter(|&p| p > 0)?
    };

    if port_hopping.is_none() {
        if let Some(mport) = non_empty(params.get("mport")).or_else(|| non_empty(params.get("ports"))) {
            if parse_first_port(&mport).is_some() {
                port_hopping = Some(mport);
            }
        }
    }

    let decoded_name = decode_component(raw_fragment).trim().to_string();
    let name = if decoded_name.is_empty() {
        "Hysteria2 Server".to_string()
    } else {
        decoded_name
    };

    let alpn = params
        .get("alpn")
        .map(|raw| {
            raw.split(',')
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(ToString::to_string)
                .collect::<Vec<_>>()
        })
        .unwrap_or_default();

    let obfs = non_empty(params.get("obfs")).filter(|o| !o.eq_ignore_ascii_case("none"));
    let obfs_password = non_empty(params.get("obfs-password"));
    let hop_interval = non_empty(params.get("hop-interval"))
        .and_then(|v| v.parse::<u32>().ok())
        .filter(|&v| v >= 5);
    let brutal_up = non_empty(params.get("up"));
    let brutal_down = non_empty(params.get("down"));

    let explicit_desc = non_empty(params.get("desc"))
        .or_else(|| non_empty(params.get("description")))
        .or_else(|| non_empty(params.get("remark")));

    let description = explicit_desc.or_else(|| Some("HYSTERIA2".to_string()));

    Some(ServerConfig {
        id: stable_id(trimmed),
        protocol: "hysteria".to_string(),
        name,
        description,
        address,
        port: first_port,
        uuid: auth,
        security: "tls".to_string(),
        flow: None,
        sni: non_empty(params.get("sni")),
        fingerprint: non_empty(params.get("fp")),
        public_key: None,
        short_id: None,
        spider_x: None,
        alpn,
        network: "hysteria".to_string(),
        header_type: None,
        path: None,
        host: None,
        xhttp_mode: None,
        xhttp_extra_json: None,
        fragment_json: None,
        obfs,
        obfs_password,
        port_hopping,
        hop_interval,
        brutal_up,
        brutal_down,
        balancer_json: None,
        raw_xray_json: None,
        raw_uri: trimmed.to_string(),
        sort_order: 0,
    })
}

fn split_host_and_port_str(host_port: &str) -> Option<(String, String)> {
    if host_port.starts_with('[') {
        let close = host_port.find(']')?;
        let host = host_port[1..close].to_string();
        let rest = &host_port[close + 1..];
        let port_str = if rest.is_empty() {
            "443".to_string()
        } else {
            rest.strip_prefix(':')?.to_string()
        };
        Some((host, port_str))
    } else if let Some(colon_idx) = host_port.rfind(':') {
        if colon_idx == 0 {
            return None;
        }
        Some((
            host_port[..colon_idx].to_string(),
            host_port[colon_idx + 1..].to_string(),
        ))
    } else {
        Some((host_port.to_string(), "443".to_string()))
    }
}

fn parse_first_port(port_expr: &str) -> Option<u16> {
    let first_seg = port_expr.split(',').next()?.trim();
    let first_num = first_seg.split('-').next()?.trim();
    first_num.parse::<u16>().ok().filter(|&p| p > 0)
}

fn parse_json_subscription(
    raw_json: &str,
    header_title: Option<&str>,
    header_description: Option<&str>,
    header_userinfo: Option<UserInfoMeta>,
    header_update_interval_hours: Option<u32>,
) -> Option<SubscriptionPayloadResult> {
    let val: Value = serde_json::from_str(raw_json).ok()?;
    let mut servers = Vec::new();
    let mut json_title: Option<String> = None;
    let mut json_interval: Option<u32> = None;
    let mut json_web_url: Option<String> = None;
    let mut json_support_url: Option<String> = None;

    match &val {
        Value::Array(items) => {
            for item in items.iter().take(MAX_SERVERS_PER_SUBSCRIPTION) {
                if servers.len() >= MAX_SERVERS_PER_SUBSCRIPTION {
                    break;
                }
                if let Some(link) = item.as_str() {
                    if let Some(mut srv) = parse_share_uri(link) {
                        srv.sort_order = servers.len() as i32;
                        servers.push(srv);
                    }
                } else if item.is_object() {
                    for mut srv in parse_json_host_entry(item) {
                        if servers.len() >= MAX_SERVERS_PER_SUBSCRIPTION {
                            break;
                        }
                        srv.sort_order = servers.len() as i32;
                        servers.push(srv);
                    }
                }
            }
        }
        Value::Object(map) => {
            json_title = map
                .get("title")
                .or_else(|| map.get("profileTitle"))
                .or_else(|| map.get("name"))
                .and_then(|v| v.as_str())
                .map(|s| s.trim().to_string())
                .filter(|s| !s.is_empty());

            json_interval = map
                .get("profileUpdateInterval")
                .or_else(|| map.get("updateIntervalHours"))
                .or_else(|| map.get("updateInterval"))
                .and_then(|v| v.as_u64().or_else(|| v.as_str().and_then(|s| s.trim().parse().ok())))
                .filter(|&h| h > 0)
                .and_then(|h| u32::try_from(h).ok());

            json_web_url = map
                .get("profileWebPageUrl")
                .or_else(|| map.get("webPageUrl"))
                .and_then(|v| v.as_str())
                .and_then(crate::sanitize_external_url);

            json_support_url = map
                .get("supportUrl")
                .and_then(|v| v.as_str())
                .and_then(crate::sanitize_external_url);

            if map.contains_key("outbounds") {
                for mut srv in parse_xray_json_servers(&val) {
                    if servers.len() >= MAX_SERVERS_PER_SUBSCRIPTION {
                        break;
                    }
                    srv.sort_order = servers.len() as i32;
                    servers.push(srv);
                }
            }

            let candidates = [
                map.get("links"),
                map.get("urls"),
                map.get("proxies"),
                map.get("configs"),
                map.get("servers"),
                map.get("hosts"),
                map.get("nodes"),
                map.get("data"),
                map.get("response").and_then(|r| r.get("links")),
                map.get("response").and_then(|r| r.get("configs")),
                map.get("response").and_then(|r| r.get("hosts")),
                map.get("response").and_then(|r| r.get("nodes")),
                map.get("response").and_then(|r| r.get("servers")),
                map.get("data").and_then(|r| r.get("links")),
                map.get("data").and_then(|r| r.get("hosts")),
                map.get("data").and_then(|r| r.get("servers")),
            ];
            for candidate in candidates.into_iter().flatten() {
                if let Some(arr) = candidate.as_array() {
                    for item in arr {
                        if servers.len() >= MAX_SERVERS_PER_SUBSCRIPTION {
                            break;
                        }
                        if let Some(link) = item.as_str() {
                            if let Some(mut srv) = parse_share_uri(link) {
                                srv.sort_order = servers.len() as i32;
                                servers.push(srv);
                            }
                        } else if item.is_object() {
                            for mut srv in parse_json_host_entry(item) {
                                if servers.len() >= MAX_SERVERS_PER_SUBSCRIPTION {
                                    break;
                                }
                                srv.sort_order = servers.len() as i32;
                                servers.push(srv);
                            }
                        }
                    }
                }
            }
        }
        _ => return None,
    }

    let ui = header_userinfo.unwrap_or_default();
    let title = header_title
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(ToString::to_string)
        .or(json_title);

    Some(SubscriptionPayloadResult {
        title,
        description: header_description.map(ToString::to_string),
        used_traffic_bytes: ui.used_bytes,
        total_traffic_bytes: ui.total_bytes,
        expire_timestamp: ui.expire_ts,
        update_interval_hours: header_update_interval_hours.or(json_interval),
        profile_web_page_url: json_web_url,
        support_url: json_support_url,
        servers,
    })
}

fn parse_json_host_entry(item: &Value) -> Vec<ServerConfig> {
    if item.get("outbounds").is_some() {
        return parse_xray_json_servers(item);
    }
    if let Some(nested) = item
        .get("config")
        .or_else(|| item.get("rawConfig"))
        .or_else(|| item.get("xrayConfig"))
        .or_else(|| item.get("xrayJson"))
    {
        let mut parsed = if let Some(s) = nested.as_str() {
            serde_json::from_str::<Value>(s)
                .ok()
                .map(|v| parse_xray_json_servers(&v))
                .unwrap_or_default()
        } else {
            parse_xray_json_servers(nested)
        };
        if !parsed.is_empty() {
            let parent_name = item
                .get("remarks")
                .or_else(|| item.get("remark"))
                .or_else(|| item.get("name"))
                .and_then(|v| v.as_str())
                .map(|s| s.trim().to_string())
                .filter(|s| !s.is_empty());
            if let Some(pname) = parent_name {
                if parsed.len() == 1 {
                    parsed[0].name = pname;
                }
            }
            return parsed;
        }
    }
    if let Some(uri) = item
        .get("link")
        .or_else(|| item.get("uri"))
        .or_else(|| item.get("url"))
        .and_then(|v| v.as_str())
    {
        if let Some(mut srv) = parse_share_uri(uri) {
            if let Some(pname) = item
                .get("remarks")
                .or_else(|| item.get("remark"))
                .or_else(|| item.get("name"))
                .and_then(|v| v.as_str())
                .map(|s| s.trim().to_string())
                .filter(|s| !s.is_empty())
            {
                srv.name = pname;
            }
            return vec![srv];
        }
    }
    Vec::new()
}

fn is_proxy_outbound(o: &Value) -> bool {
    o.get("protocol")
        .and_then(|p| p.as_str())
        .map(|p| {
            p.eq_ignore_ascii_case("vless")
                || p.eq_ignore_ascii_case("hysteria")
                || p.eq_ignore_ascii_case("trojan")
                || p.eq_ignore_ascii_case("shadowsocks")
                || p.eq_ignore_ascii_case("vmess")
        })
        .unwrap_or(false)
}

fn bounded_raw_json(raw: &str) -> Option<String> {
    if raw.len() <= MAX_RAW_XRAY_JSON_BYTES {
        Some(raw.to_string())
    } else {
        None
    }
}

fn parse_xray_json_servers(cfg: &Value) -> Vec<ServerConfig> {
    let Some(outbounds) = cfg.get("outbounds").and_then(|v| v.as_array()) else {
        return Vec::new();
    };

    let mut result = Vec::new();
    let mut consumed_outbound_indices: Vec<usize> = Vec::new();

    let cfg_name = cfg
        .get("remarks")
        .or_else(|| cfg.get("remark"))
        .or_else(|| cfg.get("name"))
        .or_else(|| cfg.get("ps"))
        .and_then(|v| v.as_str())
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty());

    let cfg_desc = cfg
        .get("description")
        .and_then(|v| v.as_str())
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty());

    let raw_repr = serde_json::to_string(cfg).unwrap_or_else(|_| "xray-json".to_string());
    let stored_raw_json = bounded_raw_json(&raw_repr);

    let balancers_arr = cfg
        .get("routing")
        .and_then(|r| r.get("balancers"))
        .and_then(|b| b.as_array())
        .filter(|arr| !arr.is_empty());

    let has_observatory = cfg.get("observatory").map(|v| v.is_object()).unwrap_or(false)
        || cfg
            .get("burstObservatory")
            .map(|v| v.is_object())
            .unwrap_or(false);

    if let Some(balancers_arr) = balancers_arr {
        let total_balancers = balancers_arr.len();
        for (bal_idx, balancer_obj) in balancers_arr.iter().enumerate() {
            let bal_tag = balancer_obj
                .get("tag")
                .and_then(|t| t.as_str())
                .map(|s| s.trim().to_string())
                .filter(|s| !s.is_empty());

            let strategy = balancer_obj
                .get("strategy")
                .and_then(|s| s.get("type"))
                .and_then(|t| t.as_str())
                .unwrap_or("leastPing")
                .to_string();

            let selectors: Vec<String> = balancer_obj
                .get("selector")
                .and_then(|s| s.as_array())
                .map(|arr| {
                    arr.iter()
                        .filter_map(|x| x.as_str().map(|s| s.to_string()))
                        .collect()
                })
                .unwrap_or_default();

            let fallback_tag = balancer_obj
                .get("fallbackTag")
                .and_then(|v| v.as_str())
                .map(|s| s.trim().to_string())
                .filter(|s| !s.is_empty());

            // Match all proxy outbounds matching selector prefixes OR fallbackTag (Remnawave docs.rw pattern)
            let mut matched_indices: Vec<usize> = outbounds
                .iter()
                .enumerate()
                .filter(|(_, o)| {
                    if !is_proxy_outbound(o) {
                        return false;
                    }
                    let tag = o.get("tag").and_then(|t| t.as_str()).unwrap_or("");
                    if selectors.is_empty() {
                        return true;
                    }
                    selectors.iter().any(|sel| tag.starts_with(sel))
                        || fallback_tag.as_deref() == Some(tag)
                })
                .map(|(i, _)| i)
                .collect();

            if let Some(ref fb) = fallback_tag {
                if let Some(pos) = matched_indices.iter().position(|&idx| {
                    outbounds[idx].get("tag").and_then(|t| t.as_str()) == Some(fb.as_str())
                }) {
                    let fb_idx = matched_indices.remove(pos);
                    matched_indices.insert(0, fb_idx);
                }
            }

            let members: Vec<ServerConfig> = matched_indices
                .iter()
                .filter_map(|&idx| {
                    parse_single_outbound_server(
                        cfg,
                        &outbounds[idx],
                        outbounds,
                        idx,
                        outbounds.len(),
                        None,
                    )
                })
                .collect();

            for &idx in &matched_indices {
                if !consumed_outbound_indices.contains(&idx) {
                    consumed_outbound_indices.push(idx);
                }
            }

            let name = match (&cfg_name, &bal_tag, total_balancers) {
                (Some(n), Some(bt), t) if t > 1 => format!("{n} · {bt}"),
                (Some(n), _, _) => n.clone(),
                (None, Some(bt), _) => bt.clone(),
                (None, None, _) => "Auto-Select (Xray JSON)".to_string(),
            };

            let balancer_meta = serde_json::json!({
                "strategy": strategy,
                "inlineMembers": members
            })
            .to_string();

            let desc = cfg_desc.clone().unwrap_or_else(|| {
                if members.is_empty() {
                    format!("Автовыбор · {strategy}")
                } else {
                    format!("Автовыбор · {} нод ({})", members.len(), strategy)
                }
            });
            let bal_id_seed = if total_balancers > 1 {
                format!(
                    "{raw_repr}::bal::{bal_idx}::{}",
                    bal_tag.as_deref().unwrap_or("")
                )
            } else {
                raw_repr.clone()
            };

            result.push(ServerConfig {
                id: stable_id(&bal_id_seed),
                protocol: "balancer".to_string(),
                name,
                description: Some(desc),
                address: "balancer".to_string(),
                port: 0,
                uuid: members
                    .first()
                    .map(|m| m.uuid.clone())
                    .unwrap_or_else(|| "balancer".to_string()),
                security: "none".to_string(),
                flow: None,
                sni: None,
                fingerprint: None,
                public_key: None,
                short_id: None,
                spider_x: None,
                alpn: Vec::new(),
                network: strategy,
                header_type: bal_tag,
                path: None,
                host: None,
                xhttp_mode: None,
                xhttp_extra_json: None,
                fragment_json: None,
                obfs: None,
                obfs_password: None,
                port_hopping: None,
                hop_interval: None,
                brutal_up: None,
                brutal_down: None,
                balancer_json: Some(balancer_meta),
                raw_xray_json: stored_raw_json.clone(),
                raw_uri: raw_repr.clone(),
                sort_order: 0,
            });
        }
    } else if has_observatory {
        // Xray JSON with observatory/burstObservatory (auto-select config without explicit routing.balancers)
        let proxy_indices: Vec<usize> = outbounds
            .iter()
            .enumerate()
            .filter(|(_, o)| is_proxy_outbound(o))
            .map(|(i, _)| i)
            .collect();
        let members: Vec<ServerConfig> = proxy_indices
            .iter()
            .filter_map(|&idx| {
                parse_single_outbound_server(cfg, &outbounds[idx], outbounds, idx, outbounds.len(), None)
            })
            .collect();
        consumed_outbound_indices.extend(proxy_indices);

        let name = cfg_name.clone().unwrap_or_else(|| "Auto-Select (Xray JSON)".to_string());
        let strategy = if cfg.get("burstObservatory").is_some() {
            "leastLoad".to_string()
        } else {
            "leastPing".to_string()
        };
        let balancer_meta = serde_json::json!({
            "strategy": strategy,
            "inlineMembers": members
        })
        .to_string();
        let desc = cfg_desc
            .clone()
            .unwrap_or_else(|| format!("Автовыбор · {} нод ({})", members.len(), strategy));

        result.push(ServerConfig {
            id: stable_id(&raw_repr),
            protocol: "balancer".to_string(),
            name,
            description: Some(desc),
            address: "balancer".to_string(),
            port: 0,
            uuid: members
                .first()
                .map(|m| m.uuid.clone())
                .unwrap_or_else(|| "balancer".to_string()),
            security: "none".to_string(),
            flow: None,
            sni: None,
            fingerprint: None,
            public_key: None,
            short_id: None,
            spider_x: None,
            alpn: Vec::new(),
            network: strategy,
            header_type: None,
            path: None,
            host: None,
            xhttp_mode: None,
            xhttp_extra_json: None,
            fragment_json: None,
            obfs: None,
            obfs_password: None,
            port_hopping: None,
            hop_interval: None,
            brutal_up: None,
            brutal_down: None,
            balancer_json: Some(balancer_meta),
            raw_xray_json: stored_raw_json.clone(),
            raw_uri: raw_repr.clone(),
            sort_order: 0,
        });
    }

    // Parse remaining standalone proxy outbounds
    let proxy_indices: Vec<usize> = outbounds
        .iter()
        .enumerate()
        .filter(|(idx, o)| is_proxy_outbound(o) && !consumed_outbound_indices.contains(idx))
        .map(|(idx, _)| idx)
        .collect();
    let standalone_count = proxy_indices.len();

    for idx in proxy_indices {
        let pass_raw = if standalone_count == 1 && result.is_empty() {
            stored_raw_json.as_deref()
        } else {
            None
        };
        if let Some(srv) = parse_single_outbound_server(
            cfg,
            &outbounds[idx],
            outbounds,
            idx,
            standalone_count,
            pass_raw,
        ) {
            result.push(srv);
        }
    }

    result
}

fn parse_single_outbound_server(
    cfg: &Value,
    primary_outbound: &Value,
    outbounds: &[Value],
    outbound_idx: usize,
    total_standalone_proxies: usize,
    raw_xray_json: Option<&str>,
) -> Option<ServerConfig> {

    let proto = primary_outbound
        .get("protocol")?
        .as_str()?
        .to_ascii_lowercase();

    let out_tag = primary_outbound
        .get("tag")
        .and_then(|v| v.as_str())
        .map(|s| s.trim().to_string())
        .filter(|t| !t.is_empty() && *t != "proxy");

    let out_remark = primary_outbound
        .get("remarks")
        .or_else(|| primary_outbound.get("remark"))
        .or_else(|| primary_outbound.get("name"))
        .or_else(|| primary_outbound.get("ps"))
        .and_then(|v| v.as_str())
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty());

    let cfg_remark = cfg
        .get("remarks")
        .or_else(|| cfg.get("remark"))
        .or_else(|| cfg.get("name"))
        .or_else(|| cfg.get("ps"))
        .and_then(|v| v.as_str())
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty());

    let name = if total_standalone_proxies > 1 {
        out_remark
            .or_else(|| match (&cfg_remark, &out_tag) {
                (Some(c), Some(t)) => Some(format!("{c} · {t}")),
                (None, Some(t)) => Some(t.clone()),
                (Some(c), None) => Some(format!("{c} #{}", outbound_idx + 1)),
                (None, None) => None,
            })
            .unwrap_or_else(|| {
                let base = if proto == "hysteria" { "Hysteria2" } else { "VLESS" };
                format!("{base} #{}", outbound_idx + 1)
            })
    } else {
        out_remark
            .or(cfg_remark)
            .or(out_tag.clone())
            .unwrap_or_else(|| if proto == "hysteria" { "Hysteria2 Server" } else { "VLESS Server" }.to_string())
    };

    let explicit_desc = cfg
        .get("description")
        .and_then(|v| v.as_str())
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty());

    let stream = primary_outbound.get("streamSettings").and_then(|v| v.as_object());
    let tls_obj = stream.and_then(|s| s.get("tlsSettings")).and_then(|v| v.as_object());

    if proto == "hysteria" {
        let settings = primary_outbound.get("settings")?;
        let address = settings.get("address")?.as_str()?.trim().to_string();
        let port = u16::try_from(settings.get("port")?.as_u64()?).ok()?;
        if address.is_empty() || port == 0 {
            return None;
        }
        let hy = stream.and_then(|s| s.get("hysteriaSettings")).and_then(|v| v.as_object());
        let auth = hy
            .and_then(|h| h.get("auth"))
            .and_then(|v| v.as_str())
            .unwrap_or("")
            .to_string();

        let sni = tls_obj
            .and_then(|o| o.get("serverName"))
            .and_then(|v| v.as_str())
            .map(|s| s.trim().to_string())
            .filter(|s| !s.is_empty());
        let alpn = tls_obj
            .and_then(|o| o.get("alpn"))
            .and_then(|v| v.as_array())
            .map(|arr| {
                arr.iter()
                    .filter_map(|x| x.as_str().map(|s| s.trim().to_string()))
                    .filter(|s| !s.is_empty())
                    .collect::<Vec<_>>()
            })
            .unwrap_or_default();

        let finalmask = stream.and_then(|s| s.get("finalmask")).and_then(|v| v.as_object());
        let mut obfs = None;
        let mut obfs_password = None;
        let mut port_hopping = None;
        let mut hop_interval = None;

        if let Some(udp_arr) = finalmask.and_then(|f| f.get("udp")).and_then(|v| v.as_array()) {
            for entry in udp_arr {
                match entry.get("type").and_then(|t| t.as_str()) {
                    Some("salamander") => {
                        obfs = Some("salamander".to_string());
                        obfs_password = entry
                            .get("settings")
                            .and_then(|s| s.get("password"))
                            .and_then(|v| v.as_str())
                            .map(ToString::to_string);
                    }
                    Some("udphop") => {
                        port_hopping = entry
                            .get("settings")
                            .and_then(|s| s.get("remotePorts"))
                            .and_then(|v| v.as_str())
                            .map(ToString::to_string);
                        hop_interval = entry
                            .get("settings")
                            .and_then(|s| s.get("interval"))
                            .and_then(|v| v.as_u64().or_else(|| v.as_str().and_then(|s| s.parse().ok())))
                            .and_then(|v| u32::try_from(v).ok());
                    }
                    _ => {}
                }
            }
        }

        let quic = finalmask.and_then(|f| f.get("quicParams")).and_then(|v| v.as_object());
        let brutal_up = quic
            .and_then(|q| q.get("brutalUp"))
            .and_then(|v| v.as_str())
            .map(ToString::to_string);
        let brutal_down = quic
            .and_then(|q| q.get("brutalDown"))
            .and_then(|v| v.as_str())
            .map(ToString::to_string);

        let raw_repr = serde_json::to_string(cfg).unwrap_or_else(|_| format!("hy2:{name}:{port}"));
        let id_seed = if total_standalone_proxies > 1 {
            format!("{raw_repr}::out::{outbound_idx}::{}", out_tag.as_deref().unwrap_or(""))
        } else {
            raw_repr.clone()
        };
        return Some(ServerConfig {
            id: stable_id(&id_seed),
            protocol: "hysteria".to_string(),
            name,
            description: explicit_desc.or_else(|| Some("HYSTERIA2".to_string())),
            address,
            port,
            uuid: auth,
            security: "tls".to_string(),
            flow: None,
            sni,
            fingerprint: None,
            public_key: None,
            short_id: None,
            spider_x: None,
            alpn,
            network: "hysteria".to_string(),
            header_type: None,
            path: None,
            host: None,
            xhttp_mode: None,
            xhttp_extra_json: None,
            fragment_json: None,
            obfs,
            obfs_password,
            port_hopping,
            hop_interval,
            brutal_up,
            brutal_down,
            balancer_json: None,
            raw_xray_json: raw_xray_json.map(ToString::to_string),
            raw_uri: raw_repr,
            sort_order: 0,
        });
    }

    if proto == "trojan" || proto == "shadowsocks" || proto == "vmess" {
        let settings = primary_outbound.get("settings")?;
        let srv_obj = settings
            .get("servers")
            .or_else(|| settings.get("vnext"))
            .and_then(|v| v.as_array())
            .and_then(|a| a.first());
        let address = srv_obj
            .and_then(|s| s.get("address"))
            .and_then(|v| v.as_str())
            .map(|s| s.trim().to_string())
            .filter(|s| !s.is_empty())?;
        let port = srv_obj
            .and_then(|s| s.get("port"))
            .and_then(|v| v.as_u64())
            .and_then(|p| u16::try_from(p).ok())
            .filter(|&p| p > 0)?;
        let uuid = srv_obj
            .and_then(|s| {
                s.get("password")
                    .or_else(|| s.get("id"))
                    .or_else(|| {
                        s.get("users")
                            .and_then(|u| u.as_array())
                            .and_then(|a| a.first())
                            .and_then(|u| u.get("id"))
                    })
            })
            .and_then(|v| v.as_str())
            .unwrap_or("xray-json")
            .to_string();
        let network = stream
            .and_then(|s| s.get("network"))
            .and_then(|v| v.as_str())
            .unwrap_or("tcp")
            .to_ascii_lowercase();
        let security = stream
            .and_then(|s| s.get("security"))
            .and_then(|v| v.as_str())
            .unwrap_or("none")
            .to_ascii_lowercase();
        let raw_repr = serde_json::to_string(cfg).unwrap_or_else(|_| format!("{proto}:{name}:{port}"));
        let id_seed = if total_standalone_proxies > 1 {
            format!("{raw_repr}::out::{outbound_idx}::{}", out_tag.as_deref().unwrap_or(""))
        } else {
            raw_repr.clone()
        };
        return Some(ServerConfig {
            id: stable_id(&id_seed),
            protocol: proto.clone(),
            name,
            description: explicit_desc.or_else(|| Some(format!("{} • Xray JSON", proto.to_ascii_uppercase()))),
            address,
            port,
            uuid,
            security,
            flow: None,
            sni: None,
            fingerprint: None,
            public_key: None,
            short_id: None,
            spider_x: None,
            alpn: Vec::new(),
            network,
            header_type: out_tag,
            path: None,
            host: None,
            xhttp_mode: None,
            xhttp_extra_json: None,
            fragment_json: None,
            obfs: None,
            obfs_password: None,
            port_hopping: None,
            hop_interval: None,
            brutal_up: None,
            brutal_down: None,
            balancer_json: None,
            raw_xray_json: raw_xray_json.map(ToString::to_string).or_else(|| bounded_raw_json(&raw_repr)),
            raw_uri: raw_repr,
            sort_order: 0,
        });
    }

    // VLESS JSON parsing
    let vnext = primary_outbound
        .get("settings")?
        .get("vnext")?
        .as_array()?
        .first()?;

    let address = vnext.get("address")?.as_str()?.trim().to_string();
    let port = u16::try_from(vnext.get("port")?.as_u64()?).ok()?;
    let user = vnext.get("users")?.as_array()?.first()?;
    let uuid = user.get("id")?.as_str()?.trim().to_string();
    let flow = user
        .get("flow")
        .and_then(|v| v.as_str())
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty());

    if address.is_empty() || uuid.is_empty() || port == 0 {
        return None;
    }

    let network = stream
        .and_then(|s| s.get("network"))
        .and_then(|v| v.as_str())
        .map(|s| s.to_ascii_lowercase())
        .unwrap_or_else(|| "tcp".to_string());

    let security = stream
        .and_then(|s| s.get("security"))
        .and_then(|v| v.as_str())
        .map(|s| s.to_ascii_lowercase())
        .unwrap_or_else(|| "none".to_string());

    let sec_obj = match security.as_str() {
        "reality" => stream.and_then(|s| s.get("realitySettings")).and_then(|v| v.as_object()),
        "tls" => tls_obj,
        _ => None,
    };

    let sni = sec_obj
        .and_then(|o| o.get("serverName"))
        .and_then(|v| v.as_str())
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty());
    let fingerprint = sec_obj
        .and_then(|o| o.get("fingerprint"))
        .and_then(|v| v.as_str())
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty());
    let public_key = sec_obj
        .and_then(|o| o.get("publicKey"))
        .and_then(|v| v.as_str())
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty());
    let short_id = sec_obj
        .and_then(|o| o.get("shortId"))
        .and_then(|v| v.as_str())
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty());
    let spider_x = sec_obj
        .and_then(|o| o.get("spiderX"))
        .and_then(|v| v.as_str())
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty());
    let alpn = sec_obj
        .and_then(|o| o.get("alpn"))
        .and_then(|v| v.as_array())
        .map(|arr| {
            arr.iter()
                .filter_map(|x| x.as_str().map(|s| s.trim().to_string()))
                .filter(|s| !s.is_empty())
                .collect::<Vec<_>>()
        })
        .unwrap_or_default();

    let mut path = None;
    let mut host = None;
    let mut xhttp_mode = None;
    let mut xhttp_extra_json = None;

    match network.as_str() {
        "xhttp" | "splithttp" => {
            let xobj = stream
                .and_then(|s| s.get("xhttpSettings").or_else(|| s.get("splithttpSettings")))
                .and_then(|v| v.as_object());
            if let Some(x) = xobj {
                path = x.get("path").and_then(|v| v.as_str()).map(ToString::to_string);
                host = x.get("host").and_then(|v| v.as_str()).map(ToString::to_string);
                xhttp_mode = x.get("mode").and_then(|v| v.as_str()).map(ToString::to_string);
                xhttp_extra_json = x.get("extra").and_then(|v| serde_json::to_string(v).ok());
            }
        }
        "ws" => {
            if let Some(ws) = stream.and_then(|s| s.get("wsSettings")).and_then(|v| v.as_object()) {
                path = ws.get("path").and_then(|v| v.as_str()).map(ToString::to_string);
                host = ws
                    .get("headers")
                    .and_then(|h| h.get("Host"))
                    .and_then(|v| v.as_str())
                    .map(ToString::to_string);
            }
        }
        "grpc" => {
            if let Some(grpc) = stream.and_then(|s| s.get("grpcSettings")).and_then(|v| v.as_object()) {
                path = grpc
                    .get("serviceName")
                    .and_then(|v| v.as_str())
                    .map(ToString::to_string);
            }
        }
        _ => {}
    }

    let dialer_tag = stream
        .and_then(|s| s.get("sockopt"))
        .and_then(|so| so.get("dialerProxy"))
        .and_then(|d| d.as_str());

    let fragment_json = if let Some(tag) = dialer_tag {
        outbounds
            .iter()
            .find(|o| o.get("tag").and_then(|t| t.as_str()) == Some(tag))
            .and_then(|o| o.get("settings"))
            .and_then(|s| s.get("fragment"))
            .and_then(|f| serde_json::to_string(f).ok())
    } else {
        stream
            .and_then(|s| s.get("finalmask"))
            .and_then(|fm| serde_json::to_string(fm).ok())
    };

    let normalized_net = if network == "splithttp" {
        "xhttp".to_string()
    } else {
        network
    };

    let description = explicit_desc.or_else(|| Some(build_clean_summary(&normalized_net, &security)));
    let raw_repr = serde_json::to_string(cfg).unwrap_or_else(|_| format!("{name}:{uuid}:{port}"));
    let id_seed = if total_standalone_proxies > 1 {
        format!("{raw_repr}::out::{outbound_idx}::{}", out_tag.as_deref().unwrap_or(""))
    } else {
        raw_repr.clone()
    };

    Some(ServerConfig {
        id: stable_id(&id_seed),
        protocol: "vless".to_string(),
        name,
        description,
        address,
        port,
        uuid,
        security,
        flow,
        sni,
        fingerprint,
        public_key,
        short_id,
        spider_x,
        alpn,
        network: normalized_net,
        header_type: None,
        path,
        host,
        xhttp_mode,
        xhttp_extra_json,
        fragment_json,
        obfs: None,
        obfs_password: None,
        port_hopping: None,
        hop_interval: None,
        brutal_up: None,
        brutal_down: None,
        balancer_json: None,
        raw_xray_json: raw_xray_json.map(ToString::to_string),
        raw_uri: raw_repr,
        sort_order: 0,
    })
}

pub fn build_clean_summary(network: &str, security: &str) -> String {
    if network.eq_ignore_ascii_case("xhttp")
        || network.eq_ignore_ascii_case("ws")
        || network.eq_ignore_ascii_case("grpc")
    {
        return format!("VLESS • {}", network.to_ascii_uppercase());
    }
    if security.eq_ignore_ascii_case("reality") || security.eq_ignore_ascii_case("tls") {
        return format!("VLESS • {}", security.to_ascii_uppercase());
    }
    "VLESS".to_string()
}

pub fn decode_profile_title(raw: &str) -> String {
    let trimmed = raw.trim();
    if let Some(b64) = strip_prefix_ci(trimmed, "base64:") {
        if let Some(decoded) = decode_base64_str(b64.trim()) {
            return decoded.trim().to_string();
        }
    }
    decode_component(trimmed).trim().to_string()
}

pub fn parse_userinfo_meta(raw: &str) -> Option<UserInfoMeta> {
    let mut upload: Option<u64> = None;
    let mut download: Option<u64> = None;
    let mut total: Option<u64> = None;
    let mut expire: Option<u64> = None;

    for part in raw.split(';') {
        let p = part.trim();
        if let Some((k, v)) = p.split_once('=') {
            let val = v.trim().parse::<u64>().ok();
            match k.trim().to_ascii_lowercase().as_str() {
                "upload" => upload = val,
                "download" => download = val,
                "total" => total = val,
                "expire" => expire = val,
                _ => {}
            }
        }
    }

    if upload.is_none() && download.is_none() && total.is_none() && expire.is_none() {
        return None;
    }

    let used = if upload.is_some() || download.is_some() {
        Some(upload.unwrap_or(0).saturating_add(download.unwrap_or(0)))
    } else {
        None
    };

    Some(UserInfoMeta {
        used_bytes: used,
        total_bytes: total,
        expire_ts: expire,
    })
}

fn strip_prefix_ci<'a>(s: &'a str, prefix: &str) -> Option<&'a str> {
    if s.get(..prefix.len())?.eq_ignore_ascii_case(prefix) {
        s.get(prefix.len()..)
    } else {
        None
    }
}

pub fn parse_vless_uri(raw_uri: &str) -> Option<ServerConfig> {
    let trimmed = raw_uri.trim();
    let without_scheme = strip_prefix_ci(trimmed, "vless://")?;
    let (main_part, raw_fragment) = match without_scheme.find('#') {
        Some(idx) => (&without_scheme[..idx], &without_scheme[idx + 1..]),
        None => (without_scheme, ""),
    };

    let (authority_part, raw_query) = match main_part.find('?') {
        Some(idx) => (&main_part[..idx], &main_part[idx + 1..]),
        None => (main_part, ""),
    };

    let at_idx = authority_part.rfind('@')?;
    if at_idx == 0 {
        return None;
    }

    let uuid = decode_component(&authority_part[..at_idx]).trim().to_string();
    let host_port = authority_part[at_idx + 1..].trim();
    let (address, port) = parse_host_port(host_port)?;

    if uuid.is_empty() || uuid.chars().any(char::is_control) || address.is_empty() || port == 0 {
        return None;
    }

    let params = parse_query_params(raw_query);
    let decoded_name = decode_component(raw_fragment).trim().to_string();
    let name = if decoded_name.is_empty() {
        "VLESS Server".to_string()
    } else {
        decoded_name
    };

    let security = non_empty(params.get("security"))
        .map(|s| s.to_ascii_lowercase())
        .unwrap_or_else(|| "none".to_string());

    let raw_network = non_empty(params.get("type"))
        .map(|s| s.to_ascii_lowercase())
        .unwrap_or_else(|| "tcp".to_string());
    let network = if raw_network == "splithttp" {
        "xhttp".to_string()
    } else {
        raw_network
    };

    let alpn = params
        .get("alpn")
        .map(|raw| {
            raw.split(',')
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(ToString::to_string)
                .collect::<Vec<_>>()
        })
        .unwrap_or_default();

    let fragment_json = non_empty(params.get("fm"));
    let xhttp_mode = non_empty(params.get("mode"));
    let flow = non_empty(params.get("flow"));

    let explicit_desc = non_empty(params.get("desc"))
        .or_else(|| non_empty(params.get("description")))
        .or_else(|| non_empty(params.get("remark")));

    let description = explicit_desc.or_else(|| Some(build_clean_summary(&network, &security)));

    Some(ServerConfig {
        id: stable_id(trimmed),
        protocol: "vless".to_string(),
        name,
        description,
        address,
        port,
        uuid,
        security,
        flow,
        sni: non_empty(params.get("sni")),
        fingerprint: non_empty(params.get("fp")),
        public_key: non_empty(params.get("pbk")),
        short_id: non_empty(params.get("sid")),
        spider_x: non_empty(params.get("spx")),
        alpn,
        network,
        header_type: non_empty(params.get("headerType")),
        path: non_empty(params.get("path")),
        host: non_empty(params.get("host")),
        xhttp_mode,
        xhttp_extra_json: non_empty(params.get("extra")),
        fragment_json,
        obfs: None,
        obfs_password: None,
        port_hopping: None,
        hop_interval: None,
        brutal_up: None,
        brutal_down: None,
        balancer_json: None,
        raw_xray_json: None,
        raw_uri: trimmed.to_string(),
        sort_order: 0,
    })
}

fn parse_host_port(host_port: &str) -> Option<(String, u16)> {
    if host_port.starts_with('[') {
        let close_bracket = host_port.find(']')?;
        let host = &host_port[1..close_bracket];
        let rest = &host_port[close_bracket + 1..];
        let port_str = rest.strip_prefix(':')?;
        let port = port_str.parse::<u16>().ok()?;
        Some((host.to_string(), port))
    } else {
        let colon_idx = host_port.rfind(':')?;
        if colon_idx == 0 {
            return None;
        }
        let host = &host_port[..colon_idx];
        let port = host_port[colon_idx + 1..].parse::<u16>().ok()?;
        Some((host.to_string(), port))
    }
}

fn parse_query_params(raw_query: &str) -> HashMap<String, String> {
    let mut map = HashMap::new();
    if raw_query.trim().is_empty() {
        return map;
    }

    for pair in raw_query.split('&') {
        if pair.is_empty() {
            continue;
        }
        match pair.find('=') {
            Some(eq_idx) => {
                let key = decode_component(&pair[..eq_idx]);
                let val = decode_component(&pair[eq_idx + 1..]);
                map.insert(key, val);
            }
            None => {
                let key = decode_component(pair);
                map.insert(key, String::new());
            }
        }
    }
    map
}

pub fn decode_component(input: &str) -> String {
    if input.is_empty() {
        return String::new();
    }
    let replaced = input.replace('+', " ");
    urlencoding::decode(&replaced)
        .map(|cow| cow.into_owned())
        .unwrap_or_else(|_| input.to_string())
}

fn non_empty(value: Option<&String>) -> Option<String> {
    value
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty())
}

fn decode_base64_str(input: &str) -> Option<String> {
    let cleaned: String = input.chars().filter(|c| !c.is_whitespace()).collect();
    if cleaned.is_empty() {
        return None;
    }
    let engines = [
        &STANDARD,
        &STANDARD_NO_PAD,
        &URL_SAFE,
        &URL_SAFE_NO_PAD,
    ];
    for engine in engines {
        if let Ok(bytes) = engine.decode(&cleaned) {
            if let Ok(text) = String::from_utf8(bytes) {
                return Some(text);
            }
        }
    }
    None
}

fn stable_id(raw_uri: &str) -> String {
    let mut hasher = Sha256::new();
    hasher.update(raw_uri.as_bytes());
    let digest = hasher.finalize();
    hex::encode(&digest[..16])
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn remnawave_advanced_balancer_with_fallback_tag() {
        let json = r#"{
            "remarks": "Auto Reality",
            "outbounds": [
                {
                    "tag": "proxy",
                    "protocol": "vless",
                    "settings": { "vnext": [{ "address": "fb.example.com", "port": 443, "users": [{ "id": "11111111-1111-1111-1111-111111111111" }] }] },
                    "streamSettings": { "network": "tcp", "security": "reality" }
                },
                {
                    "tag": "proxy-2",
                    "protocol": "vless",
                    "settings": { "vnext": [{ "address": "n2.example.com", "port": 443, "users": [{ "id": "22222222-2222-2222-2222-222222222222" }] }] },
                    "streamSettings": { "network": "tcp", "security": "reality" }
                },
                {
                    "tag": "proxy-3",
                    "protocol": "hysteria",
                    "settings": { "address": "n3.example.com", "port": 8443 },
                    "streamSettings": { "network": "hysteria", "security": "tls", "hysteriaSettings": { "auth": "secret" } }
                },
                { "tag": "direct", "protocol": "freedom" }
            ],
            "routing": {
                "balancers": [{
                    "tag": "my-balancer",
                    "selector": ["proxy-"],
                    "strategy": { "type": "leastLoad" },
                    "fallbackTag": "proxy"
                }]
            }
        }"#;

        let res = parse_subscription_payload(json);
        assert_eq!(res.len(), 1);
        assert_eq!(res[0].protocol, "balancer");
        assert_eq!(res[0].network, "leastLoad");
        assert_eq!(res[0].address, "balancer");
        assert_eq!(res[0].port, 0);
        assert!(res[0].raw_xray_json.is_some());
        let bal_json: Value = serde_json::from_str(res[0].balancer_json.as_deref().unwrap()).unwrap();
        let members = bal_json["inlineMembers"].as_array().unwrap();
        assert_eq!(members.len(), 3);
        assert_eq!(members[0]["address"], "fb.example.com");
    }

    #[test]
    fn json_array_of_xray_configs_parses_all_entries() {
        let json = r#"[
            {
                "remarks": "Node One",
                "outbounds": [
                    { "tag": "proxy", "protocol": "vless", "settings": { "vnext": [{ "address": "1.example.com", "port": 443, "users": [{ "id": "11111111-1111-1111-1111-111111111111" }] }] } }
                ]
            },
            {
                "remarks": "Auto Cluster",
                "outbounds": [
                    { "tag": "proxy-a", "protocol": "trojan", "settings": { "servers": [{ "address": "a.example.com", "port": 443, "password": "pw" }] } }
                ],
                "routing": {
                    "balancers": [{ "tag": "bal", "selector": ["proxy-"], "strategy": { "type": "leastPing" } }]
                }
            }
        ]"#;
        let res = parse_subscription_payload(json);
        assert_eq!(res.len(), 2);
        assert_eq!(res[0].name, "Node One");
        assert!(res[0].raw_xray_json.is_some());
        assert_eq!(res[1].name, "Auto Cluster");
        assert_eq!(res[1].protocol, "balancer");
        assert_eq!(res[1].address, "balancer");
        assert_eq!(res[1].port, 0);
        assert!(res[1].raw_xray_json.is_some());
    }

    #[test]
    fn multi_outbound_json_imports_all_hosts() {
        let json = r#"{
            "remarks": "Cluster",
            "outbounds": [
                {
                    "tag": "de-node",
                    "protocol": "vless",
                    "settings": { "vnext": [{ "address": "de.example.com", "port": 443, "users": [{ "id": "11111111-1111-1111-1111-111111111111" }] }] },
                    "streamSettings": { "network": "xhttp", "security": "tls" }
                },
                {
                    "tag": "fi-node",
                    "protocol": "vless",
                    "settings": { "vnext": [{ "address": "fi.example.com", "port": 443, "users": [{ "id": "22222222-2222-2222-2222-222222222222" }] }] },
                    "streamSettings": { "network": "tcp", "security": "reality" }
                }
            ]
        }"#;

        let res = parse_subscription_payload(json);
        assert_eq!(res.len(), 2);
        assert_ne!(res[0].id, res[1].id);
        assert_eq!(res[0].address, "de.example.com");
        assert_eq!(res[1].address, "fi.example.com");
    }
}
